package app.marlboroadvance.mpvex.ui.player.controls.components.panels

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.marlboroadvance.mpvex.ui.preferences.CustomButtonSettings
import app.marlboroadvance.mpvex.ui.preferences.CustomButtonsEditor
import app.marlboroadvance.mpvex.ui.preferences.PagedPanelHeader
import app.marlboroadvance.mpvex.ui.preferences.customButtonsTitle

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
    startBottom = true,
    header = { PagedPanelHeader(customButtonsTitle(editor), editor.pages, onDismissRequest) },
  ) {
    CustomButtonSettings(editor, inPlayer = true)
  }
}
