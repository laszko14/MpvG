package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.os.Process
import android.util.Log
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AudioFilterLabels
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.DialoguePresets
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Tries the dialogue enhancers on the film that is playing, one by one and all together, at every level, and measures
 * whether they work and whether the phone keeps up. The result goes to a text file in Downloads.
 *
 * The settings under test live in [DialogueManager] only, never in the preferences. Two meters in mpv's `af` list, in
 * front of and behind everything else, compare the same moment of the film with and without the enhancer.
 */
class DialogueTest(
  private val context: Context,
  private val preferences: AudioPreferences,
  private val manager: DialogueManager,
  private val scope: CoroutineScope,
  private val onShowText: (String) -> Unit,
  private val onFinished: () -> Unit,
) {
  enum class Kind(
    val title: Int,
  ) {
    NONE(R.string.dialogue_test_none),
    VOICE(R.string.dialogue_voice),
    LOUDNESS(R.string.dialogue_loudness),
    CLARITY(R.string.dialogue_clarity),
    NOISE(R.string.dialogue_noise),
    ALL(R.string.dialogue_all),
  }

  data class Step(
    val kind: Kind,
    /** 1..3, or null for the user's own strengths */
    val level: Int? = null,
    val speed: Double = 1.0,
  ) {
    /** The meters take up to a tenth of a core at 3x, which could itself be what the phone cannot keep up with. */
    val metered get() = speed == 1.0
  }

  enum class Verdict(
    val text: Int,
  ) {
    OK(R.string.dialogue_test_ok),
    NOT_ACTIVE(R.string.dialogue_test_not_active),
    AUDIO_BREAKS(R.string.dialogue_test_audio_breaks),
    NOISE_PAUSED(R.string.dialogue_test_noise_paused),
    NETWORK(R.string.dialogue_test_network),
    OUT_OF_SYNC(R.string.dialogue_test_out_of_sync),
    FRAMES(R.string.dialogue_test_frames),
  }

  /** Mean levels in dB; [high] is the part above 2 kHz. */
  data class Level(
    val all: Double,
    val high: Double?,
  )

  data class StepResult(
    val step: Step,
    val verdict: Verdict,
    val before: Level?,
    val after: Level?,
    val audioBreaks: Int,
    val droppedFrames: Long,
    /** The part of [droppedFrames] that was not even decoded */
    val undecodedFrames: Long,
    /** Null when the frame rate is unknown */
    val droppedShare: Double?,
    /** Share of one core, for the whole app */
    val cpu: Double,
    /** Whether the model that separates the voice takes part */
    val usesModel: Boolean,
    /** Share of the available time; null when the model did not run */
    val noiseLoad: Double?,
    val noisePausedShare: Double,
    /** Mean distance between sound and picture in seconds, null without a picture */
    val avSync: Double?,
    val maxAvSync: Double?,
    /** The longest time in ms that mpv's playback thread took to answer; audio filters run on that thread as well */
    val longestBlock: Long,
    /** The threads that took the most processor time, as shares of one core */
    val busiestThreads: List<Pair<String, Double>>,
    val seconds: Double,
    /** The least sound and picture in stock, in seconds */
    val minCache: Double?,
    val networkStalls: Int,
    val repeated: Boolean,
  )

  data class Report(
    val steps: List<StepResult>,
    /** Null when the file could not be saved. */
    val fileName: String?,
  )

  sealed interface State {
    data object Idle : State

    data class Running(
      /** Index in [STEPS] */
      val index: Int,
      val progress: Float,
    ) : State

    data class Done(
      val report: Report,
    ) : State
  }

  private val mutableState = MutableStateFlow<State>(State.Idle)
  val state: StateFlow<State> = mutableState.asStateFlow()

  private val mpv = Mpv()
  private var job: Job? = null

  /** The user's own speed while the test changes it, so that it is not saved with the film by mistake. */
  @Volatile
  var savedSpeed: Double? = null
    private set

  fun start() {
    if (job?.isActive == true) return
    val problem = startProblem()
    if (problem != null) {
      onShowText(context.getString(problem))
      return
    }
    mutableState.value = State.Running(0, 0f)
    job =
      scope.launch(Dispatchers.Default) {
        var report: Report? = null
        try {
          report = run()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "The test failed", e)
        } finally {
          withContext(NonCancellable + Dispatchers.Main) {
            mutableState.value = if (report != null) State.Done(report) else State.Idle
            if (report != null) onFinished() else onShowText(context.getString(R.string.dialogue_test_stopped))
          }
        }
      }
  }

  /** Stops the test without a report. */
  fun stop() {
    job?.cancel()
  }

  /** Must be called before mpv is destroyed. */
  fun shutDown() {
    mpv.close()
    stop()
  }

  fun closeReport() {
    if (state.value is State.Done) mutableState.value = State.Idle
  }

  private fun startProblem(): Int? {
    val left = mpv.double("time-remaining")
    return when {
      (mpv.int("audio-params/channel-count") ?: 0) <= 0 -> R.string.dialogue_test_no_audio
      // Live streams have no end
      left != null && left > 0 && left < FILM_SECONDS -> R.string.dialogue_test_too_short
      else -> null
    }
  }

  private suspend fun run(): Report {
    val underruns = AtomicInteger()
    val log =
      object : MPVLib.LogObserver {
        override fun logMessage(
          prefix: String,
          level: Int,
          text: String,
        ) {
          if (UNDERRUN in text) underruns.incrementAndGet()
        }
      }
    val userSpeed = mpv.double("speed") ?: 1.0
    val film = mpv.string("path")
    val channels = mpv.int("audio-params/channel-count") ?: 2
    val temperature = DialogueTestLog.Heat.read(context)
    val info = DialogueTestLog.FilmInfo.read(mpv::string)
    savedSpeed = userSpeed
    try {
      MPVLib.addLogObserver(log)
      mpv.play()
      val results =
        STEPS.mapIndexed { index, step ->
          val first = measure(index, film, channels, underruns, repeated = false)
          // A slow network says nothing about the enhancers
          if (first.networkStalls > 0) measure(index, film, channels, underruns, repeated = true) else first
        }
      val judged =
        results.map { result ->
          result.copy(verdict = verdict(result, results.first { it.step == Step(Kind.NONE, speed = result.step.speed) }))
        }
      val name = DialogueTestLog.save(context, info, settings(), judged, temperature, DialogueTestLog.Heat.read(context))
      return Report(judged, name)
    } finally {
      withContext(NonCancellable) {
        MPVLib.removeLogObserver(log)
        withContext(Dispatchers.Main) { manager.overrideSettings(null) }
        runCatching {
          removeMeters()
          mpv.setSpeed(userSpeed)
        }.onFailure { e -> Log.e(TAG, "Could not clean up", e) }
        savedSpeed = null
      }
    }
  }

  /** The user's own strengths, with every enhancer on. */
  private fun settings() =
    with(preferences) {
      DialogueEnhancer.Settings(
        voiceStrength = dialogueVoiceStrength.get(),
        clarityStrength = dialogueClarityStrength.get(),
        loudnessLevel = dialogueLoudnessLevel.get(),
        boostDb = dialogueLoudnessBoost.get(),
        noiseDb = noiseDb(dialogueClassic.get()).get(),
        protectMusic = dialogueProtectMusic.get(),
        classic = dialogueClassic.get(),
      )
    }

  private fun settings(step: Step): DialogueEnhancer.Settings {
    val own = settings()
    val all =
      if (step.level == null) {
        own
      } else {
        own.copy(
          voiceStrength = DialoguePresets.VOICE[step.level - 1],
          clarityStrength = DialoguePresets.CLARITY[step.level - 1],
          loudnessLevel = step.level,
          noiseDb = DialoguePresets.noiseDb(own.classic)[step.level - 1],
        )
      }
    val none = all.copy(voiceStrength = null, clarityStrength = null, loudnessLevel = null, noiseDb = null)
    return when (step.kind) {
      Kind.NONE -> none
      Kind.VOICE -> none.copy(voiceStrength = all.voiceStrength)
      Kind.LOUDNESS -> none.copy(loudnessLevel = all.loudnessLevel)
      Kind.CLARITY -> none.copy(clarityStrength = all.clarityStrength)
      Kind.NOISE -> none.copy(noiseDb = all.noiseDb)
      Kind.ALL -> all
    }
  }

  private fun removeMeters() {
    mpv.removeFilter(AudioFilterLabels.TEST_IN)
    mpv.removeFilter(AudioFilterLabels.TEST_OUT)
  }

  private suspend fun measure(
    index: Int,
    film: String?,
    channels: Int,
    underruns: AtomicInteger,
    repeated: Boolean,
  ): StepResult {
    val step = STEPS[index]
    val settings = settings(step)
    removeMeters()
    withContext(Dispatchers.Main) { manager.overrideSettings(settings) }
    mpv.setSpeed(step.speed)
    var waited = 0L
    while (!withContext(Dispatchers.Main) { manager.runs(settings) } && waited < APPLY_TIMEOUT_MS) {
      delay(TICK_MS)
      waited += TICK_MS
    }
    val active = waited < APPLY_TIMEOUT_MS
    if (step.metered) {
      // Behind the enhancer, so only now. New ones for every step, because they add up the sound from their start.
      mpv.command("af", "pre", "@${AudioFilterLabels.TEST_IN}:lavfi=[${meter(channels)}]")
      mpv.command("af", "add", "@${AudioFilterLabels.TEST_OUT}:lavfi=[${meter(channels)}]")
    }

    val totals = Totals()
    var settling = SETTLE_TICKS
    var stalls = 0
    var wasStalled = false
    var ticks = 0
    var stalledTicks = 0
    var counters = Counters.read(mpv, underruns)
    while (ticks < STEP_TICKS - SETTLE_TICKS) {
      val done = if (settling > 0) SETTLE_TICKS - settling else SETTLE_TICKS + ticks
      mutableState.value = State.Running(index, (index + done.toFloat() / STEP_TICKS) / STEPS.size)
      delay(TICK_MS)
      if (mpv.string("path") != film || mpv.boolean("eof-reached") == true) throw FilmEndedException()
      val stalled = mpv.boolean("paused-for-cache") == true
      if (stalled && !wasStalled) stalls++
      wasStalled = stalled
      if (stalled) stalledTicks++
      if (stalls > MAX_STALLS || stalledTicks > MAX_STALLED_TICKS) break
      if (stalled || mpv.boolean("pause") == true || mpv.boolean("seeking") == true) {
        // Neither the pause nor the first moments after it count. What came before them does.
        if (settling == 0) totals.add(counters, Counters.read(mpv, underruns))
        settling = SETTLE_TICKS
        continue
      }
      if (settling > 0) {
        settling--
        if (settling == 0) {
          counters = Counters.read(mpv, underruns)
          mpv.takeLongestCall()
        }
        continue
      }
      ticks++
      totals.sample(mpv, settings.needsModel)
    }
    if (settling == 0) totals.add(counters, Counters.read(mpv, underruns))
    return StepResult(
      step = step,
      verdict = if (active) Verdict.OK else Verdict.NOT_ACTIVE,
      before = if (step.metered) mpv.level(AudioFilterLabels.TEST_IN, channels) else null,
      after = if (step.metered) mpv.level(AudioFilterLabels.TEST_OUT, channels) else null,
      audioBreaks = totals.audioBreaks,
      droppedFrames = totals.frames,
      undecodedFrames = totals.undecodedFrames,
      droppedShare =
        mpv.double("container-fps")?.takeIf { it > 0 && totals.time > 0 }?.let { fps ->
          (totals.frames * 1000 / (fps * step.speed * totals.time)).coerceAtMost(1.0)
        },
      cpu = totals.cpu(),
      usesModel = settings.needsModel,
      noiseLoad = totals.noiseLoads.takeIf { it.isNotEmpty() }?.average(),
      noisePausedShare = if (ticks > 0) totals.noisePaused.toDouble() / ticks else 0.0,
      avSync = totals.avSyncs.takeIf { it.isNotEmpty() }?.average(),
      maxAvSync = totals.avSyncs.maxOrNull(),
      longestBlock = totals.longestBlock,
      busiestThreads = totals.busiestThreads(),
      seconds = totals.time / 1000.0,
      minCache = totals.minCache,
      networkStalls = stalls,
      repeated = repeated,
    )
  }

  private fun verdict(
    result: StepResult,
    base: StepResult,
  ): Verdict =
    when {
      result.verdict == Verdict.NOT_ACTIVE -> Verdict.NOT_ACTIVE
      // Without data from the network the sound breaks as well
      result.networkStalls > 0 -> Verdict.NETWORK
      result.audioBreaks > 0 -> Verdict.AUDIO_BREAKS
      result.noisePausedShare > 0 -> Verdict.NOISE_PAUSED
      (result.avSync ?: 0.0) > MAX_AV_SYNC -> Verdict.OUT_OF_SYNC
      // When sped up, a film may have more frames than the screen can show, also without enhancers
      result.droppedFrames > base.droppedFrames * 1.2 + MAX_DROPPED_FRAMES -> Verdict.FRAMES
      else -> Verdict.OK
    }

  private class FilmEndedException : Exception("The film ended or changed")

  /** Counters of mpv and the system that only grow. */
  private class Counters(
    val time: Long,
    val cpu: Long,
    val frames: Long,
    val undecodedFrames: Long,
    val audioBreaks: Int,
    val threads: Map<String, Long>,
  ) {
    companion object {
      fun read(
        mpv: Mpv,
        underruns: AtomicInteger,
      ): Counters {
        val undecoded = (mpv.int("decoder-frame-drop-count") ?: 0).toLong()
        return Counters(
          time = System.nanoTime() / 1_000_000,
          cpu = Process.getElapsedCpuTime(),
          frames = (mpv.int("frame-drop-count") ?: 0) + undecoded,
          undecodedFrames = undecoded,
          audioBreaks = underruns.get(),
          threads = threadTimes(),
        )
      }

      /**
       * Processor time of the app's threads in clock ticks. Threads that differ only in a number count as one,
       * but mpv's own ones are all called "Thread-" and a number.
       */
      private fun threadTimes(): Map<String, Long> {
        val times = mutableMapOf<String, Long>()
        File("/proc/self/task").listFiles().orEmpty().forEach { task ->
          // Threads can end at any moment
          val stat = runCatching { File(task, "stat").readText() }.getOrNull() ?: return@forEach
          val fullName = stat.substringAfter('(').substringBeforeLast(')')
          val name =
            if (fullName.startsWith("Thread-")) fullName else fullName.replace(Regex("[-:#_ ]*\\d+"), "").ifBlank { "?" }
          val fields = stat.substringAfterLast(')').trim().split(' ')
          // Fields 14 and 15 of the whole line: utime and stime
          val ticks = (fields.getOrNull(11)?.toLongOrNull() ?: 0) + (fields.getOrNull(12)?.toLongOrNull() ?: 0)
          times[name] = (times[name] ?: 0) + ticks
        }
        return times
      }
    }
  }

  private class Totals {
    val noiseLoads = mutableListOf<Double>()
    val avSyncs = mutableListOf<Double>()
    var noisePaused = 0
    var minCache: Double? = null
    var audioBreaks = 0
    var frames = 0L
    var undecodedFrames = 0L
    var longestBlock = 0L
    private val threads = mutableMapOf<String, Long>()
    var time = 0L
      private set
    private var cpu = 0L

    fun add(
      from: Counters,
      to: Counters,
    ) {
      time += to.time - from.time
      cpu += to.cpu - from.cpu
      frames += (to.frames - from.frames).coerceAtLeast(0)
      undecodedFrames += (to.undecodedFrames - from.undecodedFrames).coerceAtLeast(0)
      audioBreaks += to.audioBreaks - from.audioBreaks
      to.threads.forEach { (name, ticks) ->
        threads[name] = (threads[name] ?: 0) + (ticks - (from.threads[name] ?: 0)).coerceAtLeast(0)
      }
    }

    fun busiestThreads(): List<Pair<String, Double>> =
      if (time == 0L) {
        emptyList()
      } else {
        threads.entries
          .sortedByDescending { it.value }
          .take(BUSIEST_THREADS)
          .map { (name, ticks) -> name to ticks * 1000.0 / TICKS_PER_SECOND / time }
          .filter { it.second >= 0.01 }
      }

    fun cpu() = if (time > 0) cpu.toDouble() / time else 0.0

    fun sample(
      mpv: Mpv,
      noise: Boolean,
    ) {
      if (noise) DenoiseNative.load()?.let { noiseLoads += it } ?: noisePaused++
      longestBlock = maxOf(longestBlock, mpv.takeLongestCall())
      mpv.double("avsync")?.let { avSyncs += abs(it) }
      mpv.double("demuxer-cache-duration")?.let { minCache = minOf(minCache ?: it, it) }
    }
  }

  companion object {
    /** The cost hardly depends on the strengths, so the higher speeds are tried with the user's own ones only. */
    val STEPS: List<Step> =
      buildList {
        add(Step(Kind.NONE))
        Kind.entries.filter { it != Kind.NONE }.forEach { kind -> (1..3).forEach { add(Step(kind, it)) } }
        listOf(2.0, 3.0).forEach { speed ->
          add(Step(Kind.NONE, speed = speed))
          add(Step(Kind.ALL, speed = speed))
        }
      }

    private const val TAG = "DialogueTest"
    private const val TICK_MS = 250L
    private const val STEP_TICKS = 60
    private const val SETTLE_TICKS = 12
    private const val APPLY_TIMEOUT_MS = 5000L

    /** Film that the test uses up: 16 steps at 1x, two at 2x and two at 3x, with some to spare. */
    private const val FILM_SECONDS = 450.0
    private const val MAX_STALLS = 2
    private const val BUSIEST_THREADS = 5

    /** Of /proc; fixed on Linux for arm64 */
    private const val TICKS_PER_SECOND = 100
    private const val MAX_STALLED_TICKS = 120
    private const val MAX_AV_SYNC = 0.1
    private const val MAX_DROPPED_FRAMES = 10

    /** Warning of mpv when the speaker runs out of sound */
    private const val UNDERRUN = "Audio device underrun"

    /**
     * Measures the level since the start of the filter and passes the sound on unchanged. For mono and stereo the part above 2 kHz
     * travels along in extra channels, because the metadata of a side branch would be lost.
     */
    private fun meter(channels: Int): String {
      val split = "asplit[a][b];[b]highpass=f=2000[c];[a][c]join=inputs=2"
      val stats = "astats=metadata=1:measure_perchannel=RMS_level:measure_overall=none"
      return when (channels) {
        1 -> "$split:channel_layout=stereo:map=0.0-FL|1.0-FR,$stats,pan=mono|c0=c0"
        2 -> "$split:channel_layout=quad:map=0.0-FL|0.1-FR|1.0-BL|1.1-BR,$stats,pan=stereo|c0=c0|c1=c1"
        else -> "astats=metadata=1:measure_perchannel=none:measure_overall=RMS_level"
      }
    }
  }

  /** mpv for a thread other than the main one: [close] waits for the running call and lets no other one through. */
  private class Mpv {
    private var closed = false
    private var longestCall = 0L

    @Synchronized
    fun close() {
      closed = true
    }

    @Synchronized
    private fun <T> use(block: () -> T): T {
      if (closed) throw CancellationException("mpv is gone")
      val start = System.nanoTime()
      return block().also { longestCall = maxOf(longestCall, (System.nanoTime() - start) / 1_000_000) }
    }

    /** Returns the duration in ms of the longest call since the last time. */
    @Synchronized
    fun takeLongestCall(): Long = longestCall.also { longestCall = 0 }

    fun int(name: String): Int? = use { MPVLib.getPropertyInt(name) }

    fun double(name: String): Double? = use { MPVLib.getPropertyDouble(name) }

    fun boolean(name: String): Boolean? = use { MPVLib.getPropertyBoolean(name) }

    fun string(name: String): String? = use { MPVLib.getPropertyString(name) }

    fun play() = use { MPVLib.setPropertyBoolean("pause", false) }

    fun setSpeed(value: Double) = use { MPVLib.setPropertyDouble("speed", value) }

    fun command(vararg arguments: String) = use { MPVLib.command(*arguments) }

    fun removeFilter(label: String) {
      val present = string("af")?.contains(label) == true
      if (present) command("af", "remove", "@$label")
    }

    fun level(
      label: String,
      channels: Int,
    ): Level? {
      val data = use { MPVLib.getPropertyNode("af-metadata/$label") }?.asMap() ?: return null

      fun value(name: String) = data["lavfi.astats.$name.RMS_level"]?.asString()?.toDoubleOrNull()?.takeIf { it.isFinite() }

      fun mean(range: IntRange) = range.mapNotNull { value("$it") }.takeIf { it.isNotEmpty() }?.average()

      return if (channels > 2) {
        value("Overall")?.let { Level(it, null) }
      } else {
        val all = mean(1..channels) ?: return null
        val high = mean(channels + 1..2 * channels) ?: return null
        Level(all, high)
      }
    }
  }
}
