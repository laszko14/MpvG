package app.marlboroadvance.mpvex.ui.player.controls.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.player.DialogueTest
import app.marlboroadvance.mpvex.ui.theme.spacing

/** Shows over the film, at the top, which step of the [test] is running. */
@Composable
fun DialogueTestBar(
  test: DialogueTest,
  modifier: Modifier = Modifier,
) {
  val state by test.state.collectAsState()
  val running = state as? DialogueTest.State.Running ?: return
  Box(
    contentAlignment = Alignment.TopCenter,
    modifier = modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(MaterialTheme.spacing.smaller),
  ) {
    Surface(
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
    ) {
      Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            stringResource(
              R.string.dialogue_test_step,
              running.index + 1,
              DialogueTest.STEPS.size,
              DialogueTest.STEPS[running.index].title(),
            ),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = test::stop) { Text(stringResource(R.string.dialogue_test_stop)) }
        }
        LinearProgressIndicator(progress = { running.progress }, modifier = Modifier.fillMaxWidth())
      }
    }
  }
}

/** For example "Czytelna mowa, mocno" or "Wszystkie naraz, 3×". */
@Composable
fun DialogueTest.Step.title(): String {
  val level = level?.let { listOf(R.string.dialogue_weak, R.string.dialogue_medium, R.string.dialogue_strong)[it - 1] }
  return listOfNotNull(
    stringResource(kind.title),
    level?.let { stringResource(it).lowercase() },
    "${speed.toInt()}×".takeIf { speed > 1 },
  ).joinToString(", ")
}
