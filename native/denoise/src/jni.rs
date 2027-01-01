//! Functions of the Kotlin object `app.marlboroadvance.mpvex.ui.player.DenoiseNative`. They take and return plain
//! numbers only, so no JNI library is needed. The first two arguments are the JNI environment and the object.

use std::f64::consts::PI;
use std::ffi::c_void;
use std::panic::catch_unwind;
use std::time::Instant;

use crate::auto;
use crate::guard::set_speed;
use crate::engine::{current_load, is_paused, prepare, Engine, DEFAULT_LIMIT_DB, FRAME, SAMPLE_RATE};

#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_prepare(
    _env: *mut c_void,
    _object: *mut c_void,
    channels: i32,
) -> u8 {
    catch_unwind(|| prepare(channels.max(0) as usize)).unwrap_or(false) as u8
}

/// Tells the guard how fast the film plays.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_setSpeed(
    _env: *mut c_void,
    _object: *mut c_void,
    speed: f64,
) {
    set_speed(speed as f32);
}

/// Whether the filter lets the sound pass unchanged for now, because the phone cannot keep up.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_isPaused(
    _env: *mut c_void,
    _object: *mut c_void,
) -> u8 {
    is_paused() as u8
}

/// Share of the available time that the filter takes during playback, 0 while it is paused.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_currentLoad(
    _env: *mut c_void,
    _object: *mut c_void,
) -> f64 {
    current_load() as f64
}

/// What the plugin is doing by itself right now: the bits at the top of `auto.rs`.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_autoState(
    _env: *mut c_void,
    _object: *mut c_void,
) -> i32 {
    auto::state() as i32
}

/// Forgets what is known about the recording, because another one starts.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_startAutoOver(
    _env: *mut c_void,
    _object: *mut c_void,
) {
    auto::start_over();
}

/// Tells Auto the time that plays now, in seconds.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_setPosition(
    _env: *mut c_void,
    _object: *mut c_void,
    seconds: f64,
) {
    auto::set_position(seconds as f32);
}

/// Listens to a part of the film ahead of time, see [`auto::scan`]. `sound` is a direct `ByteBuffer` with `samples`
/// floats for each of two channels. Takes about as long as the filter does for that much sound.
///
/// # Safety
/// The first argument must be the JNI environment of this thread.
#[no_mangle]
pub unsafe extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_scanAuto(
    env: *mut *const *const c_void,
    _object: *mut c_void,
    at: f64,
    sound: *mut c_void,
    samples: i32,
) -> u8 {
    /// Places of the two functions in the table that the JNI specification lays down
    const GET_DIRECT_BUFFER_ADDRESS: usize = 230;
    const GET_DIRECT_BUFFER_CAPACITY: usize = 231;
    type Address = unsafe extern "C" fn(*mut *const *const c_void, *mut c_void) -> *const f32;
    type Capacity = unsafe extern "C" fn(*mut *const *const c_void, *mut c_void) -> i64;
    if sound.is_null() || samples <= 0 {
        return 0;
    }
    let address: Address = std::mem::transmute(*(*env).add(GET_DIRECT_BUFFER_ADDRESS));
    let capacity: Capacity = std::mem::transmute(*(*env).add(GET_DIRECT_BUFFER_CAPACITY));
    let (start, bytes) = (address(env, sound), capacity(env, sound));
    if start.is_null() || !start.is_aligned() || bytes < samples as i64 * 8 {
        return 0;
    }
    let sound = std::slice::from_raw_parts(start, samples as usize * 2);
    catch_unwind(|| auto::scan(at as f32, sound)).unwrap_or(false) as u8
}

struct Benchmark {
    engine: Engine,
    sound: Vec<Vec<f32>>,
    position: usize,
}

/// Returns a handle for the two functions below, or 0 when the model does not work.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_benchmarkCreate(
    _env: *mut c_void,
    _object: *mut c_void,
    channels: i32,
) -> i64 {
    catch_unwind(|| {
        let channels = channels.clamp(1, 2) as usize;
        let mut engine = Engine::new(channels, false);
        if !engine.is_working() {
            return 0;
        }
        engine.set_limit(DEFAULT_LIMIT_DB);
        let sound = (0..channels).map(|c| voice(c as u32 + 1)).collect();
        Box::into_raw(Box::new(Benchmark { engine, sound, position: 0 })) as i64
    })
    .unwrap_or(0)
}

/// Cleans the next 10 ms and returns how long that took in ns, or -1 when the model has failed.
#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_benchmarkFrame(
    _env: *mut c_void,
    _object: *mut c_void,
    handle: i64,
) -> i64 {
    // SAFETY: the handle comes from benchmarkCreate and is not used after benchmarkFree
    let Benchmark { engine, sound, position } = unsafe { &mut *(handle as *mut Benchmark) };
    let start = Instant::now();
    let input: Vec<*const f32> = sound.iter().map(|s| s[*position..*position + FRAME].as_ptr()).collect();
    let mut cleaned = vec![[0f32; FRAME]; sound.len()];
    let output: Vec<*mut f32> = cleaned.iter_mut().map(|c| c.as_mut_ptr()).collect();
    // SAFETY: all of them hold FRAME values
    unsafe { engine.run(&input, &output, FRAME) };
    *position = (*position + FRAME) % sound[0].len();
    if engine.is_working() {
        start.elapsed().as_nanos() as i64
    } else {
        -1
    }
}

#[no_mangle]
pub extern "C" fn Java_app_marlboroadvance_mpvex_ui_player_DenoiseNative_benchmarkFree(
    _env: *mut c_void,
    _object: *mut c_void,
    handle: i64,
) {
    // SAFETY: see benchmarkFrame
    drop(unsafe { Box::from_raw(handle as *mut Benchmark) });
}

/// Ten seconds of a noisy "voice". In silence or clean speech the model skips a part of the work. It does not here,
/// so the test costs as much time as a real noisy recording.
fn voice(seed: u32) -> Vec<f32> {
    let mut random = seed.wrapping_mul(2_654_435_769);
    let mut noise = || {
        // xorshift, four values added up for a bell curve
        (0..4)
            .map(|_| {
                random ^= random << 13;
                random ^= random >> 17;
                random ^= random << 5;
                random as f64 / u32::MAX as f64 - 0.5
            })
            .sum::<f64>()
    };
    let mut phase = 0.0;
    (0..10 * SAMPLE_RATE)
        .map(|i| {
            let t = i as f64 / SAMPLE_RATE as f64;
            phase += 2.0 * PI * (130.0 + 25.0 * (2.0 * PI * 0.7 * t).sin()) / SAMPLE_RATE as f64;
            let tone: f64 = (1..=24).map(|k| (k as f64 * phase).sin() / k as f64).sum();
            let pause = (2.0 * PI * 0.23 * t).sin() <= -0.7;
            let loudness = if pause { 0.0 } else { (2.0 * PI * 1.9 * t).sin().max(0.0).sqrt() };
            (0.12 * tone * loudness + 0.035 * noise()) as f32
        })
        .collect()
}
