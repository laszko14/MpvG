package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.HudCorner
import app.marlboroadvance.mpvex.preferences.HudFont
import app.marlboroadvance.mpvex.preferences.HudItem
import app.marlboroadvance.mpvex.preferences.HudPreferences
import app.marlboroadvance.mpvex.preferences.preference.Preference
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private val HudColors = listOf(
  0xFFFFFFFF, 0xFF4ADE80, 0xFF5CE1E6, 0xFFFFA94D, 0xFFFF5252, 0xFFFFEB3B, 0xFF448AFF, 0xFFE040FB, 0xFF000000, 0xFF0B1220,
).map { it.toInt() }

@Serializable
object HudPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val hud = koinInject<HudPreferences>()

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = stringResource(R.string.pref_hud_title),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = backstack::removeLastOrNull) {
              Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            }
          },
        )
      },
    ) { padding ->
      Column(
        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
      ) {
        val enabled by hud.enabled.collectAsState()
        PreferenceCard {
          HudSwitch(stringResource(R.string.hud_enabled), enabled) { hud.enabled.set(it) }
        }

        PreferenceSectionHeader(title = stringResource(R.string.hud_section_items))
        HudItem.entries.forEach { item ->
          val p = hud.items.getValue(item)
          val itemEnabled by p.enabled.collectAsState()
          val corner by p.corner.collectAsState()
          val scale by p.scalePercent.collectAsState()
          val color by p.color.collectAsState()
          PreferenceCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              HudSwitch(stringResource(item.labelRes), itemEnabled) { p.enabled.set(it) }
              if (itemEnabled) {
                if (item == HudItem.ELAPSED) {
                  val showSeconds by hud.elapsedSeconds.collectAsState()
                  HudSwitch(stringResource(R.string.hud_elapsed_seconds), showSeconds) { hud.elapsedSeconds.set(it) }
                }
                Text(stringResource(R.string.hud_corner), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  HudCorner.all.forEach { c ->
                    FilterChip(
                      selected = corner == c,
                      onClick = { p.corner.set(c) },
                      label = { Text(HudCorner.arrows[c]) },
                    )
                  }
                }
                HudSlider(stringResource(R.string.hud_scale), "$scale%", scale, 50..250, p.scalePercent)
                HudColorRow(stringResource(R.string.hud_color), color) { p.color.set(it) }
              }
            }
          }
        }

        PreferenceSectionHeader(title = stringResource(R.string.hud_section_style))
        val bgColor by hud.bgColor.collectAsState()
        val bgOpacity by hud.bgOpacityPercent.collectAsState()
        val spacing by hud.spacingDp.collectAsState()
        val bold by hud.bold.collectAsState()
        val contrast by hud.contrastPercent.collectAsState()
        val outlineWidth by hud.outlineWidthDp.collectAsState()
        val outlineColor by hud.outlineColor.collectAsState()
        val font by hud.font.collectAsState()
        PreferenceCard {
          Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HudColorRow(stringResource(R.string.hud_bg_color), bgColor) { hud.bgColor.set(it) }
            HudSlider(stringResource(R.string.hud_bg_opacity), "$bgOpacity%", bgOpacity, 0..100, hud.bgOpacityPercent)
            HudSlider(stringResource(R.string.hud_spacing), "$spacing dp", spacing, 0..24, hud.spacingDp)
            HudSwitch(stringResource(R.string.hud_bold), bold) { hud.bold.set(it) }
            HudSlider(stringResource(R.string.hud_contrast), "$contrast%", contrast, 40..100, hud.contrastPercent)
            HudSlider(stringResource(R.string.hud_outline_width), "$outlineWidth dp", outlineWidth, 0..4, hud.outlineWidthDp)
            HudColorRow(stringResource(R.string.hud_outline_color), outlineColor) { hud.outlineColor.set(it) }
            Text(stringResource(R.string.hud_font), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              HudFont.entries.forEach { f ->
                FilterChip(selected = font == f.ordinal, onClick = { hud.font.set(f.ordinal) }, label = { Text(stringResource(f.labelRes)) })
              }
            }
          }
        }
        PreferenceSectionHeader(title = stringResource(R.string.hud_section_corners))
        PreferenceCard {
          Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HudCorner.all.forEach { c ->
              val dx by hud.cornerOffsetX[c].collectAsState()
              val dy by hud.cornerOffsetY[c].collectAsState()
              Text(HudCorner.arrows[c], style = MaterialTheme.typography.titleMedium)
              HudSlider(stringResource(R.string.hud_offset_x), "$dx dp", dx, 0..48, hud.cornerOffsetX[c])
              HudSlider(stringResource(R.string.hud_offset_y), "$dy dp", dy, 0..48, hud.cornerOffsetY[c])
            }
          }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = { hud.resetAll() }) { Text(stringResource(R.string.generic_reset)) }
        }
      }
    }
  }
}

@Composable
private fun HudSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).let { it },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
    Switch(checked = checked, onCheckedChange = onChange)
  }
}

@Composable
private fun HudSlider(label: String, valueText: String, value: Int, range: IntRange, pref: Preference<Int>) {
  Column {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.bodyMedium)
      Text(valueText, style = MaterialTheme.typography.bodyMedium)
    }
    Slider(
      value = value.toFloat(),
      onValueChange = { pref.set(it.toInt()) },
      valueRange = range.first.toFloat()..range.last.toFloat(),
    )
  }
}

@Composable
private fun HudColorRow(label: String, selected: Int, onSelect: (Int) -> Unit) {
  Column {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      HudColors.forEach { c ->
        Box(
          Modifier
            .size(26.dp)
            .background(Color(c), CircleShape)
            .border(if (c == selected) 3.dp else 1.dp, if (c == selected) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
            .clickable { onSelect(c) },
        )
      }
    }
  }
}
