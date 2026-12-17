package app.marlboroadvance.mpvex.ui.player.engine

import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.core.net.toUri
import app.marlboroadvance.mpvex.R

/**
 * Playback engine chosen in settings.
 * [Auto] picks mpv by default and Media3 for formats mpv cannot open (DASH .mpd),
 * and also switches to Media3 when mpv fails to open a network stream.
 */
enum class PlaybackEngine(
  @StringRes val titleRes: Int,
  @StringRes val summaryRes: Int,
) {
  Auto(R.string.pref_playback_engine_auto, R.string.pref_playback_engine_auto_summary),
  Mpv(R.string.pref_playback_engine_mpv, R.string.pref_playback_engine_mpv_summary),
  Media3(R.string.pref_playback_engine_media3, R.string.pref_playback_engine_media3_summary),
}

object PlaybackEngineSelector {
  /** Internal intent extra: forces an engine and disables further automatic switching. */
  const val EXTRA_FORCED_ENGINE = "mpvg_forced_engine"
  const val FORCED_MPV = "mpv"
  const val FORCED_MEDIA3 = "media3"

  /** The URL carried by the intent, or null (same sources as the mpv player uses). */
  fun urlFromIntent(intent: Intent): Uri? =
    when (intent.action) {
      Intent.ACTION_VIEW -> intent.data
      Intent.ACTION_SEND ->
        if (intent.type == "text/plain") {
          intent.getStringExtra(Intent.EXTRA_TEXT)?.toUri()
        } else {
          @Suppress("DEPRECATION")
          intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        }
      else -> intent.getStringExtra("uri")?.toUri()
    }

  /** True for DASH manifests (.mpd or MIME application/dash+xml), which libmpv cannot open. */
  fun isDash(intent: Intent, url: Uri?): Boolean {
    if (intent.type?.equals("application/dash+xml", ignoreCase = true) == true) return true
    val path = url?.path?.lowercase() ?: return false
    return path.endsWith(".mpd")
  }

  fun isHttp(url: Uri?): Boolean = url?.scheme?.lowercase() in setOf("http", "https")

  /** Resolves the engine to use now. Never returns [PlaybackEngine.Auto]. */
  fun resolve(preference: PlaybackEngine, intent: Intent): PlaybackEngine {
    when (intent.getStringExtra(EXTRA_FORCED_ENGINE)) {
      FORCED_MPV -> return PlaybackEngine.Mpv
      FORCED_MEDIA3 -> return PlaybackEngine.Media3
    }
    return when (preference) {
      PlaybackEngine.Mpv -> PlaybackEngine.Mpv
      PlaybackEngine.Media3 -> PlaybackEngine.Media3
      PlaybackEngine.Auto ->
        if (isDash(intent, urlFromIntent(intent))) PlaybackEngine.Media3 else PlaybackEngine.Mpv
    }
  }

  /** Automatic fallback is allowed only in Auto mode, for network URLs, and when no engine was forced. */
  fun canFallback(preference: PlaybackEngine, intent: Intent, url: Uri? = urlFromIntent(intent)): Boolean =
    preference == PlaybackEngine.Auto &&
      !intent.hasExtra(EXTRA_FORCED_ENGINE) &&
      isHttp(url)
}
