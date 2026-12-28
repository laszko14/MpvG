package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.preferences.DialoguePresets
import java.util.Locale
import kotlin.math.abs

/**
 * Builds the audio filter graph of the dialogue enhancers. Applying it to mpv is the job of [DialogueManager].
 *
 * Four independent enhancers in one graph:
 *  - noise, voice and loudness: one plugin (`ladspa`, see `native/denoise/src/dialogue.rs`). DeepFilterNet3 separates the
 *    voice, everything else is turned down, and the loudness of the voice alone decides what the leveler does,
 *  - clarity: less boom at 250 Hz, more presence at 2.8 kHz while there is signal, less harsh "s" at 7 kHz. After the
 *    leveler, which would raise the "s" again,
 * and a limiter that always comes last.
 *
 * The classic sound (also used when the plugin does not work) has this order instead:
 *  1. noise: DeepFilterNet3, first, because everything after it would amplify the noise as well,
 *  2. voice: pulls out what both stereo channels share (usually speech) and lowers the rest,
 *  3. clarity,
 *  4. loudness: compressor with make-up gain.
 */
object DialogueEnhancer {
  /** What the user chose. A null means that the enhancer is off. Voice and clarity are preference values (tenths). */
  data class Settings(
    val voiceStrength: Int?,
    val clarityStrength: Int?,
    val loudnessLevel: Int?,
    val boostDb: Int,
    val noiseDb: Int?,
    val protectMusic: Boolean,
    val classic: Boolean,
  ) {
    val isOff get() = voiceStrength == null && clarityStrength == null && loudnessLevel == null && noiseDb == null

    /** Whether DeepFilterNet3 takes part. */
    val needsModel get() = noiseDb != null || (!classic && (voiceStrength != null || loudnessLevel != null))

    /**
     * How many channels of a film with [channels] the model has to work on. For the voice the middle is enough: that is
     * where voices are, and it takes 40 % less time. To take noise away and nothing else it needs left and right.
     */
    fun modelChannels(channels: Int) =
      if (channels == 1 || (!classic && (voiceStrength != null || noiseDb == null))) 1 else 2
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
  ) {
    val denoises get() = live.any { it.filter == "ladspa" }
  }

  /**
   * The graph for [settings], or null when there is nothing to do. [channels] is the decoder's channel count,
   * [denoiserPath] the plugin from [DenoiseNative], or null when it does not work.
   */
  fun build(
    settings: Settings,
    channels: Int,
    denoiserPath: String?,
  ): Graph? {
    if (!settings.classic && denoiserPath == null) return build(settings.copy(classic = true), channels, null)
    val noiseOff = settings.noiseDb == null || denoiserPath == null
    if (settings.copy(noiseDb = settings.noiseDb.takeUnless { noiseOff }).isOff) return null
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

    if (!settings.classic && settings.needsModel) {
      val plugin =
        when {
          channels == 1 -> "dialogue_mono"
          settings.modelChannels(channels) == 1 -> "dialogue_middle"
          else -> "dialogue_stereo"
        }
      val filter = "$PLUGIN_INPUT,ladspa=file=$denoiserPath:plugin=$plugin:latency=1"
      val controls =
        listOf(
          settings.noiseDb?.toDouble() ?: 0.0,
          if (settings.protectMusic) 1.0 else 0.0,
          voice?.let { interpolate(it, 6.0, 9.0, 14.0) } ?: 0.0,
          voice?.let { interpolate(it, 4.0, 7.0, 11.0) } ?: 0.0,
          settings.loudnessLevel?.let { byLevel(it, 0.5, 0.7, 0.85) } ?: 0.0,
        )
      chain += "$filter:controls=" + controls.withIndex().joinToString("|") { (index, value) -> "c$index=${num(value)}" }
      structure += filter
      controls.forEachIndexed { index, value -> live += LiveOption("ladspa", "c$index", value) }
    }

    if (settings.classic && settings.noiseDb != null && denoiserPath != null) {
      val plugin = if (channels == 1) "dfn3_mono" else "dfn3_stereo"
      val filter = "$PLUGIN_INPUT,ladspa=file=$denoiserPath:plugin=$plugin:latency=1"
      val limitDb = settings.noiseDb.toDouble()
      val protect = if (settings.protectMusic) 1.0 else 0.0
      chain += "$filter:controls=c0=${num(limitDb)}|c1=${num(protect)}"
      structure += filter
      live += LiveOption("ladspa", "c0", limitDb)
      live += LiveOption("ladspa", "c1", protect)
    }

    // In mono everything is "shared by both channels", so the filter would only make it louder
    if (settings.classic && voice != null && channels == 2) {
      adjustable("dialoguenhance", "original=1:voice=4", "enhance" to voice)
      // Left and right still contain the voice, hence the lowered original plus a part of the extracted center
      fixed("pan=stereo|FL=0.5*FL+0.3*FC|FR=0.5*FR+0.3*FC")
    }

    settings.clarityStrength?.let { it / 10.0 }?.let { strength ->
      // The new sound keeps more of the bass, or the background gets thin
      adjustable("highpass", "poles=2", "frequency" to if (settings.classic) 55 + 15 * strength else 35 + 8 * strength)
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
        if (settings.classic) {
          "mode=cutabove:threshold=0.02:dfrequency=7000:dqfactor=1:tfrequency=7000:tqfactor=1:attack=2:release=60"
        } else {
          "mode=cutabove:threshold=0.01:dfrequency=7000:dqfactor=0.7:tfrequency=7000:tqfactor=0.6:attack=1:release=50"
        },
        "ratio" to if (settings.classic) 0.5 else 1 + strength,
        "range" to if (settings.classic) 1 + strength / 2 else 4 + 2 * strength,
      )
    }

    settings.loudnessLevel?.takeIf { settings.classic }?.let { level ->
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

  /** The plugin works at 48 kHz only. Its `latency=1` takes the delay out again, so the picture stays in sync. */
  private const val PLUGIN_INPUT = "aformat=sample_fmts=fltp:sample_rates=48000"

  /** Always with a dot, never in the phone's locale. */
  fun num(value: Double): String = String.format(Locale.US, "%.3f", value)

  fun sameValue(
    a: Double,
    b: Double,
  ): Boolean = abs(a - b) < 0.0005

  private fun <T> byLevel(
    level: Int,
    weak: T,
    medium: T,
    strong: T,
  ): T = when {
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
}
