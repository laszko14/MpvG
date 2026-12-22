package app.marlboroadvance.mpvex.ui.player.engine

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.os.Bundle
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import app.marlboroadvance.mpvex.R
import com.google.common.util.concurrent.ListenableFuture

/**
 * Shows a video that keeps playing on a web page in BrowserG. The browser draws the page on our surface and
 * accepts play, seek and speed commands over a Media3 session; no stream address or video data reaches this app.
 *
 * See docs/contract-browserg-mpvg.md ("Zdalny obraz").
 */
@OptIn(UnstableApi::class)
class RemoteVideoActivity : AppCompatActivity() {
  private lateinit var controls: PlayerView
  private lateinit var picture: TextureView

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var controller: MediaController? = null
  private var surface: Surface? = null
  private val connectTimeout = Runnable { if (controller == null) fail("timeout") }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    setContentView(R.layout.remote_video_player)
    controls = findViewById(R.id.remote_video_controls)
    picture = findViewById(R.id.remote_video_picture)
    controls.setShowNextButton(false)
    controls.setShowPreviousButton(false)
    picture.surfaceTextureListener = pictureListener
    WindowInsetsControllerCompat(window, window.decorView).apply {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      hide(WindowInsetsCompat.Type.systemBars())
    }
    connect(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    connect(intent)
  }

  private fun connect(intent: Intent) {
    disconnect()
    // The activity is exported: accept only the known browser packages and a well-formed one-time token.
    val browser = intent.getStringExtra(EXTRA_BROWSER_PACKAGE)?.takeIf { it in BROWSER_PACKAGES }
    val token = intent.getStringExtra(KEY_TOKEN)?.takeIf { TOKEN_FORMAT.matches(it) }
    if (browser == null || token == null) {
      fail("bad intent")
      return
    }
    val future = runCatching {
      MediaController.Builder(this, SessionToken(this, ComponentName(browser, BROWSER_SERVICE)))
        .setConnectionHints(Bundle().apply { putString(KEY_TOKEN, token) })
        .setListener(controllerListener)
        .buildAsync()
    }.getOrElse {
      fail(it.javaClass.simpleName)
      return
    }
    controllerFuture = future
    controls.postDelayed(connectTimeout, CONNECT_TIMEOUT_MS)
    future.addListener({ onConnected(future) }, ContextCompat.getMainExecutor(this))
  }

  private fun onConnected(future: ListenableFuture<MediaController>) {
    if (future !== controllerFuture || future.isCancelled) return
    controls.removeCallbacks(connectTimeout)
    val connected = runCatching { future.get() }.getOrElse {
      fail(it.javaClass.simpleName)
      return
    }
    controller = connected
    connected.addListener(playerListener)
    controls.player = connected
    applyOrientation(connected.videoSize)
    if (picture.isAvailable) sendSurface(picture.width, picture.height)
  }

  private val controllerListener = object : MediaController.Listener {
    override fun onDisconnected(controller: MediaController) {
      // The page closed the video or the browser is visible again.
      if (controller === this@RemoteVideoActivity.controller) finish()
    }
  }

  private val playerListener = object : Player.Listener {
    override fun onVideoSizeChanged(videoSize: VideoSize) = applyOrientation(videoSize)
  }

  private fun applyOrientation(size: VideoSize) {
    if (size.width <= 0 || size.height <= 0) return
    requestedOrientation = if (size.width >= size.height) {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
      ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }

  private val pictureListener = object : TextureView.SurfaceTextureListener {
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
      surface = Surface(texture)
      sendSurface(width, height)
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = sendSurface(width, height)

    /** The browser may still be drawing, so the texture is released only after it confirms that it has stopped. */
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
      val old = surface
      surface = null
      val release = Runnable {
        old?.release()
        texture.release()
      }
      val connected = controller?.takeIf { it.isConnected }
      if (connected == null) {
        release.run()
      } else {
        connected.sendCustomCommand(SessionCommand(COMMAND_CLEAR_SURFACE, Bundle.EMPTY), Bundle.EMPTY)
          .addListener(release, ContextCompat.getMainExecutor(this@RemoteVideoActivity))
      }
      return false
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
  }

  private fun sendSurface(width: Int, height: Int) {
    val target = surface ?: return
    val connected = controller ?: return
    if (width <= 0 || height <= 0) return
    val args = Bundle().apply {
      putParcelable(KEY_SURFACE, target)
      putInt(KEY_WIDTH, width)
      putInt(KEY_HEIGHT, height)
    }
    val result = connected.sendCustomCommand(SessionCommand(COMMAND_SET_SURFACE, Bundle.EMPTY), args)
    result.addListener(
      {
        val code = runCatching { result.get().resultCode }.getOrDefault(SessionResult.RESULT_ERROR_UNKNOWN)
        if (code != SessionResult.RESULT_SUCCESS && connected === controller && connected.isConnected) fail("surface $code")
      },
      ContextCompat.getMainExecutor(this),
    )
  }

  private fun fail(reason: String) {
    Log.w(TAG, "Remote video failed: $reason")
    if (isFinishing) return
    Toast.makeText(this, R.string.remote_video_failed, Toast.LENGTH_LONG).show()
    finish()
  }

  private fun disconnect() {
    controls.removeCallbacks(connectTimeout)
    controls.player = null
    controller?.removeListener(playerListener)
    controller = null
    controllerFuture?.let { MediaController.releaseFuture(it) }
    controllerFuture = null
  }

  override fun onStop() {
    super.onStop()
    controller?.pause()
  }

  override fun onDestroy() {
    disconnect()
    super.onDestroy()
  }

  private companion object {
    const val TAG = "RemoteVideoActivity"
    const val CONNECT_TIMEOUT_MS = 10_000L

    // Names shared with BrowserG (RemoteVideoContract.kt). Changing them needs a new CONTRACT_VERSION.
    val BROWSER_PACKAGES = setOf("io.github.laszko14.browserg", "io.github.laszko14.browserg.debug")
    const val BROWSER_SERVICE = "com.jhaiian.clint.remotevideo.RemoteVideoService"
    const val EXTRA_BROWSER_PACKAGE = "browserg_remote_package"
    const val KEY_TOKEN = "browserg_remote_token"
    const val COMMAND_SET_SURFACE = "browserg.remote.SET_SURFACE"
    const val COMMAND_CLEAR_SURFACE = "browserg.remote.CLEAR_SURFACE"
    const val KEY_SURFACE = "surface"
    const val KEY_WIDTH = "width"
    const val KEY_HEIGHT = "height"
    val TOKEN_FORMAT = Regex("[0-9a-f]{32}")
  }
}
