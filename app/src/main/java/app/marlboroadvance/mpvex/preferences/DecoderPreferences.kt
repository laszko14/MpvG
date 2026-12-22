package app.marlboroadvance.mpvex.preferences

import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.getEnum
import app.marlboroadvance.mpvex.ui.player.Debanding

/** Hardware decoding mode used when "Try hardware decoding" is on (mpv `hwdec`). */
enum class HwDecodeMode(
  @androidx.annotation.StringRes val titleRes: Int,
  @androidx.annotation.StringRes val summaryRes: Int,
  val mpvValue: String,
) {
  ZeroCopy(R.string.pref_hwdec_mode_zero_copy, R.string.pref_hwdec_mode_zero_copy_summary, "mediacodec,no"),
  Copy(R.string.pref_hwdec_mode_copy, R.string.pref_hwdec_mode_copy_summary, "mediacodec-copy,no"),
}

class DecoderPreferences(
  preferenceStore: PreferenceStore,
) {
  val profile = preferenceStore.getString("mpv_profile", "fast")
  val tryHWDecoding = preferenceStore.getBoolean("try_hw_dec", true)
  val hwDecodeMode = preferenceStore.getEnum("hw_decode_mode", HwDecodeMode.ZeroCopy)
  val gpuNext = preferenceStore.getBoolean("gpu_next")
  val useVulkan = preferenceStore.getBoolean("use_vulkan", false)
  val useYUV420P = preferenceStore.getBoolean("use_yuv420p", false)
  val frameInterpolation = preferenceStore.getBoolean("frame_interpolation", false)

  val debanding = preferenceStore.getEnum("debanding", Debanding.None)
  val debandIterations = preferenceStore.getInt("deband_iterations", 1)
  val debandThreshold = preferenceStore.getInt("deband_threshold", 48)
  val debandRange = preferenceStore.getInt("deband_range", 16)
  val debandGrain = preferenceStore.getInt("deband_grain", 32)

  val brightnessFilter = preferenceStore.getInt("filter_brightness")
  val saturationFilter = preferenceStore.getInt("filter_saturation")
  val gammaFilter = preferenceStore.getInt("filter_gamma")
  val contrastFilter = preferenceStore.getInt("filter_contrast")
  val hueFilter = preferenceStore.getInt("filter_hue")
  val sharpnessFilter = preferenceStore.getInt("filter_sharpness")

  // Night filter (warmth = GLSL shader on the video, dim = black layer above video and controls), both 0-100
  val nightFilterEnabled = preferenceStore.getBoolean("night_filter_enabled", false)
  val nightFilterWarmth = preferenceStore.getInt("night_filter_warmth", 0)
  val nightFilterDim = preferenceStore.getInt("night_filter_dim", 0)

  // Anime4K Preferences
  val enableAnime4K = preferenceStore.getBoolean("enable_anime4k", false)
  val anime4kMode = preferenceStore.getString("anime4k_mode", "OFF")
  val anime4kQuality = preferenceStore.getString("anime4k_quality", "FAST")
}
