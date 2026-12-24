package app.marlboroadvance.mpvex.ui.player.controls.components.panels

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.preferences.CustomButtonSettings
import app.marlboroadvance.mpvex.ui.preferences.CustomButtonsEditor
import app.marlboroadvance.mpvex.ui.theme.spacing

/** Ustawienia wszystkich własnych przycisków podczas filmu, te same co na ekranie ustawień. */
@Composable
fun CustomButtonsPanel(
  editor: CustomButtonsEditor,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  DraggablePanel(
    modifier = modifier,
    scrollable = false,
    header = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = MaterialTheme.spacing.medium, end = MaterialTheme.spacing.small),
      ) {
        Text(
          stringResource(R.string.cb_title),
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismissRequest) {
          Icon(Icons.Default.Close, stringResource(R.string.close), modifier = Modifier.size(32.dp))
        }
      }
    },
  ) {
    CustomButtonSettings(editor, inPlayer = true)
  }
}
