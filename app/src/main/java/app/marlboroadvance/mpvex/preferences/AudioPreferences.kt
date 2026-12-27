package app.marlboroadvance.mpvex.preferences

import androidx.annotation.StringRes
import app.marlboroadvance.mpvex.R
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

  /** Noise removal (DeepFilterNet3): by how many dB at most, see [DialoguePresets.NOISE_DB]. For the classic sound. */
  val dialogueNoiseEnabled = preferenceStore.getBoolean("audio_dialogue_noise", legacyDialogueLevel > 0)
  val dialogueNoiseDb =
    preferenceStore.getInt(
      "audio_dialogue_noise_db",
      // Up to 0.64 there were three levels only
      DialoguePresets.NOISE_DB[
        preferenceStore.getInt("audio_dialogue_noise_level", defaultDialogueLevel).get().coerceIn(1, 3) - 1,
      ],
    )

  /** The same for the new sound, see [DialoguePresets.STRONG_NOISE_DB]. Starts at the level chosen for the classic one. */
  val dialogueStrongNoiseDb =
    preferenceStore.getInt(
      "audio_dialogue_strong_noise_db",
      DialoguePresets.STRONG_NOISE_DB[
        DialoguePresets.NOISE_DB.indexOfFirst { dialogueNoiseDb.get() <= it }.coerceAtLeast(0),
      ],
    )

  /** The strength of the noise removal for the chosen sound. */
  fun noiseDb(classic: Boolean) = if (classic) dialogueNoiseDb else dialogueStrongNoiseDb

  /** Music counts as noise for the model; this turns it down by 3 dB at most. */
  val dialogueProtectMusic = preferenceStore.getBoolean("audio_dialogue_protect_music", true)

  val dialogueSwitches =
    listOf(dialogueVoiceEnabled, dialogueLoudnessEnabled, dialogueClarityEnabled, dialogueNoiseEnabled)

  /** Sets the master switch. With nothing chosen, turning it on also picks the two most useful enhancers. */
  fun setDialogueEnabled(enabled: Boolean) {
    if (enabled && dialogueSwitches.none { it.get() }) {
      dialogueVoiceEnabled.set(true)
      dialogueLoudnessEnabled.set(true)
    }
    dialogueEnabled.set(enabled)
  }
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
  val STRONG_NOISE_DB = listOf(15, 20, 30)
  const val MAX_BOOST_DB = 6

  fun noiseDb(classic: Boolean) = if (classic) NOISE_DB else STRONG_NOISE_DB
}

/** Labels of the audio filters managed by the app, so they can be added and removed independently. */
object AudioFilterLabels {
  const val NORMALIZE = "mpvex_norm"
  const val REVERSE = "mpvex_reverse"
  const val DIALOGUE = "mpvex_dialogue"
  const val TEST_IN = "mpvex_test_in"
  const val TEST_OUT = "mpvex_test_out"
}
