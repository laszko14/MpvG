//! DeepFilterNet3 behind an interface that takes blocks of any size.

use std::collections::VecDeque;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::Mutex;
use std::time::Instant;

use df::tract::{DfParams, DfTract, ReduceMask, RuntimeParams};
use ndarray::{Array2, ArrayView2, ArrayViewMut2};

use crate::guard;
use crate::music::MusicDetector;

pub const SAMPLE_RATE: usize = 48_000;
/// The model works on frames of 10 ms.
pub const FRAME: usize = 480;
/// STFT overlap (one frame) and the two frames that the model looks ahead.
const MODEL_DELAY: usize = 3 * FRAME;
/// Output is always this many samples behind the input. A block may end one sample short of a full frame, so
/// `FRAME - 1` samples have to be in stock to answer every block at once.
pub const LATENCY: usize = MODEL_DELAY + FRAME - 1;

/// Below this the library would return the sound without its usual delay.
const MIN_LIMIT_DB: f32 = 0.1;
pub const DEFAULT_LIMIT_DB: f32 = 12.0;
/// The most that music is turned down while it is protected. Enough to hear a voice better, hardly noticeable.
const MUSIC_LIMIT_DB: f32 = 3.0;
/// The limit never changes faster than this per frame (24 dB per second down, 12 up).
const LIMIT_STEP_DOWN_DB: f32 = 0.24;
const LIMIT_STEP_UP_DB: f32 = 0.12;
/// Frames over which the sound goes from cleaned to unchanged and back when the model pauses.
const FADE_FRAMES: f32 = 5.0;

/// Loaded models with a clean state, by channel count. Loading takes long and mpv builds the filter anew after every
/// seek, so each filter gets a copy instead (the weights are shared).
static TEMPLATES: Mutex<[Option<Model>; 2]> = Mutex::new([None, None]);

#[derive(Clone)]
struct Model(DfTract);

// SAFETY: a model is only ever used by one thread at a time: the template under the lock, a copy by its owner.
unsafe impl Send for Model {}

fn load(channels: usize) -> Option<Model> {
    let params = RuntimeParams::new(
        channels,
        0.0,
        DEFAULT_LIMIT_DB,
        -15.0,
        35.0,
        35.0,
        // One mask for both channels keeps the voice in its place
        ReduceMask::MAX,
    );
    catch_unwind(|| DfTract::new(DfParams::default(), &params).ok())
        .ok()
        .flatten()
        .filter(|m| m.sr == SAMPLE_RATE && m.hop_size == FRAME && m.lookahead == 2 && m.fft_size == 2 * FRAME)
        .map(Model)
}

fn model(channels: usize) -> Option<Model> {
    let mut templates = TEMPLATES.lock().unwrap_or_else(|e| e.into_inner());
    let slot = templates.get_mut(channels.checked_sub(1)?)?;
    if slot.is_none() {
        *slot = load(channels);
    }
    slot.clone()
}

/// Loads the model for 1 or 2 channels ahead of time.
pub fn prepare(channels: usize) -> bool {
    model(channels).is_some()
}

pub struct Engine {
    channels: usize,
    /// None: the model failed. The sound then passes unchanged, with the same delay.
    model: Option<Model>,
    limit_db: f32,
    /// The limit in use, on its way to `limit_db` or to the one for music
    current_db: f32,
    protect_music: bool,
    detect_music: bool,
    detector: MusicDetector,
    /// Whether the model pauses when it takes too long
    guarded: bool,
    /// Share of the cleaned sound, below 1 only around a pause
    wet: f32,
    input: Array2<f32>,
    output: Array2<f32>,
    filled: usize,
    ready: Vec<VecDeque<f32>>,
    dry: Vec<VecDeque<f32>>,
}

impl Engine {
    pub fn new(channels: usize, guarded: bool) -> Self {
        Self {
            channels,
            model: model(channels),
            limit_db: DEFAULT_LIMIT_DB,
            current_db: f32::NAN,
            protect_music: true,
            detect_music: true,
            detector: MusicDetector::new(),
            guarded,
            // A pause goes on after a seek
            wet: if guarded && is_paused() { 0.0 } else { 1.0 },
            input: Array2::zeros((channels, FRAME)),
            output: Array2::zeros((channels, FRAME)),
            filled: 0,
            ready: vec![VecDeque::from(vec![0.0; FRAME - 1]); channels],
            dry: vec![VecDeque::from(vec![0.0; MODEL_DELAY]); channels],
        }
    }

    pub fn is_working(&self) -> bool {
        self.model.is_some()
    }

    /// Whether the output is the voice alone, and not the sound as it came because of a pause.
    pub fn is_at_work(&self) -> bool {
        self.model.is_some() && self.wet == 1.0
    }

    /// The most that noise is turned down, in dB.
    pub fn set_limit(&mut self, db: f32) {
        self.limit_db = if db.is_finite() { db.clamp(MIN_LIMIT_DB, 60.0) } else { DEFAULT_LIMIT_DB };
    }

    /// Whether music is turned down by `MUSIC_LIMIT_DB` at most.
    pub fn set_protect_music(&mut self, protect: bool) {
        self.protect_music = protect;
        self.detect_music = protect;
    }

    /// Whether [`Engine::music`] is kept up to date, without any effect on the sound.
    pub fn set_detect_music(&mut self, detect: bool) {
        self.detect_music = detect;
    }

    /// Whether the sound that the model takes away is noise (0) or music (1).
    pub fn music(&self) -> f32 {
        self.detector.music()
    }

    fn update_limit(&mut self) {
        let music = if self.protect_music { self.detector.music() } else { 0.0 };
        let target = self.limit_db + music * (self.limit_db.min(MUSIC_LIMIT_DB) - self.limit_db);
        let next = if self.current_db.is_nan() {
            target
        } else {
            self.current_db + (target - self.current_db).clamp(-LIMIT_STEP_DOWN_DB, LIMIT_STEP_UP_DB)
        };
        if next != self.current_db {
            self.current_db = next;
            if let Some(model) = &mut self.model {
                model.0.set_atten_lim(next);
            }
        }
    }

    pub fn push(&mut self, channel: usize, position: usize, sample: f32) {
        // A NaN would stay in the memory of the model forever
        self.input[(channel, position)] = if sample.is_finite() { sample } else { 0.0 };
    }

    /// Takes `samples` per channel from `input` and writes as many to `output`. The two may be the same memory.
    ///
    /// # Safety
    /// Every pointer must be valid for `samples` values.
    pub unsafe fn run(&mut self, input: &[*const f32], output: &[*mut f32], samples: usize) {
        let mut done = 0;
        while done < samples {
            let n = (FRAME - self.filled).min(samples - done);
            for (c, port) in input.iter().enumerate() {
                for i in 0..n {
                    self.push(c, self.filled + i, *port.add(done + i));
                }
            }
            self.filled += n;
            if self.filled == FRAME {
                self.filled = 0;
                self.process();
            }
            for (c, port) in output.iter().enumerate() {
                for i in 0..n {
                    *port.add(done + i) = self.ready[c].pop_front().unwrap_or(0.0);
                }
            }
            done += n;
        }
    }

    /// Like [`Engine::run`], with the samples by channel.
    pub fn run_in_place(&mut self, sound: &mut [Vec<f32>]) {
        let samples = sound.iter().map(Vec::len).min().unwrap_or(0);
        let output: Vec<*mut f32> = sound.iter_mut().map(|c| c.as_mut_ptr()).collect();
        let input: Vec<*const f32> = output.iter().map(|&c| c as *const f32).collect();
        // SAFETY: every channel holds at least `samples` values
        unsafe { self.run(&input, &output, samples) }
    }

    /// Cleans the full frame in `input`.
    pub fn process(&mut self) {
        let speed = guard::speed();
        let (work, use_it) = if self.guarded { shared_guard(|g| g.next(Instant::now(), speed)) } else { (true, true) };
        // The last frames before a pause still need the model, or the sound would jump
        let fading_out = !work && self.wet > 0.0;
        let ok = (work || fading_out) && self.model.is_some() && {
            let start = Instant::now();
            let ok = self.clean();
            if work && self.guarded {
                shared_guard(|g| g.done(Instant::now(), speed, start.elapsed()));
            }
            ok
        };
        let from = self.wet;
        self.wet = match (ok, use_it) {
            (true, true) => (from + 1.0 / FADE_FRAMES).min(1.0),
            (true, false) => (from - 1.0 / FADE_FRAMES).max(0.0),
            (false, _) => 0.0,
        };
        for c in 0..self.channels {
            self.dry[c].extend(self.input.row(c).iter());
            for i in 0..FRAME {
                let dry = self.dry[c].pop_front().unwrap_or(0.0);
                let wet = from + (self.wet - from) * (i + 1) as f32 / FRAME as f32;
                self.ready[c].push_back(if !ok || wet == 0.0 {
                    dry
                } else if wet == 1.0 {
                    self.output[(c, i)]
                } else {
                    dry + wet * (self.output[(c, i)] - dry)
                });
            }
        }
    }

    /// Runs the model from `input` to `output`; false when it has failed.
    fn clean(&mut self) -> bool {
        self.update_limit();
        let Self { model, input, output, .. } = self;
        let ok = match model {
            Some(model) => catch_unwind(AssertUnwindSafe(|| {
                let input: ArrayView2<f32> = input.view();
                let output: ArrayViewMut2<f32> = output.view_mut();
                model.0.process(input, output).is_ok()
            }))
            .unwrap_or(false),
            None => false,
        };
        let ok = ok && self.output.iter().all(|v| v.is_finite());
        if !ok {
            self.model = None;
        }
        if ok && self.detect_music {
            // Scaled up to what the model would remove without a limit
            let scale = 1.0 / (self.channels as f32 * (1.0 - 10f32.powf(-self.current_db / 20.0)));
            let Self { detector, dry, output, input, channels, .. } = self;
            detector.push((0..FRAME).map(|i| {
                let removed: f32 = (0..*channels)
                    .map(|c| dry[c].get(i).copied().unwrap_or(input[(c, i)]) - output[(c, i)])
                    .sum();
                removed * scale
            }));
        }
        ok
    }
}

fn shared_guard<T>(use_it: impl FnOnce(&mut guard::Guard) -> T) -> T {
    use_it(&mut guard::SHARED.lock().unwrap_or_else(|e| e.into_inner()))
}

/// Share of the available time that the model takes, 0 while it rests.
pub fn current_load() -> f32 {
    shared_guard(|g| g.load())
}

/// Whether the model rests because the phone cannot keep up.
pub fn is_paused() -> bool {
    shared_guard(|g| g.is_paused())
}
