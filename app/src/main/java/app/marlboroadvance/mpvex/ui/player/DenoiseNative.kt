package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * DeepFilterNet3 (sources: `native/denoise`). mpv loads the same library as a plugin of its `ladspa` filter. Both
 * share the loaded models, so [prepare] saves mpv from loading one in the middle of playback.
 */
object DenoiseNative {
  private const val TAG = "DenoiseNative"
  private const val LIBRARY = "mpvg_denoise"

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

  /** Share of the available time that the filter takes, or null while it is paused. For [DialogueTest]. */
  fun load(): Double? = if (!inUse || isPaused()) null else currentLoad()

  /** Returns a handle for [benchmarkFrame] and [benchmarkFree], or 0 when the library or the model does not work. */
  fun createBenchmark(channels: Int): Long = if (loaded) benchmarkCreate(channels) else 0L

  private external fun prepare(channels: Int): Boolean

  private external fun setSpeed(speed: Double)

  private external fun isPaused(): Boolean

  private external fun currentLoad(): Double

  private external fun benchmarkCreate(channels: Int): Long

  /** Cleans 10 ms of a noisy test sound; returns how long that took in ns, or -1 when the model has failed. */
  external fun benchmarkFrame(handle: Long): Long

  external fun benchmarkFree(handle: Long)
}
