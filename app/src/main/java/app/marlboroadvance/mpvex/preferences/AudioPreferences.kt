package app.marlboroadvance.mpvex.preferences

import androidx.annotation.StringRes
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.preference.Preference
import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.getEnum

class AudioPreferences(
  preferenceStore: PreferenceStore,
) {
  val preferredLanguages = preferenceStore.getString("audio_preferred_languages")
  val defaultAudioDelay = preferenceStore.getInt("audio_delay_default")
  val audioPitchCorrection = preferenceStore.getBoolean("audio_pitch_correction", true)
  val audioChannels = preferenceStore.getEnum("audio_channels", AudioChannels.AutoSafe)
  val volumeBoostCap = preferenceStore.getInt("audio_volume_boost_cap", 30)
  val automaticBackgroundPlayback = preferenceStore.getBoolean("automatic_background_playback", false)
  val volumeNormalization = preferenceStore.getBoolean("audio_volume_normalization", false)

  // Dialogue enhancers (see DialogueEnhancer). Until v0.63 there was a single level (0 = off, 1..3) for all of them;
  // it only provides the defaults here, so an existing choice carries over.
  private val legacyDialogueLevel = preferenceStore.getInt("audio_dialogue_level", 0).get().coerceIn(0, 3)
  private val defaultDialogueLevel = if (legacyDialogueLevel > 0) legacyDialogueLevel else 2

  /** Master switch: off keeps the choices below, but none of them is applied. */
  val dialogueEnabled = preferenceStore.getBoolean("audio_dialogue_enabled", legacyDialogueLevel > 0)

  /** The sound from before v0.69: gentler, and the model removes noise only. */
  val dialogueClassic = preferenceStore.getBoolean("audio_dialogue_classic", false)

  /** Voice in front of music. Strength in tenths, see [DialoguePresets.VOICE]. */
  val dialogueVoiceEnabled = preferenceStore.getBoolean("audio_dialogue_voice", true)
  val dialogueVoiceStrength =
    preferenceStore.getInt("audio_dialogue_voice_strength", DialoguePresets.VOICE[defaultDialogueLevel - 1])

  /** Even loudness (compressor), level 1..3, plus an overall boost in dB. */
  val dialogueLoudnessEnabled = preferenceStore.getBoolean("audio_dialogue_loudness", true)
  val dialogueLoudnessLevel = preferenceStore.getInt("audio_dialogue_loudness_level", defaultDialogueLevel)
  val dialogueLoudnessBoost = preferenceStore.getInt("audio_dialogue_loudness_boost", 4)

  /** Clear speech (equalizer). Strength in tenths, see [DialoguePresets.CLARITY]. */
  val dialogueClarityEnabled = preferenceStore.getBoolean("audio_dialogue_clarity", legacyDialogueLevel > 0)
  val dialogueClarityStrength =
    preferenceStore.getInt("audio_dialogue_clarity_strength", DialoguePresets.CLARITY[defaultDialogueLevel - 1])

  /** Noise removal (DeepFilterNet3): by how many dB at most, see [DialoguePresets.NOISE_DB]. */
  val dialogueNoiseEnabled = preferenceStore.getBoolean("audio_dialogue_noise", legacyDialogueLevel > 0)
  val dialogueNoiseDb =
    preferenceStore.getInt(
      "audio_dialogue_noise_db",
      // Up to 0.64 there were three levels only
      DialoguePresets.NOISE_DB[
        preferenceStore.getInt("audio_dialogue_noise_level", defaultDialogueLevel).get().coerceIn(1, 3) - 1,
      ],
    )

  /** Music counts as noise for the model; this turns it down by 3 dB at most. */
  val dialogueProtectMusic = preferenceStore.getBoolean("audio_dialogue_protect_music", true)

  val dialogueSwitches =
    listOf(dialogueVoiceEnabled, dialogueLoudnessEnabled, dialogueClarityEnabled, dialogueNoiseEnabled)

  /** Which set of enhancers is in use besides [dialogueScene]. Only one at a time, or noise would be removed twice. */
  val dialogueSource = preferenceStore.getEnum("audio_dialogue_source", DialogueSource.None)

  /** The panel with a plus and a minus for each enhancer. */
  val dialogueMine =
    DialogueMine.entries.associateWith { preferenceStore.getInt("audio_dialogue_mine_${it.name.lowercase()}", 0) }

  /** The same for recordings of one or two people talking, with hardly any music. */
  val dialogueVoice =
    DialogueVoice.entries.associateWith { preferenceStore.getInt("audio_dialogue_speech_${it.name.lowercase()}", 0) }

  /** How much [DialogueSource.Auto] does, 1 to 3. */
  val dialogueAutoStrength = preferenceStore.getInt("audio_dialogue_auto_strength", 2)

  /** Filters for a kind of film; they work together with either source, and on their own. */
  val dialogueScene =
    DialogueScene.entries.associateWith { preferenceStore.getInt("audio_dialogue_scene_${it.name.lowercase()}", 0) }

  init {
    // Up to v0.72 there was one source only. Saved at once, because dialogueEnabled changes later.
    if (!dialogueSource.isSet()) {
      dialogueSource.set(if (dialogueEnabled.get()) DialogueSource.Switches else DialogueSource.None)
    }
  }

  private val sceneIsSet get() = dialogueScene.values.any { it.get() > 0 }

  /** Sets the master switch. With nothing chosen, turning it on also picks the enhancers with switches. */
  fun setDialogueEnabled(enabled: Boolean) {
    if (enabled && dialogueSource.get() == DialogueSource.None && !sceneIsSet) {
      setDialogueSwitchesEnabled(true)
    } else {
      dialogueEnabled.set(enabled)
    }
  }

  /** Turns the enhancers with switches on or off. With none of them chosen, it picks the two most useful ones. */
  fun setDialogueSwitchesEnabled(enabled: Boolean) {
    if (enabled) {
      if (dialogueSwitches.none { it.get() }) {
        dialogueVoiceEnabled.set(true)
        dialogueLoudnessEnabled.set(true)
      }
      dialogueSource.set(DialogueSource.Switches)
      dialogueEnabled.set(true)
    } else {
      if (dialogueSource.get() == DialogueSource.Switches) dialogueSource.set(DialogueSource.None)
      turnOffWhenEmpty()
    }
  }

  /** Lets the plugin find out by itself what the voice needs, instead of any other source. */
  fun setDialogueAuto(enabled: Boolean) {
    if (enabled) {
      dialogueSource.set(DialogueSource.Auto)
      dialogueEnabled.set(true)
    } else {
      if (dialogueSource.get() == DialogueSource.Auto) dialogueSource.set(DialogueSource.None)
      turnOffWhenEmpty()
    }
  }

  /** Changes levels of [dialogueMine], which takes over from the other sources. */
  fun setDialogueMine(levels: Map<DialogueMine, Int>) = setSource(DialogueSource.Mine, dialogueMine, levels)

  /** Changes levels of [dialogueVoice], which takes over from the other sources. */
  fun setDialogueVoice(levels: Map<DialogueVoice, Int>) = setSource(DialogueSource.Voice, dialogueVoice, levels)

  private fun <T : DialogueLevel> setSource(
    source: DialogueSource,
    preferences: Map<T, Preference<Int>>,
    levels: Map<T, Int>,
  ) {
    levels.forEach { (enhancer, level) -> preferences.getValue(enhancer).set(level.coerceIn(0, enhancer.max)) }
    if (preferences.values.any { it.get() > 0 }) {
      dialogueSource.set(source)
      dialogueEnabled.set(true)
    } else {
      if (dialogueSource.get() == source) dialogueSource.set(DialogueSource.None)
      turnOffWhenEmpty()
    }
  }

  fun setDialogueScene(levels: Map<DialogueScene, Int>) {
    levels.forEach { (filter, level) -> dialogueScene.getValue(filter).set(level.coerceIn(0, filter.max)) }
    if (sceneIsSet) dialogueEnabled.set(true) else turnOffWhenEmpty()
  }

  private fun turnOffWhenEmpty() {
    if (dialogueSource.get() == DialogueSource.None && !sceneIsSet) dialogueEnabled.set(false)
  }
}

enum class DialogueSource {
  None,

  /** Each enhancer has a switch: voice, loudness, clarity, noise. */
  Switches,

  /** [DialogueMine] */
  Mine,

  /** [DialogueVoice] */
  Voice,

  /** The plugin listens to the recording and decides, see `native/denoise/src/auto.rs`. */
  Auto,
}

/** Something with a level from 0 (off) to [max]. */
interface DialogueLevel {
  val title: Int
  val max: Int
}

/** Enhancers from level 0 (off) to [max]. */
enum class DialogueMine(
  @StringRes override val title: Int,
  override val max: Int,
) : DialogueLevel {
  Noise(R.string.dialogue_mine_noise, 10),

  /** For a shrill, harsh or hissing voice */
  Softer(R.string.dialogue_mine_softer, 10),

  /** For a voice that is too low, boomy or muffled */
  Brighter(R.string.dialogue_mine_brighter, 10),

  /** Raises quiet speech only */
  Quiet(R.string.dialogue_mine_quiet, 10),
  Enhance(R.string.dialogue_mine_enhance, 5),
  Drc(R.string.dialogue_mine_drc, 3),
}

/** Enhancers for recordings of speech: noisy, with any voice, heard in earphones. */
enum class DialogueVoice(
  @StringRes override val title: Int,
  override val max: Int = 10,
) : DialogueLevel {
  /** Fans, hiss, washing machines */
  Noise(R.string.dialogue_voice_noise),

  /** Everything below the voice */
  Hum(R.string.dialogue_voice_hum),

  /** Piercing tones, as they come */
  Shrill(R.string.dialogue_voice_shrill),

  /** For a voice like from a telephone */
  Thin(R.string.dialogue_voice_thin),
  Whisper(R.string.dialogue_voice_whisper),
  Shout(R.string.dialogue_voice_shout),
}

/** Filters for a kind of film, from level 0 (off) to [max]. */
enum class DialogueScene(
  @StringRes val title: Int,
  val max: Int = 5,
) {
  Background(R.string.dialogue_scene_background),
  Booms(R.string.dialogue_scene_booms),
  Syllables(R.string.dialogue_scene_syllables),
  Shine(R.string.dialogue_scene_shine),
  Headphones(R.string.dialogue_scene_headphones),
}

enum class AudioChannels(
  @StringRes val title: Int,
  val property: String,
  val value: String,
) {
  Auto(R.string.pref_audio_channels_auto, "audio-channels", "auto"),
  AutoSafe(R.string.pref_audio_channels_auto_safe, "audio-channels", "auto-safe"),
  Mono(R.string.pref_audio_channels_mono, "audio-channels", "mono"),
  Stereo(R.string.pref_audio_channels_stereo, "audio-channels", "stereo"),
  // Applied as the labeled audio filter [AudioFilterLabels.REVERSE] so it does not replace other filters.
  ReverseStereo(R.string.pref_audio_channels_stereo_reversed, "af", "pan=[stereo|c0=c1|c1=c0]"),
  ;

  /** The value for [NORMALIZE_PROPERTY]. What left and right share gets 3 dB louder in mono, which distorts. */
  val normalize get() = if (this == Mono) "yes" else "no"

  companion object {
    const val NORMALIZE_PROPERTY = "audio-normalize-downmix"
  }
}

/**
 * Slider values (in tenths, noise in dB) of the weak, medium and strong preset. The first and last one are the
 * slider's limits.
 */
object DialoguePresets {
  val VOICE = listOf(5, 15, 30)
  val CLARITY = listOf(10, 20, 30)
  val NOISE_DB = listOf(6, 9, 12)
  const val MAX_BOOST_DB = 6

  /** Noise removal in dB for the levels of [DialogueMine.Noise] */
  val MINE_NOISE_DB = listOf(3, 5, 7, 9, 11, 13, 16, 20, 25, 30)

  /** The same for [DialogueVoice.Noise]. */
  val VOICE_NOISE_DB = listOf(4, 6, 8, 10, 12, 14, 17, 20, 24, 30)

  /** Ready levels for a kind of film; what is missing is off. */
  val SCENES =
    listOf(
      R.string.dialogue_scene_action to
        mapOf(DialogueScene.Background to 3, DialogueScene.Booms to 3, DialogueScene.Syllables to 1),
      R.string.dialogue_scene_old to mapOf(DialogueScene.Syllables to 2, DialogueScene.Shine to 2),
      R.string.dialogue_scene_phones to mapOf(DialogueScene.Booms to 2, DialogueScene.Headphones to 3),
      R.string.dialogue_scene_night to
        mapOf(DialogueScene.Background to 2, DialogueScene.Booms to 5, DialogueScene.Syllables to 2),
    ).map { (title, levels) -> title to DialogueScene.entries.associateWith { levels[it] ?: 0 } }
}

/** Labels of the audio filters managed by the app, so they can be added and removed independently. */
object AudioFilterLabels {
  const val NORMALIZE = "mpvex_norm"
  const val REVERSE = "mpvex_reverse"
  const val DIALOGUE = "mpvex_dialogue"
  const val TEST_IN = "mpvex_test_in"
  const val TEST_OUT = "mpvex_test_out"
}
