package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.HudCorner
import app.marlboroadvance.mpvex.preferences.HudFont
import app.marlboroadvance.mpvex.preferences.HudItem
import app.marlboroadvance.mpvex.preferences.HudPreferences
import app.marlboroadvance.mpvex.preferences.HudTime
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.player.controls.components.HudCapsules
import app.marlboroadvance.mpvex.ui.player.controls.components.HudTimes
import app.marlboroadvance.mpvex.ui.player.controls.components.HudValues
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private val HudColors = listOf(
  0xFFFFFFFF, 0xFF4ADE80, 0xFF6EE7B7, 0xFF5CE1E6, 0xFF448AFF, 0xFFC4B5FD, 0xFFE040FB, 0xFFFF5252, 0xFFFFA94D, 0xFFFFEB3B,
  0xFF000000, 0xFF0B1220,
).map { it.toInt() }

private const val PAGE_TIME = "time"
private const val PAGE_ITEMS = "items"
private const val PAGE_STYLE = "style"
private const val PAGE_CORNERS = "corners"

/** Sample values for the settings opened outside the player. */
private val SampleTimes = HudTimes(position = 2487f, duration = 6312f, speed = 1.5f)
private val SampleValues = HudValues(clock = "21:37", batteryPercent = 76, downloadMbps = 8.4, times = SampleTimes)

/** The preview is smaller than the real screen, so the texts in it are enlarged to stay readable. */
private const val PREVIEW_ZOOM = 1.6f

@Serializable
object HudPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val pages = remember { SettingsPages() }

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = hudTitle(pages),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = { if (pages.isRoot) backstack.removeLastOrNull() else pages.back() }) {
              Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          },
        )
      },
    ) { padding ->
      HudSettings(pages, Modifier.fillMaxSize().padding(padding))
    }
  }
}

/** Title of the open settings page. */
@Composable
fun hudTitle(pages: SettingsPages): String = stringResource(
  when (pages.current) {
    PAGE_TIME -> R.string.hud_time_title
    PAGE_ITEMS -> R.string.hud_items_title
    PAGE_STYLE -> R.string.hud_section_style
    PAGE_CORNERS -> R.string.hud_corners_title
    else -> R.string.pref_hud_title
  },
)

/** All HUD settings. In the player [liveTimes] replaces the samples and the HUD on the video is the preview. */
@Composable
fun HudSettings(pages: SettingsPages, modifier: Modifier = Modifier, liveTimes: HudTimes? = null) {
  val hud = koinInject<HudPreferences>()
  PagedSettings(
    pages = pages,
    modifier = modifier,
    preview = if (liveTimes == null) ({ HudPreview(hud) }) else null,
  ) {
    when (pages.current) {
      PAGE_TIME -> TimePage(hud, liveTimes ?: SampleTimes)
      PAGE_ITEMS -> ItemsPage(hud, pages)
      PAGE_STYLE -> StylePage(hud, pages)
      PAGE_CORNERS -> CornersPage(hud)
      else -> HudFolders(hud, pages)
    }
  }
}

@Composable
private fun HudPreview(hud: HudPreferences) {
  val screen = landscapeScreenDp()
  val enabled by hud.enabled.collectAsState()
  BoxWithConstraints(Modifier.filmPreview(screen)) {
    val density = LocalDensity.current
    val scale = maxWidth.value / screen.width * PREVIEW_ZOOM
    if (enabled) {
      CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
        HudCapsules(hud, SampleValues, Modifier.fillMaxSize())
      }
    }
  }
}

@Composable
private fun HudFolders(hud: HudPreferences, pages: SettingsPages) {
  val enabled by hud.enabled.collectAsState()
  val times = HudTime.parse(hud.times.collectAsState().value).flatten()
  val items = HudItem.entries.filter { it != HudItem.TIME && hud.items.getValue(it).enabled.collectAsState().value }
  val bgOpacity by hud.bgOpacityPercent.collectAsState()
  val textOpacity by hud.textOpacityPercent.collectAsState()

  SettingsCard {
    Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
      CbSwitchRow(stringResource(R.string.hud_enabled), null, enabled, hud.enabled::set)
    }
  }
  FolderRow(
    Icons.Outlined.Timelapse,
    stringResource(R.string.hud_time_title),
    times.map { stringResource(it.shortLabelRes) }.joinToString(", ").ifEmpty { stringResource(R.string.hud_nothing_shown) },
  ) { pages.open(PAGE_TIME) }
  FolderRow(
    Icons.Outlined.Widgets,
    stringResource(R.string.hud_items_title),
    items.map { stringResource(it.labelRes) }.joinToString(", ").ifEmpty { stringResource(R.string.hud_nothing_shown) },
  ) { pages.open(PAGE_ITEMS) }
  FolderRow(Icons.Outlined.Palette, stringResource(R.string.hud_section_style), stringResource(R.string.hud_opacity_summary, bgOpacity, textOpacity)) {
    pages.open(PAGE_STYLE)
  }
  FolderRow(Icons.Outlined.OpenWith, stringResource(R.string.hud_corners_title), stringResource(R.string.hud_corners_summary)) {
    pages.open(PAGE_CORNERS)
  }
  OutlinedButton(onClick = { hud.resetAll() }) { Text(stringResource(R.string.generic_reset)) }
}

/** Which times are shown, their row, order from left to right and colors. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimePage(hud: HudPreferences, values: HudTimes) {
  val rows = HudTime.parse(hud.times.collectAsState().value)
  val times = rows.flatten()
  var chosen by remember { mutableStateOf(HudTime.ELAPSED) }
  val selected = chosen.takeIf { it in times } ?: times.firstOrNull()
  fun save(new: List<List<HudTime>>) = hud.times.set(HudTime.encode(new))

  SettingsLabel(stringResource(R.string.hud_time_order))
  if (selected == null) {
    SettingsNote(stringResource(R.string.hud_time_empty))
  } else {
    rows.filter { it.isNotEmpty() }.forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        row.forEach { time -> TimeTile(hud, time, values, selected = time == selected, onClick = { chosen = time }) }
      }
    }
    val rowIndex = rows.indexOfFirst { selected in it }
    val row = rows[rowIndex]
    val index = row.indexOf(selected)
    fun move(by: Int) = save(rows.map { r -> if (r === row) r.toMutableList().apply { add(index + by, removeAt(index)) } else r })
    fun changeRow() = save(rows.mapIndexed { i, r -> if (i == rowIndex) r - selected else r + selected })
    SettingsCard {
      Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(selected.labelRes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
          OutlinedIconButton(onClick = { move(-1) }, enabled = index > 0) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.cb_move_btn_left))
          }
          OutlinedIconButton(onClick = { move(1) }, enabled = index < row.lastIndex) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.cb_move_btn_right))
          }
          OutlinedButton(onClick = { changeRow() }) {
            Text(stringResource(if (rowIndex == 0) R.string.hud_time_to_second_row else R.string.hud_time_to_first_row))
          }
          OutlinedButton(
            onClick = {
              val rest = times - selected
              rest.getOrNull(times.indexOf(selected).coerceAtMost(rest.lastIndex))?.let { chosen = it }
              save(rows.map { it - selected })
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          ) { Text(stringResource(R.string.cb_ready_remove)) }
        }
        val pref = hud.timeColors.getValue(selected)
        val color by pref.collectAsState()
        HudColorRow(stringResource(R.string.hud_color), color, pref::set)
        if (selected == HudTime.REMAINING_AT_SPEED && HudTime.REMAINING in times) SettingsNote(stringResource(R.string.hud_time_at_speed_note))
      }
    }
  }

  val missing = HudTime.entries - times.toSet()
  if (missing.isNotEmpty()) {
    SettingsLabel(stringResource(R.string.cb_ready_add))
    missing.forEach { time ->
      SettingsCard {
        Row(
          Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(Modifier.weight(1f)) {
            Text(stringResource(time.labelRes), style = MaterialTheme.typography.titleSmall)
            values.text(time)?.let { SettingsNote(it) }
          }
          Button(
            onClick = {
              chosen = time
              save(listOf(rows[0] + time) + rows.drop(1))
            },
          ) { Text(stringResource(R.string.cb_ready_add)) }
        }
      }
    }
  }

  SettingsLabel(stringResource(R.string.hud_time_shared))
  SettingsCard {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { CornerAndScale(hud, HudItem.TIME) }
  }
}

/** One time the way it looks in the HUD; tapping it selects it for editing. */
@Composable
private fun RowScope.TimeTile(hud: HudPreferences, time: HudTime, values: HudTimes, selected: Boolean, onClick: () -> Unit) {
  val color by hud.timeColors.getValue(time).collectAsState()
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = Color(0xFF0B1220),
    border = BorderStroke(
      if (selected) 2.dp else 1.dp,
      if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier.weight(1f),
  ) {
    Column(Modifier.padding(horizontal = 2.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        values.text(time) ?: "–",
        color = Color(color),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
      )
      Text(
        stringResource(time.shortLabelRes),
        color = Color.White.copy(alpha = 0.75f),
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun CornerAndScale(hud: HudPreferences, item: HudItem) {
  val prefs = hud.items.getValue(item)
  val corner by prefs.corner.collectAsState()
  val scale by prefs.scalePercent.collectAsState()
  Text(stringResource(R.string.hud_corner), style = MaterialTheme.typography.bodyMedium)
  CornerChips(corner, prefs.corner::set)
  CbSliderRow(stringResource(R.string.hud_scale), "$scale%", scale, 50..250, prefs.scalePercent::set)
}

@Composable
private fun CornerChips(selected: Int, onSelect: (Int) -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    HudCorner.all.forEach { c ->
      FilterChip(selected = selected == c, onClick = { onSelect(c) }, label = { Text(HudCorner.arrows[c]) })
    }
  }
}

@Composable
private fun ItemsPage(hud: HudPreferences, pages: SettingsPages) {
  HudItem.entries.filter { it != HudItem.TIME }.forEach { item ->
    val prefs = hud.items.getValue(item)
    val enabled by prefs.enabled.collectAsState()
    val corner by prefs.corner.collectAsState()
    val scale by prefs.scalePercent.collectAsState()
    val color by prefs.color.collectAsState()
    SettingsGroup(
      pages,
      item.key,
      when (item) {
        HudItem.BATTERY -> Icons.Outlined.BatteryFull
        HudItem.SPEED -> Icons.Outlined.Speed
        HudItem.DOWNLOAD -> Icons.Outlined.Download
        else -> Icons.Outlined.Schedule
      },
      stringResource(item.labelRes),
      if (enabled) stringResource(R.string.hud_item_summary, HudCorner.arrows.getOrElse(corner) { "" }, scale) else stringResource(R.string.hud_item_hidden),
    ) {
      CbSwitchRow(stringResource(R.string.hud_item_show), null, enabled, prefs.enabled::set)
      if (enabled) {
        CornerAndScale(hud, item)
        // The clock is always white
        if (item != HudItem.CLOCK) HudColorRow(stringResource(R.string.hud_color), color, prefs.color::set)
      }
    }
  }
}

@Composable
private fun StylePage(hud: HudPreferences, pages: SettingsPages) {
  val bgColor by hud.bgColor.collectAsState()
  val bgOpacity by hud.bgOpacityPercent.collectAsState()
  val spacing by hud.spacingDp.collectAsState()
  val bold by hud.bold.collectAsState()
  val textOpacity by hud.textOpacityPercent.collectAsState()
  val outlineWidth by hud.outlineWidthDp.collectAsState()
  val outlineColor by hud.outlineColor.collectAsState()
  val font by hud.font.collectAsState()

  SettingsCard {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(stringResource(R.string.hud_group_opacity), style = MaterialTheme.typography.titleMedium)
      CbSliderRow(stringResource(R.string.hud_bg_opacity), "$bgOpacity%", bgOpacity, 0..100, hud.bgOpacityPercent::set)
      CbSliderRow(stringResource(R.string.hud_text_opacity), "$textOpacity%", textOpacity, 10..100, hud.textOpacityPercent::set)
      SettingsNote(stringResource(R.string.hud_opacity_note))
    }
  }
  SettingsGroup(
    pages, "bg", Icons.Outlined.FormatColorFill, stringResource(R.string.hud_group_bg), stringResource(R.string.hud_bg_summary),
  ) {
    HudColorRow(stringResource(R.string.hud_bg_color), bgColor, hud.bgColor::set)
    CbSliderRow(stringResource(R.string.hud_spacing), "$spacing dp", spacing, 0..24, hud.spacingDp::set)
  }
  SettingsGroup(
    pages,
    "text",
    Icons.Outlined.TextFields,
    stringResource(R.string.hud_group_text),
    stringResource(R.string.hud_text_summary, stringResource(HudFont.entries.getOrElse(font) { HudFont.DEFAULT }.labelRes).lowercase()),
  ) {
    Text(stringResource(R.string.hud_font), style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      HudFont.entries.forEach { f ->
        FilterChip(selected = font == f.ordinal, onClick = { hud.font.set(f.ordinal) }, label = { Text(stringResource(f.labelRes)) })
      }
    }
    CbSwitchRow(stringResource(R.string.hud_bold), null, bold, hud.bold::set)
  }
  SettingsGroup(
    pages,
    "outline",
    Icons.Outlined.BorderColor,
    stringResource(R.string.hud_group_outline),
    if (outlineWidth == 0) stringResource(R.string.cb_auto_hide_off) else "$outlineWidth dp",
  ) {
    CbSliderRow(stringResource(R.string.hud_outline_width), "$outlineWidth dp", outlineWidth, 0..4, hud.outlineWidthDp::set)
    HudColorRow(stringResource(R.string.hud_outline_color), outlineColor, hud.outlineColor::set)
  }
}

@Composable
private fun CornersPage(hud: HudPreferences) {
  var corner by remember { mutableStateOf(HudCorner.TOP_LEFT) }
  val dx by hud.cornerOffsetX[corner].collectAsState()
  val dy by hud.cornerOffsetY[corner].collectAsState()
  SettingsNote(stringResource(R.string.hud_corners_note))
  SettingsCard {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(stringResource(R.string.hud_corner), style = MaterialTheme.typography.bodyMedium)
      CornerChips(corner) { corner = it }
      CbSliderRow(stringResource(R.string.hud_offset_x), "$dx dp", dx, 0..48, hud.cornerOffsetX[corner]::set)
      CbSliderRow(stringResource(R.string.hud_offset_y), "$dy dp", dy, 0..48, hud.cornerOffsetY[corner]::set)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HudColorRow(label: String, selected: Int, onSelect: (Int) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      HudColors.forEach { c ->
        Box(
          Modifier
            .size(36.dp)
            .background(Color(c), CircleShape)
            .border(if (c == selected) 3.dp else 1.dp, if (c == selected) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
            .clickable { onSelect(c) },
        )
      }
    }
  }
}
