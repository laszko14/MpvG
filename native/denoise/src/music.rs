//! Tells music from noise in the sound that the model takes away.
//!
//! The model keeps speech only, so music counts as noise for it. Tones make narrow peaks in the spectrum, noise is
//! even: the flatness of narrow bands (geometric / arithmetic mean of the power) separates the two, whatever the
//! volume or the color of the noise. Thresholds: measured on 7 pieces of music and 14 noises, each alone and under
//! speech, before and after AAC. The even hum of the mains or of a motor has tones as well and counts as half music.

use std::sync::atomic::{AtomicU32, Ordering::Relaxed};
use std::sync::Arc;

use realfft::num_complex::Complex32;
use realfft::{RealFftPlanner, RealToComplex};

use crate::engine::{FRAME, SAMPLE_RATE};

const WINDOW: usize = 2048;
const HOP: usize = 2 * FRAME;
const LOW_HZ: usize = 100;
const HIGH_HZ: usize = 4000;
/// Bins per band
const BAND: usize = 8;
const FIRST_BIN: usize = LOW_HZ * WINDOW / SAMPLE_RATE;
const BANDS: usize = (HIGH_HZ - LOW_HZ) * WINDOW / SAMPLE_RATE / BAND;

const SPECTRUM_SECONDS: f32 = 0.3;
/// Quick to notice music, slower to call it over, so that quiet bars do not make the volume jump.
const TO_MUSIC_SECONDS: f32 = 0.3;
const TO_NOISE_SECONDS: f32 = 1.0;
/// The spectrum of a single window is uneven even for noise, so the result is not used at first.
const WARM_UP: usize = 25;
/// Mean flatness in dB: from here on up it is noise,
const NOISE_DB: f32 = -0.55;
/// and from here on down music.
const MUSIC_DB: f32 = -0.95;
/// Mean power per bin that is as good as silence (about -65 dBFS in total)
const SILENCE: f32 = 1e-4;

/// The last flatness of any filter. mpv builds the filter anew after a seek; the film mostly goes on the same way.
/// Starts at music: noise that fades within a second or two bothers less than music that sinks and comes back.
static LAST: AtomicU32 = AtomicU32::new(MUSIC_DB.to_bits());

pub struct MusicDetector {
    fft: Arc<dyn RealToComplex<f32>>,
    window: Vec<f32>,
    /// The latest `WINDOW` samples
    samples: Vec<f32>,
    fresh: usize,
    work: Vec<f32>,
    bins: Vec<Complex32>,
    scratch: Vec<Complex32>,
    power: Vec<f32>,
    windows: usize,
    flatness: f32,
}

fn smoothing(seconds: f32) -> f32 {
    (-(HOP as f32) / SAMPLE_RATE as f32 / seconds).exp()
}

impl MusicDetector {
    pub fn new() -> Self {
        let fft = RealFftPlanner::new().plan_fft_forward(WINDOW);
        Self {
            window: (0..WINDOW)
                .map(|i| 0.5 - 0.5 * (std::f32::consts::TAU * i as f32 / WINDOW as f32).cos())
                .collect(),
            samples: vec![0.0; WINDOW],
            fresh: 0,
            work: fft.make_input_vec(),
            bins: fft.make_output_vec(),
            scratch: fft.make_scratch_vec(),
            fft,
            power: vec![0.0; BANDS * BAND],
            windows: 0,
            flatness: f32::from_bits(LAST.load(Relaxed)),
        }
    }

    /// Takes one frame of what the model has removed.
    pub fn push(&mut self, removed: impl Iterator<Item = f32>) {
        self.samples.drain(..FRAME);
        self.samples.extend(removed);
        self.samples.resize(WINDOW, 0.0);
        self.fresh += FRAME;
        if self.fresh >= HOP {
            self.fresh = 0;
            self.analyze();
        }
    }

    fn analyze(&mut self) {
        for ((to, sample), w) in self.work.iter_mut().zip(&self.samples).zip(&self.window) {
            *to = sample * w;
        }
        if self.fft.process_with_scratch(&mut self.work, &mut self.bins, &mut self.scratch).is_err() {
            return;
        }
        let bins = &self.bins[FIRST_BIN..FIRST_BIN + BANDS * BAND];
        // Between words and in silence there is nothing to judge
        if bins.iter().map(|b| b.norm_sqr()).sum::<f32>() < SILENCE * bins.len() as f32 {
            return;
        }
        let keep = if self.windows == 0 { 0.0 } else { smoothing(SPECTRUM_SECONDS) };
        for (power, bin) in self.power.iter_mut().zip(bins) {
            *power = keep * *power + (1.0 - keep) * bin.norm_sqr();
        }
        self.windows += 1;
        if self.windows <= WARM_UP {
            return;
        }
        let flatness = self
            .power
            .chunks_exact(BAND)
            .map(|band| {
                let log = band.iter().map(|p| (p + 1e-9).log10()).sum::<f32>() / BAND as f32;
                let mean = band.iter().sum::<f32>() / BAND as f32 + 1e-9;
                10.0 * (log - mean.log10())
            })
            .sum::<f32>()
            / BANDS as f32;
        let keep = smoothing(if flatness < self.flatness { TO_MUSIC_SECONDS } else { TO_NOISE_SECONDS });
        self.flatness = keep * self.flatness + (1.0 - keep) * flatness;
        LAST.store(self.flatness.to_bits(), Relaxed);
    }

    /// 0 = noise, 1 = music.
    pub fn music(&self) -> f32 {
        ((NOISE_DB - self.flatness) / (NOISE_DB - MUSIC_DB)).clamp(0.0, 1.0)
    }
}
