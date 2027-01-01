//! Puts the voice in front: takes music, effects and noise away from it and keeps its loudness even.
//!
//! The model gives the voice alone, and that is what everything here goes by. So quiet speech is raised by its own
//! level and not by that of the music, and only the voice is: the background keeps its loudness.
//!
//! The background stays audible. It makes room while somebody speaks and comes back slowly afterwards, so a scene
//! without dialogue sounds almost as it was made, and a conversation does not start with a leap.

use std::collections::VecDeque;

use crate::auto::{self, Observer, Sharpness, Shares, Tone};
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

/// How much of the attenuation is left while nobody speaks. More of it for noise, which should not come back.
const VOICE_REST: f32 = 0.3;
const NOISE_REST: f32 = 0.3;
/// It makes room only once this many of the last frames have a voice. In music and effects the model now and then
/// takes something short for one.
const SPEECH_FRAMES: usize = 12;
const SPEECH_WINDOW_FRAMES: usize = 30;
/// The background makes room within the lookahead, waits this long after the last word, and then comes back in 2 s.
const ROOM_FRAMES: f32 = 40.0;
const ROOM_HOLD_FRAMES: u32 = 80;
const ROOM_BACK_FRAMES: f32 = 200.0;

/// Loudness of the voice that the leveler aims at, in dBFS (RMS).
const TARGET_DB: f32 = -22.0;
/// A quieter "voice" is a leftover of something else, and so is what is this much below the loudest voice. That one is
/// forgotten by 1.5 dB per second.
const SILENCE_DB: f32 = -54.0;
const SILENCE_RANGE_DB: f32 = 32.0;
/// What the model takes for a voice this much below everything else is not heard, and must not be raised.
const HIDDEN_DB: f32 = 16.0;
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
/// After this long without a voice its gain goes back to 0 dB, 10 dB per second. Until then it stays.
const HOLD_FRAMES: u32 = 100;
const GAIN_STEP_BACK_DB: f32 = 0.1;

/// On its own it aims at the usual loudness of the speaker, unless that is outside this range,
const USUAL_LEAST_DB: f32 = -24.0;
const USUAL_MOST_DB: f32 = -13.0;
/// and leaves sentences alone that differ less than this.
const AUTO_RANGE_DB: f32 = 3.0;
const AUTO_BOOST_DB: f32 = 12.0;
const AUTO_CUT_DB: f32 = 6.0;
/// The usual loudness is the mean of this many frames of speech (20 s), and is not relied on before it has the first.
const USUAL_FRAMES: f32 = 2000.0;
const USUAL_FIRST_FRAMES: f32 = 50.0;
const QUIETER_DB: f32 = 6.0;
/// The model takes some of the voice away together with the noise: 1.4 dB of it at a limit of 12 dB.
const VOICE_LOSS: f32 = 0.12;
/// Of a whisper it takes more, 2 to 3.5 dB at 6 dB.
const WHISPER_LOSS: f32 = 0.3;
/// What the user is told stays true for this long at least.
const SHOWN_FRAMES: u32 = 300;

fn gain(db: f32) -> f32 {
    10f32.powf(db / 20.0)
}

/// What the user chose, in the order of the controls `c0`..`c5`.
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
    /// 1 to 3: the plugin finds out by itself what to do, and how much of it is the user's choice. The amounts above
    /// do not count then. 0 = off
    pub auto: f32,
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
    /// Whether the background makes room for a voice (1) or not (0)
    room: f32,
    /// By channel of the model: sound that waits for the model
    dry: Vec<VecDeque<f32>>,
    /// By channel of the model, the voice and everything else, waiting for the leveler
    waiting: Vec<VecDeque<(f32, f32)>>,
    /// The sides, as late as `waiting`
    sides: VecDeque<f32>,
    leveler: Leveler,
    auto: Option<Auto>,
    /// Sound of the current frame that has been written, and the amounts at both of its ends
    position: usize,
    background: (f32, f32),
    side_gain: (f32, f32),
    level_gain: (f32, f32),
}

/// What takes part only while the plugin decides by itself
struct Auto {
    observer: Observer,
    sharpness: Sharpness,
    /// By channel of the model
    tones: Vec<Tone>,
    shares: (Shares, Shares),
    /// Frames since each of the things in [`auto::state`] was done
    unseen: [u32; 7],
}

impl Auto {
    fn new(channels: usize) -> Self {
        Self {
            observer: Observer::new(),
            sharpness: Sharpness::new(LOOKAHEAD_FRAMES),
            tones: (0..channels).map(|_| Tone::new()).collect(),
            shares: Default::default(),
            unseen: [u32::MAX; 7],
        }
    }

    /// Tells the user what is being done.
    fn show(&mut self, level_db: f32) {
        let plan = &self.observer.memory.now;
        let doing = [
            (auto::LISTENING, self.observer.is_listening()),
            (auto::NOISE, plan.noise_db > 2.0),
            (auto::HUM, plan.hum_db.iter().any(|&db| db > 2.0)),
            (auto::SHRILL, plan.shrill > 0.1),
            (auto::THIN, plan.thin > 0.1),
            (auto::QUIET, level_db > 2.0),
            (auto::SHOUT, level_db < -2.0),
        ];
        let mut state = 0;
        for (unseen, (bit, now)) in self.unseen.iter_mut().zip(doing) {
            *unseen = if now { 0 } else { unseen.saturating_add(1) };
            if now || (bit != auto::LISTENING && *unseen < SHOWN_FRAMES) {
                state |= bit;
            }
        }
        auto::set_state(state);
    }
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
            room: 0.0,
            dry: vec![VecDeque::from(vec![0.0; LATENCY]); channels],
            waiting: vec![VecDeque::from(vec![(0.0, 0.0); LOOKAHEAD_FRAMES * FRAME]); channels],
            sides: VecDeque::from(vec![0.0; DIALOGUE_LATENCY]),
            leveler: Leveler::new(),
            auto: None,
            position: 0,
            background: (1.0, 1.0),
            side_gain: (1.0, 1.0),
            level_gain: (1.0, 1.0),
        }
    }

    pub fn set(&mut self, settings: Settings) {
        let auto = settings.auto > 0.5;
        self.engine.set_detect_music(auto || (settings.protect_music && settings.voice_db < settings.noise_db));
        if auto != self.auto.is_some() {
            self.auto = auto.then(|| Auto::new(self.dry.len()));
        }
        if let Some(auto) = &mut self.auto {
            auto.observer.set_level(settings.auto);
        }
        self.settings = settings;
    }

    /// Replaces the sound, by channel. It comes back `DIALOGUE_LATENCY` samples later.
    pub fn run(&mut self, sound: &mut [Vec<f32>]) {
        // One broken sample would stay in the filters for good
        sound.iter_mut().flatten().filter(|sample| !sample.is_finite()).for_each(|sample| *sample = 0.0);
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
            let (mut voices, mut rests) = (0.0, 0.0);
            for c in 0..channels {
                let dry = self.dry[c].pop_front().unwrap_or(0.0);
                let voice = voice[c][i];
                power += voice * voice;
                mix += dry * dry;
                voices += voice;
                rests += dry - voice;
                self.waiting[c].push_back((voice, dry - voice));
                let (voice, rest) = self.waiting[c].pop_front().unwrap_or((0.0, 0.0));
                sound[c][i] = match &mut self.auto {
                    None => voice * level + rest * background,
                    Some(Auto { tones, shares: (from, to), .. }) => {
                        let rest = tones[c].rest(rest, from, to, part);
                        tones[c].all(voice * level + rest * background, from, to, part)
                    }
                };
            }
            if let Some(auto) = &mut self.auto {
                let side = if self.layout == Layout::Middle { sound[1][i] } else { 0.0 };
                auto.observer.push(voices / channels as f32, rests / channels as f32, side);
            }
            self.leveler.push(power / channels as f32, mix / channels as f32);
            if self.layout == Layout::Middle {
                let middle = sound[0][i];
                let side = self.sides.pop_front().unwrap_or(0.0) * at(self.side_gain);
                sound[0][i] = middle + side;
                sound[1][i] = middle - side;
            }
        }
    }

    fn next_frame(&mut self) {
        if self.auto.is_some() {
            return self.next_auto_frame();
        }
        let Settings { noise_db, protect_music, voice_db, sides_db, leveling, .. } = self.settings;
        let music = if protect_music { self.engine.music() } else { 0.0 };
        let noise_db = noise_db + music * (noise_db.min(MUSIC_LIMIT_DB) - noise_db);
        let step = |now: Option<f32>, target: f32| match now {
            None => target,
            Some(now) => now + (target - now).clamp(-AMOUNT_STEP_DB, AMOUNT_STEP_DB),
        };
        let level_db = self.leveler.next_gain(Leveling::Fixed(leveling));
        if self.leveler.quiet == 0 {
            self.room = (self.room + 1.0 / ROOM_FRAMES).min(1.0);
        } else if self.leveler.quiet > ROOM_HOLD_FRAMES {
            self.room = (self.room - 1.0 / ROOM_BACK_FRAMES).max(0.0);
        }
        // Without the voice in front there is nothing to make room for, and noise is turned down all the time
        let rest = |db: f32, rest: f32| if voice_db > 0.0 { db * (rest + (1.0 - rest) * self.room) } else { db };
        let limit_db = step(self.limit_db, rest(voice_db, VOICE_REST).max(rest(noise_db, NOISE_REST)));
        let sides_db = step(self.sides_db, rest(sides_db, VOICE_REST));
        self.background = (gain(-self.limit_db.unwrap_or(limit_db)), gain(-limit_db));
        self.side_gain = (gain(-self.sides_db.unwrap_or(sides_db)), gain(-sides_db));
        self.limit_db = Some(limit_db);
        self.sides_db = Some(sides_db);
        self.level_gain = (self.level_gain.1, gain(level_db));
    }

    fn next_auto_frame(&mut self) {
        let Some(auto) = &mut self.auto else { return };
        let sharp = auto.observer.end_frame(self.engine.is_at_work(), self.engine.music());
        let strength = auto.observer.strength();
        let memory = &mut auto.observer.memory;
        let level_db = self.leveler.next_gain(Leveling::Auto { strength, usual: &mut memory.usual });
        if let (Some(level), true) = (self.leveler.level_db, memory.usual.1 >= USUAL_FIRST_FRAMES) {
            auto.observer.quieter = ((memory.usual.0 - level - QUIETER_DB) / 4.0).clamp(0.0, 1.0);
        }
        let plan = memory.now;
        let loss_db = (VOICE_LOSS + WHISPER_LOSS * auto.observer.whisper.max(auto.observer.quieter)) * plan.noise_db;
        for tone in &mut auto.tones {
            tone.set_mains(plan.mains);
        }
        auto.shares = (auto.shares.1, Shares::new(&plan, auto.sharpness.next(sharp)));
        auto.show(level_db);
        self.background = (self.background.1, gain(-plan.noise_db));
        self.side_gain = (self.side_gain.1, gain(-plan.sides_db));
        self.level_gain = (self.level_gain.1, gain(level_db + loss_db));
        // Where the amounts start when the user takes over again
        (self.limit_db, self.sides_db) = (Some(plan.noise_db), Some(plan.sides_db));
    }
}

/// How the leveler knows what to aim at
enum Leveling<'a> {
    /// The share of the distance to `TARGET_DB` that it covers
    Fixed(f32),
    /// The usual loudness of the speaker, as far as it is known. Good recordings keep theirs.
    Auto { strength: f32, usual: &'a mut (f32, f32) },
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
    /// Loudness of the last `LEVEL_FRAMES` of the sentence that is heard now
    means: VecDeque<f32>,
    /// Frames since that sentence started, and since its last voice
    age: usize,
    pause: usize,
    level_db: Option<f32>,
    level_before_db: Option<f32>,
    silent: u32,
    /// Frames since somebody really spoke, not just a short sound like a voice
    quiet: u32,
    /// Frames until the last speech has left
    speech_left: usize,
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
            means: VecDeque::new(),
            age: 0,
            pause: PAUSE_FRAMES,
            level_db: None,
            level_before_db: None,
            silent: 0,
            quiet: 0,
            speech_left: 0,
            gain_db: 0.0,
        }
    }

    fn push(&mut self, power: f32, mix: f32) {
        self.power += power;
        self.mix += mix;
        self.samples += 1;
    }

    /// Ends a frame and returns the gain in dB.
    fn next_gain(&mut self, leveling: Leveling) -> f32 {
        if self.samples > 0 {
            self.measure(self.power / self.samples as f32, self.mix / self.samples as f32);
            (self.power, self.mix, self.samples) = (0.0, 0.0, 0);
        }
        // Around the sound that is about to leave
        let now = self.frames.len() - LOOKAHEAD_FRAMES;
        let speaking = self.frames.range(now - 15..now + 3).any(|frame| frame.1);
        let voice_ahead = self.frames.range(now..).any(|frame| frame.1);
        self.silent = if speaking || voice_ahead { 0 } else { self.silent + 1 };
        let speech = self.frames.range(self.frames.len() - SPEECH_WINDOW_FRAMES..).filter(|frame| frame.1).count();
        if speech >= SPEECH_FRAMES {
            self.speech_left = LOOKAHEAD_FRAMES;
        }
        self.quiet = if self.speech_left > 0 { 0 } else { self.quiet.saturating_add(1) };
        self.speech_left = self.speech_left.saturating_sub(1);
        if matches!(leveling, Leveling::Fixed(share) if share <= 0.0) {
            self.move_gain(0.0, GAIN_STEP_PAUSE_DB, GAIN_STEP_PAUSE_DB);
            return self.gain_db;
        }
        match self.level_db {
            Some(level) if self.silent == 0 && !matches!(&leveling, Leveling::Auto { usual, .. } if usual.1 == 0.0 && self.quiet > 0) => {
                let (target, loudest) = match leveling {
                    Leveling::Fixed(share) => {
                        // 9 dB at 0.5, 14 dB at 0.85
                        let max_boost = (9.0 + (share - 0.5) * 5.0 / 0.35).max(0.0);
                        (((TARGET_DB - level) * share).clamp(-MAX_CUT_DB, max_boost), TARGET_DB + SHOUT_DB)
                    }
                    Leveling::Auto { strength, usual } => {
                        if speaking && self.quiet == 0 && self.age > UNSURE_FRAMES {
                            usual.1 += 1.0;
                            // Whispered sentences say little about how somebody usually talks
                            let weight = if level < usual.0 - QUIETER_DB { 0.2 } else { 1.0 };
                            usual.0 += (level - usual.0) * weight / usual.1.min(USUAL_FRAMES);
                        }
                        let known = usual.1 >= USUAL_FIRST_FRAMES;
                        let aim = if known { usual.0 } else { level }.clamp(USUAL_LEAST_DB, USUAL_MOST_DB);
                        // Nothing up to `AUTO_RANGE_DB`, everything from twice that on
                        let missing = aim - level;
                        let boost = missing.min(2.0 * (missing - AUTO_RANGE_DB));
                        let boost = (boost * strength).clamp(0.0, AUTO_BOOST_DB);
                        let cut = ((level - aim - AUTO_RANGE_DB) * strength).clamp(0.0, AUTO_CUT_DB);
                        // 10, 8 or 7 dB above the usual loudness
                        (boost - cut, aim + 6.0 + 2.0 / strength)
                    }
                };
                if !speaking {
                    self.move_gain(target, GAIN_STEP_PAUSE_DB, GAIN_STEP_PAUSE_DB);
                } else if self.age + 3 > LOOKAHEAD_FRAMES {
                    self.move_gain(target, GAIN_STEP_DOWN_DB, GAIN_STEP_UP_DB);
                } // else the end of the sentence before is leaving, and its gain stays
                let shout = self.frames.range(now..now + SHOUT_FRAMES).map(|frame| frame.0).sum::<f32>();
                let most = (loudest - decibels(shout / SHOUT_FRAMES as f32)).max(-MAX_CUT_DB);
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
    fn measure(&mut self, frame: f32, mix: f32) {
        self.loudest = frame.max(self.loudest * power(-LOUDEST_STEP_DB));
        let floor = power(SILENCE_DB).max(self.loudest * power(-SILENCE_RANGE_DB)).max(mix * power(-HIDDEN_DB));
        let voice = frame > floor;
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
