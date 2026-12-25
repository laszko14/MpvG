package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.util.Log
import app.marlboroadvance.mpvex.preferences.DialoguePresets
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Builds the audio filter graph of the dialogue enhancers. Applying it to mpv is the job of [DialogueManager].
 *
 * Four independent enhancers in one graph, in this order:
 *  1. noise: RNNoise (`arnndn`), first, because everything after it would amplify the noise as well,
 *  2. voice: pulls out what both stereo channels share (usually speech) and lowers the rest,
 *  3. clarity: less boom at 250 Hz, more presence at 2.8 kHz while there is signal, less harsh "s" at 7 kHz,
 *  4. loudness: compressor with make-up gain,
 * and a limiter that always comes last.
 */
object DialogueEnhancer {
  private const val TAG = "DialogueEnhancer"
  private const val MODEL_ASSET = "dialogue/mp.rnnn"
  private const val MODEL_DIR = "dialogue"
  private const val MODEL_FILE = "mp.rnnn"

  /** What the user chose. A null means that the enhancer is off. Strengths are preference values (tenths). */
  data class Settings(
    val voiceStrength: Int?,
    val clarityStrength: Int?,
    val loudnessLevel: Int?,
    val boostDb: Int,
    val noiseLevel: Int?,
  ) {
    val isOff get() = voiceStrength == null && clarityStrength == null && loudnessLevel == null && noiseLevel == null
  }

  /** A filter option that can be changed while playing with `af-command`. */
  data class LiveOption(
    val filter: String,
    val option: String,
    val value: Double,
  )

  /**
   * @property structure identical for two graphs that differ only in [live] values
   * @property boostDb input gain of the limiter; needs a ramp, because a sudden change of gain clicks
   */
  data class Graph(
    val chain: String,
    val structure: String,
    val live: List<LiveOption>,
    val boostDb: Double,
  )

  /** The graph for [settings], or null when everything is off. [channels] is the decoder's channel count. */
  fun build(
    settings: Settings,
    channels: Int,
    model: String?,
  ): Graph? {
    if (settings.isOff) return null
    val chain = mutableListOf<String>()
    val structure = mutableListOf<String>()
    val live = mutableListOf<LiveOption>()

    fun fixed(filter: String) {
      chain += filter
      structure += filter
    }

    /** [name] is a filter name, optionally with an instance name (`filter@name`) to address it. */
    fun adjustable(
      name: String,
      fixedOptions: String,
      vararg options: Pair<String, Double>,
    ) {
      chain += "$name=$fixedOptions:" + options.joinToString(":") { (option, value) -> "$option=${num(value)}" }
      structure += "$name=$fixedOptions"
      options.forEach { (option, value) -> live += LiveOption(name, option, value) }
    }

    // `dialoguenhance` accepts stereo only. Surround has a real center channel, so that one is raised instead.
    val voice = settings.voiceStrength?.let { it / 10.0 }
    if (channels > 2) {
      fixed(
        if (voice != null) {
          val front = num(interpolate(voice, 0.7, 0.5, 0.35))
          val rear = num(interpolate(voice, 0.4, 0.3, 0.2))
          "pan=stereo|FL=$front*FL+1.0*FC+$rear*BL+$rear*SL|FR=$front*FR+1.0*FC+$rear*BR+$rear*SR"
        } else {
          "aformat=channel_layouts=stereo"
        },
      )
    }

    settings.noiseLevel?.let { level ->
      fixed(
        if (model != null) {
          "arnndn=m=$model:mix=${byLevel(level, "0.5", "0.75", "0.95")}"
        } else {
          "afftdn=nr=${byLevel(level, "10", "18", "28")}:nf=-30:tn=1:gs=3"
        },
      )
    }

    // In mono everything is "shared by both channels", so the filter would only make it louder
    if (voice != null && channels == 2) {
      adjustable("dialoguenhance", "original=1:voice=4", "enhance" to voice)
      // Left and right still contain the voice, hence the lowered original plus a part of the extracted center
      fixed("pan=stereo|FL=0.5*FL+0.3*FC|FR=0.5*FR+0.3*FC")
    }

    settings.clarityStrength?.let { it / 10.0 }?.let { strength ->
      adjustable("highpass", "poles=2", "frequency" to 55 + 15 * strength)
      adjustable("equalizer", "frequency=250:width_type=q:width=1", "gain" to -(strength + 0.5))
      // Note: the filter applies twice the `range` in dB, so 3 means up to +6 dB
      adjustable(
        "adynamicequalizer@pres",
        "mode=boostabove:threshold=0.003:dfrequency=2500:dqfactor=0.7:tfrequency=2800:tqfactor=0.7:attack=10:release=150",
        "ratio" to strength / 10,
        "range" to strength,
      )
      adjustable(
        "adynamicequalizer@syb",
        "mode=cutabove:threshold=0.02:dfrequency=7000:dqfactor=1:tfrequency=7000:tqfactor=1:attack=2:release=60:ratio=0.5",
        "range" to 1 + strength / 2,
      )
    }

    settings.loudnessLevel?.let { level ->
      fixed(
        byLevel(
          level,
          "acompressor=threshold=-30dB:ratio=2:attack=20:release=400:knee=6dB:makeup=8dB:link=maximum",
          "acompressor=threshold=-36dB:ratio=2.5:attack=15:release=350:knee=6dB:makeup=13dB:link=maximum",
          "acompressor=threshold=-40dB:ratio=3:attack=10:release=300:knee=6dB:makeup=17dB:link=maximum",
        ),
      )
    }

    val boostDb = if (settings.loudnessLevel != null) settings.boostDb.toDouble() else 0.0
    chain += "alimiter=level_in=${num(boostDb)}dB:$LIMITER"
    structure += "alimiter=$LIMITER"
    return Graph(chain.joinToString(","), structure.joinToString(","), live, boostDb)
  }

  private const val LIMITER = "limit=0.89:attack=5:release=80:level=0:latency=1"

  /** Always with a dot, never in the phone's locale. */
  fun num(value: Double): String = String.format(Locale.US, "%.3f", value)

  fun sameValue(
    a: Double,
    b: Double,
  ): Boolean = abs(a - b) < 0.0005

  private fun byLevel(
    level: Int,
    weak: String,
    medium: String,
    strong: String,
  ) = when {
    level <= 1 -> weak
    level == 2 -> medium
    else -> strong
  }

  /** Value for a voice strength between the presets, along straight lines through them. */
  private fun interpolate(
    strength: Double,
    weak: Double,
    medium: Double,
    strong: Double,
  ): Double {
    val (low, mid, high) = DialoguePresets.VOICE.map { it / 10.0 }
    return if (strength <= mid) {
      weak + (medium - weak) * ((strength - low) / (mid - low)).coerceIn(0.0, 1.0)
    } else {
      medium + (strong - medium) * ((strength - mid) / (high - mid)).coerceIn(0.0, 1.0)
    }
  }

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
}
