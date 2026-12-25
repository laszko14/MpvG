package app.marlboroadvance.mpvex.ui.player.controls.components.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.marlboroadvance.mpvex.preferences.HudCorner
import app.marlboroadvance.mpvex.preferences.HudItem
import app.marlboroadvance.mpvex.preferences.HudPreferences
import app.marlboroadvance.mpvex.ui.player.controls.components.HudTimes
import app.marlboroadvance.mpvex.ui.preferences.HudSettings
import app.marlboroadvance.mpvex.ui.preferences.PagedPanelHeader
import app.marlboroadvance.mpvex.ui.preferences.SettingsPages
import app.marlboroadvance.mpvex.ui.preferences.hudTitle
import org.koin.compose.koinInject

/** Ustawienia HUD podczas filmu, te same co na ekranie ustawień. Zmiany widać od razu na filmie. */
@Composable
fun HudPanel(
  times: HudTimes,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hud = koinInject<HudPreferences>()
  val pages = remember { SettingsPages() }
  // Panel otwiera się po stronie przeciwnej do czasu, żeby go nie zasłaniać
  val timeOnRight = remember { hud.items.getValue(HudItem.TIME).corner.get().let { it == HudCorner.TOP_RIGHT || it == HudCorner.BOTTOM_RIGHT } }
  DraggablePanel(
    modifier = modifier,
    scrollable = false,
    startLeft = timeOnRight,
    header = { PagedPanelHeader(hudTitle(pages), pages, onDismissRequest) },
  ) {
    HudSettings(pages, liveTimes = times)
  }
}
