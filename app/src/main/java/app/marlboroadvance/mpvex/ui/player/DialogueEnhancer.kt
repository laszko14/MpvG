package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.preferences.DialogueMine
import app.marlboroadvance.mpvex.preferences.DialoguePresets
import app.marlboroadvance.mpvex.preferences.DialogueScene
import app.marlboroadvance.mpvex.preferences.DialogueVoice
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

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
 *
 * The user's own set ([Settings.mine]) or the one for recordings of speech ([Settings.speech]) replaces the enhancers
 * above, and [Settings.scene] comes after any of them.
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
    /** Levels above 0. Its noise removal is in [noiseDb]. */
    val mine: Map<DialogueMine, Int> = emptyMap(),
    /** Levels above 0. Its noise removal is in [noiseDb] as well. */
    val speech: Map<DialogueVoice, Int> = emptyMap(),
    /** 1 to 3: the plugin decides by itself what to do, and this is how much of it. */
    val auto: Int? = null,
    /** Levels above 0. */
    val scene: Map<DialogueScene, Int> = emptyMap(),
  ) {
    val isOff
      get() =
        voiceStrength == null && clarityStrength == null && loudnessLevel == null && noiseDb == null &&
          mine.isEmpty() && speech.isEmpty() && auto == null && scene.isEmpty()

    /** How even the plugin makes the loudness of the voice, 0 to 1. */
    val leveling
      get() =
        (mine[DialogueMine.Quiet] ?: speech[DialogueVoice.Whisper])?.let { it / 10.0 }
          ?: loudnessLevel?.let { byLevel(it, 0.5, 0.7, 0.85) }
          ?: 0.0

    /** Whether DeepFilterNet3 takes part. */
    val needsModel get() = auto != null || noiseDb != null || (!classic && (voiceStrength != null || leveling > 0))

    /**
     * How many channels of a film with [channels] the model has to work on. For the voice the middle is enough: that is
     * where voices are, and it takes 40 % less time. To take noise away and nothing else it needs left and right.
     */
    fun modelChannels(channels: Int) =
      if (channels == 1 || auto != null || (!classic && (voiceStrength != null || noiseDb == null))) 1 else 2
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
    if (denoiserPath == null && (!settings.classic || settings.noiseDb != null)) {
      val rest =
        settings.copy(
          classic = true,
          noiseDb = null,
          mine = settings.mine - DialogueMine.Quiet,
          speech = settings.speech - DialogueVoice.Noise - DialogueVoice.Whisper,
          auto = null,
        )
      return build(rest, channels, null)
    }
    if (settings.isOff) return null
    val chain = mutableListOf<String>()
    val structure = mutableListOf<String>()
    val live = mutableListOf<LiveOption>()

    fun fixed(filter: String) {
      chain += filter
      structure += filter
    }

    /** Adds one or more filters, some of them [Adjustable]. */
    fun add(vararg parts: Any) {
      chain += parts.joinToString("")
      structure += parts.joinToString("") { if (it is Adjustable) it.structure else it.toString() }
      parts.filterIsInstance<Adjustable>().forEach { live += it.live }
    }

    fun adjustable(
      name: String,
      fixedOptions: String,
      vararg options: Pair<String, Double>,
    ) = add(Adjustable(name, fixedOptions, *options))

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

    // Before the model, which then has less to do. Two filters make it steep, so it can come close to the voice.
    settings.speech[DialogueVoice.Hum]?.let { level ->
      val frequency = "frequency" to 50.0 + 8 * level
      adjustable("highpass@hum1", "poles=2:width_type=q:width=0.54", frequency)
      adjustable("highpass@hum2", "poles=2:width_type=q:width=1.31", frequency)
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
          settings.leveling,
          settings.auto?.toDouble() ?: 0.0,
        )
      chain += "$filter:controls=" + controls.withIndex().joinToString("|") { (index, value) -> "c$index=${num(value)}" }
      structure += filter
      controls.forEachIndexed { index, value -> live += LiveOption("ladspa", "c$index", value) }
    }

    if (settings.classic && settings.noiseDb != null) {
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
      adjustable("highpass@low", "poles=2", "frequency" to if (settings.classic) 55 + 15 * strength else 35 + 8 * strength)
      adjustable("equalizer@boom", "frequency=250:width_type=q:width=1", "gain" to -(strength + 0.5))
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

    // Removing noise makes the voice 1 to 3 dB quieter
    settings.speech[DialogueVoice.Noise]?.let { level ->
      adjustable("volume@voice", "precision=float", "volume" to fromDb(0.5 + 0.17 * level))
    }

    settings.speech[DialogueVoice.Thin]?.let { it / 10.0 }?.let { strength ->
      adjustable("bass@thin", "frequency=420:width_type=q:width=0.7", "gain" to 7 * strength)
      adjustable("equalizer@nose", "frequency=1500:width_type=q:width=0.9", "gain" to -3 * strength)
      adjustable("treble@thin", "frequency=3000:width_type=q:width=0.7", "gain" to -2 * strength)
    }

    // Leaves "s" alone. Applies twice the `range` in dB.
    settings.speech[DialogueVoice.Shrill]?.let { it / 10.0 }?.let { strength ->
      listOf(2700, 4200).forEach { frequency ->
        adjustable(
          "adynamicequalizer@shrill$frequency",
          "mode=cutabove:dfrequency=$frequency:dqfactor=1.4:tfrequency=$frequency:tqfactor=1.4:attack=2:release=60",
          "threshold" to 0.05 * 0.24.pow(strength),
          "ratio" to 1 + 2 * strength,
          "range" to 1 + 2.5 * strength,
        )
      }
    }

    // After the leveler, so that normal speech stays below the threshold
    settings.speech[DialogueVoice.Shout]?.let { it / 10.0 }?.let { strength ->
      adjustable(
        "acompressor@shout",
        "attack=2:release=180:knee=2:link=maximum",
        "threshold" to fromDb(-8 - 13 * strength),
        "ratio" to 1.6 + 4.4 * strength,
      )
    }

    settings.mine[DialogueMine.Softer]?.let { it / 10.0 }?.let { strength ->
      adjustable("treble@soft", "frequency=5000:width_type=q:width=0.6", "gain" to -3.5 * strength)
      // The higher the level, the sooner they act and the more they take. Both apply twice the `range` in dB.
      val threshold = "threshold" to 0.05 * 0.16.pow(strength)
      adjustable(
        "adynamicequalizer@shrill",
        "mode=cutabove:dfrequency=3300:dqfactor=0.8:tfrequency=3300:tqfactor=0.8:attack=3:release=80",
        threshold,
        "ratio" to 1 + 1.5 * strength,
        "range" to 1 + 2 * strength,
      )
      adjustable(
        "adynamicequalizer@hiss",
        "mode=cutabove:dfrequency=7000:dqfactor=0.7:tfrequency=7000:tqfactor=0.6:attack=1:release=50",
        threshold,
        "ratio" to 1 + 2 * strength,
        "range" to 1 + 3 * strength,
      )
    }

    settings.mine[DialogueMine.Brighter]?.let { it / 10.0 }?.let { strength ->
      adjustable("highpass@rumble", "poles=2", "frequency" to 40 + 70 * strength)
      adjustable("bass@bright", "frequency=230:width_type=q:width=0.7", "gain" to -8 * strength)
      adjustable("equalizer@mud", "frequency=300:width_type=q:width=0.8", "gain" to -4 * strength)
      adjustable("equalizer@words", "frequency=2600:width_type=q:width=0.7", "gain" to 5 * strength)
      adjustable("treble@bright", "frequency=5500:width_type=q:width=0.7", "gain" to 3 * strength)
    }

    // The values of this one and of DRC are those of the REX Player that the user had before
    settings.mine[DialogueMine.Enhance]?.takeIf { channels != 1 }?.let { level ->
      val (enhance, center) = ENHANCE_LEVELS[level - 1]
      adjustable("dialoguenhance@mine", "original=1", "enhance" to enhance, "voice" to center)
      fixed("pan=stereo|FL=FL+0.707*FC|FR=FR+0.707*FC")
    }

    settings.mine[DialogueMine.Drc]?.let { level ->
      val drc = DRC_LEVELS[level - 1]
      adjustable(
        "acompressor@drc",
        "link=average",
        "threshold" to drc.threshold,
        "ratio" to drc.ratio,
        "attack" to drc.attack,
        "release" to drc.release,
        "makeup" to drc.makeup,
      )
    }

    // The sides are what differs between left and right, so in mono there are none
    settings.scene[DialogueScene.Background]?.takeIf { channels != 1 }?.let { level ->
      add(
        "asplit=3[bg_a][bg_b][bg_c];[bg_a]pan=mono|c0=0.5*c0+0.5*c1[bg_mid];[bg_b]pan=mono|c0=0.5*c0-0.5*c1[bg_side];" +
          "[bg_c]pan=mono|c0=0.5*c0+0.5*c1,highpass@bg=f=300,lowpass@bg=f=3400[bg_key];[bg_side][bg_key]",
        Adjustable(
          "sidechaincompress@bg",
          "threshold=0.01:attack=30:release=600:knee=4",
          "ratio" to BACKGROUND_RATIOS[level - 1],
        ),
        "[bg_quiet];[bg_mid][bg_quiet]join=inputs=2:channel_layout=stereo:map=0.0-FL|1.0-FR," +
          "pan=stereo|c0=c0+c1|c1=c0-c1",
      )
    }

    settings.scene[DialogueScene.Booms]?.let { level ->
      add(
        "acrossover=split=160:order=4th[boom_low][boom_rest];[boom_low]",
        Adjustable(
          "acompressor@booms",
          "attack=8:release=250:knee=2",
          "threshold" to BOOM_THRESHOLDS[level - 1],
          "ratio" to BOOM_RATIOS[level - 1],
        ),
        "[boom_quiet];[boom_quiet][boom_rest]amix=inputs=2:normalize=0",
      )
    }

    // Quiet consonants are raised by adding a strongly compressed copy of their range
    settings.scene[DialogueScene.Syllables]?.let { level ->
      add(
        "asplit=2[syl_a][syl_b];[syl_b]highpass@syl=f=1800,lowpass@syl=f=7000," +
          "acompressor@syl=threshold=-45dB:ratio=6:attack=2:release=60,",
        Adjustable("volume@syl", "precision=float", "volume" to SYLLABLE_VOLUMES[level - 1]),
        "[syl_c];[syl_a][syl_c]amix=inputs=2:normalize=0",
      )
    }

    settings.scene[DialogueScene.Shine]?.let { level ->
      adjustable("aexciter@shine", "drive=8.5:freq=3500:ceil=16000:blend=0", "amount" to SHINE_AMOUNTS[level - 1])
    }

    settings.scene[DialogueScene.Headphones]?.takeIf { channels != 1 }?.let { level ->
      adjustable(
        "crossfeed@phones",
        "slope=0.5:level_in=1",
        "strength" to CROSSFEED_STRENGTHS[level - 1],
        "range" to 0.2 + 0.1 * level,
      )
    }

    if (chain.isEmpty()) return null
    val boostDb = if (settings.loudnessLevel != null) settings.boostDb.toDouble() else 0.0
    chain += "alimiter=level_in=${num(boostDb)}dB:$LIMITER"
    structure += "alimiter=$LIMITER"
    return Graph(chain.joinToString(","), structure.joinToString(","), live, boostDb)
  }

  /** A filter with options that can change while playing. [name] can have an instance name (`filter@name`). */
  private class Adjustable(
    name: String,
    fixedOptions: String,
    vararg options: Pair<String, Double>,
  ) {
    val structure = "$name=$fixedOptions"
    val live = options.map { (option, value) -> LiveOption(name, option, value) }

    override fun toString() = structure + live.joinToString("") { ":${it.option}=${num(it.value)}" }
  }

  private class Drc(
    thresholdDb: Double,
    val ratio: Double,
    val attack: Double,
    val release: Double,
    val makeup: Double,
  ) {
    val threshold = fromDb(thresholdDb)
  }

  /** `enhance` and `voice` */
  private val ENHANCE_LEVELS = listOf(0.55 to 2.0, 0.85 to 3.0, 1.2 to 4.0, 1.7 to 6.0, 2.3 to 8.0)
  private val DRC_LEVELS =
    listOf(
      Drc(-16.0, 2.0, 8.0, 100.0, 1.0),
      Drc(-20.0, 4.0, 5.0, 50.0, 2.0),
      Drc(-24.0, 6.0, 5.0, 70.0, 2.0),
    )
  private val BACKGROUND_RATIOS = listOf(1.15, 1.35, 1.7, 2.4, 4.0)
  private val BOOM_THRESHOLDS = listOf(-24.0, -27.0, -30.0, -33.0, -36.0).map(::fromDb)
  private val BOOM_RATIOS = listOf(2.0, 3.0, 4.0, 6.0, 10.0)
  private val SYLLABLE_VOLUMES = listOf(0.8, 1.4, 2.2, 3.2, 4.4)
  private val SHINE_AMOUNTS = listOf(0.7, 1.0, 1.3, 1.7, 2.2)
  private val CROSSFEED_STRENGTHS = listOf(0.08, 0.15, 0.25, 0.4, 0.6)

  private fun fromDb(db: Double) = 10.0.pow(db / 20)

  private const val LIMITER = "limit=0.89:attack=5:release=80:level=0:latency=1"

  /** The plugin works at 48 kHz only. Its `latency=1` takes the delay out again, so the picture stays in sync. */
  private const val PLUGIN_INPUT = "aformat=sample_fmts=fltp:sample_rates=48000"

  /** Always with a dot, never in the phone's locale. */
  fun num(value: Double): String = String.format(Locale.US, "%.4f", value)

  fun sameValue(
    a: Double,
    b: Double,
  ): Boolean = abs(a - b) < 0.00005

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
