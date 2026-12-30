
package app.marlboroadvance.mpvex.preferences

import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.getEnum
import app.marlboroadvance.mpvex.ui.player.PlayerOrientation
import app.marlboroadvance.mpvex.ui.player.RepeatMode
import app.marlboroadvance.mpvex.ui.player.VideoAspect
import app.marlboroadvance.mpvex.ui.player.engine.PlaybackEngine

class PlayerPreferences(
  preferenceStore: PreferenceStore,
) {
  val playbackEngine = preferenceStore.getEnum("playback_engine", PlaybackEngine.Auto)
  val orientation = preferenceStore.getEnum("player_orientation", PlayerOrientation.Video)
  val invertDuration = preferenceStore.getBoolean("invert_duration")
  val holdForMultipleSpeed = preferenceStore.getFloat("hold_for_multiple_speed", 2f)
  val showDynamicSpeedOverlay = preferenceStore.getBoolean("show_dynamic_speed_overlay", true)

  /** Dymki u góry ekranu po naciśnięciu gotowych przycisków (przewinięcie, prędkość). */
  val showButtonBubbles = preferenceStore.getBoolean("show_button_bubbles", false)

  /** Krycie dymków w odtwarzaczu (prędkość, przewinięcie i pozostałe komunikaty), 10..100%. */
  val bubbleOpacityPercent = preferenceStore.getInt("bubble_opacity_percent", 100)
  val showDoubleTapOvals = preferenceStore.getBoolean("show_double_tap_ovals", true)
  val showSeekTimeWhileSeeking = preferenceStore.getBoolean("show_seek_time_while_seeking", true)
  val usePreciseSeeking = preferenceStore.getBoolean("use_precise_seeking", false)

  // Mini progress bar shown at the bottom while the main controls are hidden
  val miniBarEnabled = preferenceStore.getBoolean("mini_bar_enabled", true)
  val miniBarThickness = preferenceStore.getInt("mini_bar_thickness_dp", 3)
  val miniBarProgressColor = preferenceStore.getInt("mini_bar_progress_color", 0xFFFF5252.toInt())
  val miniBarBufferColor = preferenceStore.getInt("mini_bar_buffer_color", 0xFFFFFFFF.toInt())
  val miniBarOpacity = preferenceStore.getInt("mini_bar_opacity_percent", 90)
  val miniBarBottomMargin = preferenceStore.getInt("mini_bar_bottom_margin_dp", 0)
  val miniBarSideMargin = preferenceStore.getInt("mini_bar_side_margin_dp", 0)
  val miniBarShowWhenPaused = preferenceStore.getBoolean("mini_bar_show_when_paused", true)

  val brightnessGesture = preferenceStore.getBoolean("gestures_brightness", true)
  val volumeGesture = preferenceStore.getBoolean("volume_brightness", true)
  val pinchToZoomGesture = preferenceStore.getBoolean("pinch_to_zoom_gesture", true)
  val horizontalSwipeToSeek = preferenceStore.getBoolean("horizontal_swipe_to_seek", true)
  val swipeToSubtitleSeek = preferenceStore.getBoolean("swipe_to_subtitle_seek", false)
  val moveSubtitleByDragging = preferenceStore.getBoolean("move_subtitle_by_dragging", true)
  val horizontalSwipeSensitivity = preferenceStore.getFloat("horizontal_swipe_sensitivity", 0.05f) // legacy, unused since v0.33
  // Swipe seek with speed-dependent acceleration
  val swipeSeekSlowSecPerCm = preferenceStore.getFloat("swipe_seek_slow_sec_per_cm", 1.0f)
  val swipeSeekFullScreenMinutes = preferenceStore.getFloat("swipe_seek_full_screen_minutes", 5.0f)
  val swipeSeekThresholdCmPerSec = preferenceStore.getFloat("swipe_seek_threshold_cm_per_sec", 3.0f)
  val swipeSeekAccelPower = preferenceStore.getFloat("swipe_seek_accel_power", 2.0f)

  val customAspectRatios = preferenceStore.getStringSet("custom_aspect_ratios", emptySet())

  val defaultSpeed = preferenceStore.getFloat("default_speed", 1f)
  val speedPresets =
    preferenceStore.getStringSet(
      "default_speed_presets",
      setOf("0.25", "0.5", "0.75", "1.0", "1.25", "1.5", "1.75", "2.0", "2.5", "3.0", "3.5", "4.0"),
    )
  val displayVolumeAsPercentage = preferenceStore.getBoolean("display_volume_as_percentage", true)
  val swapVolumeAndBrightness = preferenceStore.getBoolean("display_volume_on_right")
  val showLoadingCircle = preferenceStore.getBoolean("show_loading_circle", true)
  val savePositionOnQuit = preferenceStore.getBoolean("save_position", true)

  val closeAfterReachingEndOfVideo = preferenceStore.getBoolean("close_after_eof", true)

  val rememberBrightness = preferenceStore.getBoolean("remember_brightness")
  val defaultBrightness = preferenceStore.getFloat("default_brightness", -1f)

  val allowGesturesInPanels = preferenceStore.getBoolean("allow_gestures_in_panels")
  val showSystemStatusBar = preferenceStore.getBoolean("show_system_status_bar")
  val showSystemNavigationBar = preferenceStore.getBoolean("show_system_navigation_bar")
  val reduceMotion = preferenceStore.getBoolean("reduce_motion", true)
  val playerGradientOpacity = preferenceStore.getFloat("player_gradient_opacity", 1.0f)
  val playerTimeToDisappear = preferenceStore.getInt("player_time_to_disappear", 4000)

  val defaultVideoZoom = preferenceStore.getFloat("default_video_zoom", 0f)
  val panAndZoomEnabled = preferenceStore.getBoolean("pan_and_zoom_enabled", false)

  val includeSubtitlesInSnapshot = preferenceStore.getBoolean("include_subtitles_in_snapshot", false)

  val playlistMode = preferenceStore.getBoolean("playlist_mode", true)
  val playlistViewMode = preferenceStore.getBoolean("playlist_view_mode_list", true) // true = list, false = grid

  val useWavySeekbar = preferenceStore.getBoolean("use_wavy_seekbar", true)
  val bottomControlsBelowSeekbar = preferenceStore.getBoolean("bottom_controls_below_seekbar", false)
  val showSeekBarWhenSeeking = preferenceStore.getBoolean("show_seekbar_when_seeking", true)

  val customSkipDuration = preferenceStore.getInt("custom_skip_duration", 90)

  val repeatMode = preferenceStore.getEnum("repeat_mode", RepeatMode.OFF)
  val shuffleEnabled = preferenceStore.getBoolean("shuffle_enabled", false)

  // New: autoplay next video when current file ends
  val autoplayNextVideo = preferenceStore.getBoolean("autoplay_next_video", true)

  val autoPiPOnNavigation = preferenceStore.getBoolean("auto_pip_on_navigation", false)

  val keepScreenOnWhenPaused = preferenceStore.getBoolean("keep_screen_on_when_paused", false)
  val resumeOnUnlock = preferenceStore.getBoolean("resume_on_unlock", false)

  // Persist aspect ratio setting (default to Fit)
  val defaultVideoAspect = preferenceStore.getEnum("default_video_aspect", VideoAspect.Fit)
  val defaultCustomAspectRatio = preferenceStore.getObject(
    key = "default_custom_aspect_ratio",
    defaultValue = -1.0,
    serializer = { it.toString() },
    deserializer = { it.toDoubleOrNull() ?: -1.0 }
  )

  // Custom Buttons - JSON List
  val customButtons = preferenceStore.getString("custom_buttons_json", "[]")
  // Profile (zestawy) własnych przycisków: aktywny + zapisane JSON-y
  val customButtonProfiles = preferenceStore.getString("custom_buttons_profiles_json", "")

  // Ambience Mode
  val isAmbientEnabled = preferenceStore.getBoolean("ambient_enabled", false)

  // External media controls
  val disableMediaButtons = preferenceStore.getBoolean("disable_media_buttons", false)
}
