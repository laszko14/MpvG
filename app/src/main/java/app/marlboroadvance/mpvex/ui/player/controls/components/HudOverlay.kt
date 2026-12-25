package app.marlboroadvance.mpvex.ui.player.controls.components

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.preferences.HudCorner
import app.marlboroadvance.mpvex.preferences.HudFont
import app.marlboroadvance.mpvex.preferences.HudItem
import app.marlboroadvance.mpvex.preferences.HudPreferences
import app.marlboroadvance.mpvex.preferences.HudTime
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import java.util.Date
import java.util.Locale

/**
 * Corner HUD: semi-transparent capsules with the clock, battery, playback speed, download speed
 * of the stream and the chosen times of the video. Always visible (does not hide with the controls) and
 * not touchable, so it never blocks gestures. Items sharing a corner share one capsule.
 */
@Composable
fun HudOverlay(
  position: Float,
  duration: Float,
  speed: Float,
  controlsVisible: Boolean,
  isPortrait: Boolean,
  modifier: Modifier = Modifier,
) {
  val hud = koinInject<HudPreferences>()
  val player = koinInject<PlayerPreferences>()
  val hudEnabled by hud.enabled.collectAsState()
  if (!hudEnabled) return

  val context = LocalContext.current
  val miniBarEnabled by player.miniBarEnabled.collectAsState()
  val miniBarMargin by player.miniBarBottomMargin.collectAsState()
  val miniBarThickness by player.miniBarThickness.collectAsState()

  // Clock, battery, download speed: light polling, only while the HUD is composed
  var clockText by remember { mutableStateOf("") }
  var batteryPercent by remember { mutableStateOf(-1) }
  var downloadMbps by remember { mutableStateOf<Double?>(null) }
  LaunchedEffect(Unit) {
    val timeFormat = android.text.format.DateFormat.getTimeFormat(context)
    var tick = 0
    while (true) {
      downloadMbps = readDownloadMbps()
      if (tick % 5 == 0) {
        clockText = timeFormat.format(Date())
        readBattery(context)?.let { batteryPercent = it }
      }
      tick++
      delay(1000)
    }
  }

  val topShift by animateDpAsState(if (controlsVisible) 56.dp else 0.dp, label = "hudTop")
  val bottomShift by animateDpAsState(
    if (controlsVisible) (if (isPortrait) 150.dp else 96.dp) else 0.dp,
    label = "hudBottom",
  )
  val miniBarSpace = if (miniBarEnabled) (miniBarMargin + miniBarThickness).dp else 0.dp

  // Only the vertical insets (status/navigation bar, top/bottom cutout) are respected. Side insets
  // (camera cutout, navigation bar in landscape) are ignored so the left and right margins are
  // symmetric and depend only on the corner adjustment in the settings.
  HudCapsules(
    hud = hud,
    values = HudValues(clockText, batteryPercent, downloadMbps, HudTimes(position, duration, speed)),
    topShift = topShift,
    bottomShift = bottomShift + miniBarSpace,
    modifier = modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)),
  )
}

/** Position, length (seconds) and speed the shown times are computed from. */
data class HudTimes(val position: Float, val duration: Float, val speed: Float) {
  /** Text of [time], or null while the length of the video is unknown. */
  fun text(time: HudTime): String? {
    if (time == HudTime.ELAPSED) return formatHudTime(position)
    if (duration <= 0f) return null
    val remaining = (duration - position).coerceAtLeast(0f)
    return when (time) {
      HudTime.LENGTH -> formatHudTime(duration)
      HudTime.REMAINING -> "\u2212" + formatHudTime(remaining)
      else -> "\u2212" + formatHudTime(if (speed > 0f) remaining / speed else remaining)
    }
  }

  /** Texts to show, row by row, without empty rows. At 1x the time left at the current speed only repeats the plain one. */
  fun visible(rows: List<List<HudTime>>): List<List<Pair<HudTime, String>>> {
    val repeated = rows.any { HudTime.REMAINING in it } && kotlin.math.abs(speed - 1f) <= 0.01f
    return rows
      .map { row -> row.filterNot { it == HudTime.REMAINING_AT_SPEED && repeated }.mapNotNull { t -> text(t)?.let { t to it } } }
      .filter { it.isNotEmpty() }
  }
}

/** Everything the HUD shows; empty clock, negative battery and null download are left out. */
data class HudValues(val clock: String, val batteryPercent: Int, val downloadMbps: Double?, val times: HudTimes)

/** The capsules themselves, also used by the preview in the settings. */
@Composable
fun HudCapsules(
  hud: HudPreferences,
  values: HudValues,
  modifier: Modifier = Modifier,
  topShift: Dp = 0.dp,
  bottomShift: Dp = 0.dp,
) {
  val bgColor by hud.bgColor.collectAsState()
  val bgOpacity by hud.bgOpacityPercent.collectAsState()
  val spacing by hud.spacingDp.collectAsState()
  val bold by hud.bold.collectAsState()
  val textOpacity by hud.textOpacityPercent.collectAsState()
  val outlineWidth by hud.outlineWidthDp.collectAsState()
  val outlineColor by hud.outlineColor.collectAsState()
  val fontIndex by hud.font.collectAsState()
  val offsetsX = hud.cornerOffsetX.map { it.collectAsState().value }
  val offsetsY = hud.cornerOffsetY.map { it.collectAsState().value }
  val timeOrder by hud.times.collectAsState()
  val timeColors = hud.timeColors.mapValues { it.value.collectAsState().value }
  val timeRows = values.times.visible(HudTime.parse(timeOrder))

  // Read the preferences as state so changes in the settings apply at once
  val corners = hud.items.mapValues { it.value.corner.collectAsState().value }
  val scales = hud.items.mapValues { it.value.scalePercent.collectAsState().value }
  val colors = hud.items.mapValues { it.value.color.collectAsState().value }
  val enabledStates = hud.items.mapValues { it.value.enabled.collectAsState().value }
  val shown = HudItem.entries.filter { item ->
    when (item) {
      HudItem.CLOCK -> enabledStates.getValue(item) && values.clock.isNotEmpty()
      HudItem.BATTERY -> enabledStates.getValue(item) && values.batteryPercent >= 0
      HudItem.DOWNLOAD -> enabledStates.getValue(item) && values.downloadMbps != null
      HudItem.SPEED -> enabledStates.getValue(item)
      HudItem.TIME -> timeRows.isNotEmpty()
    }
  }

  val family = when (HudFont.entries.getOrElse(fontIndex) { HudFont.DEFAULT }) {
    HudFont.DEFAULT -> FontFamily.Default
    HudFont.SANS -> FontFamily.SansSerif
    HudFont.SERIF -> FontFamily.Serif
    HudFont.MONO -> FontFamily.Monospace
  }
  val textAlpha = textOpacity.coerceIn(10, 100) / 100f

  Box(modifier = modifier) {
    HudCorner.all.forEach { corner ->
      val itemsHere = shown.filter { corners.getValue(it) == corner }
      if (itemsHere.isEmpty()) return@forEach
      val top = corner == HudCorner.TOP_LEFT || corner == HudCorner.TOP_RIGHT
      val left = corner == HudCorner.TOP_LEFT || corner == HudCorner.BOTTOM_LEFT
      val align = when (corner) {
        HudCorner.TOP_LEFT -> Alignment.TopStart
        HudCorner.TOP_RIGHT -> Alignment.TopEnd
        HudCorner.BOTTOM_LEFT -> Alignment.BottomStart
        else -> Alignment.BottomEnd
      }
      val edge = spacing.dp
      Row(
        modifier = Modifier
          .align(align)
          .padding(
            start = edge + if (left) offsetsX[corner].dp else 0.dp,
            end = edge + if (left) 0.dp else offsetsX[corner].dp,
            top = edge + if (top) topShift + offsetsY[corner].dp else 0.dp,
            bottom = edge + if (top) 0.dp else bottomShift + offsetsY[corner].dp,
          )
          .background(Color(bgColor).copy(alpha = bgOpacity.coerceIn(0, 100) / 100f), RoundedCornerShape(14.dp))
          .padding(horizontal = (edge + 4.dp), vertical = (edge / 2 + 2.dp)),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        itemsHere.forEach { item ->
          val size = (14f * scales.getValue(item).coerceIn(50, 250) / 100f).sp
          val color = Color(colors.getValue(item)).copy(alpha = textAlpha)
          val white = Color.White.copy(alpha = textAlpha)
          when (item) {
            HudItem.CLOCK -> HudText(values.clock, white, size, bold, family, outlineWidth, outlineColor)
            HudItem.BATTERY -> HudText(
              "${values.batteryPercent}%",
              color, size, bold, family, outlineWidth, outlineColor,
            )
            HudItem.SPEED -> HudText(formatSpeed(values.times.speed), color, size, bold, family, outlineWidth, outlineColor)
            HudItem.DOWNLOAD -> HudText(
              String.format(Locale.US, "%.1f Mb/s", values.downloadMbps ?: 0.0),
              color, size, bold, family, outlineWidth, outlineColor,
            )
            HudItem.TIME -> TimeGrid(timeRows, alignLeft = left) { time, text ->
              val timeColor = time?.let { Color(timeColors.getValue(it)).copy(alpha = textAlpha) } ?: Color.Transparent
              HudText(text, timeColor, size, bold, family, outlineWidth, outlineColor)
            }
          }
        }
      }
    }
  }
}

/**
 * Times in even columns, each aligned to its right edge. A shorter row fills the columns nearest to the screen edge;
 * [cell] gets a null time for an empty place, so that both rows keep their height.
 */
@Composable
private fun TimeGrid(rows: List<List<Pair<HudTime, String>>>, alignLeft: Boolean, cell: @Composable (HudTime?, String) -> Unit) {
  val columns = rows.maxOfOrNull { it.size } ?: 0
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    repeat(columns) { column ->
      Column(horizontalAlignment = Alignment.End) {
        rows.forEach { row ->
          val entry = row.getOrNull(if (alignLeft) column else column - (columns - row.size))
          cell(entry?.first, entry?.second ?: " ")
        }
      }
    }
  }
}

@Composable
private fun HudText(
  text: String,
  color: Color,
  size: androidx.compose.ui.unit.TextUnit,
  bold: Boolean,
  family: FontFamily,
  outlineWidthDp: Int,
  outlineColor: Int,
) {
  val weight = if (bold) FontWeight.Bold else FontWeight.Normal
  val density = LocalDensity.current
  Box {
    if (outlineWidthDp > 0) {
      Text(
        text = text,
        style = TextStyle(
          color = Color(outlineColor).copy(alpha = color.alpha),
          fontSize = size,
          fontWeight = weight,
          fontFamily = family,
          drawStyle = Stroke(width = with(density) { (outlineWidthDp * 2).dp.toPx() }, join = StrokeJoin.Round),
        ),
        maxLines = 1,
        softWrap = false,
      )
    }
    Text(
      text = text,
      style = TextStyle(color = color, fontSize = size, fontWeight = weight, fontFamily = family),
      maxLines = 1,
      softWrap = false,
    )
  }
}

/** Stream download rate (Mb/s) from mpv, or null when the current file is not a network stream. */
private fun readDownloadMbps(): Double? = runCatching {
  val path = MPVLib.getPropertyString("path") ?: return@runCatching null
  val isNetwork = path.startsWith("http://") || path.startsWith("https://") ||
    path.startsWith("rtmp") || path.startsWith("rtsp") || path.startsWith("ftp")
  if (!isNetwork) return@runCatching null
  val bytesPerSecond = (MPVLib.getPropertyInt("cache-speed") ?: 0).coerceAtLeast(0)
  bytesPerSecond * 8.0 / 1_000_000.0
}.getOrNull()

private fun readBattery(context: Context): Int? {
  val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
  val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
  val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
  if (level < 0 || scale <= 0) return null
  return level * 100 / scale
}

private fun formatSpeed(speed: Float): String =
  String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.') + "\u00D7"

/** Without leading zeros: 0:07, 41:27, 1:45:12. */
private fun formatHudTime(seconds: Float): String {
  val total = seconds.toInt().coerceAtLeast(0)
  val h = total / 3600
  val m = (total % 3600) / 60
  val s = total % 60
  return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}
