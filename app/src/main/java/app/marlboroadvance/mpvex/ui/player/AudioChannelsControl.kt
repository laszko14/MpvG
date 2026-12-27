package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.preferences.AudioChannels
import app.marlboroadvance.mpvex.preferences.AudioFilterLabels
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import `is`.xyz.mpv.MPVLib

/** Saves [channels] and applies them to the film that is playing. */
fun AudioPreferences.applyAudioChannels(channels: AudioChannels) {
  audioChannels.set(channels)
  MPVLib.setPropertyString(AudioChannels.NORMALIZE_PROPERTY, channels.normalize)
  // Reversed stereo is a labeled filter, so toggling it leaves other audio filters untouched
  runCatching { MPVLib.command("af", "remove", "@${AudioFilterLabels.REVERSE}") }
  if (channels == AudioChannels.ReverseStereo) {
    MPVLib.setPropertyString(AudioChannels.AutoSafe.property, AudioChannels.AutoSafe.value)
    runCatching {
      MPVLib.command("af", "add", "@${AudioFilterLabels.REVERSE}:${AudioChannels.ReverseStereo.value}")
    }
  } else {
    MPVLib.setPropertyString(channels.property, channels.value)
  }
}
