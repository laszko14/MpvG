package app.marlboroadvance.mpvex.ui.player

import android.util.Log
import app.marlboroadvance.mpvex.preferences.DecoderPreferences
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Keeps the night filter's warmth shader in mpv in sync with the preferences.
 * The shader removes blue and part of green, so it can go much warmer than the system night light.
 */
class NightFilterManager(
  private val decoderPreferences: DecoderPreferences,
  private val cacheDir: File,
  private val scope: CoroutineScope,
) {
  // Conflated: while a slider is dragged only the newest value is compiled
  private val requests = Channel<Unit>(Channel.CONFLATED)
  private var started = false
  private var shaderSeq = 0
  private var shaderFile: File? = null

  /** Must be called once mpv exists: a command sent to mpv before that would crash the app. */
  fun onMpvInitialized() {
    if (started) {
      reapply()
      return
    }
    started = true
    scope.launch {
      for (request in requests) {
        apply()
        delay(MIN_UPDATE_INTERVAL_MS)
      }
    }
    combine(
      decoderPreferences.nightFilterEnabled.changes(),
      decoderPreferences.nightFilterWarmth.changes(),
    ) { enabled, warmth -> if (enabled) warmth else 0 }
      .distinctUntilChanged()
      .onEach { reapply() }
      .launchIn(scope)
  }

  fun reapply() {
    requests.trySend(Unit)
  }

  fun cleanup() {
    requests.close()
    shaderFile?.delete()
    shaderFile = null
  }

  private fun apply() {
    val warmth =
      if (decoderPreferences.nightFilterEnabled.get()) decoderPreferences.nightFilterWarmth.get().coerceIn(0, 100) else 0
    val oldFile = shaderFile
    if (warmth == 0 && oldFile == null) return

    runCatching {
      // A new file name each time, because mpv caches shaders by path (same approach as AmbientModeManager).
      // The new shader goes in before the old one comes out, so no unfiltered (bright) frame appears in between.
      shaderFile =
        if (warmth > 0) {
          File(cacheDir, "night_${++shaderSeq}.glsl").also {
            it.writeText(buildShader(warmth / 100f))
            MPVLib.command("change-list", "glsl-shaders", "append", it.absolutePath)
          }
        } else {
          null
        }
      if (oldFile != null) {
        MPVLib.command("change-list", "glsl-shaders", "remove", oldFile.absolutePath)
        oldFile.delete()
      }
    }.onFailure { e -> Log.e(TAG, "Failed to update the night filter", e) }
  }

  private fun buildShader(warmth: Float): String {
    val green = String.format(Locale.US, "%.3f", 1f - MAX_GREEN_CUT * warmth)
    val blue = String.format(Locale.US, "%.3f", 1f - warmth)
    return """
//!HOOK OUTPUT
//!BIND HOOKED
//!DESC MpvG night filter

vec4 hook() {
    vec4 color = HOOKED_tex(HOOKED_pos);
    color.rgb *= vec3(1.0, $green, $blue);
    return color;
}
    """.trimIndent() + "\n"
  }

  private companion object {
    const val TAG = "NightFilterManager"
    const val MIN_UPDATE_INTERVAL_MS = 80L

    /** Share of green removed at full warmth; blue is removed completely. */
    const val MAX_GREEN_CUT = 0.6f
  }
}
