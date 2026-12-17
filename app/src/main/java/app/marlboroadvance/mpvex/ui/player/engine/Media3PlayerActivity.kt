package app.marlboroadvance.mpvex.ui.player.engine

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.ui.player.PlayerActivity
import app.marlboroadvance.mpvex.utils.media.BrowserGStreamInfo
import app.marlboroadvance.mpvex.utils.media.HttpUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/**
 * Second playback engine based on Media3 (ExoPlayer). Used for DASH (.mpd) links that libmpv
 * cannot open, and as an automatic fallback when mpv fails to open a network stream.
 *
 * Deliberately minimal: standard Media3 controls only. Ambient, audio filters, Lua scripts,
 * mpv.conf and the custom gestures live in the mpv player and are not available here.
 */
@OptIn(UnstableApi::class)
class Media3PlayerActivity : AppCompatActivity() {
  private val playerPreferences: PlayerPreferences by inject()

  private var player: ExoPlayer? = null
  private lateinit var playerView: PlayerView
  private lateinit var switchButton: Button

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    playerView = PlayerView(this).apply {
      setBackgroundColor(Color.BLACK)
      controllerShowTimeoutMs = CONTROLLER_TIMEOUT_MS
      setShowNextButton(false)
      setShowPreviousButton(false)
    }
    switchButton = Button(this).apply {
      setText(R.string.media3_switch_to_mpv)
      visibility = View.GONE
      setOnClickListener { handOverToMpv(forced = true) }
    }
    val root = FrameLayout(this).apply {
      setBackgroundColor(Color.BLACK)
      addView(
        playerView,
        FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
      )
      addView(
        switchButton,
        FrameLayout.LayoutParams(
          FrameLayout.LayoutParams.WRAP_CONTENT,
          FrameLayout.LayoutParams.WRAP_CONTENT,
          Gravity.TOP or Gravity.END,
        ),
      )
    }
    setContentView(root)

    // Keep the "mpv" button below the status bar and in sync with the controller visibility.
    ViewCompat.setOnApplyWindowInsetsListener(switchButton) { v, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
      v.layoutParams = (v.layoutParams as FrameLayout.LayoutParams).apply { setMargins(0, bars.top, bars.right, 0) }
      insets
    }
    playerView.setControllerVisibilityListener(
      PlayerView.ControllerVisibilityListener { visibility -> switchButton.visibility = visibility },
    )

    hideSystemBars()
    if (!routeIfNeeded(intent)) startPlayback(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (!routeIfNeeded(intent)) startPlayback(intent)
  }

  /** If this intent should be played by mpv, hand it over and report true. */
  private fun routeIfNeeded(intent: Intent): Boolean {
    val engine = PlaybackEngineSelector.resolve(playerPreferences.playbackEngine.get(), intent)
    if (engine != PlaybackEngine.Mpv) return false
    handOverToMpv(forced = false)
    return true
  }

  private fun startPlayback(intent: Intent) {
    val url = PlaybackEngineSelector.urlFromIntent(intent)
    if (url == null) {
      Toast.makeText(this, getString(R.string.media3_playback_error, "no URL"), Toast.LENGTH_LONG).show()
      finish()
      return
    }

    // Same stream sent again with a new token: continue from where this session is, or keep it
    val running = player
    var resumeMs: Long? = null
    val previousUrl = lastUrl
    if (running != null && previousUrl != null && HttpUtils.isNetworkStream(url) && sameResource(previousUrl, url)) {
      if (previousUrl == url.toString() && lastHeaders == intent.extras?.getStringArray("headers")?.toList()) {
        return // identical address and headers: nothing to reload
      }
      resumeMs = running.currentPosition.takeIf { it > 2000 }
    }
    lastUrl = url.toString()
    lastHeaders = intent.extras?.getStringArray("headers")?.toList()

    releasePlayer()

    val extras = intent.extras
    val headers = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
    var userAgent: String? = null

    if (HttpUtils.isNetworkStream(url)) {
      HttpUtils.extractRefererDomain(url)?.let { headers["Referer"] = it }
    }
    // Same format as the mpv player: ["Key", "Value", "Key", "Value", ...] (1DM, BrowserG)
    extras?.getStringArray("headers")?.toList()?.chunked(2)?.forEach { pair ->
      val key = pair.getOrNull(0)
      val value = pair.getOrNull(1)
      if (key.isNullOrBlank() || value.isNullOrBlank()) return@forEach
      if (key.equals("User-Agent", ignoreCase = true)) userAgent = value else headers[key] = value
    }

    val httpFactory = DefaultHttpDataSource.Factory()
      .setAllowCrossProtocolRedirects(true)
      .setDefaultRequestProperties(headers)
      .apply { userAgent?.let { setUserAgent(it) } }

    // Links from 1DM often have no .m3u8/.mpd in the path: find the stream type first
    startJob?.cancel()
    startJob = lifecycleScope.launch {
      val mime = detectMimeType(intent, url, headers, userAgent)
      if (isFinishing || isDestroyed) return@launch
      createPlayer(intent, url, httpFactory, mime, resumeMs)
    }
  }

  private var lastUrl: String? = null
  private var lastHeaders: List<String>? = null

  /** Same video, only the query (token) differs. */
  private fun sameResource(a: String, b: android.net.Uri): Boolean {
    val x = android.net.Uri.parse(a)
    return x.scheme == b.scheme && x.host == b.host && x.port == b.port && x.path == b.path
  }

  private var startJob: Job? = null

  /** MIME type of an adaptive stream (HLS/DASH) from the intent, the URL, or the server's Content-Type. */
  private suspend fun detectMimeType(
    intent: Intent,
    url: android.net.Uri,
    headers: Map<String, String>,
    userAgent: String?,
  ): String? {
    when (intent.type?.lowercase()) {
      "application/dash+xml" -> return MimeTypes.APPLICATION_MPD
      "application/x-mpegurl", "application/vnd.apple.mpegurl", "application/mpegurl" -> return MimeTypes.APPLICATION_M3U8
    }
    val text = url.toString().lowercase()
    if (url.path?.lowercase()?.endsWith(".mpd") == true) return MimeTypes.APPLICATION_MPD
    if (url.path?.lowercase()?.endsWith(".m3u8") == true) return MimeTypes.APPLICATION_M3U8
    if (!PlaybackEngineSelector.isHttp(url)) return null
    // Known progressive extensions need no probing
    val path = url.path?.lowercase().orEmpty()
    if (listOf(".mp4", ".mkv", ".webm", ".avi", ".mov", ".ts", ".mp3", ".m4a").any { path.endsWith(it) }) return null
    return withContext(Dispatchers.IO) {
      runCatching {
        val conn = java.net.URL(url.toString()).openConnection() as java.net.HttpURLConnection
        try {
          conn.connectTimeout = 8000
          conn.readTimeout = 8000
          conn.setRequestProperty("User-Agent", userAgent ?: "libmpv")
          headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
          conn.setRequestProperty("Range", "bytes=0-0")
          val ct = conn.contentType?.lowercase().orEmpty()
          when {
            "dash+xml" in ct -> MimeTypes.APPLICATION_MPD
            "mpegurl" in ct -> MimeTypes.APPLICATION_M3U8
            ".m3u8" in text -> MimeTypes.APPLICATION_M3U8
            ".mpd" in text -> MimeTypes.APPLICATION_MPD
            else -> null
          }
        } finally {
          conn.disconnect()
        }
      }.getOrNull()
    }
  }

  private fun createPlayer(
    intent: Intent,
    url: android.net.Uri,
    httpFactory: DefaultHttpDataSource.Factory,
    mimeType: String?,
    resumeMs: Long? = null,
  ) {
    releasePlayer()
    val extras = intent.extras

    val exo = ExoPlayer.Builder(this)
      .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(DefaultDataSource.Factory(this, httpFactory)))
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(C.USAGE_MEDIA)
          .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
          .build(),
        true,
      )
      .setHandleAudioBecomingNoisy(true)
      .build()

    exo.addListener(
      object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
          Log.e(TAG, "Media3 playback error: ${error.errorCodeName}", error)
          onPlaybackError(error)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
          if (videoSize.width <= 0 || videoSize.height <= 0) return
          requestedOrientation = if (videoSize.width >= videoSize.height) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
          } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
          }
        }
      },
    )

    playerView.player = exo
    player = exo

    // BrowserG sent a master playlist / MPD plus the quality the user picked: pin adaptive selection to that height
    // (without a matching track ExoPlayer ignores the limit and chooses by itself).
    BrowserGStreamInfo.parse(extras?.getString("browserg_stream_info"))
      ?.takeIf { it.wantsQualitySelection && it.height != null }
      ?.let { info ->
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
          .setMinVideoSize(1, info.height!!)
          .setMaxVideoSize(Int.MAX_VALUE, info.height)
          .build()
      }

    // Same unit as the mpv player: "position" is in milliseconds.
    val startMs = resumeMs ?: extras?.getInt("position", -1)?.takeIf { it > 0 }?.toLong()
    exo.setMediaItem(
      MediaItem.Builder()
        .setUri(url.toString().toUri())
        .apply { mimeType?.let { setMimeType(it) } }
        .build(),
    )
    if (startMs != null) exo.seekTo(startMs)
    exo.prepare()
    exo.playWhenReady = true
  }

  private fun onPlaybackError(error: PlaybackException) {
    // The server refused the link: mpv would get the same answer, so say so instead of switching engines
    val httpStatus = (generateSequence(error as Throwable?) { it.cause }
      .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
      .firstOrNull())?.responseCode
    if (httpStatus != null && httpStatus in EXPIRED_LINK_STATUSES) {
      Toast.makeText(this, getString(R.string.stream_link_expired, httpStatus), Toast.LENGTH_LONG).show()
      return
    }
    // Auto mode: Media3 was reached through an automatic choice, nothing forced it. Give mpv a try.
    if (PlaybackEngineSelector.canFallback(playerPreferences.playbackEngine.get(), intent)) {
      handOverToMpv(forced = true)
      return
    }
    val detail = if (httpStatus != null) "${error.errorCodeName} (HTTP $httpStatus)" else error.errorCodeName
    Toast.makeText(this, getString(R.string.media3_playback_error, detail), Toast.LENGTH_LONG).show()
  }

  /** Starts the mpv player with the same intent. [forced] disables further automatic switching. */
  private fun handOverToMpv(forced: Boolean) {
    val next = Intent(intent).setClass(this, PlayerActivity::class.java)
    if (forced) next.putExtra(PlaybackEngineSelector.EXTRA_FORCED_ENGINE, PlaybackEngineSelector.FORCED_MPV)
    // Continue from the current position (the "position" extra is in milliseconds)
    player?.currentPosition?.takeIf { it > 0 }?.let { next.putExtra("position", it.toInt()) }
    startActivity(next)
    finish()
  }

  private fun hideSystemBars() {
    WindowInsetsControllerCompat(window, window.decorView).apply {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      hide(WindowInsetsCompat.Type.systemBars())
    }
  }

  private fun releasePlayer() {
    player?.let {
      playerView.player = null
      it.release()
    }
    player = null
  }

  override fun onStop() {
    super.onStop()
    player?.pause()
  }

  override fun onDestroy() {
    releasePlayer()
    super.onDestroy()
  }

  companion object {
    private const val TAG = "Media3PlayerActivity"
    private const val CONTROLLER_TIMEOUT_MS = 4000
    private val EXPIRED_LINK_STATUSES = setOf(401, 403, 404, 410)
  }
}
