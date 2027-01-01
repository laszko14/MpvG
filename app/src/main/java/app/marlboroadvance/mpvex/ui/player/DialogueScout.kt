package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Process
import android.os.SystemClock
import android.util.Log
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong

/**
 * Listens to the film ahead of time for Auto, so that the amounts are known before a part is heard.
 *
 * mpv holds up to two minutes of the film that it has already downloaded. From there this takes [PART_SECONDS] out of
 * every [STEP_SECONDS], so nothing is downloaded twice. The plugin judges them in `native/denoise/src/auto.rs`. When it
 * does not work (no cache, or a codec that the phone lacks), Auto goes by what has been played.
 */
class DialogueScout(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  /** When the parts play that have been dealt with, in seconds */
  private val parts = sortedSetOf<Double>()
  @Volatile private var failures = 0
  private var files = 0
  private var job: Job? = null

  /** Another film starts. */
  fun reset() {
    job?.cancel()
    parts.clear()
    failures = 0
  }

  /** To be called about once a second on the main thread, while Auto is on. */
  fun tick() {
    val position = MPVLib.getPropertyDouble("time-pos") ?: return
    DenoiseNative.setPlayPosition(position)
    if (job?.isActive == true || failures >= MAX_FAILURES) return
    // The sound that is playing goes first. Null while paused, too
    if ((DenoiseNative.load() ?: return) > MAX_LOAD) return
    val cached = MPVLib.getPropertyDouble("demuxer-cache-time") ?: return
    // Rounded, because mpv does not understand 1.0E-4
    val at = (nextPart(position) * 100).roundToLong() / 100.0
    if (at + PART_SECONDS + MARGIN_SECONDS > minOf(cached, position + AHEAD_SECONDS)) return

    parts += at
    val file = File(context.cacheDir, "dialogue_scout_${files++ % 2}.mkv")
    // Takes a few ms, and mpv must not be gone meanwhile, hence the main thread
    runCatching { MPVLib.command("dump-cache", "$at", "${at + PART_SECONDS}", file.path) }
    job =
      scope.launch(Dispatchers.IO) {
        val done =
          runCatching {
            val sound = decode(file)
            ensureActive()
            sound != null && inBackground { DenoiseNative.scan(at, sound) }
          }.onFailure { e -> Log.w(TAG, "Could not listen ahead", e) }
            .getOrDefault(false)
        ensureActive()
        failures = if (done) 0 else failures + 1
      }
    job?.invokeOnCompletion { file.delete() }
  }

  /** The first time from [position] on that is not near a known part */
  private fun nextPart(position: Double): Double {
    var next = position
    for (part in parts) {
      if (part > next - STEP_SECONDS && part < next + PART_SECONDS) next = part + STEP_SECONDS
    }
    return next
  }

  private inline fun <T> inBackground(work: () -> T): T {
    val thread = Process.myTid()
    val before = Process.getThreadPriority(thread)
    Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
    try {
      return work()
    } finally {
      Process.setThreadPriority(thread, before)
    }
  }

  /** The first [PART_SECONDS] of the sound in [file] as 48 kHz stereo floats in a direct buffer, or null. */
  private fun decode(file: File): ByteBuffer? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
      extractor.setDataSource(file.path)
      val track =
        (0 until extractor.trackCount).firstOrNull {
          extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return null
      extractor.selectTrack(track)
      val format = extractor.getTrackFormat(track)
      codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: return null)
      codec.configure(format, null, null, 0)
      codec.start()
      val sound = Sound((PART_SECONDS * SAMPLE_RATE).toInt())
      val info = MediaCodec.BufferInfo()
      val deadline = SystemClock.elapsedRealtime() + DECODE_LIMIT_MS
      var allRead = false
      while (!sound.isFull && SystemClock.elapsedRealtime() < deadline) {
        if (!allRead) {
          val index = codec.dequeueInputBuffer(WAIT_US)
          if (index >= 0) {
            val size = extractor.readSampleData(codec.getInputBuffer(index) ?: return null, 0)
            allRead = size < 0
            val flags = if (allRead) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
            codec.queueInputBuffer(index, 0, maxOf(size, 0), maxOf(extractor.sampleTime, 0), flags)
            extractor.advance()
          }
        }
        val index = codec.dequeueOutputBuffer(info, WAIT_US)
        if (index >= 0) {
          codec.getOutputBuffer(index)?.let { buffer ->
            buffer.position(info.offset).limit(info.offset + info.size)
            sound.add(buffer.order(ByteOrder.nativeOrder()), codec.getOutputFormat(index))
          }
          codec.releaseOutputBuffer(index, false)
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
      }
      return sound.finish()
    } finally {
      runCatching { codec?.release() }
      extractor.release()
    }
  }

  /** Collects decoded sound as 48 kHz stereo. Good enough to be measured, not to be heard. */
  private class Sound(
    private val frames: Int,
  ) {
    private val bytes = ByteBuffer.allocateDirect(frames * FRAME_BYTES).order(ByteOrder.nativeOrder())
    private val floats = bytes.asFloatBuffer()

    /** Place of the next output frame between the input frames, counted from the one before the current buffer */
    private var place = 1.0
    private var lastLeft = 0f
    private var lastRight = 0f
    val isFull get() = floats.position() >= frames * 2

    fun add(
      buffer: ByteBuffer,
      format: MediaFormat,
    ) {
      val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
      val step = format.getInteger(MediaFormat.KEY_SAMPLE_RATE) / SAMPLE_RATE
      val encoding =
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
          format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
          AudioFormat.ENCODING_PCM_16BIT
        }
      val read: (Int) -> Float
      val samples: Int
      when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> {
          val shorts = buffer.asShortBuffer()
          samples = shorts.remaining()
          read = { shorts.get(it) / 32768f }
        }
        AudioFormat.ENCODING_PCM_FLOAT -> {
          val values = buffer.asFloatBuffer()
          samples = values.remaining()
          read = { values.get(it) }
        }
        else -> error("PCM encoding $encoding")
      }
      for (frame in 0 until samples / channels) {
        val first = frame * channels
        var left = read(first)
        var right = if (channels > 1) read(first + 1) else left
        if (channels > 2) {
          // Front left, front right, center: the voice is in the center
          val center = read(first + 2)
          left = 0.7f * left + center
          right = 0.7f * right + center
        }
        while (place <= 1.0 && !isFull) {
          val share = place.toFloat()
          floats.put(lastLeft + (left - lastLeft) * share).put(lastRight + (right - lastRight) * share)
          place += step
        }
        place -= 1.0
        lastLeft = left
        lastRight = right
      }
    }

    /** Null when there is too little to judge. */
    fun finish(): ByteBuffer? {
      val size = floats.position() * Float.SIZE_BYTES
      return if (size < SAMPLE_RATE * FRAME_BYTES) null else bytes.apply { limit(size) }
    }
  }

  private companion object {
    const val TAG = "DialogueScout"
    const val PART_SECONDS = 4.0
    const val STEP_SECONDS = 12.0
    const val AHEAD_SECONDS = 84.0
    const val MARGIN_SECONDS = 1.0
    const val MAX_FAILURES = 3

    /** The filter pauses at 0.8. */
    const val MAX_LOAD = 0.65
    const val SAMPLE_RATE = 48000.0
    const val FRAME_BYTES = 2 * Float.SIZE_BYTES
    const val WAIT_US = 5000L
    const val DECODE_LIMIT_MS = 5000L
  }
}
