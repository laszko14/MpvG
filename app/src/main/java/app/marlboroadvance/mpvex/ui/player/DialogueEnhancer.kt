package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.util.Log
import app.marlboroadvance.mpvex.preferences.AudioFilterLabels
import `is`.xyz.mpv.MPVLib
import java.io.File

/**
 * "Clear dialogue" audio chain for speech-heavy streams: noise reduction plus dialogue boost in one switch.
 *
 * Level 1 = gentle, 2 = clear, 3 = maximum. A higher level boosts dialogue more AND removes more noise.
 *
 * Order matters: the noise is removed FIRST (RNNoise, filter `arnndn`), only then the signal is levelled,
 * gated, equalized and compressed. Compression and make-up gain amplify everything that is still in the
 * signal, so removing noise after them would be too late.
 *
 *  - arnndn `mix` sets how much of the denoised signal is used: 0.6 (about -8 dB noise in pauses),
 *    0.85 (about -16 dB) and 1.0 (full). The model file is bundled in assets and copied to filesDir.
 *  - Without the model (copy failed or filter rejected) the chain falls back to `afftdn`, which is much weaker
 *    (it mostly helps against hiss, hardly against rumble or broadband noise).
 *  - dynaudnorm (levels 2, 3) brings the speech to a predictable level so that the following gate threshold
 *    is safe for quiet and loud streams alike; then the gate removes what the denoiser left in pauses.
 *  - Each chain starts with a 5.1 -> stereo downmix that boosts the center channel (harmless for mono and
 *    stereo: missing channels are ignored) and ends with a limiter.
 *
 * The chain is added as a labeled libavfilter graph, so it coexists with volume normalization, reversed
 * stereo and the user's own mpv.conf filters.
 */
object DialogueEnhancer {
  private const val TAG = "DialogueEnhancer"
  const val MAX_LEVEL = 3

  private const val MODEL_ASSET = "dialogue/mp.rnnn"
  private const val MODEL_DIR = "dialogue"
  private const val MODEL_FILE = "mp.rnnn"

  /** Result of [apply]. */
  enum class Result {
    /** Filter active with the neural denoiser. */
    OK,

    /** Filter active, but with the weaker fallback denoiser (model not available). */
    FALLBACK,

    /** Filter is not in the audio chain (the audio stays unchanged). */
    FAILED,
  }

  private const val DOWNMIX =
    "pan=stereo|FL=0.8*FL+1.0*FC+0.3*BL+0.3*SL|FR=0.8*FR+1.0*FC+0.3*BR+0.3*SR"
  private const val LIMITER = "alimiter=limit=0.95:attack=5:release=60:level=0"

  /** Denoiser: RNNoise with the model when [model] is set, otherwise the weaker FFT denoiser. */
  private fun denoise(
    model: String?,
    mix: String,
    fallbackReductionDb: Int,
  ): String =
    if (model != null) {
      "arnndn=m=$model:mix=$mix"
    } else {
      "afftdn=nr=$fallbackReductionDb:nf=-30:tn=1:gs=3"
    }

  /** The filter list for [level] (1..3), or null when the level is off or unknown. */
  fun filtersFor(
    level: Int,
    model: String?,
  ): List<String>? =
    when (level) {
      1 ->
        listOf(
          DOWNMIX,
          "highpass=f=70",
          denoise(model, "0.6", 10),
          "equalizer=f=2500:t=q:w=1:g=2",
          "acompressor=threshold=-24dB:ratio=2.2:attack=15:release=300:knee=6dB:makeup=8.6dB",
          LIMITER,
        )
      2 ->
        listOf(
          DOWNMIX,
          "highpass=f=90",
          "lowpass=f=9000",
          denoise(model, "0.85", 18),
          "dynaudnorm=f=400:g=11:p=0.9:m=3:s=0",
          "agate=threshold=0.01:ratio=2:range=0.3:attack=5:release=200",
          "equalizer=f=250:t=q:w=1:g=-2",
          "equalizer=f=2500:t=q:w=0.9:g=3",
          "deesser=i=0.3:m=0.5:f=0.5",
          "acompressor=threshold=-22dB:ratio=2.5:attack=10:release=250:knee=6dB:makeup=10.3dB",
          LIMITER,
        )
      3 ->
        listOf(
          DOWNMIX,
          "highpass=f=100",
          "lowpass=f=8000",
          denoise(model, "1.0", 28),
          "dynaudnorm=f=300:g=9:p=0.9:m=5:s=0",
          "agate=threshold=0.012:ratio=3:range=0.15:attack=5:release=200",
          "equalizer=f=250:t=q:w=1:g=-3",
          "equalizer=f=2800:t=q:w=0.8:g=4",
          "deesser=i=0.4:m=0.5:f=0.5",
          "acompressor=threshold=-24dB:ratio=3.5:attack=8:release=200:knee=6dB:makeup=14.3dB",
          LIMITER,
        )
      else -> null
    }

  /** The libavfilter graph for [level] (1..3), or null when the level is off or unknown. */
  fun chainFor(
    level: Int,
    model: String?,
  ): String? = filtersFor(level, model)?.joinToString(",")

  /** Next level on a click: 0 -> 1 -> 2 -> 3 -> 0 (off). */
  fun nextLevel(level: Int): Int = if (level >= MAX_LEVEL || level < 0) 0 else level + 1

  /**
   * Path of the bundled RNNoise model in the app's files dir (copied from assets when missing), or null when it
   * is not usable. A path with characters that are special in a filter graph is rejected.
   */
  fun modelPath(context: Context): String? =
    try {
      val file = File(File(context.filesDir, MODEL_DIR), MODEL_FILE)
      if (!file.isFile || file.length() == 0L) {
        file.parentFile?.mkdirs()
        context.assets.open(MODEL_ASSET).use { input ->
          file.outputStream().use { output -> input.copyTo(output) }
        }
      }
      val path = file.absolutePath
      if (!file.isFile || file.length() == 0L) {
        null
      } else if (path.any { it in ":,[]'\\;= " }) {
        Log.w(TAG, "Model path has characters that are not allowed in a filter graph: $path")
        null
      } else {
        path
      }
    } catch (e: Exception) {
      Log.w(TAG, "Could not prepare the denoising model", e)
      null
    }

  /**
   * Applies [level] to the running player: removes the previous chain (if any), then adds the new one.
   * Tries the neural denoiser first and falls back to the weaker one when mpv rejects the filter graph.
   */
  fun apply(
    context: Context,
    level: Int,
  ): Result {
    val hasFilter = runCatching { MPVLib.getPropertyString("af") }.getOrNull()?.contains(AudioFilterLabels.DIALOGUE) == true
    if (hasFilter) runCatching { MPVLib.command("af", "remove", "@${AudioFilterLabels.DIALOGUE}") }
    if (chainFor(level, null) == null) return Result.OK // level 0 = off

    val model = modelPath(context)
    if (model != null && tryAdd(chainFor(level, model)!!)) return Result.OK
    return if (tryAdd(chainFor(level, null)!!)) Result.FALLBACK else Result.FAILED
  }

  /** Adds the graph and verifies that it ended up in the chain (MPVLib.command() does not report errors). */
  private fun tryAdd(chain: String): Boolean =
    try {
      MPVLib.command("af", "add", "@${AudioFilterLabels.DIALOGUE}:lavfi=[$chain]")
      // When mpv rejects a filter graph the chain stays unchanged (audio keeps playing without the effect).
      val af = runCatching { MPVLib.getPropertyString("af") }.getOrNull()
      af == null || af.contains(AudioFilterLabels.DIALOGUE)
    } catch (e: Exception) {
      Log.e(TAG, "Could not add the dialogue filter", e)
      false
    }
}
