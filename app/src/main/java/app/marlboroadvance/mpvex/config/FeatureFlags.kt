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

  /** "Network streams" settings screen (ui/preferences/PreferencesScreen.kt). Off: fixed defaults plus automatic rules in PlayerActivity.applyStreamOptions. */
  const val NETWORK_SETTINGS = false

  /** Jellyfin integration. No feature code was found in the repo (only a comment in PlayerActivity.kt), so nothing is gated yet. */
  const val JELLYFIN = false

  /** Web Share (LAN file sharing). No such feature was found. NetworkStreamingProxy binds to 127.0.0.1 and serves internal streams only, so it stays on. Nothing is gated yet. */
  const val WEB_SHARE = false
}
