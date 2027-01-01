package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import app.marlboroadvance.mpvex.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.nio.ByteBuffer

/**
 * DeepFilterNet3 (sources: `native/denoise`). mpv loads the same library as a plugin of its `ladspa` filter. Both
 * share the loaded models, so [prepare] saves mpv from loading one in the middle of playback.
 */
object DenoiseNative {
  private const val TAG = "DenoiseNative"
  private const val LIBRARY = "mpvg_denoise"

  const val AUTO_LISTENING = 1

  @Volatile private var speed = 1.0

  @Volatile private var inUse = false

  /** Whether the filter lets the sound pass unchanged for now, because the phone cannot keep up. */
  val paused: StateFlow<Boolean> get() = mutablePaused
  private val mutablePaused = MutableStateFlow(false)

  private val loaded: Boolean by lazy {
    try {
      System.loadLibrary(LIBRARY)
      true
    } catch (e: LinkageError) {
      Log.e(TAG, "Could not load $LIBRARY", e)
      false
    }
  }

  /**
   * Loads the model for [channels] (1 or 2) and returns the path of the plugin, or null when it does not work.
   * Takes up to about a second the first time, so not for the main thread.
   */
  fun pluginPath(
    context: Context,
    channels: Int,
  ): String? {
    val file = File(context.applicationInfo.nativeLibraryDir, System.mapLibraryName(LIBRARY))
    return when {
      !loaded || !file.isFile -> null
      // Special in a filter graph
      file.path.any { it in ":,[]'\\; " } -> {
        Log.w(TAG, "Library path has characters that are not allowed in a filter graph: $file")
        null
      }
      !prepare(channels) -> null
      else -> {
        inUse = true
        setSpeed(speed)
        file.path
      }
    }
  }

  /** The filter has to know how fast the film plays to tell whether it keeps up. */
  fun onSpeed(value: Double) {
    speed = value
    if (inUse) setSpeed(value)
  }

  /** Updates [paused]. [active] = the filter is in the graph. */
  fun checkPaused(active: Boolean) {
    mutablePaused.value = active && inUse && isPaused()
  }

  /** Auto starts to listen anew. Seeking does not count as a new recording. */
  fun onNewRecording() {
    if (inUse) startAutoOver()
  }

  /** Tells Auto which time plays now, in seconds, so that it knows which of the parts from [scan] are near. */
  fun setPlayPosition(seconds: Double) {
    if (inUse) setPosition(seconds)
  }

  /**
   * Lets Auto listen to a part of the film that plays at [at] seconds: [sound] = direct buffer of 48 kHz stereo floats.
   * Takes up to a few seconds.
   */
  fun scan(
    at: Double,
    sound: ByteBuffer,
  ): Boolean = inUse && scanAuto(at, sound, sound.limit() / (2 * Float.SIZE_BYTES))

  /** What Auto is doing right now: bits as in [AutoFix], or [AUTO_LISTENING] while it does not know the voice yet. */
  fun autoDoes(): Int = if (inUse) autoState() else AUTO_LISTENING

  /** Share of the available time that the filter takes, or null while it is paused. For [DialogueTest]. */
  fun load(): Double? = if (!inUse || isPaused()) null else currentLoad()

  /** Returns a handle for [benchmarkFrame] and [benchmarkFree], or 0 when the library or the model does not work. */
  fun createBenchmark(channels: Int): Long = if (loaded) benchmarkCreate(channels) else 0L

  private external fun prepare(channels: Int): Boolean

  private external fun setSpeed(speed: Double)

  private external fun isPaused(): Boolean

  private external fun startAutoOver()

  private external fun autoState(): Int

  private external fun setPosition(seconds: Double)

  private external fun scanAuto(
    at: Double,
    sound: ByteBuffer,
    samples: Int,
  ): Boolean

  private external fun currentLoad(): Double

  private external fun benchmarkCreate(channels: Int): Long

  /** Cleans 10 ms of a noisy test sound; returns how long that took in ns, or -1 when the model has failed. */
  external fun benchmarkFrame(handle: Long): Long

  external fun benchmarkFree(handle: Long)
}

/** Something that Auto can do about a voice. The bits are those of `native/denoise/src/auto.rs`. */
enum class AutoFix(
  val bit: Int,
  @StringRes val title: Int,
) {
  Shout(64, R.string.dialogue_auto_shout),
  Quiet(32, R.string.dialogue_auto_quiet),
  Noise(2, R.string.dialogue_auto_noise),
  Hum(4, R.string.dialogue_auto_hum),
  Shrill(8, R.string.dialogue_auto_shrill),
  Thin(16, R.string.dialogue_auto_thin),
}
