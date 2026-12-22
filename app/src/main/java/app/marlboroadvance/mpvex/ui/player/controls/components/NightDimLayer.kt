package app.marlboroadvance.mpvex.ui.player.controls.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.marlboroadvance.mpvex.preferences.DecoderPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import org.koin.compose.koinInject

/** At 100% the picture keeps a tenth of its brightness, so the screen never goes fully black. */
private const val MAX_DIM_ALPHA = 0.9f

/** Night filter dimming: goes below the phone's minimum brightness. It has no pointer input, so touches pass through. */
@Composable
fun NightDimLayer() {
  val preferences = koinInject<DecoderPreferences>()
  val enabled by preferences.nightFilterEnabled.collectAsState()
  val dim by preferences.nightFilterDim.collectAsState()
  if (enabled && dim > 0) {
    Box(
      Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = dim.coerceIn(0, 100) / 100f * MAX_DIM_ALPHA)),
    )
  }
}
