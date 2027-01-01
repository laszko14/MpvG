package app.marlboroadvance.mpvex.ui.player.controls.components.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.DialogueLevel
import app.marlboroadvance.mpvex.preferences.DialoguePresets
import app.marlboroadvance.mpvex.preferences.DialogueScene
import app.marlboroadvance.mpvex.preferences.DialogueSource
import app.marlboroadvance.mpvex.preferences.preference.Preference
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.ui.player.DenoiseNative
import app.marlboroadvance.mpvex.ui.theme.spacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOLD_MS = 450L
private const val REPEAT_MS = 180L

/** How visible levels are that are saved but not in use. */
private const val UNUSED_ALPHA = 0.5f

/** One row for each enhancer of [source]. Six of them fit on a phone held sideways. */
@Composable
internal fun <T : DialogueLevel> DialogueLevelsTab(
  preferences: AudioPreferences,
  source: DialogueSource,
  levels: Map<T, Preference<Int>>,
  onSet: (Map<T, Int>) -> Unit,
) {
  val enabled by preferences.dialogueEnabled.collectAsState()
  val current by preferences.dialogueSource.collectAsState()
  val active = enabled && current == source
  val paused by DenoiseNative.paused.collectAsState()

  Column(
    verticalArrangement = Arrangement.spacedBy(2.dp),
    modifier = Modifier.padding(horizontal = MaterialTheme.spacing.smaller).padding(bottom = MaterialTheme.spacing.smaller),
  ) {
    if (active && paused) Note(R.string.dialogue_noise_paused, MaterialTheme.colorScheme.error)
    levels.forEach { (enhancer, preference) ->
      val level by preference.collectAsState()
      val title = stringResource(enhancer.title)
      val onStep = { step: Int -> onSet(mapOf(enhancer to preference.get() + step)) }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(tileColor(active && level > 0)),
      ) {
        StepButton(title, -1, preference, enhancer.max, onStep)
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f).padding(horizontal = MaterialTheme.spacing.extraSmall),
        ) {
          TitleAndLevel(title, level, enhancer.max, active)
          LevelBar(level, enhancer.max, active)
        }
        StepButton(title, 1, preference, enhancer.max, onStep)
      }
    }
  }
}

/** Ready sets for a kind of film, and a tile for each filter. */
@Composable
internal fun DialogueSceneTab(preferences: AudioPreferences) {
  val active by preferences.dialogueEnabled.collectAsState()
  val levels = preferences.dialogueScene.mapValues { (_, preference) -> preference.collectAsState().value }

  Column(
    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller),
    modifier = Modifier.padding(horizontal = MaterialTheme.spacing.smaller).padding(bottom = MaterialTheme.spacing.smaller),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      DialoguePresets.SCENES.forEach { (title, preset) ->
        val selected = active && levels == preset
        Surface(
          selected = selected,
          onClick = { preferences.setDialogueScene(if (selected) preset.mapValues { 0 } else preset) },
          shape = MaterialTheme.shapes.medium,
          color = if (selected) MaterialTheme.colorScheme.primary else tileColor(true),
          contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        ) {
          Text(
            stringResource(title),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 14.dp),
          )
        }
      }
    }
    // The odd one at the end takes the whole width
    DialogueScene.entries.chunked(2).forEach { filters ->
      Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller)) {
        filters.forEach { filter ->
          SceneTile(preferences, filter, levels.getValue(filter), active, Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun SceneTile(
  preferences: AudioPreferences,
  filter: DialogueScene,
  level: Int,
  active: Boolean,
  modifier: Modifier,
) {
  val title = stringResource(filter.title)
  val preference = preferences.dialogueScene.getValue(filter)
  val onStep = { step: Int -> preferences.setDialogueScene(mapOf(filter to preference.get() + step)) }
  Column(
    modifier
      .clip(MaterialTheme.shapes.large)
      .background(tileColor(active && level > 0))
      .padding(top = MaterialTheme.spacing.smaller),
  ) {
    Box(Modifier.padding(horizontal = 12.dp)) { TitleAndLevel(title, level, filter.max, active) }
    Row(verticalAlignment = Alignment.CenterVertically) {
      StepButton(title, -1, preference, filter.max, onStep)
      LevelBar(level, filter.max, active, Modifier.weight(1f))
      StepButton(title, 1, preference, filter.max, onStep)
    }
  }
}

@Composable
private fun tileColor(raised: Boolean): Color =
  MaterialTheme.colorScheme.onSurface.copy(alpha = if (raised) 0.12f else 0.05f)

@Composable
private fun TitleAndLevel(
  title: String,
  level: Int,
  max: Int,
  active: Boolean,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall)) {
    Text(
      title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Text(
      if (level > 0) "$level/$max" else stringResource(R.string.dialogue_level_off),
      style = MaterialTheme.typography.bodyMedium,
      maxLines = 1,
      color =
        if (active && level > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** Shows the level; only the buttons change it. */
@Composable
private fun LevelBar(
  level: Int,
  max: Int,
  active: Boolean,
  modifier: Modifier = Modifier,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(3.dp),
    modifier = modifier.fillMaxWidth().alpha(if (active) 1f else UNUSED_ALPHA),
  ) {
    repeat(max) { index ->
      Spacer(
        Modifier
          .weight(1f)
          .height(7.dp)
          .background(
            if (index < level) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
            },
            RoundedCornerShape(4.dp),
          ),
      )
    }
  }
}

/** Plus or minus. Goes on while it is held. */
@Composable
private fun StepButton(
  title: String,
  step: Int,
  preference: Preference<Int>,
  max: Int,
  onStep: (Int) -> Unit,
) {
  val level by preference.collectAsState()
  val possible = level + step in 0..max
  val currentOnStep by rememberUpdatedState(onStep)
  val scope = rememberCoroutineScope()
  var pressed by remember { mutableStateOf(false) }
  val label = stringResource(if (step > 0) R.string.dialogue_more else R.string.dialogue_less, title)

  fun go() {
    if (preference.get() + step in 0..max) currentOnStep(step)
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(if (pressed && possible) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else Color.Transparent)
        .semantics {
          role = Role.Button
          contentDescription = label
          if (!possible) disabled()
          onClick {
            go()
            true
          }
        }.pointerInput(preference, step, max) {
          var held = false
          detectTapGestures(
            onPress = {
              held = false
              pressed = true
              val repeating: Job =
                scope.launch {
                  delay(HOLD_MS)
                  held = true
                  while (true) {
                    go()
                    delay(REPEAT_MS)
                  }
                }
              try {
                tryAwaitRelease()
              } finally {
                repeating.cancel()
                pressed = false
              }
            },
            onTap = { if (!held) go() },
          )
        },
  ) {
    Icon(
      if (step > 0) Icons.Default.Add else Icons.Default.Remove,
      contentDescription = null,
      modifier = Modifier.alpha(if (possible) 1f else 0.3f),
    )
  }
}
