//! Finds out what is wrong with the voice in a recording and how much to do about it. No model of its own: it goes by
//! the voice and the rest that DeepFilterNet3 has told apart.
//!
//! Thresholds: measured on normal speech, whispers and shouts of the EARS recordings, alone and with noises of ESC-50.
//! The model takes a whisper for noise in part, so a whisper gets less noise removal, and so does anything unclear.
//! A good recording passes unchanged.

use std::collections::VecDeque;
use std::f32::consts::TAU;
use std::sync::atomic::{AtomicU32, Ordering::Relaxed};
use std::sync::{Arc, Mutex};

use realfft::num_complex::Complex32;
use realfft::{RealFftPlanner, RealToComplex};

use crate::engine::{FRAME, SAMPLE_RATE};

pub const HARMONICS: usize = 6;

/// What is being done right now, for the user: bits of [`state`].
pub const LISTENING: u32 = 1;
pub const NOISE: u32 = 2;
pub const HUM: u32 = 4;
pub const SHRILL: u32 = 8;
pub const THIN: u32 = 16;
pub const QUIET: u32 = 32;
pub const SHOUT: u32 = 64;

static STATE: AtomicU32 = AtomicU32::new(LISTENING);
/// Counts the recordings, see [`start_over`].
static RECORDING: AtomicU32 = AtomicU32::new(0);
/// What is known about the recording. mpv builds the filter anew after every seek, and the new one goes on with this.
static KNOWN: Mutex<Option<(u32, Memory)>> = Mutex::new(None);

pub fn state() -> u32 {
    STATE.load(Relaxed)
}

pub fn set_state(state: u32) {
    STATE.store(state, Relaxed);
}

/// Forgets the recording, because another one starts.
pub fn start_over() {
    RECORDING.fetch_add(1, Relaxed);
    set_state(LISTENING);
}

const WINDOW: usize = 2048;
/// Frames between two spectra
const HOP_FRAMES: usize = 2;
/// Spectra of speech that the long average goes back (20 s), and the ones that tell a whisper (1 s)
const LONG_SPECTRA: f32 = 1000.0;
const SHORT_SPECTRA: f32 = 50.0;
/// Breath in the voice: below the first it is normal speech, above the second a whisper.
const WHISPER_FROM_DB: f32 = -11.0;
const WHISPER_TO_DB: f32 = -7.0;
/// Only spectra this close to the loudest one count, which leaves out breaths and the ends of words.
const SPECTRUM_RANGE_DB: f32 = 20.0;

/// The voice: this much below the loudest one, above this level, and not hidden in the rest.
const VOICE_RANGE_DB: f32 = 25.0;
/// A whisper after normal speech, which the model has made even quieter
const FAINT_RANGE_DB: f32 = 36.0;
const VOICE_LEAST_DB: f32 = -58.0;
const VOICE_HIDDEN_DB: f32 = 14.0;
const LOUDEST_STEP_DB: f32 = 0.015;
/// Somebody speaks when this many of the last frames have a voice. The model now and then takes a knock for one.
const SPEECH_FRAMES: u32 = 12;
const SPEECH_WINDOW: u32 = 30;
/// A pause starts this many frames after the last voice, when its echo is gone.
const PAUSE_FRAMES: u32 = 6;
/// and a sentence ends after this many.
const SENTENCE_FRAMES: u32 = 40;

/// Seconds of speech before the sound of the voice is judged, and before the judgement counts in full
const FIRST_SECONDS: f32 = 3.0;
const SURE_SECONDS: f32 = 10.0;
/// How often it decides, in frames
const DECIDE_FRAMES: u32 = 25;

/// Noise removal starts when the noise is less than this much below the voice, and ends a bit later.
const NOISE_START_DB: f32 = 20.0;
const NOISE_END_DB: f32 = 23.0;
/// From here on it gets the whole amount.
const NOISE_FULL_DB: f32 = 6.0;
const NOISE_LEAST_DB: f32 = 3.0;
const NOISE_MOST_DB: f32 = 12.0;
/// The most for a whisper, and as long as little is known
const NOISE_CAREFUL_DB: f32 = 6.0;
/// The most that is left for music without speech
const MUSIC_DB: f32 = 3.0;
/// Noise quieter than this needs nothing.
const NOISE_HEARD_DB: f32 = -60.0;

const HUM_RATE: usize = SAMPLE_RATE / HUM_STEP;
const HUM_STEP: usize = 24;
const HUM_WINDOW: usize = 1024;
const HUM_HOP: usize = 256;
/// Lines of the mains above what is next to them: three of them this high are a hum, and below the second one it ends.
const HUM_START_DB: f32 = 8.0;
const HUM_END_DB: f32 = 5.0;
const HUM_MOST_DB: f32 = 12.0;
/// Spectra before the lines can be trusted
const HUM_WARM_UP: u32 = 20;

fn db(power: f32) -> f32 {
    10.0 * power.max(1e-12).log10()
}

fn power(db: f32) -> f32 {
    10f32.powf(db / 10.0)
}

/// 0 at `from` and below, 1 at `to` and above, or the other way round
fn ramp(value: f32, from: f32, to: f32) -> f32 {
    ((value - from) / (to - from)).clamp(0.0, 1.0)
}

/// Finds the median of levels in dB, and forgets old ones.
#[derive(Clone)]
struct Levels {
    counts: [f32; 100],
    total: f32,
}

impl Levels {
    const KEEP: f32 = 0.999;

    fn add(&mut self, level_db: f32) {
        self.counts.iter_mut().for_each(|c| *c *= Self::KEEP);
        self.counts[(-level_db).clamp(0.0, 99.0) as usize] += 1.0;
        self.total = self.total * Self::KEEP + 1.0;
    }

    /// The level that `share` of them are below
    fn at(&self, share: f32) -> f32 {
        let mut left = self.total * share;
        for (i, count) in self.counts.iter().enumerate().rev() {
            left -= count;
            if left <= 0.0 {
                return -(i as f32) - 0.5;
            }
        }
        -0.5
    }
}

/// Mean power of a voice by band
#[derive(Clone, Copy, Default)]
struct Bands {
    /// 80-300 Hz: what a telephone cuts off
    low: f32,
    /// 300-1500 Hz
    vowels: f32,
    /// 300-3000 Hz
    middle: f32,
    /// 2-5 kHz: what hurts
    sharp: f32,
    /// 4.5-8 kHz: what a whisper is full of
    breath: f32,
}

impl Bands {
    fn of(bins: &[Complex32]) -> Self {
        let sum = |from: usize, to: usize| {
            let at = |hz: usize| hz * WINDOW / SAMPLE_RATE;
            bins[at(from) + 1..=at(to)].iter().map(|b| b.norm_sqr()).sum::<f32>() + 1e-12
        };
        Self {
            low: sum(80, 300),
            vowels: sum(300, 1500),
            middle: sum(300, 3000),
            sharp: sum(2000, 5000),
            breath: sum(4500, 8000),
        }
    }

    fn mix(&mut self, new: &Bands, share: f32) {
        for (old, new) in [
            (&mut self.low, new.low),
            (&mut self.vowels, new.vowels),
            (&mut self.middle, new.middle),
            (&mut self.sharp, new.sharp),
            (&mut self.breath, new.breath),
        ] {
            *old += (new - *old) * share;
        }
    }
}

/// Everything that is known about a recording
#[derive(Clone)]
pub struct Memory {
    /// Frames with speech
    speech: f32,
    /// Frames since somebody spoke
    silent: u32,
    voice: f32,
    noise: Levels,
    rest: Levels,
    /// Mean power of the sides while somebody speaks
    sides: f32,
    spectra: f32,
    bands: Bands,
    /// Level in dB of the bins for hum, as it is in the quiet quarter of the time
    hum_bins: Vec<f32>,
    hum_spectra: u32,
    /// What to do about it
    pub plan: Plan,
    /// The amounts in use, on their way to the plan
    pub now: Plan,
    /// The usual loudness of the speaker in dB, and the frames that it is known from. Kept by the leveler
    pub usual: (f32, f32),
}

impl Default for Memory {
    fn default() -> Self {
        let levels = Levels { counts: [0.0; 100], total: 0.0 };
        Self {
            speech: 0.0,
            silent: 0,
            voice: 0.0,
            noise: levels.clone(),
            rest: levels,
            sides: 0.0,
            spectra: 0.0,
            bands: Bands::default(),
            hum_bins: Vec::new(),
            hum_spectra: 0,
            plan: Plan::default(),
            now: Plan::default(),
            usual: (0.0, 0.0),
        }
    }
}

#[derive(Clone, Copy, Default, Debug)]
pub struct Plan {
    /// By how much everything but the voice is turned down
    pub noise_db: f32,
    pub sides_db: f32,
    /// By how much the lines of the mains are turned down further
    pub hum_db: [f32; HARMONICS],
    /// 50 or 60 Hz
    pub mains: f32,
    /// How much is done about a shrill and a thin voice, 0 to 1
    pub shrill: f32,
    pub thin: f32,
}

impl Plan {
    /// Goes towards `to` by one frame. All of it is too slow to be heard as a change.
    fn approach(&mut self, to: &Plan) {
        let step = |now: &mut f32, to: f32, up: f32, down: f32| *now += (to - *now).clamp(-down, up);
        // 3 dB per second down, 1.5 back. A whisper cannot wait that long.
        let back = if self.noise_db > to.noise_db + 3.0 { 0.1 } else { 0.015 };
        step(&mut self.noise_db, to.noise_db, 0.03, back);
        step(&mut self.sides_db, to.sides_db, 0.03, back);
        if self.mains != to.mains && self.hum_db.iter().all(|&h| h == 0.0) {
            self.mains = to.mains;
        }
        for (now, &to_db) in self.hum_db.iter_mut().zip(&to.hum_db) {
            step(now, if self.mains == to.mains { to_db } else { 0.0 }, 0.03, 0.03);
        }
        // 5 s for the whole way
        step(&mut self.shrill, to.shrill, 0.002, 0.002);
        step(&mut self.thin, to.thin, 0.002, 0.002);
    }
}

struct Spectrum {
    fft: Arc<dyn RealToComplex<f32>>,
    window: Vec<f32>,
    samples: VecDeque<f32>,
    fresh: usize,
    work: Vec<f32>,
    bins: Vec<Complex32>,
    scratch: Vec<Complex32>,
}

impl Spectrum {
    fn new(size: usize) -> Self {
        let fft = RealFftPlanner::new().plan_fft_forward(size);
        Self {
            window: (0..size).map(|i| (0.5 - 0.5 * (TAU * i as f32 / size as f32).cos()) * 2.0 / size as f32).collect(),
            samples: VecDeque::from(vec![0.0; size]),
            fresh: 0,
            work: fft.make_input_vec(),
            bins: fft.make_output_vec(),
            scratch: fft.make_scratch_vec(),
            fft,
        }
    }

    fn push(&mut self, sample: f32) {
        self.samples.pop_front();
        self.samples.push_back(sample);
        self.fresh += 1;
    }

    fn take(&mut self) -> Option<&[Complex32]> {
        self.fresh = 0;
        for ((to, sample), w) in self.work.iter_mut().zip(&self.samples).zip(&self.window) {
            *to = sample * w;
        }
        self.fft.process_with_scratch(&mut self.work, &mut self.bins, &mut self.scratch).ok()?;
        Some(&self.bins)
    }
}

/// Listens to one recording.
pub struct Observer {
    recording: u32,
    pub memory: Memory,
    /// 0.6 to 1.25, as the user wants it
    strength: f32,
    spectrum: Spectrum,
    hum: Spectrum,
    hum_filter: [Band; 2],
    hum_samples: usize,
    /// Power of the current frame: voice, rest, sides, and two bands of the voice
    sums: [f32; 5],
    frames: u32,
    loudest: f32,
    loudest_spectrum: f32,
    /// Bits for the last `SPEECH_WINDOW` frames that have a voice
    voices: u32,
    pause: u32,
    /// Of the last second of the sentence
    short: Bands,
    short_spectra: f32,
    pub whisper: f32,
    /// Whether the sentence is much quieter than usual, 0 to 1. Told by the leveler
    pub quieter: f32,
    sharp: Band,
    vowels: Band,
}

impl Observer {
    pub fn new() -> Self {
        let recording = RECORDING.load(Relaxed);
        let known = KNOWN.lock().unwrap_or_else(|e| e.into_inner()).take();
        Self {
            recording,
            memory: known.filter(|known| known.0 == recording).map(|known| known.1).unwrap_or_default(),
            strength: 1.0,
            spectrum: Spectrum::new(WINDOW),
            hum: Spectrum::new(HUM_WINDOW),
            hum_filter: [Band::low_pass(500.0, 0.54), Band::low_pass(500.0, 1.31)],
            hum_samples: 0,
            sums: [0.0; 5],
            frames: 0,
            loudest: 0.0,
            loudest_spectrum: 0.0,
            voices: 0,
            pause: 0,
            short: Bands::default(),
            short_spectra: 0.0,
            whisper: 0.0,
            quieter: 0.0,
            sharp: Band::pass(3300.0, 0.9),
            vowels: Band::pass(700.0, 0.6),
        }
    }

    /// `level` = 1 to 3
    pub fn set_level(&mut self, level: f32) {
        self.strength = if level < 1.5 {
            0.6
        } else if level < 2.5 {
            1.0
        } else {
            1.25
        };
    }

    pub fn strength(&self) -> f32 {
        self.strength
    }

    /// Takes one sample of the voice, of everything else, and of the sides.
    pub fn push(&mut self, voice: f32, rest: f32, sides: f32) {
        self.spectrum.push(voice);
        let sharp = self.sharp.run(voice);
        let vowels = self.vowels.run(voice);
        for (sum, sample) in self.sums.iter_mut().zip([voice, rest, sides, sharp, vowels]) {
            *sum += sample * sample;
        }
        let low = self.hum_filter.iter_mut().fold(voice + rest, |sample, filter| filter.run(sample));
        self.hum_samples += 1;
        if self.hum_samples == HUM_STEP {
            self.hum_samples = 0;
            self.hum.push(low);
        }
    }

    /// Ends a frame. Returns how sharp the voice is in it, 0 to 1. `reliable` = the model is at work.
    pub fn end_frame(&mut self, reliable: bool, music: f32) -> f32 {
        let recording = RECORDING.load(Relaxed);
        if recording != self.recording {
            let now = self.memory.now;
            self.recording = recording;
            self.memory = Memory { now, ..Memory::default() };
            self.loudest = 0.0;
            self.loudest_spectrum = 0.0;
            self.whisper = 0.0;
            self.short_spectra = 0.0;
        }
        let [voice, rest, sides, sharp, vowels] = self.sums.map(|sum| sum / FRAME as f32);
        self.sums = [0.0; 5];
        self.frames = self.frames.wrapping_add(1);
        if reliable {
            self.measure(voice, rest, sides);
        }
        if self.frames % DECIDE_FRAMES == 0 {
            self.decide(music);
            let known = (self.recording, self.memory.clone());
            *KNOWN.lock().unwrap_or_else(|e| e.into_inner()) = Some(known);
        }
        let Memory { now, plan, .. } = &mut self.memory;
        now.approach(plan);
        // "s" and "sh" have no vowel in them and hurt less than they help
        let hiss = ramp(db(vowels) - db(voice), -18.0, -12.0);
        ramp(db(sharp) - db(vowels), -12.0, -3.0) * (0.4 + 0.6 * hiss)
    }

    fn measure(&mut self, voice: f32, rest: f32, sides: f32) {
        self.loudest = voice.max(self.loudest * power(-LOUDEST_STEP_DB));
        let faint = voice > self.loudest * power(-FAINT_RANGE_DB)
            && voice > power(VOICE_LEAST_DB)
            && voice > rest * power(-VOICE_HIDDEN_DB);
        let heard = faint && voice > self.loudest * power(-VOICE_RANGE_DB);
        self.voices = (self.voices << 1 | faint as u32) & ((1 << SPEECH_WINDOW) - 1);
        let speaking = self.voices.count_ones() >= SPEECH_FRAMES;
        self.pause = if faint { 0 } else { self.pause + 1 };
        if self.pause == SENTENCE_FRAMES {
            self.short_spectra = 0.0;
        }
        let memory = &mut self.memory;
        memory.silent = if speaking { 0 } else { memory.silent.saturating_add(1) };
        if speaking && heard {
            memory.speech += 1.0;
            let share = 1.0 / memory.speech.min(1000.0);
            memory.voice += (voice - memory.voice) * share;
            memory.sides += (sides - memory.sides) * share;
        }
        // Digital silence says nothing about the noise in the rest of the recording
        if rest + voice > 1e-10 {
            memory.rest.add(db(rest));
            if self.pause >= PAUSE_FRAMES {
                memory.noise.add(db(rest));
            }
        }
        if self.frames as usize % HOP_FRAMES == 0 && speaking && faint {
            if let Some(bins) = self.spectrum.take() {
                let bands = Bands::of(bins);
                let all = bands.low + bands.middle + bands.sharp + bands.breath;
                self.loudest_spectrum = all.max(self.loudest_spectrum * power(-2.0 * LOUDEST_STEP_DB));
                if all > self.loudest_spectrum * power(-SPECTRUM_RANGE_DB) {
                    memory.spectra += 1.0;
                    memory.bands.mix(&bands, 1.0 / memory.spectra.min(LONG_SPECTRA));
                }
                self.short_spectra += 1.0;
                self.short.mix(&bands, 1.0 / self.short_spectra.min(SHORT_SPECTRA));
            }
        }
        if self.hum.fresh >= HUM_HOP {
            if let Some(bins) = self.hum.take() {
                let levels = bins[..HUM_BINS].iter().map(|b| db(b.norm_sqr()));
                let step = if memory.hum_spectra < HUM_WARM_UP { 4.0 } else { 1.5 };
                memory.hum_spectra = memory.hum_spectra.saturating_add(1);
                if memory.hum_bins.is_empty() {
                    memory.hum_bins = levels.collect();
                } else {
                    for (quiet, level) in memory.hum_bins.iter_mut().zip(levels) {
                        *quiet += (level - *quiet).clamp(-0.75 * step, 0.25 * step);
                    }
                }
            }
        }
    }

    fn decide(&mut self, music: f32) {
        let strength = self.strength;
        let memory = &mut self.memory;
        let bands = &memory.bands;
        let seconds = memory.speech / 100.0;
        // Until enough of a sentence is known, it is taken for what the one before was
        if self.short_spectra >= 25.0 {
            self.whisper = ramp(db(self.short.breath) - db(self.short.middle), WHISPER_FROM_DB, WHISPER_TO_DB);
        }
        let careful = self.whisper.max(self.quieter);
        let old = memory.plan;
        let mut plan = Plan { mains: old.mains, ..Plan::default() };

        // Noise
        let voice_db = db(memory.voice);
        let noise_db = if memory.noise.total >= 30.0 { memory.noise.at(0.5) } else { memory.rest.at(0.25) };
        let distance = voice_db - noise_db;
        let limit = if old.noise_db > 0.0 { NOISE_END_DB } else { NOISE_START_DB };
        let wanted = if noise_db < NOISE_HEARD_DB {
            0.0
        } else if memory.speech < SPEECH_FRAMES as f32 {
            if memory.rest.total > 50.0 { NOISE_CAREFUL_DB } else { 0.0 }
        } else if distance < limit {
            let share = ramp(distance, NOISE_START_DB, NOISE_FULL_DB);
            NOISE_LEAST_DB + (NOISE_MOST_DB - NOISE_LEAST_DB) * share
        } else {
            0.0
        };
        let mut most = NOISE_MOST_DB * strength;
        most -= (most - NOISE_CAREFUL_DB).max(0.0) * careful;
        if seconds < FIRST_SECONDS {
            most = most.min(NOISE_CAREFUL_DB);
        }
        if memory.silent > 800 {
            most -= (most - MUSIC_DB).max(0.0) * ramp(music, 0.8, 1.0);
        }
        plan.noise_db = (wanted * strength).min(most);
        // A change that nobody would notice is not worth a change
        if (plan.noise_db - old.noise_db).abs() < 1.0 && (plan.noise_db > 0.0) == (old.noise_db > 0.0) {
            plan.noise_db = old.noise_db;
        }
        // A voice on one side must not move to the middle
        plan.sides_db = plan.noise_db * ramp(db(memory.sides) - voice_db, -6.0, -12.0);

        // Hum
        if memory.hum_spectra >= HUM_WARM_UP {
            let lines = [50.0, 60.0].map(|mains| (mains, hum_lines(&memory.hum_bins, mains)));
            let third = |lines: &[f32; HARMONICS]| {
                let mut sorted = *lines;
                sorted.sort_by(f32::total_cmp);
                sorted[HARMONICS - 3]
            };
            let (mains, lines) = if third(&lines[0].1) >= third(&lines[1].1) { lines[0] } else { lines[1] };
            let on = old.hum_db.iter().any(|&h| h > 0.0) && old.mains == mains;
            if third(&lines) > if on { HUM_END_DB } else { HUM_START_DB } {
                plan.mains = mains;
                plan.hum_db = lines.map(|line| {
                    if line > HUM_END_DB { (line - 2.0).clamp(3.0, HUM_MOST_DB) * strength.min(1.0) } else { 0.0 }
                });
            }
        }

        // The sound of the voice
        if seconds >= FIRST_SECONDS {
            let sure = (0.6 + 0.4 * ramp(seconds, FIRST_SECONDS, SURE_SECONDS)) * strength;
            let voiced = (1.0 - self.whisper) * (1.0 - ramp(db(bands.breath) - db(bands.middle), -12.0, -9.0));
            let sharp = db(bands.sharp) - db(bands.vowels);
            let thin = db(bands.low) - db(bands.middle);
            let wide = |on: bool| if on { 1.0 } else { 0.0 };
            plan.shrill = ramp(sharp, -6.0 - wide(old.shrill > 0.0), -1.0) * voiced * sure;
            plan.thin = ramp(thin, -11.0 + wide(old.thin > 0.0), -15.0) * voiced * sure;
        }
        memory.plan = plan;
        #[cfg(feature = "trace")]
        eprintln!(
            "{:6.1}s mowa {seconds:5.1} glos {voice_db:5.1} halas {noise_db:5.1} szept {:.2}/{:.2} EC {:5.1} ostro {:5.1} dol {:5.1} boki {:5.1} muz {music:.2} plan {plan:.2?}",
            self.frames as f32 / 100.0,
            self.whisper,
            self.quieter,
            db(self.short.breath) - db(self.short.middle),
            db(memory.bands.sharp) - db(memory.bands.vowels),
            db(memory.bands.low) - db(memory.bands.middle),
            db(memory.sides) - voice_db,
        );
    }

    /// Whether anything is known yet
    pub fn is_listening(&self) -> bool {
        self.memory.speech < 100.0 * FIRST_SECONDS
    }
}

const HUM_BINS: usize = 60 * HARMONICS * HUM_WINDOW / HUM_RATE + 16;

/// By how much the lines of the mains are above what is next to them, in dB
fn hum_lines(bins: &[f32], mains: f32) -> [f32; HARMONICS] {
    std::array::from_fn(|k| {
        let center = (mains * (k + 1) as f32 * HUM_WINDOW as f32 / HUM_RATE as f32).round() as usize;
        let top = bins[center - 1..=center + 1].iter().copied().fold(f32::MIN, f32::max);
        let mut beside: Vec<f32> = (4..=10).flat_map(|d| [bins[center - d], bins[center + d]]).collect();
        beside.sort_by(f32::total_cmp);
        top - beside[beside.len() / 2]
    })
}

/// A filter of second order that takes one band out of the sound. Adding a share of it back to the sound raises or
/// lowers that band, and the share can change at any time without a click.
#[derive(Clone, Copy)]
pub struct Band {
    b: [f32; 3],
    a: [f32; 2],
    z: [f32; 2],
}

impl Band {
    fn new(hz: f32, q: f32, b: impl FnOnce(f32, f32) -> [f32; 3]) -> Self {
        let (sin, cos) = (TAU * hz / SAMPLE_RATE as f32).sin_cos();
        let alpha = sin / (2.0 * q);
        let a0 = 1.0 + alpha;
        Self { b: b(alpha, cos).map(|b| b / a0), a: [-2.0 * cos / a0, (1.0 - alpha) / a0], z: [0.0; 2] }
    }

    /// 0 dB at `hz`
    pub fn pass(hz: f32, q: f32) -> Self {
        Self::new(hz, q, |alpha, _| [alpha, 0.0, -alpha])
    }

    pub fn low_pass(hz: f32, q: f32) -> Self {
        Self::new(hz, q, |_, cos| [(1.0 - cos) / 2.0, 1.0 - cos, (1.0 - cos) / 2.0])
    }

    pub fn run(&mut self, x: f32) -> f32 {
        let y = self.b[0] * x + self.z[0];
        self.z[0] = self.b[1] * x - self.a[0] * y + self.z[1];
        self.z[1] = self.b[2] * x - self.a[1] * y;
        y
    }
}

/// The most that is done about a shrill voice (at each of two frequencies), and about a thin one
const SHRILL_DB: f32 = -5.0;
const THIN_LOW_DB: f32 = 4.0;
const THIN_NOSE_DB: f32 = -2.5;
/// A sharp sound is over after about this many frames.
const SHARP_BACK: f32 = 0.15;

/// Changes the sound of one channel.
pub struct Tone {
    hum: [Band; HARMONICS],
    mains: f32,
    low: Band,
    nose: Band,
    sharp: [Band; 2],
}

/// Shares of the bands in [`Tone`] at the two ends of a frame
#[derive(Clone, Copy, Default)]
pub struct Shares {
    hum: [f32; HARMONICS],
    low: f32,
    nose: f32,
    sharp: f32,
}

impl Shares {
    /// `sharp` = how sharp the voice is right now
    pub fn new(plan: &Plan, sharp: f32) -> Self {
        let share = |db: f32| 10f32.powf(db / 20.0) - 1.0;
        Self {
            hum: plan.hum_db.map(|db| share(-db)),
            low: share(THIN_LOW_DB * plan.thin),
            nose: share(THIN_NOSE_DB * plan.thin),
            sharp: share(SHRILL_DB * plan.shrill * sharp),
        }
    }

    fn at(from: f32, to: f32, part: f32) -> f32 {
        from + (to - from) * part
    }
}

impl Tone {
    pub fn new() -> Self {
        Self {
            hum: [Band::pass(50.0, 1.0); HARMONICS],
            mains: 0.0,
            low: Band::low_pass(400.0, 0.6),
            nose: Band::pass(1500.0, 0.9),
            sharp: [Band::pass(2700.0, 1.4), Band::pass(4200.0, 1.4)],
        }
    }

    /// Must only change while no hum is removed.
    pub fn set_mains(&mut self, mains: f32) {
        if mains != self.mains && mains > 0.0 {
            self.mains = mains;
            // Each line is about 8 Hz wide
            self.hum = std::array::from_fn(|k| {
                let hz = mains * (k + 1) as f32;
                Band::pass(hz, hz / 8.0)
            });
        }
    }

    /// Takes the hum out of what is not the voice.
    pub fn rest(&mut self, x: f32, from: &Shares, to: &Shares, part: f32) -> f32 {
        if self.mains == 0.0 {
            return x;
        }
        let mut y = x;
        for (k, band) in self.hum.iter_mut().enumerate() {
            y += band.run(x) * Shares::at(from.hum[k], to.hum[k], part);
        }
        y
    }

    pub fn all(&mut self, x: f32, from: &Shares, to: &Shares, part: f32) -> f32 {
        let mut y = x + self.low.run(x) * Shares::at(from.low, to.low, part);
        y += self.nose.run(x) * Shares::at(from.nose, to.nose, part);
        for band in &mut self.sharp {
            y += band.run(y) * Shares::at(from.sharp, to.sharp, part);
        }
        y
    }
}

/// Keeps how sharp the voice is until the sound leaves.
pub struct Sharpness {
    waiting: VecDeque<f32>,
    now: f32,
}

impl Sharpness {
    pub fn new(frames: usize) -> Self {
        Self { waiting: VecDeque::from(vec![0.0; frames]), now: 0.0 }
    }

    /// Takes that of the newest frame and returns that of the one that is about to leave.
    pub fn next(&mut self, newest: f32) -> f32 {
        self.waiting.push_back(newest);
        self.waiting.pop_front();
        let ahead = self.waiting.iter().take(2).copied().fold(0.0, f32::max);
        self.now = ahead.max(self.now - SHARP_BACK);
        self.now
    }
}
