//! Runs the engine on a thread of its own.
//!
//! mpv filters the sound on the thread that also hands the picture to the screen, and it asks for up to about half a
//! second of sound in one go. With the model on that thread the picture would wait and lose frames.

use std::collections::VecDeque;
use std::io;
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::Arc;
use std::thread::{Builder, JoinHandle};

use crate::dialogue::{Dialogue, Settings, DIALOGUE_LATENCY};
use crate::engine::{Engine, LATENCY, SAMPLE_RATE};

/// Sound in stock, so that a request can be answered while the model still works on it.
const STOCK: usize = SAMPLE_RATE / 2;

/// What works on the sound.
pub enum Processor {
    /// Noise removal only
    Classic(Engine),
    Dialogue(Dialogue),
}

impl Processor {
    fn latency(&self) -> usize {
        match self {
            Processor::Classic(_) => LATENCY,
            Processor::Dialogue(_) => DIALOGUE_LATENCY,
        }
    }

    fn run(&mut self, sound: &mut [Vec<f32>], settings: Settings) {
        match self {
            Processor::Classic(engine) => {
                engine.set_limit(settings.noise_db);
                engine.set_protect_music(settings.protect_music);
                engine.run_in_place(sound);
            }
            Processor::Dialogue(dialogue) => {
                dialogue.set(settings);
                dialogue.run(sound);
            }
        }
    }
}

struct Block {
    /// The samples by channel; cleaned in place
    sound: Vec<Vec<f32>>,
    settings: Settings,
}

pub struct Worker {
    /// None only while dropping
    todo: Option<Sender<Block>>,
    done: Receiver<Block>,
    ready: Vec<VecDeque<f32>>,
    latency: usize,
    stop: Arc<AtomicBool>,
    thread: Option<JoinHandle<()>>,
}

impl Worker {
    pub fn new(channels: usize, mut processor: Processor) -> io::Result<Self> {
        let latency = STOCK + processor.latency();
        let (todo, inbox) = channel::<Block>();
        let (outbox, done) = channel();
        let stop = Arc::new(AtomicBool::new(false));
        let stopped = stop.clone();
        let thread = Builder::new().name("denoise".into()).spawn(move || {
            for mut block in inbox {
                if stopped.load(Relaxed) {
                    break;
                }
                processor.run(&mut block.sound, block.settings);
                if outbox.send(block).is_err() {
                    break;
                }
            }
        })?;
        Ok(Self {
            todo: Some(todo),
            done,
            ready: vec![VecDeque::from(vec![0.0; STOCK]); channels],
            latency,
            stop,
            thread: Some(thread),
        })
    }

    /// Output is this many samples behind the input. FFmpeg takes the delay out again.
    pub fn latency(&self) -> usize {
        self.latency
    }

    /// Takes `samples` per channel from `input` and writes as many to `output`. Waits for the model only when the
    /// stock has run out. The two may be the same memory.
    ///
    /// # Safety
    /// Every pointer must be valid for `samples` values.
    pub unsafe fn run(
        &mut self,
        input: &[*const f32],
        output: &[*mut f32],
        samples: usize,
        settings: Settings,
    ) {
        let sound = input.iter().map(|&port| std::slice::from_raw_parts(port, samples).to_vec()).collect();
        if let Some(todo) = &self.todo {
            // Fails only when the thread has died; the sound then ends in silence below
            let _ = todo.send(Block { sound, settings });
        }
        while let Ok(block) = self.done.try_recv() {
            self.store(block);
        }
        while self.ready[0].len() < samples {
            match self.done.recv() {
                Ok(block) => self.store(block),
                Err(_) => break,
            }
        }
        for (ready, &port) in self.ready.iter_mut().zip(output) {
            for i in 0..samples {
                *port.add(i) = ready.pop_front().unwrap_or(0.0);
            }
        }
    }

    fn store(&mut self, block: Block) {
        for (ready, sound) in self.ready.iter_mut().zip(block.sound) {
            ready.extend(sound);
        }
    }
}

impl Drop for Worker {
    fn drop(&mut self) {
        // The library may be unloaded afterwards, so the thread has to be gone. It finishes one block at most.
        self.stop.store(true, Relaxed);
        self.todo = None;
        if let Some(thread) = self.thread.take() {
            let _ = thread.join();
        }
    }
}
