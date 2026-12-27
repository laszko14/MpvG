//! Puts the voice in front: takes music, effects and noise away from it and keeps its loudness even.
//!
//! The model gives the voice alone, and that is what everything here goes by. So quiet speech is raised by its own
//! level and not by that of the music, and in the gaps between words the background is not pulled up.

use std::collections::VecDeque;

use crate::engine::{Engine, FRAME, LATENCY, SAMPLE_RATE};

/// The sound waits this long, so that the leveler knows how loud a sentence is before it starts.
const LOOKAHEAD_FRAMES: usize = 60;
pub const DIALOGUE_LATENCY: usize = LATENCY + LOOKAHEAD_FRAMES * FRAME;

/// The model is asked for (almost) nothing but the voice. How much of the rest stays is decided here.
const VOICE_ONLY_DB: f32 = 60.0;
/// The most that music is turned down while it is protected.
const MUSIC_LIMIT_DB: f32 = 3.0;
/// The amounts never change faster than this per frame.
const AMOUNT_STEP_DB: f32 = 0.5;

/// Loudness of the voice that the leveler aims at, in dBFS (RMS).
const TARGET_DB: f32 = -20.0;
/// A quieter "voice" is a leftover of something else, and so is what is this much below the loudest voice. That one is
/// forgotten by 1.5 dB per second.
const SILENCE_DB: f32 = -58.0;
const SILENCE_RANGE_DB: f32 = 32.0;
const LOUDEST_STEP_DB: f32 = 0.015;
/// The level is that of the loudest `MEAN_FRAMES` among the last `LEVEL_FRAMES` of the sentence, a bit less.
const MEAN_FRAMES: usize = 20;
const LEVEL_FRAMES: usize = 250;
const PEAK_TO_LEVEL_DB: f32 = 1.5;
/// A pause this long ends a sentence. The next one may be somebody else's, so it is measured anew.
const PAUSE_FRAMES: usize = 40;
/// A sentence is not taken for much quieter than the one before until this much of it is known.
const UNSURE_FRAMES: usize = 60;
const UNSURE_DB: f32 = 5.0;
const MAX_CUT_DB: f32 = 12.0;
/// While somebody speaks the gain moves slowly, which nobody hears: 25 dB per second down, 10 up.
const GAIN_STEP_DOWN_DB: f32 = 0.25;
const GAIN_STEP_UP_DB: f32 = 0.1;
/// Before a sentence it has to get there in time.
const GAIN_STEP_PAUSE_DB: f32 = 0.7;
/// A shout may be this much above the target, and is turned down at once.
const SHOUT_FRAMES: usize = 10;
const SHOUT_DB: f32 = 8.0;
const GAIN_STEP_SHOUT_DB: f32 = 1.0;
/// Everything together is raised to this much above the target at most. So a quiet voice in loud music is not raised,
/// because the music would be, too.
const MIX_FRAMES: usize = 40;
const MIX_DB: f32 = 4.0;
/// After this long without a voice the gain goes back to 0 dB, 10 dB per second. Until then it stays.
const HOLD_FRAMES: u32 = 100;
const GAIN_STEP_BACK_DB: f32 = 0.1;

fn gain(db: f32) -> f32 {
    10f32.powf(db / 20.0)
}

/// What the user chose, in the order of the controls `c0`..`c4`.
#[derive(Clone, Copy, Debug, Default)]
pub struct Settings {
    /// The most that noise is turned down
    pub noise_db: f32,
    /// Whether music is turned down by `MUSIC_LIMIT_DB` at most, as far as `noise_db` goes
    pub protect_music: bool,
    /// The most that everything but the voice is turned down, music included
    pub voice_db: f32,
    /// By how much the sides are turned down, that is what differs between left and right
    pub sides_db: f32,
    /// Share of the distance to the target loudness that the leveler covers, 0 = off
    pub leveling: f32,
}

/// Which sound the model works on.
#[derive(Clone, Copy, PartialEq)]
pub enum Layout {
    Mono,
    /// Stereo, but only the middle goes through the model. Voices are in the middle, and it takes 40 % less time.
    Middle,
    /// Left and right go through the model, so the sides are cleaned as well.
    Stereo,
}

pub struct Dialogue {
    layout: Layout,
    engine: Engine,
    settings: Settings,
    /// The amounts in use, on their way to the settings
    limit_db: Option<f32>,
    sides_db: Option<f32>,
    /// By channel of the model: sound that waits for the model
    dry: Vec<VecDeque<f32>>,
    /// By channel of the model, sound that waits for the leveler
    waiting: Vec<VecDeque<f32>>,
    /// The sides, as late as `waiting`
    sides: VecDeque<f32>,
    leveler: Leveler,
    /// Sound of the current frame that has been written, and the amounts at both of its ends
    position: usize,
    background: (f32, f32),
    side_gain: (f32, f32),
    level_gain: (f32, f32),
}

impl Dialogue {
    pub fn new(layout: Layout) -> Self {
        let channels = if layout == Layout::Stereo { 2 } else { 1 };
        let mut engine = Engine::new(channels, true);
        engine.set_limit(VOICE_ONLY_DB);
        engine.set_protect_music(false);
        Self {
            layout,
            engine,
            settings: Settings::default(),
            limit_db: None,
            sides_db: None,
            dry: vec![VecDeque::from(vec![0.0; LATENCY]); channels],
            waiting: vec![VecDeque::from(vec![0.0; LOOKAHEAD_FRAMES * FRAME]); channels],
            sides: VecDeque::from(vec![0.0; DIALOGUE_LATENCY]),
            leveler: Leveler::new(),
            position: 0,
            background: (1.0, 1.0),
            side_gain: (1.0, 1.0),
            level_gain: (1.0, 1.0),
        }
    }

    pub fn set(&mut self, settings: Settings) {
        self.engine.set_detect_music(settings.protect_music && settings.voice_db < settings.noise_db);
        self.settings = settings;
    }

    /// Replaces the sound, by channel. It comes back `DIALOGUE_LATENCY` samples later.
    pub fn run(&mut self, sound: &mut [Vec<f32>]) {
        if self.layout == Layout::Middle {
            let (left, right) = sound.split_at_mut(1);
            for (l, r) in left[0].iter_mut().zip(right[0].iter_mut()) {
                (*l, *r) = ((*l + *r) / 2.0, (*l - *r) / 2.0);
            }
            self.sides.extend(right[0].iter());
        }
        let channels = self.dry.len();
        let samples = sound[0].len();
        let mut voice: Vec<Vec<f32>> = sound[..channels].to_vec();
        self.engine.run_in_place(&mut voice);
        for (dry, sound) in self.dry.iter_mut().zip(sound.iter()) {
            dry.extend(sound);
        }
        for i in 0..samples {
            if self.position == 0 {
                self.next_frame();
            }
            let part = (self.position + 1) as f32 / FRAME as f32;
            self.position = (self.position + 1) % FRAME;
            let at = |(from, to): (f32, f32)| from + (to - from) * part;
            let (background, level) = (at(self.background), at(self.level_gain));
            let (mut power, mut mix) = (0.0, 0.0);
            for c in 0..channels {
                let dry = self.dry[c].pop_front().unwrap_or(0.0);
                let voice = voice[c][i];
                power += voice * voice;
                let mixed = voice + background * (dry - voice);
                mix += mixed * mixed;
                self.waiting[c].push_back(mixed);
                sound[c][i] = self.waiting[c].pop_front().unwrap_or(0.0) * level;
            }
            if self.layout == Layout::Middle {
                // The oldest side sample belongs to the sound that leaves now
                let side = self.sides.get(LOOKAHEAD_FRAMES * FRAME).map_or(0.0, |side| side * at(self.side_gain));
                mix += side * side;
            }
            self.leveler.push(power / channels as f32, mix / channels as f32);
            if self.layout == Layout::Middle {
                let middle = sound[0][i];
                let side = self.sides.pop_front().unwrap_or(0.0) * at(self.side_gain) * level;
                sound[0][i] = middle + side;
                sound[1][i] = middle - side;
            }
        }
    }

    fn next_frame(&mut self) {
        let Settings { noise_db, protect_music, voice_db, sides_db, leveling } = self.settings;
        let music = if protect_music { self.engine.music() } else { 0.0 };
        let noise_db = noise_db + music * (noise_db.min(MUSIC_LIMIT_DB) - noise_db);
        let step = |now: Option<f32>, target: f32| match now {
            None => target,
            Some(now) => now + (target - now).clamp(-AMOUNT_STEP_DB, AMOUNT_STEP_DB),
        };
        let limit_db = step(self.limit_db, voice_db.max(noise_db));
        let sides_db = step(self.sides_db, sides_db);
        self.background = (gain(-self.limit_db.unwrap_or(limit_db)), gain(-limit_db));
        self.side_gain = (gain(-self.sides_db.unwrap_or(sides_db)), gain(-sides_db));
        self.limit_db = Some(limit_db);
        self.sides_db = Some(sides_db);
        self.level_gain = (self.level_gain.1, gain(self.leveler.next_gain(leveling)));
    }
}

/// Measures the voice and says how much louder or quieter it should be.
struct Leveler {
    power: f32,
    mix: f32,
    samples: usize,
    /// Power of the last frames, and whether they have a voice. The sound that is about to leave is `LOOKAHEAD_FRAMES`
    /// older than the newest one.
    frames: VecDeque<(f32, bool)>,
    loudest: f32,
    /// Power of everything together, for the same frames
    mixes: VecDeque<f32>,
    /// Loudness of the last `LEVEL_FRAMES` of the sentence that is heard now
    means: VecDeque<f32>,
    /// Frames since that sentence started, and since its last voice
    age: usize,
    pause: usize,
    level_db: Option<f32>,
    level_before_db: Option<f32>,
    silent: u32,
    gain_db: f32,
}

impl Leveler {
    fn new() -> Self {
        Self {
            power: 0.0,
            mix: 0.0,
            samples: 0,
            frames: VecDeque::from(vec![(0.0, false); LOOKAHEAD_FRAMES + MEAN_FRAMES]),
            loudest: 0.0,
            mixes: VecDeque::from(vec![0.0; LOOKAHEAD_FRAMES + MEAN_FRAMES]),
            means: VecDeque::new(),
            age: 0,
            pause: PAUSE_FRAMES,
            level_db: None,
            level_before_db: None,
            silent: 0,
            gain_db: 0.0,
        }
    }

    fn push(&mut self, power: f32, mix: f32) {
        self.power += power;
        self.mix += mix;
        self.samples += 1;
    }

    /// Ends a frame and returns the gain in dB.
    fn next_gain(&mut self, leveling: f32) -> f32 {
        if self.samples > 0 {
            self.measure(self.power / self.samples as f32);
            self.mixes.push_back(self.mix / self.samples as f32);
            self.mixes.pop_front();
            (self.power, self.mix, self.samples) = (0.0, 0.0, 0);
        }
        if leveling <= 0.0 {
            self.move_gain(0.0, GAIN_STEP_PAUSE_DB, GAIN_STEP_PAUSE_DB);
            return self.gain_db;
        }
        // Around the sound that is about to leave
        let now = self.frames.len() - LOOKAHEAD_FRAMES;
        let speaking = self.frames.range(now - 15..now + 3).any(|frame| frame.1);
        let voice_ahead = self.frames.range(now..).any(|frame| frame.1);
        self.silent = if speaking || voice_ahead { 0 } else { self.silent + 1 };
        match self.level_db {
            Some(level) if self.silent == 0 => {
                // 12 dB at 0.5, 20 dB at 0.85
                let max_boost = (12.0 + (leveling - 0.5) * 8.0 / 0.35).max(0.0);
                let target = ((TARGET_DB - level) * leveling).clamp(-MAX_CUT_DB, max_boost);
                let mix = self.mixes.range(now..now + MIX_FRAMES).sum::<f32>() / MIX_FRAMES as f32;
                let target = target.min((TARGET_DB + MIX_DB - decibels(mix)).max(0.0));
                if !speaking {
                    self.move_gain(target, GAIN_STEP_PAUSE_DB, GAIN_STEP_PAUSE_DB);
                } else if self.age + 3 > LOOKAHEAD_FRAMES {
                    self.move_gain(target, GAIN_STEP_DOWN_DB, GAIN_STEP_UP_DB);
                } // else the end of the sentence before is leaving, and its gain stays
                let shout = self.frames.range(now..now + SHOUT_FRAMES).map(|frame| frame.0).sum::<f32>();
                let most = (TARGET_DB + SHOUT_DB - decibels(shout / SHOUT_FRAMES as f32)).max(-MAX_CUT_DB);
                if self.gain_db > most {
                    self.move_gain(most, GAIN_STEP_SHOUT_DB, 0.0);
                }
            }
            _ if self.silent > HOLD_FRAMES => self.move_gain(0.0, GAIN_STEP_BACK_DB, GAIN_STEP_BACK_DB),
            _ => {}
        }
        self.gain_db
    }

    /// Takes the newest frame.
    fn measure(&mut self, frame: f32) {
        self.loudest = frame.max(self.loudest * power(-LOUDEST_STEP_DB));
        let voice = frame > power(SILENCE_DB).max(self.loudest * power(-SILENCE_RANGE_DB));
        self.frames.push_back((frame, voice));
        self.frames.pop_front();
        self.age += 1;
        self.pause += 1;
        if voice {
            if self.pause > PAUSE_FRAMES {
                self.age = 0;
                self.means.clear();
                self.level_before_db = self.level_db;
            }
            self.pause = 0;
        } else if self.means.is_empty() {
            return;
        }
        let known = MEAN_FRAMES.min(self.age + 1);
        let sum = self.frames.range(self.frames.len() - known..).map(|frame| frame.0).sum::<f32>();
        self.means.push_back(sum / MEAN_FRAMES as f32);
        if self.means.len() > LEVEL_FRAMES {
            self.means.pop_front();
        }
        let mut level = decibels(self.means.iter().copied().fold(0.0, f32::max)) - PEAK_TO_LEVEL_DB;
        if let (true, Some(before)) = (self.age < UNSURE_FRAMES, self.level_before_db) {
            level = level.max(before - UNSURE_DB);
        }
        self.level_db = Some(level);
    }

    fn move_gain(&mut self, target: f32, down: f32, up: f32) {
        self.gain_db += (target - self.gain_db).clamp(-down, up);
    }
}

fn decibels(power: f32) -> f32 {
    10.0 * (power + 1e-12).log10()
}

fn power(db: f32) -> f32 {
    10f32.powf(db / 10.0)
}

/// Assumed by the comments on the steps above
const _: () = assert!(SAMPLE_RATE / FRAME == 100);
