//! The LADSPA interface (ladspa.h 1.1), as far as FFmpeg's `ladspa` filter uses it.
//!
//! Plugins: `dfn3_mono` and `dfn3_stereo`. Controls: `c0` = the most that noise is turned down, in dB; `c1` = 1 to
//! turn music down less than noise, 0 to treat both the same.

use std::ffi::{c_char, c_int, c_ulong, c_void};
use std::ptr::null;

use crate::engine::{DEFAULT_LIMIT_DB, SAMPLE_RATE};
use crate::worker::{Worker, WORKER_LATENCY};

const INPUT: c_int = 1;
const OUTPUT: c_int = 2;
const CONTROL: c_int = 4;
const AUDIO: c_int = 8;

const BOUNDED_BELOW: c_int = 0x1;
const BOUNDED_ABOVE: c_int = 0x2;
/// Default = the arithmetic mean of a range from 0 to 2 * DEFAULT_LIMIT_DB
const DEFAULT_MIDDLE: c_int = 0xC0;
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

const NO_HINT: RangeHint = RangeHint { descriptor: 0, lower: 0.0, upper: 0.0 };
const LIMIT_HINT: RangeHint = RangeHint {
    descriptor: BOUNDED_BELOW | BOUNDED_ABOVE | DEFAULT_MIDDLE,
    lower: 0.0,
    upper: 2.0 * DEFAULT_LIMIT_DB,
};

const MUSIC_HINT: RangeHint = RangeHint { descriptor: TOGGLED | DEFAULT_1, lower: 0.0, upper: 1.0 };

// Ports: inputs, outputs, limit, protect music, latency
static MONO_PORTS: [c_int; 5] =
    [INPUT | AUDIO, OUTPUT | AUDIO, INPUT | CONTROL, INPUT | CONTROL, OUTPUT | CONTROL];
static MONO_NAMES: Shared<[*const c_char; 5]> = Shared([
    text!("Input"),
    text!("Output"),
    text!("Attenuation limit (dB)"),
    text!("Protect music"),
    text!("latency"),
]);
static MONO_HINTS: Shared<[RangeHint; 5]> = Shared([NO_HINT, NO_HINT, LIMIT_HINT, MUSIC_HINT, NO_HINT]);

static STEREO_PORTS: [c_int; 7] = [
    INPUT | AUDIO,
    INPUT | AUDIO,
    OUTPUT | AUDIO,
    OUTPUT | AUDIO,
    INPUT | CONTROL,
    INPUT | CONTROL,
    OUTPUT | CONTROL,
];
static STEREO_NAMES: Shared<[*const c_char; 7]> = Shared([
    text!("Input L"),
    text!("Input R"),
    text!("Output L"),
    text!("Output R"),
    text!("Attenuation limit (dB)"),
    text!("Protect music"),
    text!("latency"),
]);
static STEREO_HINTS: Shared<[RangeHint; 7]> =
    Shared([NO_HINT, NO_HINT, NO_HINT, NO_HINT, LIMIT_HINT, MUSIC_HINT, NO_HINT]);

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

struct Plugin {
    worker: Worker,
    ports: Vec<*mut f32>,
}

unsafe fn instantiate(channels: usize, rate: c_ulong) -> *mut c_void {
    if rate as usize != SAMPLE_RATE {
        return std::ptr::null_mut();
    }
    match Worker::new(channels) {
        Ok(worker) => {
            let ports = vec![std::ptr::null_mut(); 2 * channels + 3];
            Box::into_raw(Box::new(Plugin { worker, ports })) as *mut c_void
        }
        Err(_) => std::ptr::null_mut(),
    }
}

unsafe extern "C" fn instantiate_mono(_: *const Descriptor, rate: c_ulong) -> *mut c_void {
    instantiate(1, rate)
}

unsafe extern "C" fn instantiate_stereo(_: *const Descriptor, rate: c_ulong) -> *mut c_void {
    instantiate(2, rate)
}

unsafe extern "C" fn connect_port(plugin: *mut c_void, port: c_ulong, data: *mut f32) {
    let plugin = &mut *(plugin as *mut Plugin);
    if let Some(slot) = plugin.ports.get_mut(port as usize) {
        *slot = data;
    }
}

unsafe extern "C" fn run(plugin: *mut c_void, samples: c_ulong) {
    let Plugin { worker, ports } = &mut *(plugin as *mut Plugin);
    let channels = (ports.len() - 3) / 2;
    let (audio, control) = ports.split_at(2 * channels);
    if !control[2].is_null() {
        *control[2] = WORKER_LATENCY as f32;
    }
    if audio.iter().any(|p| p.is_null()) {
        return;
    }
    let limit_db = if control[0].is_null() { DEFAULT_LIMIT_DB } else { *control[0] };
    let protect_music = control[1].is_null() || *control[1] > 0.5;
    let mut input = [null(); 2];
    for (to, from) in input.iter_mut().zip(&audio[..channels]) {
        *to = *from as *const f32;
    }
    worker.run(&input[..channels], &audio[channels..], samples as usize, limit_db, protect_music);
}

unsafe extern "C" fn cleanup(plugin: *mut c_void) {
    drop(Box::from_raw(plugin as *mut Plugin));
}

#[no_mangle]
pub extern "C" fn ladspa_descriptor(index: c_ulong) -> *const Descriptor {
    match index {
        0 => &MONO.0,
        1 => &STEREO.0,
        _ => null(),
    }
}
