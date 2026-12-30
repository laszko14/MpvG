package app.marlboroadvance.mpvex.ui.player.controls.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import org.koin.compose.koinInject

private val MiniBarColors = listOf(
  0xFFFFFFFF, 0xFFFF5252, 0xFFFF9800, 0xFFFFEB3B, 0xFF4CAF50, 0xFF00BCD4, 0xFF448AFF, 0xFFE040FB,
).map { it.toInt() }

/**
 * Thin progress bar at the bottom of the screen, shown while the main controls are hidden.
 * Draws the real position and, in a second colour, the buffered part of the stream.
 * Nothing is drawn when the duration is unknown (live streams), so no false progress is shown.
 * A long press opens its settings.
 */
@Composable
fun MiniProgressBar(
  controlsVisible: Boolean,
  paused: Boolean,
  position: Float,
  duration: Float,
  bufferedUntil: Float,
  modifier: Modifier = Modifier,
  showSystemNavigationBar: Boolean = false,
) {
  val prefs = koinInject<PlayerPreferences>()
  val enabled by prefs.miniBarEnabled.collectAsState()
  val thickness by prefs.miniBarThickness.collectAsState()
  val progressColor by prefs.miniBarProgressColor.collectAsState()
  val bufferColor by prefs.miniBarBufferColor.collectAsState()
  val opacity by prefs.miniBarOpacity.collectAsState()
  val bottomMargin by prefs.miniBarBottomMargin.collectAsState()
  val sideMargin by prefs.miniBarSideMargin.collectAsState()
  val showWhenPaused by prefs.miniBarShowWhenPaused.collectAsState()
  var settingsOpen by remember { mutableStateOf(false) }

  val visible = enabled && !controlsVisible && duration > 0f && (showWhenPaused || !paused)
  if (visible) {
    val navPadding = if (showSystemNavigationBar) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    val touchHeight = maxOf(thickness.dp, 20.dp)
    val alpha = opacity.coerceIn(10, 100) / 100f
    Box(
      modifier = modifier
        .padding(start = sideMargin.dp, end = sideMargin.dp, bottom = navPadding + bottomMargin.dp)
        .height(touchHeight)
        .pointerInput(Unit) { detectTapGestures(onLongPress = { settingsOpen = true }) },
      contentAlignment = Alignment.BottomStart,
    ) {
      Canvas(Modifier.fillMaxWidth().height(thickness.dp)) {
        val w = size.width
        val h = size.height
        val pos = (position / duration).coerceIn(0f, 1f)
        val buf = (bufferedUntil / duration).coerceIn(pos, 1f)
        drawRect(Color.Black.copy(alpha = 0.35f * alpha), Offset.Zero, Size(w, h))
        if (buf > pos) {
          drawRect(Color(bufferColor).copy(alpha = alpha * 0.55f), Offset(w * pos, 0f), Size(w * (buf - pos), h))
        }
        drawRect(Color(progressColor).copy(alpha = alpha), Offset.Zero, Size(w * pos, h))
      }
    }
  }

  if (settingsOpen) {
    MiniBarSettingsDialog(prefs = prefs, onDismiss = { settingsOpen = false })
  }
}

@Composable
private fun MiniBarSettingsDialog(
  prefs: PlayerPreferences,
  onDismiss: () -> Unit,
) {
  val enabled by prefs.miniBarEnabled.collectAsState()
  val thickness by prefs.miniBarThickness.collectAsState()
  val progressColor by prefs.miniBarProgressColor.collectAsState()
  val bufferColor by prefs.miniBarBufferColor.collectAsState()
  val opacity by prefs.miniBarOpacity.collectAsState()
  val bottomMargin by prefs.miniBarBottomMargin.collectAsState()
  val sideMargin by prefs.miniBarSideMargin.collectAsState()
  val showWhenPaused by prefs.miniBarShowWhenPaused.collectAsState()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.mini_bar_settings_title)) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchRow(stringResource(R.string.mini_bar_enabled), enabled) { prefs.miniBarEnabled.set(it) }
        SwitchRow(stringResource(R.string.mini_bar_show_when_paused), showWhenPaused) { prefs.miniBarShowWhenPaused.set(it) }
        SliderRow(stringResource(R.string.mini_bar_thickness), "$thickness dp", thickness, 1..8) { prefs.miniBarThickness.set(it) }
        SliderRow(stringResource(R.string.mini_bar_opacity), "$opacity%", opacity, 10..100) { prefs.miniBarOpacity.set(it) }
        SliderRow(stringResource(R.string.mini_bar_bottom_margin), "$bottomMargin dp", bottomMargin, 0..48) { prefs.miniBarBottomMargin.set(it) }
        SliderRow(stringResource(R.string.mini_bar_side_margin), "$sideMargin dp", sideMargin, 0..64) { prefs.miniBarSideMargin.set(it) }
        ColorRow(stringResource(R.string.mini_bar_progress_color), progressColor) { prefs.miniBarProgressColor.set(it) }
        ColorRow(stringResource(R.string.mini_bar_buffer_color), bufferColor) { prefs.miniBarBufferColor.set(it) }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.generic_ok)) } },
    dismissButton = {
      TextButton(
        onClick = {
          prefs.miniBarEnabled.delete()
          prefs.miniBarThickness.delete()
          prefs.miniBarProgressColor.delete()
          prefs.miniBarBufferColor.delete()
          prefs.miniBarOpacity.delete()
          prefs.miniBarBottomMargin.delete()
          prefs.miniBarSideMargin.delete()
          prefs.miniBarShowWhenPaused.delete()
        },
      ) { Text(stringResource(R.string.generic_reset)) }
    },
  )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Switch(checked = checked, onCheckedChange = onChange)
  }
}

@Composable
private fun SliderRow(label: String, valueText: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
  Column {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.bodyMedium)
      Text(valueText, style = MaterialTheme.typography.bodyMedium)
    }
    Slider(
      value = value.toFloat(),
      onValueChange = { onChange(it.toInt()) },
      valueRange = range.first.toFloat()..range.last.toFloat(),
      steps = range.last - range.first - 1,
    )
  }
}

@Composable
private fun ColorRow(label: String, selected: Int, onSelect: (Int) -> Unit) {
  Column {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      MiniBarColors.forEach { c ->
        Box(
          Modifier
            .size(28.dp)
            .background(Color(c), CircleShape)
            .border(if (c == selected) 3.dp else 1.dp, if (c == selected) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
            .clickable { onSelect(c) },
        )
      }
    }
  }
}
