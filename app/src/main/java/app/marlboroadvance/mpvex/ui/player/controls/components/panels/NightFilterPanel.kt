package app.marlboroadvance.mpvex.ui.player.controls.components.panels

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.DecoderPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.components.SliderItem
import app.marlboroadvance.mpvex.ui.theme.spacing
import org.koin.compose.koinInject

private const val FIRST_USE_WARMTH = 50

@Composable
fun NightFilterPanel(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val preferences = koinInject<DecoderPreferences>()
  val enabled by preferences.nightFilterEnabled.collectAsState()
  val warmth by preferences.nightFilterWarmth.collectAsState()
  val dim by preferences.nightFilterDim.collectAsState()

  DraggablePanel(
    modifier = modifier,
    header = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = MaterialTheme.spacing.medium)
          .padding(top = MaterialTheme.spacing.small),
      ) {
        Text(
          stringResource(R.string.night_filter_title),
          style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.weight(1f))
        Switch(
          checked = enabled,
          onCheckedChange = {
            // First use: with both sliders at 0 the switch would visibly do nothing
            if (it && warmth == 0 && dim == 0) preferences.nightFilterWarmth.set(FIRST_USE_WARMTH)
            preferences.nightFilterEnabled.set(it)
          },
        )
        IconButton(onClick = onDismissRequest) {
          Icon(Icons.Default.Close, null, modifier = Modifier.size(32.dp))
        }
      }
    },
  ) {
    Column(Modifier.padding(bottom = MaterialTheme.spacing.medium)) {
      // Moving a slider also turns the filter on
      SliderItem(
        label = stringResource(R.string.night_filter_warmth),
        value = warmth,
        valueText = "$warmth%",
        onChange = {
          preferences.nightFilterWarmth.set(it)
          preferences.nightFilterEnabled.set(true)
        },
        max = 100,
      )
      SliderItem(
        label = stringResource(R.string.night_filter_dim),
        value = dim,
        valueText = "$dim%",
        onChange = {
          preferences.nightFilterDim.set(it)
          preferences.nightFilterEnabled.set(true)
        },
        max = 100,
      )
      Text(
        stringResource(R.string.night_filter_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
      )
    }
  }
}
