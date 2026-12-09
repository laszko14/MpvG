package app.marlboroadvance.mpvex.ui.player

import android.util.Log
import app.marlboroadvance.mpvex.preferences.AudioFilterLabels
import `is`.xyz.mpv.MPVLib

/**
 * "Clear dialogue" audio chain for speech-heavy streams.
 *
 * One switch with three levels (1 gentle, 2 clear, 3 maximum). The chain is added as a labeled libavfilter
 * graph, so it coexists with volume normalization, reversed stereo and the user's own mpv.conf filters.
 * Each chain starts with a 5.1 -> stereo downmix that boosts the center channel (it is harmless for stereo
 * input: missing channels are ignored and the signal is only attenuated by ~2 dB) and ends with a limiter.
 *
 * Noise reduction (arnndn) is intentionally not included: it needs a model file that is not bundled.
 */
object DialogueEnhancer {
  private const val TAG = "DialogueEnhancer"
  const val MAX_LEVEL = 3

  private const val DOWNMIX =
    "pan=stereo|FL=0.8*FL+1.0*FC+0.3*BL+0.3*SL|FR=0.8*FR+1.0*FC+0.3*BR+0.3*SR"
  private const val LIMITER = "alimiter=limit=0.95:attack=5:release=60"

  private val chains =
    mapOf(
      1 to
        listOf(
          DOWNMIX,
          "highpass=f=70",
          "equalizer=f=2500:t=q:w=1:g=2",
          "acompressor=threshold=-24dB:ratio=2:attack=20:release=300:knee=6dB:makeup=3dB",
          LIMITER,
        ),
      2 to
        listOf(
          DOWNMIX,
          "highpass=f=90",
          "lowpass=f=9000",
          "equalizer=f=250:t=q:w=1:g=-2",
          "equalizer=f=2500:t=q:w=0.9:g=3",
          "deesser=i=0.3:m=0.5:f=0.5",
          "acompressor=threshold=-26dB:ratio=3.5:attack=10:release=250:knee=6dB:makeup=6dB",
          "dynaudnorm=f=300:g=15:p=0.9:m=6:s=8",
          LIMITER,
        ),
      3 to
        listOf(
          DOWNMIX,
          "highpass=f=100",
          "lowpass=f=8000",
          "equalizer=f=250:t=q:w=1:g=-3",
          "equalizer=f=2800:t=q:w=0.8:g=4",
          "deesser=i=0.4:m=0.5:f=0.5",
          "acompressor=threshold=-30dB:ratio=5:attack=8:release=200:knee=6dB:makeup=9dB",
          "speechnorm=e=6.25:r=0.0001:l=1",
          LIMITER,
        ),
    )

  /** The libavfilter graph for [level] (1..3), or null when the level is off or unknown. */
  fun chainFor(level: Int): String? = chains[level]?.joinToString(",")

  /** Next level on a click: 0 -> 1 -> 2 -> 3 -> 0 (off). */
  fun nextLevel(level: Int): Int = if (level >= MAX_LEVEL || level < 0) 0 else level + 1

  /**
   * Applies [level] to the running player: removes the previous chain (if any), then adds the new one.
   * Returns false when the filter could not be added (e.g. the player is not ready yet).
   */
  fun apply(level: Int): Boolean {
    return try {
      runCatching { MPVLib.command("af", "remove", "@${AudioFilterLabels.DIALOGUE}") }
      val chain = chainFor(level) ?: return true
      MPVLib.command("af", "add", "@${AudioFilterLabels.DIALOGUE}:lavfi=[$chain]")
      true
    } catch (e: Exception) {
      Log.e(TAG, "Could not apply dialogue level $level", e)
      false
    }
  }
}
