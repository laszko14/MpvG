package app.marlboroadvance.mpvex.ui.player.controls.components

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.preferences.HudCorner
import app.marlboroadvance.mpvex.preferences.HudFont
import app.marlboroadvance.mpvex.preferences.HudItem
import app.marlboroadvance.mpvex.preferences.HudPreferences
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import java.util.Date
import java.util.Locale

/**
 * Corner HUD: semi-transparent capsules with the clock, battery, playback speed, download speed
 * of the stream, the time remaining and the elapsed time. Always visible (does not hide with the controls) and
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
  val bgColor by hud.bgColor.collectAsState()
  val bgOpacity by hud.bgOpacityPercent.collectAsState()
  val spacing by hud.spacingDp.collectAsState()
  val elapsedSeconds by hud.elapsedSeconds.collectAsState()
  val bold by hud.bold.collectAsState()
  val contrast by hud.contrastPercent.collectAsState()
  val outlineWidth by hud.outlineWidthDp.collectAsState()
  val outlineColor by hud.outlineColor.collectAsState()
  val fontIndex by hud.font.collectAsState()
  val offsetsX = hud.cornerOffsetX.map { it.collectAsState().value }
  val offsetsY = hud.cornerOffsetY.map { it.collectAsState().value }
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

  val itemPrefs = hud.items
  val shown = HudItem.entries.filter { item ->
    val p = itemPrefs.getValue(item)
    if (!p.enabled.get()) return@filter false
    when (item) {
      HudItem.CLOCK -> clockText.isNotEmpty()
      HudItem.BATTERY -> batteryPercent >= 0
      HudItem.DOWNLOAD -> downloadMbps != null
      HudItem.REMAINING -> duration > 0f
      HudItem.ELAPSED -> true
      HudItem.SPEED -> true
    }
  }
  // Read the preferences as state so changes in the settings apply at once
  val corners = HudItem.entries.associateWith { itemPrefs.getValue(it).corner.collectAsState().value }
  val scales = HudItem.entries.associateWith { itemPrefs.getValue(it).scalePercent.collectAsState().value }
  val colors = HudItem.entries.associateWith { itemPrefs.getValue(it).color.collectAsState().value }
  val enabledStates = HudItem.entries.associateWith { itemPrefs.getValue(it).enabled.collectAsState().value }

  val topShift by animateDpAsState(if (controlsVisible) 56.dp else 0.dp, label = "hudTop")
  val bottomShift by animateDpAsState(
    if (controlsVisible) (if (isPortrait) 150.dp else 96.dp) else 0.dp,
    label = "hudBottom",
  )
  val miniBarSpace = if (miniBarEnabled) (miniBarMargin + miniBarThickness).dp else 0.dp
  val family = when (HudFont.entries.getOrElse(fontIndex) { HudFont.DEFAULT }) {
    HudFont.DEFAULT -> FontFamily.Default
    HudFont.SANS -> FontFamily.SansSerif
    HudFont.SERIF -> FontFamily.Serif
    HudFont.MONO -> FontFamily.Monospace
  }
  val textAlpha = contrast.coerceIn(40, 100) / 100f

  // Only the vertical insets (status/navigation bar, top/bottom cutout) are respected. Side insets
  // (camera cutout, navigation bar in landscape) are ignored so the left and right margins are
  // symmetric and depend only on the corner adjustment in the settings.
  Box(modifier = modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))) {
    HudCorner.all.forEach { corner ->
      val itemsHere = shown.filter { corners.getValue(it) == corner && enabledStates.getValue(it) }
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
            bottom = edge + if (top) 0.dp else bottomShift + miniBarSpace + offsetsY[corner].dp,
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
            HudItem.CLOCK -> HudText(clockText, white, size, bold, family, outlineWidth, outlineColor)
            HudItem.BATTERY -> HudText(
              "$batteryPercent%",
              color, size, bold, family, outlineWidth, outlineColor,
            )
            HudItem.SPEED -> HudText(formatSpeed(speed), color, size, bold, family, outlineWidth, outlineColor)
            HudItem.DOWNLOAD -> HudText(
              String.format(Locale.US, "%.1f Mb/s", downloadMbps ?: 0.0),
              color, size, bold, family, outlineWidth, outlineColor,
            )
            HudItem.ELAPSED -> HudText(formatElapsed(position, elapsedSeconds), color, size, bold, family, outlineWidth, outlineColor)
            HudItem.REMAINING -> {
              val remaining = (duration - position).coerceAtLeast(0f)
              HudText("\u2212" + formatClock(remaining), white, size, bold, family, outlineWidth, outlineColor)
              if (speed > 0f && kotlin.math.abs(speed - 1f) > 0.01f) {
                HudText("\u2212" + formatClock(remaining / speed), color, size, bold, family, outlineWidth, outlineColor)
              }
            }
          }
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
          color = Color(outlineColor),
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

private fun formatClock(seconds: Float): String {
  val total = seconds.toInt().coerceAtLeast(0)
  val h = total / 3600
  val m = (total % 3600) / 60
  val s = total % 60
  return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
}

/** Elapsed playback time without seconds: H:MM (e.g. 0:21, 1:05), or H:MM:SS when seconds are enabled. */
private fun formatElapsed(seconds: Float, withSeconds: Boolean): String {
  val total = seconds.toInt().coerceAtLeast(0)
  if (withSeconds) return String.format(Locale.US, "%d:%02d:%02d", total / 3600, (total % 3600) / 60, total % 60)
  return String.format(Locale.US, "%d:%02d", total / 3600, (total % 3600) / 60)
}
