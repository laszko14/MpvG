package app.marlboroadvance.mpvex.config

/**
 * MpvG feature switches. `false` turns a feature off at runtime without deleting its code.
 * Removing the code for good is a separate, later decision.
 */
object FeatureFlags {
  /** Shorts tab (ui/browser/MainScreen.kt). */
  const val SHORTS = false

  /** Network tab with SMB, FTP and WebDAV (ui/browser/MainScreen.kt). */
  const val NETWORK_SHARES = false

  /** Update check against REX Player releases (utils/update/UpdateFeature.kt). */
  const val UPDATER = false

  /** Media library scans: on launch and after folder changes (App.kt, ViewModels). */
  const val LIBRARY_SCAN = false

  /** yt-dlp / ytdl hook in libmpv (ui/player/MPVView.kt). */
  const val YTDL = false
}
