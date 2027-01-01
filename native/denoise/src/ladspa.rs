//! The LADSPA interface (ladspa.h 1.1), as far as FFmpeg's `ladspa` filter uses it.
//!
//! Plugins: `dfn3_mono` and `dfn3_stereo` remove noise and nothing else. Controls: `c0` = the most that noise is turned
//! down, in dB; `c1` = 1 to turn music down less than noise, 0 to treat both the same.
//! `dialogue_mono`, `dialogue_middle` and `dialogue_stereo` (see `dialogue.rs`) have four more: `c2` = the most that
//! everything but the voice is turned down, in dB; `c3` = by how many dB the sides are turned down (`dialogue_middle`
//! only); `c4` = how even the loudness of the voice gets, 0 to 1; `c5` = 1 to 3 to let the plugin find out what to do by
//! itself (see `auto.rs`), instead of `c0` to `c4`.

use std::ffi::{c_char, c_int, c_ulong, c_void};
use std::ptr::null;

use crate::dialogue::{Dialogue, Layout, Settings};
use crate::engine::{Engine, DEFAULT_LIMIT_DB, SAMPLE_RATE};
use crate::worker::{Processor, Worker};

const INPUT: c_int = 1;
const OUTPUT: c_int = 2;
const CONTROL: c_int = 4;
const AUDIO: c_int = 8;

const BOUNDED_BELOW: c_int = 0x1;
const BOUNDED_ABOVE: c_int = 0x2;
/// Default = the arithmetic mean of the range
const DEFAULT_MIDDLE: c_int = 0xC0;
const DEFAULT_0: c_int = 0x200;
const TOGGLED: c_int = 0x4;
const DEFAULT_1: c_int = 0x240;

#[repr(C)]
struct RangeHint {
    descriptor: c_int,
    lower: f32,
    upper: f32,
}

#[repr(C)]
pub struct Descriptor {
    unique_id: c_ulong,
    label: *const c_char,
    properties: c_int,
    name: *const c_char,
    maker: *const c_char,
    copyright: *const c_char,
    port_count: c_ulong,
    port_descriptors: *const c_int,
    port_names: *const *const c_char,
    port_range_hints: *const RangeHint,
    implementation_data: *mut c_void,
    instantiate: Option<unsafe extern "C" fn(*const Descriptor, c_ulong) -> *mut c_void>,
    connect_port: Option<unsafe extern "C" fn(*mut c_void, c_ulong, *mut f32)>,
    activate: Option<unsafe extern "C" fn(*mut c_void)>,
    run: Option<unsafe extern "C" fn(*mut c_void, c_ulong)>,
    run_adding: Option<unsafe extern "C" fn(*mut c_void, c_ulong)>,
    set_run_adding_gain: Option<unsafe extern "C" fn(*mut c_void, f32)>,
    deactivate: Option<unsafe extern "C" fn(*mut c_void)>,
    cleanup: Option<unsafe extern "C" fn(*mut c_void)>,
}

struct Shared<T>(T);
// SAFETY: constant data, the pointers lead to other constants
unsafe impl<T> Sync for Shared<T> {}

macro_rules! text {
    ($s:literal) => {
        concat!($s, "\0").as_ptr() as *const c_char
    };
}

const LIMIT_NAME: *const c_char = text!("Attenuation limit (dB)");
const MUSIC_NAME: *const c_char = text!("Protect music");
const VOICE_NAME: *const c_char = text!("Background attenuation (dB)");
const SIDES_NAME: *const c_char = text!("Side attenuation (dB)");
const LEVELING_NAME: *const c_char = text!("Leveling");
const AUTO_NAME: *const c_char = text!("Auto");
const LATENCY_NAME: *const c_char = text!("latency");

const NO_HINT: RangeHint = RangeHint { descriptor: 0, lower: 0.0, upper: 0.0 };
const LIMIT_HINT: RangeHint = RangeHint {
    descriptor: BOUNDED_BELOW | BOUNDED_ABOVE | DEFAULT_MIDDLE,
    lower: 0.0,
    upper: 2.0 * DEFAULT_LIMIT_DB,
};

const MUSIC_HINT: RangeHint = RangeHint { descriptor: TOGGLED | DEFAULT_1, lower: 0.0, upper: 1.0 };
const AMOUNT_HINT: RangeHint =
    RangeHint { descriptor: BOUNDED_BELOW | BOUNDED_ABOVE | DEFAULT_0, lower: 0.0, upper: 60.0 };
const LEVELING_HINT: RangeHint =
    RangeHint { descriptor: BOUNDED_BELOW | BOUNDED_ABOVE | DEFAULT_0, lower: 0.0, upper: 1.0 };
const AUTO_HINT: RangeHint =
    RangeHint { descriptor: BOUNDED_BELOW | BOUNDED_ABOVE | DEFAULT_0, lower: 0.0, upper: 3.0 };

const AUDIO_IN: c_int = INPUT | AUDIO;
const AUDIO_OUT: c_int = OUTPUT | AUDIO;
const CONTROL_IN: c_int = INPUT | CONTROL;
const CONTROL_OUT: c_int = OUTPUT | CONTROL;

// Ports: inputs, outputs, controls, latency
static MONO_PORTS: [c_int; 5] = [AUDIO_IN, AUDIO_OUT, CONTROL_IN, CONTROL_IN, CONTROL_OUT];
static MONO_NAMES: Shared<[*const c_char; 5]> =
    Shared([text!("Input"), text!("Output"), LIMIT_NAME, MUSIC_NAME, LATENCY_NAME]);
static MONO_HINTS: Shared<[RangeHint; 5]> = Shared([NO_HINT, NO_HINT, LIMIT_HINT, MUSIC_HINT, NO_HINT]);

static STEREO_PORTS: [c_int; 7] =
    [AUDIO_IN, AUDIO_IN, AUDIO_OUT, AUDIO_OUT, CONTROL_IN, CONTROL_IN, CONTROL_OUT];
static STEREO_NAMES: Shared<[*const c_char; 7]> = Shared([
    text!("Input L"),
    text!("Input R"),
    text!("Output L"),
    text!("Output R"),
    LIMIT_NAME,
    MUSIC_NAME,
    LATENCY_NAME,
]);
static STEREO_HINTS: Shared<[RangeHint; 7]> =
    Shared([NO_HINT, NO_HINT, NO_HINT, NO_HINT, LIMIT_HINT, MUSIC_HINT, NO_HINT]);

static DIALOGUE_MONO_PORTS: [c_int; 9] = [
    AUDIO_IN,
    AUDIO_OUT,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_OUT,
];
static DIALOGUE_MONO_NAMES: Shared<[*const c_char; 9]> = Shared([
    text!("Input"),
    text!("Output"),
    LIMIT_NAME,
    MUSIC_NAME,
    VOICE_NAME,
    SIDES_NAME,
    LEVELING_NAME,
    AUTO_NAME,
    LATENCY_NAME,
]);
static DIALOGUE_MONO_HINTS: Shared<[RangeHint; 9]> = Shared([
    NO_HINT,
    NO_HINT,
    AMOUNT_HINT,
    MUSIC_HINT,
    AMOUNT_HINT,
    AMOUNT_HINT,
    LEVELING_HINT,
    AUTO_HINT,
    NO_HINT,
]);

static DIALOGUE_STEREO_PORTS: [c_int; 11] = [
    AUDIO_IN,
    AUDIO_IN,
    AUDIO_OUT,
    AUDIO_OUT,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_IN,
    CONTROL_OUT,
];
static DIALOGUE_STEREO_NAMES: Shared<[*const c_char; 11]> = Shared([
    text!("Input L"),
    text!("Input R"),
    text!("Output L"),
    text!("Output R"),
    LIMIT_NAME,
    MUSIC_NAME,
    VOICE_NAME,
    SIDES_NAME,
    LEVELING_NAME,
    AUTO_NAME,
    LATENCY_NAME,
]);
static DIALOGUE_STEREO_HINTS: Shared<[RangeHint; 11]> = Shared([
    NO_HINT,
    NO_HINT,
    NO_HINT,
    NO_HINT,
    AMOUNT_HINT,
    MUSIC_HINT,
    AMOUNT_HINT,
    AMOUNT_HINT,
    LEVELING_HINT,
    AUTO_HINT,
    NO_HINT,
]);

const fn descriptor(
    id: c_ulong,
    label: *const c_char,
    ports: &'static [c_int],
    names: *const *const c_char,
    hints: *const RangeHint,
    instantiate: unsafe extern "C" fn(*const Descriptor, c_ulong) -> *mut c_void,
) -> Descriptor {
    Descriptor {
        unique_id: id,
        label,
        properties: 0,
        name: text!("DeepFilterNet3"),
        maker: text!("MpvG"),
        copyright: text!("DeepFilterNet: MIT/Apache-2.0"),
        port_count: ports.len() as c_ulong,
        port_descriptors: ports.as_ptr(),
        port_names: names,
        port_range_hints: hints,
        implementation_data: std::ptr::null_mut(),
        instantiate: Some(instantiate),
        connect_port: Some(connect_port),
        activate: None,
        run: Some(run),
        run_adding: None,
        set_run_adding_gain: None,
        deactivate: None,
        cleanup: Some(cleanup),
    }
}

static MONO: Shared<Descriptor> = Shared(descriptor(
    7_843_301,
    text!("dfn3_mono"),
    &MONO_PORTS,
    &MONO_NAMES.0 as *const _,
    &MONO_HINTS.0 as *const _,
    instantiate_mono,
));
static STEREO: Shared<Descriptor> = Shared(descriptor(
    7_843_302,
    text!("dfn3_stereo"),
    &STEREO_PORTS,
    &STEREO_NAMES.0 as *const _,
    &STEREO_HINTS.0 as *const _,
    instantiate_stereo,
));

static DIALOGUE_MONO: Shared<Descriptor> = Shared(descriptor(
    7_843_303,
    text!("dialogue_mono"),
    &DIALOGUE_MONO_PORTS,
    &DIALOGUE_MONO_NAMES.0 as *const _,
    &DIALOGUE_MONO_HINTS.0 as *const _,
    instantiate_dialogue_mono,
));
static DIALOGUE_MIDDLE: Shared<Descriptor> = Shared(descriptor(
    7_843_304,
    text!("dialogue_middle"),
    &DIALOGUE_STEREO_PORTS,
    &DIALOGUE_STEREO_NAMES.0 as *const _,
    &DIALOGUE_STEREO_HINTS.0 as *const _,
    instantiate_dialogue_middle,
));
static DIALOGUE_STEREO: Shared<Descriptor> = Shared(descriptor(
    7_843_305,
    text!("dialogue_stereo"),
    &DIALOGUE_STEREO_PORTS,
    &DIALOGUE_STEREO_NAMES.0 as *const _,
    &DIALOGUE_STEREO_HINTS.0 as *const _,
    instantiate_dialogue_stereo,
));

struct Plugin {
    worker: Worker,
    channels: usize,
    ports: Vec<*mut f32>,
}

unsafe fn instantiate(
    descriptor: *const Descriptor,
    rate: c_ulong,
    channels: usize,
    processor: impl FnOnce() -> Processor,
) -> *mut c_void {
    if rate as usize != SAMPLE_RATE {
        return std::ptr::null_mut();
    }
    match Worker::new(channels, processor()) {
        Ok(worker) => {
            let ports = vec![std::ptr::null_mut(); (*descriptor).port_count as usize];
            Box::into_raw(Box::new(Plugin { worker, channels, ports })) as *mut c_void
        }
        Err(_) => std::ptr::null_mut(),
    }
}

unsafe extern "C" fn instantiate_mono(d: *const Descriptor, rate: c_ulong) -> *mut c_void {
    instantiate(d, rate, 1, || Processor::Classic(Engine::new(1, true)))
}

unsafe extern "C" fn instantiate_stereo(d: *const Descriptor, rate: c_ulong) -> *mut c_void {
    instantiate(d, rate, 2, || Processor::Classic(Engine::new(2, true)))
}

unsafe extern "C" fn instantiate_dialogue_mono(d: *const Descriptor, rate: c_ulong) -> *mut c_void {
    instantiate(d, rate, 1, || Processor::Dialogue(Dialogue::new(Layout::Mono)))
}

unsafe extern "C" fn instantiate_dialogue_middle(d: *const Descriptor, rate: c_ulong) -> *mut c_void {
    instantiate(d, rate, 2, || Processor::Dialogue(Dialogue::new(Layout::Middle)))
}

unsafe extern "C" fn instantiate_dialogue_stereo(d: *const Descriptor, rate: c_ulong) -> *mut c_void {
    instantiate(d, rate, 2, || Processor::Dialogue(Dialogue::new(Layout::Stereo)))
}

unsafe extern "C" fn connect_port(plugin: *mut c_void, port: c_ulong, data: *mut f32) {
    let plugin = &mut *(plugin as *mut Plugin);
    if let Some(slot) = plugin.ports.get_mut(port as usize) {
        *slot = data;
    }
}

unsafe extern "C" fn run(plugin: *mut c_void, samples: c_ulong) {
    let Plugin { worker, channels, ports } = &mut *(plugin as *mut Plugin);
    let channels = *channels;
    let (audio, control) = ports.split_at(2 * channels);
    let Some((latency, control)) = control.split_last() else { return };
    if !latency.is_null() {
        **latency = worker.latency() as f32;
    }
    if audio.iter().any(|p| p.is_null()) {
        return;
    }
    let value = |index: usize, default: f32, max: f32| match control.get(index) {
        Some(port) if !port.is_null() && (**port).is_finite() => (**port).clamp(0.0, max),
        _ => default,
    };
    let settings = Settings {
        noise_db: value(0, 0.0, 60.0),
        protect_music: value(1, 1.0, 1.0) > 0.5,
        voice_db: value(2, 0.0, 60.0),
        sides_db: value(3, 0.0, 60.0),
        leveling: value(4, 0.0, 1.0),
        auto: value(5, 0.0, 3.0),
    };
    let mut input = [null(); 2];
    for (to, from) in input.iter_mut().zip(&audio[..channels]) {
        *to = *from as *const f32;
    }
    worker.run(&input[..channels], &audio[channels..], samples as usize, settings);
}

unsafe extern "C" fn cleanup(plugin: *mut c_void) {
    drop(Box::from_raw(plugin as *mut Plugin));
}

#[no_mangle]
pub extern "C" fn ladspa_descriptor(index: c_ulong) -> *const Descriptor {
    match index {
        0 => &MONO.0,
        1 => &STEREO.0,
        2 => &DIALOGUE_MONO.0,
        3 => &DIALOGUE_MIDDLE.0,
        4 => &DIALOGUE_STEREO.0,
        _ => null(),
    }
}
