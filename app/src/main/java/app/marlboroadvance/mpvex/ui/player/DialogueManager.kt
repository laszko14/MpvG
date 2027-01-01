package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.util.Log
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AudioFilterLabels
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.DialogueMine
import app.marlboroadvance.mpvex.preferences.DialoguePresets
import app.marlboroadvance.mpvex.preferences.DialogueSource
import app.marlboroadvance.mpvex.preferences.DialogueVoice
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps the dialogue enhancers' filter graph in mpv in sync with the preferences and the current audio track.
 *
 * The graph is one labeled `af` entry, so it coexists with volume normalization, reversed stereo and the user's own
 * mpv.conf filters. Turning an enhancer on or off replaces the entry (a gap of a few dozen ms, longer when the denoiser
 * was on). Sliders only send commands to the running graph, which is seamless. mpv does not store those commands and
 * rebuilds the graph from the entry after every seek, so the entry is brought up to date right after the next seek.
 */
class DialogueManager(
  private val audioPreferences: AudioPreferences,
  private val context: Context,
  private val scope: CoroutineScope,
  private val onShowText: (String) -> Unit,
) {
  // Conflated: while a slider is dragged only the newest state matters
  private val requests = Channel<Unit>(Channel.CONFLATED)
  private var started = false
  private val scout = DialogueScout(context, scope)

  /** The graph running in mpv, including values changed by commands. */
  private var applied: DialogueEnhancer.Graph? = null

  /** The chain as written in mpv's `af` property. */
  private var storedChain: String? = null

  /** What [apply] has last dealt with; null when mpv rejected it. */
  private var handledSettings: DialogueEnhancer.Settings? = null

  /** A chain that mpv rejected; not tried again until the next file. */
  private var rejectedChain: String? = null

  /** mpv refused the denoiser; the other enhancers then work without it. */
  private var denoiserRefused = false
  private var denoiserErrorShown = false
  private var pauseShown = false

  /** Used instead of the preferences while [DialogueTest] runs, so that an interrupted test cannot change them. */
  private var testSettings: DialogueEnhancer.Settings? = null
  // Set on the mpv event thread, read on the main thread
  @Volatile private var fileLoaded = false
  @Volatile private var seeked = false

  /** Must be called once mpv exists: a command sent to mpv before that would crash the app. */
  fun onMpvInitialized() {
    if (started) {
      requests.trySend(Unit)
      return
    }
    started = true
    val saved = savedSettings()
    if (saved.needsModel) {
      // Loading the model takes a while, so start before the film does. Most streams are stereo.
      scope.launch(Dispatchers.IO) { DenoiseNative.pluginPath(context, saved.modelChannels(2)) }
    }
    scope.launch {
      for (request in requests) {
        apply()
        delay(MIN_UPDATE_INTERVAL_MS)
      }
    }
    MPVLib.propFloat["speed"].onEach { speed -> if (speed != null) DenoiseNative.onSpeed(speed.toDouble()) }.launchIn(scope)
    scope.launch {
      while (true) {
        delay(PAUSE_CHECK_MS)
        DenoiseNative.checkPaused(active = applied?.denoises == true)
        if (handledSettings?.auto != null && applied?.denoises == true) scout.tick()
        if (DenoiseNative.paused.value && !pauseShown) {
          pauseShown = true
          onShowText(context.getString(R.string.dialogue_noise_paused))
        }
      }
    }
    with(audioPreferences) {
      merge(
        dialogueEnabled.changes(),
        dialogueClassic.changes(),
        dialogueVoiceEnabled.changes(),
        dialogueVoiceStrength.changes(),
        dialogueLoudnessEnabled.changes(),
        dialogueLoudnessLevel.changes(),
        dialogueLoudnessBoost.changes(),
        dialogueClarityEnabled.changes(),
        dialogueClarityStrength.changes(),
        dialogueNoiseEnabled.changes(),
        dialogueNoiseDb.changes(),
        dialogueProtectMusic.changes(),
        dialogueSource.changes(),
        dialogueAutoStrength.changes(),
        *(dialogueMine.values + dialogueVoice.values + dialogueScene.values).map { it.changes() }.toTypedArray(),
      )
    }.onEach { requests.trySend(Unit) }
      .launchIn(scope)
  }

  /** Checks that the graph is really there (the attempt before the first file may have come too early). */
  fun onFileLoaded() {
    fileLoaded = true
    DenoiseNative.onNewRecording()
    scout.reset()
    requests.trySend(Unit)
  }

  fun onAudioReconfig() {
    requests.trySend(Unit)
  }

  fun onPlaybackRestart() {
    seeked = true
    requests.trySend(Unit)
  }

  fun cleanup() {
    requests.close()
  }

  /** Replaces the preferences until it is called with null. */
  fun overrideSettings(settings: DialogueEnhancer.Settings?) {
    testSettings = settings
    requests.trySend(Unit)
  }

  /** Whether mpv runs the graph for [settings], with nothing left out. */
  fun runs(settings: DialogueEnhancer.Settings): Boolean =
    settings == handledSettings &&
      (applied != null) == !settings.isOff &&
      (applied?.denoises == true) == settings.needsModel

  private fun settings(): DialogueEnhancer.Settings = testSettings ?: savedSettings()

  private fun savedSettings(): DialogueEnhancer.Settings =
    with(audioPreferences) {
      val enabled = dialogueEnabled.get()
      val scene = dialogueScene.mapValues { it.value.get() }.filterValues { enabled && it > 0 }
      val source = dialogueSource.get()
      if (source == DialogueSource.Mine || source == DialogueSource.Voice) {
        val on = enabled && source == DialogueSource.Mine
        val mine = dialogueMine.mapValues { it.value.get() }.filterValues { on && it > 0 }
        val speech = dialogueVoice.mapValues { it.value.get() }.filterValues { enabled && !on && it > 0 }
        return DialogueEnhancer.Settings(
          voiceStrength = null,
          clarityStrength = null,
          loudnessLevel = null,
          boostDb = 0,
          noiseDb =
            mine[DialogueMine.Noise]?.let { DialoguePresets.MINE_NOISE_DB[it - 1] }
              ?: speech[DialogueVoice.Noise]?.let { DialoguePresets.VOICE_NOISE_DB[it - 1] },
          // A steady hum passes for music, and recordings of speech have hardly any
          protectMusic = source == DialogueSource.Mine,
          classic = false,
          mine = mine - DialogueMine.Noise,
          speech = speech,
          scene = scene,
        )
      }
      if (source == DialogueSource.Auto) {
        return DialogueEnhancer.Settings(
          voiceStrength = null,
          clarityStrength = null,
          loudnessLevel = null,
          boostDb = 0,
          noiseDb = null,
          protectMusic = false,
          classic = false,
          auto = dialogueAutoStrength.get().coerceIn(1, 3).takeIf { enabled },
          scene = scene,
        )
      }
      val on = enabled && source == DialogueSource.Switches
      val classic = dialogueClassic.get()
      DialogueEnhancer.Settings(
        voiceStrength = dialogueVoiceStrength.get().takeIf { on && dialogueVoiceEnabled.get() },
        clarityStrength = dialogueClarityStrength.get().takeIf { on && dialogueClarityEnabled.get() },
        loudnessLevel = dialogueLoudnessLevel.get().takeIf { on && dialogueLoudnessEnabled.get() },
        boostDb = dialogueLoudnessBoost.get(),
        noiseDb = dialogueNoiseDb.get().takeIf { on && dialogueNoiseEnabled.get() },
        protectMusic = dialogueProtectMusic.get(),
        classic = classic,
        scene = scene,
      )
    }

  private suspend fun apply() {
    if (fileLoaded) {
      fileLoaded = false
      rejectedChain = null
      pauseShown = false
      if (applied != null && !isInMpv()) {
        applied = null
        storedChain = null
      }
    }
    val afterSeek = seeked
    seeked = false

    val settings = settings()
    // Unknown before the first file; most streams are stereo
    val channels = runCatching { MPVLib.getPropertyInt("audio-params/channel-count") }.getOrNull()?.takeIf { it > 0 } ?: 2
    val denoiserPath =
      if (!settings.needsModel || denoiserRefused) {
        null
      } else {
        // Anything above stereo is mixed down before the denoiser
        withContext(Dispatchers.IO) { DenoiseNative.pluginPath(context, settings.modelChannels(channels)) }
      }
    if (settings.needsModel && denoiserPath == null) showDenoiserError()
    val graph = DialogueEnhancer.build(settings, channels, denoiserPath)
    val current = applied

    when {
      graph == null -> {
        if (current != null || isInMpv()) {
          runCatching { MPVLib.command("af", "remove", "@${AudioFilterLabels.DIALOGUE}") }
          recoverSound(current)
        }
        applied = null
        storedChain = null
      }
      graph.chain == rejectedChain -> Unit
      current == null || current.structure != graph.structure || (afterSeek && storedChain != graph.chain) ->
        replace(settings, channels, graph)
      else -> update(current, graph)
    }
    handledSettings = settings.takeUnless { graph != null && graph.chain == rejectedChain }
  }

  private fun replace(
    settings: DialogueEnhancer.Settings,
    channels: Int,
    graph: DialogueEnhancer.Graph,
  ) {
    var result: DialogueEnhancer.Graph? = graph.takeIf { add(it) }
    if (result == null && graph.denoises) {
      // Perhaps only the denoiser is refused
      result = DialogueEnhancer.build(settings, channels, null)?.takeIf { add(it) }
      denoiserRefused = result != null
      if (denoiserRefused) showDenoiserError()
    }
    if (result == null) {
      rejectedChain = graph.chain
      onShowText(context.getString(R.string.dialogue_error))
      return
    }
    recoverSound(applied)
    applied = result
    storedChain = result.chain
  }

  /**
   * The denoiser holds about half a second of sound, which is lost together with the old graph. Without this the sound
   * would jump ahead and the picture would take seconds to catch up. mpv does the same, but not in every case.
   */
  private fun recoverSound(removed: DialogueEnhancer.Graph?) {
    if (removed?.denoises != true) return
    runCatching { MPVLib.command("seek", "0", "relative+exact") }
      .onFailure { e -> Log.e(TAG, "Could not recover the sound", e) }
  }

  private fun showDenoiserError() {
    if (denoiserErrorShown) return
    denoiserErrorShown = true
    onShowText(context.getString(R.string.dialogue_noise_error))
  }

  /** Changes only the values that differ, in the running graph. */
  private suspend fun update(
    from: DialogueEnhancer.Graph,
    to: DialogueEnhancer.Graph,
  ) {
    from.live.zip(to.live).forEach { (old, new) ->
      if (!DialogueEnhancer.sameValue(old.value, new.value)) {
        command(new.option, DialogueEnhancer.num(new.value), new.filter)
      }
    }
    var boost = from.boostDb
    while (!DialogueEnhancer.sameValue(boost, to.boostDb)) {
      boost += (to.boostDb - boost).coerceIn(-BOOST_STEP_DB, BOOST_STEP_DB)
      command("level_in", "${DialogueEnhancer.num(boost)}dB", "alimiter")
      delay(BOOST_STEP_MS)
    }
    applied = to
  }

  private fun command(
    option: String,
    value: String,
    filter: String,
  ) {
    runCatching { MPVLib.command("af-command", AudioFilterLabels.DIALOGUE, option, value, filter) }
      .onFailure { e -> Log.e(TAG, "Could not change $option", e) }
  }

  /** Adds the graph or replaces it in place, and verifies it (MPVLib.command() does not report errors). */
  private fun add(graph: DialogueEnhancer.Graph): Boolean =
    runCatching {
      MPVLib.command("af", "add", "@${AudioFilterLabels.DIALOGUE}:lavfi=[${graph.chain}]")
      isInMpv(graph.chain)
    }.onFailure { e -> Log.e(TAG, "Could not add the dialogue filter", e) }
      .getOrDefault(false)

  private fun isInMpv(content: String = AudioFilterLabels.DIALOGUE): Boolean =
    runCatching { MPVLib.getPropertyString("af") }.getOrNull()?.contains(content) == true

  private companion object {
    const val TAG = "DialogueManager"
    const val MIN_UPDATE_INTERVAL_MS = 80L
    const val PAUSE_CHECK_MS = 1000L
    const val BOOST_STEP_DB = 0.25
    const val BOOST_STEP_MS = 20L
  }
}
