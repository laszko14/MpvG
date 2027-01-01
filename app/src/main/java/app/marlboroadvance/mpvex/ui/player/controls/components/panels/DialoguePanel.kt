package app.marlboroadvance.mpvex.ui.player.controls.components.panels

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AudioChannels
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.DialogueMine
import app.marlboroadvance.mpvex.preferences.DialoguePresets
import app.marlboroadvance.mpvex.preferences.DialogueScene
import app.marlboroadvance.mpvex.preferences.DialogueSource
import app.marlboroadvance.mpvex.preferences.DialogueVoice
import app.marlboroadvance.mpvex.preferences.preference.Preference
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.components.SliderItem
import app.marlboroadvance.mpvex.ui.player.AutoFix
import app.marlboroadvance.mpvex.ui.player.DenoiseNative
import app.marlboroadvance.mpvex.ui.player.DialogueTest
import app.marlboroadvance.mpvex.ui.player.applyAudioChannels
import app.marlboroadvance.mpvex.ui.player.controls.components.title
import app.marlboroadvance.mpvex.ui.theme.spacing
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

private val LEVELS = listOf(1, 2, 3)
private const val AUTO_REFRESH_MS = 500L

private enum class DialogueTab(
  @StringRes val title: Int,
) {
  Auto(R.string.dialogue_tab_auto),
  Voice(R.string.dialogue_tab_voice),
  Mine(R.string.dialogue_tab_mine),
  Scene(R.string.dialogue_tab_scene),
  Switches(R.string.dialogue_tab_current),
}

/** All dialogue enhancers. The tabs replace each other, except for [DialogueTab.Scene], which works with any. */
@Composable
fun DialoguePanel(
  test: DialogueTest,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val preferences = koinInject<AudioPreferences>()
  val enabled by preferences.dialogueEnabled.collectAsState()
  var tab by rememberSaveable {
    mutableStateOf(
      when {
        // The result of the test is there
        test.state.value is DialogueTest.State.Done -> DialogueTab.Switches
        preferences.dialogueSource.get() == DialogueSource.Switches -> DialogueTab.Switches
        preferences.dialogueSource.get() == DialogueSource.Voice -> DialogueTab.Voice
        preferences.dialogueSource.get() == DialogueSource.Mine -> DialogueTab.Mine
        preferences.dialogueSource.get() == DialogueSource.None && preferences.dialogueEnabled.get() -> DialogueTab.Scene
        else -> DialogueTab.Auto
      },
    )
  }

  DraggablePanel(
    modifier = modifier,
    header = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacing.smaller),
      ) {
        // Scrolls only when the phone's font is large
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
          DialogueTab.entries.forEach { entry ->
            val selected = tab == entry
            Surface(
              selected = selected,
              onClick = { tab = entry },
              shape = CircleShape,
              color = if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else Color.Transparent,
              contentColor =
                if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
              Text(
                stringResource(entry.title),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 14.dp),
              )
            }
          }
        }
        if (tab != DialogueTab.Switches && tab != DialogueTab.Auto) {
          IconButton(onClick = { preferences.setDialogueEnabled(!enabled) }, modifier = Modifier.size(40.dp)) {
            Icon(
              Icons.Default.PowerSettingsNew,
              stringResource(R.string.dialogue_compare),
              tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = {
              when (tab) {
                DialogueTab.Mine -> preferences.setDialogueMine(DialogueMine.entries.associateWith { 0 })
                DialogueTab.Voice -> preferences.setDialogueVoice(DialogueVoice.entries.associateWith { 0 })
                DialogueTab.Scene -> preferences.setDialogueScene(DialogueScene.entries.associateWith { 0 })
                DialogueTab.Auto, DialogueTab.Switches -> Unit
              }
            },
            modifier = Modifier.size(40.dp),
          ) {
            Icon(Icons.Default.RestartAlt, stringResource(R.string.dialogue_reset))
          }
        }
        IconButton(onClick = onDismissRequest, modifier = Modifier.size(40.dp)) {
          Icon(Icons.Default.Close, null)
        }
      }
    },
  ) {
    when (tab) {
      DialogueTab.Auto -> DialogueAutoTab(preferences)
      DialogueTab.Mine ->
        DialogueLevelsTab(preferences, DialogueSource.Mine, preferences.dialogueMine, preferences::setDialogueMine)
      DialogueTab.Voice ->
        DialogueLevelsTab(preferences, DialogueSource.Voice, preferences.dialogueVoice, preferences::setDialogueVoice)
      DialogueTab.Scene -> DialogueSceneTab(preferences)
      DialogueTab.Switches -> DialogueSwitchesTab(preferences, test, onDismissRequest)
    }
  }
}

/** One switch: the plugin listens to the recording and decides. Below it is what it is doing right now. */
@Composable
private fun DialogueAutoTab(preferences: AudioPreferences) {
  val source by preferences.dialogueSource.collectAsState()
  val anyEnabled by preferences.dialogueEnabled.collectAsState()
  val enabled = anyEnabled && source == DialogueSource.Auto
  val strength by preferences.dialogueAutoStrength.collectAsState()
  val paused by DenoiseNative.paused.collectAsState()
  val doing by produceState(DenoiseNative.AUTO_LISTENING, enabled) {
    while (enabled) {
      value = DenoiseNative.autoDoes()
      delay(AUTO_REFRESH_MS)
    }
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller),
    modifier = Modifier.padding(bottom = MaterialTheme.spacing.medium),
  ) {
    SwitchRow(
      title = R.string.dialogue_auto_title,
      description = R.string.dialogue_auto_desc,
      checked = enabled,
      onChange = preferences::setDialogueAuto,
    )
    Chips(
      labels = listOf(R.string.dialogue_auto_gentle, R.string.dialogue_auto_normal, R.string.dialogue_strong),
      selected = strength - 1,
      onSelect = {
        preferences.dialogueAutoStrength.set(it + 1)
        preferences.setDialogueAuto(true)
      },
    )
    if (enabled) {
      if (paused) {
        Note(R.string.dialogue_noise_paused, MaterialTheme.colorScheme.error)
      } else {
        val fixes = AutoFix.entries.filter { doing and it.bit != 0 }.map { stringResource(it.title) }
        Text(
          when {
            fixes.isNotEmpty() -> stringResource(R.string.dialogue_auto_now, fixes.joinToString(" · "))
            doing and DenoiseNative.AUTO_LISTENING != 0 -> stringResource(R.string.dialogue_auto_listening)
            else -> stringResource(R.string.dialogue_auto_good)
          },
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
          // Two lines always, so that the panel does not jump
          minLines = 2,
          modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
        )
      }
    }
  }
}

/** The four dialogue enhancers, each with its own switch, and one row that sets them all. */
@Composable
private fun DialogueSwitchesTab(
  preferences: AudioPreferences,
  test: DialogueTest,
  onDismissRequest: () -> Unit,
) {
  val source by preferences.dialogueSource.collectAsState()
  val anyEnabled by preferences.dialogueEnabled.collectAsState()
  val enabled = anyEnabled && source == DialogueSource.Switches
  val voiceOn by preferences.dialogueVoiceEnabled.collectAsState()
  val voice by preferences.dialogueVoiceStrength.collectAsState()
  val loudnessOn by preferences.dialogueLoudnessEnabled.collectAsState()
  val loudness by preferences.dialogueLoudnessLevel.collectAsState()
  val boost by preferences.dialogueLoudnessBoost.collectAsState()
  val clarityOn by preferences.dialogueClarityEnabled.collectAsState()
  val clarity by preferences.dialogueClarityStrength.collectAsState()
  val noiseOn by preferences.dialogueNoiseEnabled.collectAsState()
  val classic by preferences.dialogueClassic.collectAsState()
  val noise by preferences.dialogueNoiseDb.collectAsState()
  val audioChannels by preferences.audioChannels.collectAsState()
  val protectMusic by preferences.dialogueProtectMusic.collectAsState()
  val noisePaused by DenoiseNative.paused.collectAsState()
  val testState by test.state.collectAsState()
  val normalization by preferences.volumeNormalization.collectAsState()

  val switches = preferences.dialogueSwitches

  // With the master switch off every enhancer shows as off. Turning one on then starts with that one only.
  fun setSwitch(
    target: Preference<Boolean>,
    on: Boolean,
  ) {
    if (on && !enabled) switches.forEach { if (it != target) it.set(false) }
    target.set(on)
    if (on) {
      preferences.setDialogueSwitchesEnabled(true)
    } else if (switches.none { it.get() }) {
      preferences.setDialogueSwitchesEnabled(false)
    }
  }

  Column(Modifier.padding(bottom = MaterialTheme.spacing.medium)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacing.medium),
    ) {
      Text(
        stringResource(R.string.btn_label_dialogue_enhance),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.weight(1f),
      )
      Switch(checked = enabled, onCheckedChange = { preferences.setDialogueSwitchesEnabled(it) })
    }
    (testState as? DialogueTest.State.Done)?.let { done ->
      TestReport(done.report, onClose = test::closeReport)
      HorizontalDivider(Modifier.padding(vertical = MaterialTheme.spacing.smaller))
    }
    Text(
      stringResource(R.string.dialogue_sound),
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
    )
    Chips(
      labels = listOf(R.string.dialogue_sound_new, R.string.dialogue_sound_classic),
      selected = if (classic) 1 else 0,
      onSelect = { preferences.dialogueClassic.set(it == 1) },
    )
    Note(if (classic) R.string.dialogue_sound_classic_desc else R.string.dialogue_sound_new_desc)
    if (noisePaused) Note(R.string.dialogue_noise_paused, MaterialTheme.colorScheme.error)
    SwitchRow(
      title = R.string.dialogue_mono,
      description = R.string.dialogue_mono_desc,
      checked = audioChannels == AudioChannels.Mono,
      onChange = { preferences.applyAudioChannels(if (it) AudioChannels.Mono else AudioChannels.AutoSafe) },
    )
    HorizontalDivider(Modifier.padding(vertical = MaterialTheme.spacing.smaller))
    val allOn = enabled && voiceOn && loudnessOn && clarityOn && noiseOn
    Text(
      stringResource(R.string.dialogue_all),
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
    )
    LevelChips(
      selected =
        LEVELS.firstOrNull {
          allOn &&
            loudness == it &&
            noise == DialoguePresets.NOISE_DB[it - 1] &&
            voice == DialoguePresets.VOICE[it - 1] &&
            clarity == DialoguePresets.CLARITY[it - 1]
        },
      onSelect = {
        preferences.dialogueVoiceStrength.set(DialoguePresets.VOICE[it - 1])
        preferences.dialogueClarityStrength.set(DialoguePresets.CLARITY[it - 1])
        preferences.dialogueLoudnessLevel.set(it)
        preferences.dialogueNoiseDb.set(DialoguePresets.NOISE_DB[it - 1])
        switches.forEach { switch -> switch.set(true) }
        preferences.setDialogueSwitchesEnabled(true)
      },
    )
    HorizontalDivider(Modifier.padding(vertical = MaterialTheme.spacing.smaller))

    Enhancer(
      title = R.string.dialogue_voice,
      description = if (classic) R.string.dialogue_voice_desc else R.string.dialogue_voice_new_desc,
      checked = enabled && voiceOn,
      onCheckedChange = { setSwitch(preferences.dialogueVoiceEnabled, it) },
    ) {
      LevelChips(
        selected = LEVELS.firstOrNull { voice == DialoguePresets.VOICE[it - 1] },
        onSelect = { preferences.dialogueVoiceStrength.set(DialoguePresets.VOICE[it - 1]) },
      )
      SliderItem(
        label = stringResource(R.string.dialogue_voice_strength),
        value = voice,
        valueText = tenths(voice),
        onChange = { preferences.dialogueVoiceStrength.set(it) },
        min = DialoguePresets.VOICE.first(),
        max = DialoguePresets.VOICE.last(),
      )
    }
    Enhancer(
      title = R.string.dialogue_loudness,
      description = R.string.dialogue_loudness_desc,
      checked = enabled && loudnessOn,
      onCheckedChange = { setSwitch(preferences.dialogueLoudnessEnabled, it) },
    ) {
      LevelChips(selected = loudness, onSelect = { preferences.dialogueLoudnessLevel.set(it) })
      SliderItem(
        label = stringResource(R.string.dialogue_loudness_boost),
        value = boost,
        valueText = "+$boost dB",
        onChange = { preferences.dialogueLoudnessBoost.set(it) },
        max = DialoguePresets.MAX_BOOST_DB,
      )
      if (normalization) Note(R.string.dialogue_normalization_warning, MaterialTheme.colorScheme.error)
    }
    Enhancer(
      title = R.string.dialogue_clarity,
      description = R.string.dialogue_clarity_desc,
      checked = enabled && clarityOn,
      onCheckedChange = { setSwitch(preferences.dialogueClarityEnabled, it) },
    ) {
      LevelChips(
        selected = LEVELS.firstOrNull { clarity == DialoguePresets.CLARITY[it - 1] },
        onSelect = { preferences.dialogueClarityStrength.set(DialoguePresets.CLARITY[it - 1]) },
      )
      SliderItem(
        label = stringResource(R.string.dialogue_clarity_strength),
        value = clarity,
        valueText = tenths(clarity),
        onChange = { preferences.dialogueClarityStrength.set(it) },
        min = DialoguePresets.CLARITY.first(),
        max = DialoguePresets.CLARITY.last(),
      )
    }
    Enhancer(
      title = R.string.dialogue_noise,
      description = R.string.dialogue_noise_desc,
      checked = enabled && noiseOn,
      onCheckedChange = { setSwitch(preferences.dialogueNoiseEnabled, it) },
    ) {
      LevelChips(
        selected = LEVELS.firstOrNull { noise == DialoguePresets.NOISE_DB[it - 1] },
        onSelect = { preferences.dialogueNoiseDb.set(DialoguePresets.NOISE_DB[it - 1]) },
      )
      SliderItem(
        label = stringResource(R.string.dialogue_noise_strength),
        value = noise,
        valueText = "$noise dB",
        onChange = { preferences.dialogueNoiseDb.set(it) },
        min = DialoguePresets.NOISE_DB.first(),
        max = DialoguePresets.NOISE_DB.last(),
      )
      // The voice in front turns the music down anyway
      if (classic || !voiceOn) {
        SwitchRow(
          title = R.string.dialogue_protect_music,
          description = R.string.dialogue_protect_music_desc,
          checked = protectMusic,
          onChange = { preferences.dialogueProtectMusic.set(it) },
        )
      }
    }
    HorizontalDivider(Modifier.padding(vertical = MaterialTheme.spacing.smaller))
    Button(
      onClick = {
        test.closeReport()
        onDismissRequest()
        test.start()
      },
      enabled = testState !is DialogueTest.State.Running,
      modifier = Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacing.medium),
    ) {
      Text(stringResource(R.string.dialogue_test_start))
    }
    Note(R.string.dialogue_test_note)
    Note(R.string.dialogue_note)
  }
}

@Composable
private fun TestReport(
  report: DialogueTest.Report,
  onClose: () -> Unit,
) {
  Column(Modifier.padding(horizontal = MaterialTheme.spacing.medium)) {
    Text(stringResource(R.string.dialogue_test_result), style = MaterialTheme.typography.titleMedium)
    report.steps.forEach { result ->
      Row(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller),
        modifier = Modifier.fillMaxWidth().padding(vertical = MaterialTheme.spacing.extraSmall),
      ) {
        Text(result.step.title(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
          stringResource(result.verdict.text),
          style = MaterialTheme.typography.bodyMedium,
          color =
            if (result.verdict == DialogueTest.Verdict.OK) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.error
            },
        )
      }
    }
    Text(
      report.fileName?.let { stringResource(R.string.dialogue_test_saved, it) }
        ?: stringResource(R.string.dialogue_test_not_saved),
      style = MaterialTheme.typography.bodySmall,
    )
    TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) {
      Text(stringResource(R.string.dialogue_test_close))
    }
  }
}

/** A switch with a description; the controls show only while it is on. */
@Composable
private fun Enhancer(
  @StringRes title: Int,
  @StringRes description: Int,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  controls: @Composable () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.extraSmall),
  ) {
    Column(Modifier.weight(1f)) {
      Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
      Text(
        stringResource(description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
  if (checked) controls()
}

@Composable
private fun LevelChips(
  selected: Int?,
  onSelect: (Int) -> Unit,
) = Chips(
  labels = listOf(R.string.dialogue_weak, R.string.dialogue_medium, R.string.dialogue_strong),
  selected = selected?.minus(1),
  onSelect = { onSelect(it + 1) },
)

@Composable
private fun Chips(
  labels: List<Int>,
  selected: Int?,
  onSelect: (Int) -> Unit,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller),
    modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
  ) {
    labels.forEachIndexed { index, label ->
      FilterChip(
        selected = selected == index,
        onClick = { onSelect(index) },
        label = { Text(stringResource(label), maxLines = 1) },
      )
    }
  }
}

@Composable
private fun SwitchRow(
  title: Int,
  description: Int,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
    modifier = Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacing.medium),
  ) {
    Column(Modifier.weight(1f)) {
      Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
      Text(
        stringResource(description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onChange)
  }
}

@Composable
internal fun Note(
  @StringRes text: Int,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  Text(
    stringResource(text),
    style = MaterialTheme.typography.bodySmall,
    color = color,
    modifier =
      Modifier.padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.extraSmall),
  )
}

private fun tenths(value: Int): String = "%.1f".format(value / 10f)
