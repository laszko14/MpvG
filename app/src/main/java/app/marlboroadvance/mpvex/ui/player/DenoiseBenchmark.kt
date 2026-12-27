package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Measures whether this phone can run DeepFilterNet3 while a film plays at a given speed.
 *
 * mpv filters the sound before it speeds it up, so at 3x three times as much sound has to be cleaned per second.
 * The test feeds sound at exactly that pace, in stereo, on one thread, as the player would. Feeding it as fast as
 * possible instead would keep the processor at its highest clock and look better than real playback.
 */
class DenoiseBenchmark(
  private val context: Context,
) {
  sealed interface Progress {
    data object Loading : Progress

    data class Speed(
      val speed: Int,
      val secondsLeft: Int,
      val long: Boolean,
    ) : Progress

    data object TopSpeed : Progress
  }

  enum class Verdict { OK, TIGHT, FAIL }

  /**
   * @property load share of the time spent computing, 1 = one core fully busy
   * @property maxLagMs how far the computing fell behind the playback at the worst moment
   */
  data class Paced(
    val speed: Int,
    val load: Double,
    val maxLagMs: Long,
  ) {
    /** From a load of 0.8 on the player pauses the noise removal, see `native/denoise/src/guard.rs`. */
    val verdict
      get() =
        when {
          load < 0.7 && maxLagMs < 150 -> Verdict.OK
          load < 0.8 && maxLagMs < 1000 -> Verdict.TIGHT
          else -> Verdict.FAIL
        }
  }

  data class LongRun(
    val whole: Paced,
    val startLoad: Double,
    val endLoad: Double,
  )

  data class Result(
    val loadSeconds: Double,
    val topSpeed: Double,
    val speeds: List<Paced>,
    val longRun: LongRun?,
    val batteryBefore: Double?,
    val batteryAfter: Double?,
  )

  /** The library or the model does not work. */
  class LoadException : Exception()

  suspend fun run(onProgress: (Progress) -> Unit): Result {
    onProgress(Progress.Loading)
    val batteryBefore = batteryTemperature(context)
    val loadStart = System.nanoTime()
    return withContext(Dispatchers.Default) {
      val handle = DenoiseNative.createBenchmark(CHANNELS)
      if (handle == 0L) throw LoadException()
      try {
        val loadSeconds = (System.nanoTime() - loadStart) / 1e9
        onProgress(Progress.TopSpeed)
        val topSpeed = topSpeed(handle)
        val speeds =
          SPEEDS.map { speed ->
            paced(handle, speed, SHORT_SECONDS) { left, _ -> onProgress(Progress.Speed(speed, left, long = false)) }
          }
        // The highest speed that worked, to see what heat does to it
        val longRun =
          speeds.lastOrNull { it.verdict != Verdict.FAIL }?.speed?.let { speed ->
            val loads = mutableListOf<Double>()
            val whole =
              paced(handle, speed, LONG_SECONDS) { left, load ->
                if (load != null) loads += load
                onProgress(Progress.Speed(speed, left, long = true))
              }
            LongRun(whole, loads.take(EDGE_SECONDS).average(), loads.takeLast(EDGE_SECONDS).average())
          }
        Result(loadSeconds, topSpeed, speeds, longRun, batteryBefore, batteryTemperature(context))
      } finally {
        DenoiseNative.benchmarkFree(handle)
      }
    }
  }

  private suspend fun topSpeed(handle: Long): Double {
    val frames = TOP_SPEED_SOUND_SECONDS * FRAMES_PER_SECOND
    var busy = 0L
    repeat(frames) {
      currentContextEnsureActive()
      busy += frame(handle)
    }
    return TOP_SPEED_SOUND_SECONDS / (busy / 1e9)
  }

  /** [onSecond] gets the seconds left and the load in the past second (null at the start). */
  private suspend fun paced(
    handle: Long,
    speed: Int,
    seconds: Int,
    onSecond: (Int, Double?) -> Unit,
  ): Paced {
    onSecond(seconds, null)
    // Sound comes from the decoder in pieces, not frame by frame
    val chunkNs = CHUNK_FRAMES * 1_000_000_000L / FRAMES_PER_SECOND / speed
    val start = System.nanoTime()
    val end = start + seconds * 1_000_000_000L
    var due = start
    var busy = 0L
    var maxLag = 0L
    var secondStart = start
    var secondBusy = 0L
    while (true) {
      currentContextEnsureActive()
      var now = System.nanoTime()
      if (now >= end) break
      if (now < due) {
        Thread.sleep((due - now) / 1_000_000, ((due - now) % 1_000_000).toInt())
      }
      repeat(CHUNK_FRAMES) {
        val time = frame(handle)
        busy += time
        secondBusy += time
      }
      due += chunkNs
      now = System.nanoTime()
      maxLag = max(maxLag, now - due)
      if (now - secondStart >= 1_000_000_000L) {
        onSecond(((end - now) / 1_000_000_000L).toInt().coerceAtLeast(0), secondBusy.toDouble() / (now - secondStart))
        secondStart = now
        secondBusy = 0
      }
    }
    return Paced(speed, busy.toDouble() / (System.nanoTime() - start), maxLag / 1_000_000)
  }

  private fun frame(handle: Long): Long =
    DenoiseNative.benchmarkFrame(handle).also { if (it < 0) throw LoadException() }

  private suspend fun currentContextEnsureActive() = kotlin.coroutines.coroutineContext.ensureActive()

  private companion object {
    const val CHANNELS = 2
    const val FRAMES_PER_SECOND = 100
    const val CHUNK_FRAMES = 4
    const val TOP_SPEED_SOUND_SECONDS = 10
    const val SHORT_SECONDS = 20
    const val LONG_SECONDS = 240
    const val EDGE_SECONDS = 30
    val SPEEDS = listOf(1, 2, 3)
  }
}

internal fun batteryTemperature(context: Context): Double? =
  context
    .registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    ?.takeIf { it != Int.MIN_VALUE }
    ?.let { it / 10.0 }
