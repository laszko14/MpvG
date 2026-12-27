//! Pauses the model when the phone cannot keep up, before the sound starts to break up.
//!
//! mpv filters the sound before it speeds it up, so at 3x a frame of 10 ms has to be done in 3.3 ms. The state is
//! shared by all filters, because mpv builds a new one after every seek.

use std::sync::atomic::{AtomicU32, Ordering::Relaxed};
use std::sync::Mutex;
use std::time::{Duration, Instant};

const FRAME_SECONDS: f32 = 0.01;
/// Load is the share of the available time that the model takes. The rest is for decoding and the other filters.
const MAX_LOAD: f32 = 0.8;
/// A lower playback speed starts the model again at once if this is what to expect.
const SAFE_LOAD: f32 = 0.6;
/// Time over which the load is averaged. mpv has about 0.2 s of sound in stock.
const AVERAGE_SECONDS: f32 = 0.5;
/// One slow frame says little, the phone may have been busy with something else.
const MAX_FRAME_LOAD: f32 = 3.0;
/// Frames that a trial takes. The sound of the model is not used yet; its memory fills up meanwhile.
const TRIAL_FRAMES: u32 = 50;
const FIRST_PAUSE: Duration = Duration::from_secs(5);
const LONGEST_PAUSE: Duration = Duration::from_secs(60);
/// After this long without trouble the next pause is short again.
const CALM: Duration = Duration::from_secs(60);

static SPEED: AtomicU32 = AtomicU32::new(1f32.to_bits());
pub static SHARED: Mutex<Guard> = Mutex::new(Guard::new());

pub fn set_speed(speed: f32) {
    if speed.is_finite() && speed > 0.0 {
        SPEED.store(speed.to_bits(), Relaxed);
    }
}

pub fn speed() -> f32 {
    f32::from_bits(SPEED.load(Relaxed))
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum State {
    Running { since: Option<Instant> },
    /// The model rests, the sound passes unchanged.
    Paused { until: Instant },
    /// The model works, but the sound still passes unchanged.
    Trial { frames: u32 },
}

pub struct Guard {
    state: State,
    load: f32,
    /// Seconds per frame when it last became too much
    cost: f32,
    pause: Duration,
}

impl Guard {
    pub const fn new() -> Self {
        Self { state: State::Running { since: None }, load: 0.0, cost: 0.0, pause: FIRST_PAUSE }
    }

    /// Whether the model should work on the next frame, and whether its sound may be used.
    pub fn next(&mut self, now: Instant, speed: f32) -> (bool, bool) {
        if let State::Paused { until } = self.state {
            if now >= until || self.cost * speed / FRAME_SECONDS < SAFE_LOAD {
                self.load = 0.0;
                self.state = State::Trial { frames: 0 };
            }
        }
        match self.state {
            State::Running { .. } => (true, true),
            State::Paused { .. } => (false, false),
            State::Trial { .. } => (true, false),
        }
    }

    /// Reports how long the model took for a frame.
    pub fn done(&mut self, now: Instant, speed: f32, took: Duration) {
        let load = (took.as_secs_f32() * speed / FRAME_SECONDS).min(MAX_FRAME_LOAD);
        let keep = (-FRAME_SECONDS / speed / AVERAGE_SECONDS).exp();
        self.load = keep * self.load + (1.0 - keep) * load;
        match &mut self.state {
            State::Running { since } => {
                let since = *since.get_or_insert(now);
                if self.load > MAX_LOAD {
                    if now - since > CALM {
                        self.pause = FIRST_PAUSE;
                    }
                    self.pause(now, speed, self.load);
                }
            }
            State::Trial { frames } => {
                *frames += 1;
                // The average has just started from zero, so take that into account
                let load = self.load / (1.0 - keep.powi(*frames as i32));
                if self.load > MAX_LOAD || *frames >= TRIAL_FRAMES && load > MAX_LOAD {
                    self.pause(now, speed, load);
                } else if *frames >= TRIAL_FRAMES {
                    self.load = load;
                    self.state = State::Running { since: Some(now) };
                }
            }
            State::Paused { .. } => {}
        }
    }

    fn pause(&mut self, now: Instant, speed: f32, load: f32) {
        self.cost = load * FRAME_SECONDS / speed;
        self.state = State::Paused { until: now + self.pause };
        self.pause = (self.pause * 2).min(LONGEST_PAUSE);
    }

    /// Share of the available time that the model takes on average.
    pub fn load(&self) -> f32 {
        if self.is_paused() { 0.0 } else { self.load }
    }

    pub fn is_paused(&self) -> bool {
        !matches!(self.state, State::Running { .. })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Plays `seconds` of film time at `speed` with a model that takes `ms` per frame. Returns the share of frames
    /// with clean sound and the most that the computing fell behind, in seconds.
    fn play(guard: &mut Guard, now: &mut Instant, seconds: f32, speed: f32, ms: impl Fn(usize) -> f32) -> (f32, f32) {
        let (mut clean, mut behind, mut worst) = (0, 0f32, 0f32);
        let frames = (seconds * speed / FRAME_SECONDS) as usize;
        for i in 0..frames {
            let (work, used) = guard.next(*now, speed);
            let budget = FRAME_SECONDS / speed;
            let mut took = 0.0;
            if work {
                took = ms(i) / 1000.0;
                guard.done(*now, speed, Duration::from_secs_f32(took));
            }
            behind = (behind + took - budget).max(0.0);
            worst = worst.max(behind);
            *now += Duration::from_secs_f32(took.max(budget));
            clean += used as usize;
        }
        (clean as f32 / frames as f32, worst)
    }

    #[test]
    fn fast_phone_never_pauses() {
        let (mut g, mut t) = (Guard::new(), Instant::now());
        for speed in [1.0, 2.0, 3.0] {
            assert_eq!(play(&mut g, &mut t, 60.0, speed, |_| 2.0).0, 1.0);
        }
    }

    #[test]
    fn slow_phone_pauses_in_time_and_returns() {
        let (mut g, mut t) = (Guard::new(), Instant::now());
        assert_eq!(play(&mut g, &mut t, 20.0, 1.0, |_| 4.5).0, 1.0);
        let (clean, behind) = play(&mut g, &mut t, 120.0, 3.0, |_| 4.5);
        assert!(clean < 0.05 && behind < 0.2, "{clean} {behind}");
        // Back to normal speed: a trial of half a second, then clean sound without waiting for the pause to end
        let (clean, _) = play(&mut g, &mut t, 20.0, 1.0, |_| 4.5);
        assert!(clean > 0.97, "{clean}");
    }

    #[test]
    fn much_too_slow() {
        let (mut g, mut t) = (Guard::new(), Instant::now());
        let (clean, behind) = play(&mut g, &mut t, 300.0, 1.0, |_| 20.0);
        assert!(clean < 0.01, "{clean}");
        assert!(behind < 0.45, "{behind}");
    }

    #[test]
    fn hiccups_do_no_harm() {
        let (mut g, mut t) = (Guard::new(), Instant::now());
        // 100 ms every 2 s
        assert_eq!(play(&mut g, &mut t, 60.0, 1.0, |i| if i % 200 == 150 { 100.0 } else { 3.0 }).0, 1.0);
    }

    #[test]
    fn heat_passes() {
        let (mut g, mut t) = (Guard::new(), Instant::now());
        play(&mut g, &mut t, 30.0, 1.0, |_| 9.5);
        assert!(g.is_paused());
        play(&mut g, &mut t, 61.0, 1.0, |_| 3.0);
        assert!(!g.is_paused());
    }
}
