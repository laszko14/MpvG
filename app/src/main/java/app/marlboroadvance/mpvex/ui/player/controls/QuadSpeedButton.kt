package app.marlboroadvance.mpvex.ui.player.controls

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.ui.preferences.CB_QUAD_GAP
import app.marlboroadvance.mpvex.ui.preferences.CB_QUAD_HEIGHT
import app.marlboroadvance.mpvex.ui.preferences.CB_QUAD_LABEL
import app.marlboroadvance.mpvex.ui.preferences.CustomButton
import app.marlboroadvance.mpvex.ui.preferences.PILL_LONG_DEFAULT
import app.marlboroadvance.mpvex.ui.preferences.pillFields
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_SPEED = 1f
private const val MAX_SPEED = 4f
private const val STEPS_PER_UNIT = 4

private const val LONG_PRESS_MS = 350L
private const val SLIDE_SLOP_DP = 8f
private const val SLIDE_STEP_DP = 28f
private const val SCREEN_MARGIN_DP = 14f
private const val CLOSE_AFTER_SLIDE_MS = 250L
private const val CLOSE_AFTER_PICK_MS = 700L
private const val CLOSE_IDLE_MS = 4000L

const val SPEED_BAR_HEIGHT_DP = 64f
const val SPEED_BAR_MAX_WIDTH_DP = 520f
private const val SPEED_BAR_INSET_DP = 14f

private val DefaultAccent = Color(0xFF1ED760)

private fun snapSpeed(value: Float): Float =
    ((value * STEPS_PER_UNIT).roundToInt() / STEPS_PER_UNIT.toFloat()).coerceIn(MIN_SPEED, MAX_SPEED)

private fun accentOf(button: CustomButton) = if (button.arrowColor != 0) Color(button.arrowColor) else DefaultAccent

// 1,25 jest na przycisku skrócone do 1,2, żeby zajmowało mniej miejsca
fun speedFieldLabel(speed: Float): String = formatGestureNumber(if (speed == 1.25f) 1.2f else speed)

/** Wymiary poczwórnego przycisku w dp. */
private class QuadMetrics(button: CustomButton) {
    val height = button.heightDp.coerceIn(CB_QUAD_HEIGHT).toFloat()
    val pad = maxOf(1.5f, height * 0.08f)
    val fontDp = minOf(button.labelDp.coerceIn(CB_QUAD_LABEL).toFloat(), (height - 2 * pad) * 0.95f)
    val labels = button.pillFields.map { f -> f.label.ifBlank { speedFieldLabel(f.value) + if (fontDp < MIN_LABEL_DP) "" else "x" } }
    private val gap = button.gapDp.coerceIn(CB_QUAD_GAP).toFloat()

    /** Dodatkowe miejsce na zaokrąglenie z obu stron. */
    val end = maxOf(0f, height * 0.28f - gap / 2f)
    val fields = labels.mapIndexed { i, label ->
        pillTextWidthEm(label) * fontDp + gap + if (i == 0 || i == labels.lastIndex) end else 0f
    }
    val width = fields.sum()

    fun fieldAt(x: Float): Int {
        var edge = 0f
        fields.forEachIndexed { i, w ->
            edge += w
            if (x < edge) return i
        }
        return fields.lastIndex
    }
}

fun quadSizeDp(button: CustomButton): Size = QuadMetrics(button).let { Size(it.width, it.height) }

/** Otwarty pasek prędkości. */
class SpeedBarState {
    class CloseTimer(val delayMs: Long)

    var id by mutableStateOf<String?>(null)
        private set
    var value by mutableFloatStateOf(MIN_SPEED)

    /** null = palec jest na przycisku albo na pasku. */
    var timer by mutableStateOf<CloseTimer?>(null)
        private set

    fun open(buttonId: String, speed: Float) {
        id = buttonId
        value = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        timer = null
    }

    fun hold() {
        timer = null
    }

    fun closeAfter(delayMs: Long) {
        timer = CloseTimer(delayMs)
    }

    fun close() {
        id = null
        timer = null
    }
}

@Composable
fun rememberSpeedBarState(): SpeedBarState {
    val bar = remember { SpeedBarState() }
    val timer = bar.timer
    LaunchedEffect(timer) {
        if (timer != null) {
            delay(timer.delayMs)
            bar.close()
        }
    }
    return bar
}

private class QuadInputContext(
    val button: CustomButton,
    val start: Float,
    val areaX: Float,
    val widthPx: Float,
    val speed: Float,
    val onChoose: (Float, Boolean) -> Unit,
    val onFieldLongPress: (Int) -> Unit,
)

/**
 * Dotyk poczwórnego przycisku: dotknięcie pola ustawia prędkość, przytrzymanie robi to, co wybrano dla pola
 * ([onFieldLongPress]), a domyślnie otwiera pasek; ruch w bok
 * bez odrywania palca zmienia ją co 0,25. [start] = lewa krawędź przycisku w obszarze dotyku, [areaX] = położenie
 * obszaru na ekranie szerokości [widthPx] (px). [onChoose] dostaje prędkość i informację, czy pokazać komunikat.
 */
@Composable
fun Modifier.quadSpeedInput(
    button: CustomButton,
    start: Float,
    areaX: Float,
    widthPx: Float,
    bar: SpeedBarState,
    flash: TripleFlash,
    speed: Float,
    onChoose: (Float, Boolean) -> Unit,
    onFieldLongPress: (Int) -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(QuadInputContext(button, start, areaX, widthPx, speed, onChoose, onFieldLongPress))
    return this.pointerInput(button.id) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            val field = QuadMetrics(current.button).fieldAt((down.position.x - current.start) / density)
            flash.press(field)
            bar.hold()

            var last = down.position
            var holding = false
            var ownAction = false
            var moved = false
            var finished = false
            var fromX = 0f
            var fromSpeed = MIN_SPEED
            val longPressAt = SystemClock.uptimeMillis() + LONG_PRESS_MS

            fun slide() {
                val dx = last.x - fromX
                if (!moved && abs(dx) < SLIDE_SLOP_DP.dp.toPx()) return
                moved = true
                // Krok zależy od miejsca do krawędzi ekranu, żeby z każdego pola dało się dojść do 1x i do 4x
                val x = current.areaX + fromX
                val steps = (if (dx > 0) MAX_SPEED - fromSpeed else fromSpeed - MIN_SPEED) * STEPS_PER_UNIT
                val room = (if (dx > 0) current.widthPx - x else x) - SCREEN_MARGIN_DP.dp.toPx()
                val step = if (steps < 0.5f) SLIDE_STEP_DP.dp.toPx() else minOf(SLIDE_STEP_DP.dp.toPx(), room / steps).coerceAtLeast(1f)
                val value = snapSpeed(fromSpeed + (dx / step).roundToInt() / STEPS_PER_UNIT.toFloat())
                if (value == bar.value) return
                bar.value = value
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                current.onChoose(value, false)
            }

            try {
                while (!finished) {
                    val event = if (holding) {
                        awaitPointerEvent()
                    } else {
                        withTimeoutOrNull((longPressAt - SystemClock.uptimeMillis()).coerceAtLeast(1L)) { awaitPointerEvent() }
                    }
                    if (event == null) {
                        holding = true
                        if (current.button.pillFields.getOrNull(field)?.longMode != PILL_LONG_DEFAULT) {
                            ownAction = true
                            bar.close()
                            current.onFieldLongPress(field)
                            continue
                        }
                        fromX = last.x
                        fromSpeed = snapSpeed(current.speed)
                        bar.open(current.button.id, current.speed)
                        flash.release()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        continue
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    // Przerwanie dotyku przez system przychodzi jako zużyte puszczenie palca.
                    if (change.isConsumed) break
                    last = change.position
                    change.consume()
                    if (holding && !ownAction) slide()
                    if (!change.pressed) {
                        finished = true
                        if (!holding) {
                            bar.close()
                            // Zjechanie palcem z przycisku rezygnuje z wyboru
                            if (last.x in 0f..size.width.toFloat() && last.y in 0f..size.height.toFloat()) {
                                current.button.pillFields.getOrNull(field)?.let { current.onChoose(it.value, true) }
                            }
                        } else if (!ownAction) {
                            bar.closeAfter(if (moved) CLOSE_AFTER_SLIDE_MS else CLOSE_IDLE_MS)
                        }
                    }
                }
            } finally {
                flash.release()
                if (!finished) bar.close()
            }
        }
    }
}

/** Poczwórny przycisk z własną obsługą dotyku, do zwykłego układu (ekran pionowy). */
@Composable
fun QuadSpeedButton(
    button: CustomButton,
    speed: Float,
    bar: SpeedBarState,
    onChoose: (Float, Boolean) -> Unit,
    onFieldLongPress: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val flash = rememberTripleFlash()
    var x by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = modifier
            .heightIn(min = PILL_MIN_TOUCH_DP.dp)
            .onGloballyPositioned { x = it.positionInRoot().x }
            .quadSpeedInput(button, 0f, x, LocalWindowInfo.current.containerSize.width.toFloat(), bar, flash, speed, onChoose, onFieldLongPress),
        contentAlignment = Alignment.Center,
    ) {
        QuadSpeedPill(button, speed, lit = flash.lit)
    }
}

/** Wygląd poczwórnego przycisku; bieżąca prędkość ma inny kolor cyfr. */
@Composable
fun QuadSpeedPill(button: CustomButton, speed: Float, modifier: Modifier = Modifier, lit: Int = -1) {
    fun pick(own: Int, auto: Long) = if (own != 0) Color(own) else Color(auto)
    val background = pick(button.bgColor, 0xFF0B0B0D).copy(alpha = button.opacityPercent.coerceIn(0, 100) / 100f)
    val flashColor = pick(button.flashColor, 0xFF3A3A40)
    val textColor = pick(button.textColor, 0xFFFFFFFF)
    val litTextColor = if (flashColor.luminance() > 0.5f) Color(0xFF111113) else Color.White
    val contentAlpha = button.textOpacityPercent.coerceIn(0, 100) / 100f
    val m = remember(button) { QuadMetrics(button) }
    val speeds = button.pillFields.map { it.value }
    val style = pillTextStyle(m.fontDp)

    Row(
        modifier = modifier
            .size(m.width.dp, m.height.dp)
            .drawBehind { drawRoundRect(background, cornerRadius = CornerRadius(size.height / 2f)) },
    ) {
        m.labels.forEachIndexed { i, label ->
            val color = when {
                i == lit -> litTextColor
                abs(speed - speeds[i]) < 0.01f -> accentOf(button)
                else -> textColor
            }
            val first = i == 0
            val last = i == m.labels.lastIndex
            Box(
                modifier = Modifier
                    .size(m.fields[i].dp, m.height.dp)
                    .drawBehind {
                        if (i != lit) return@drawBehind
                        val pad = m.pad.dp.toPx()
                        val left = if (first) pad else 0f
                        val area = Size(size.width - left - if (last) pad else 0f, size.height - 2 * pad)
                        drawRoundRect(flashColor, Offset(left, pad), area, CornerRadius(minOf(area.width, area.height) / 2f))
                    }
                    .padding(start = if (first) m.end.dp else 0.dp, end = if (last) m.end.dp else 0.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = color.copy(alpha = contentAlpha), maxLines = 1, softWrap = false, style = style)
            }
        }
    }
}

/** Napis ma pasować do wymiarów przycisku, więc nie zależy od systemowej wielkości czcionki. */
@Composable
private fun pillTextStyle(sizeDp: Float): TextStyle {
    val size = with(LocalDensity.current) { sizeDp.dp.toSp() }
    return TextStyle(
        fontFamily = pillLabelFont,
        fontWeight = FontWeight.Bold,
        fontSize = size,
        lineHeight = size,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

/** Pasek prędkości 1x-4x co 0,25: sama podziałka bez tła, z cieniem, żeby było ją widać także na jasnym filmie. */
@Composable
fun SpeedBar(button: CustomButton, bar: SpeedBarState, onChoose: (Float) -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val choose by rememberUpdatedState(onChoose)
    val measurer = rememberTextMeasurer()
    val shadow = Shadow(Color.Black, blurRadius = with(LocalDensity.current) { 3.dp.toPx() })
    val small = pillTextStyle(11f).copy(color = Color.White, shadow = shadow)
    val large = pillTextStyle(16f).copy(color = Color.White, shadow = shadow)
    val accent = accentOf(button)

    fun set(value: Float) {
        val snapped = snapSpeed(value)
        if (snapped == bar.value) return
        bar.value = snapped
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        choose(snapped)
    }

    Box(
        modifier
            .semantics {
                stateDescription = formatGestureNumber(bar.value) + "x"
                progressBarRangeInfo = ProgressBarRangeInfo(bar.value, MIN_SPEED..MAX_SPEED, 11)
                setProgress {
                    set(it)
                    bar.closeAfter(CLOSE_IDLE_MS)
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    bar.hold()
                    val inset = SPEED_BAR_INSET_DP.dp.toPx()
                    fun at(x: Float) = MIN_SPEED + (x - inset) / (size.width - 2 * inset) * (MAX_SPEED - MIN_SPEED)
                    set(at(down.position.x))
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            change.consume()
                            set(at(change.position.x))
                            if (!change.pressed) break
                        }
                    } finally {
                        bar.closeAfter(CLOSE_AFTER_PICK_MS)
                    }
                }
            }
            .graphicsLayer { alpha = button.barOpacityPercent.coerceIn(20, 100) / 100f }
            .drawBehind { drawSpeedScale(bar.value, accent, measurer, small, large) },
    )
}

private fun DrawScope.drawSpeedScale(value: Float, accent: Color, measurer: TextMeasurer, small: TextStyle, large: TextStyle) {
    val inset = SPEED_BAR_INSET_DP.dp.toPx()
    val lineY = 36.dp.toPx()
    val stroke = 2.dp.toPx()
    val length = size.width - 2 * inset
    fun x(speed: Float) = inset + (speed - MIN_SPEED) / (MAX_SPEED - MIN_SPEED) * length
    fun label(text: String, centerX: Float, top: Float, style: TextStyle) {
        val t = measurer.measure(text, style, softWrap = false, maxLines = 1)
        val left = (centerX - t.size.width / 2f).coerceIn(0f, (size.width - t.size.width).coerceAtLeast(0f))
        drawText(t, topLeft = Offset(left, top))
    }

    val ticks = 0..((MAX_SPEED - MIN_SPEED) * STEPS_PER_UNIT).roundToInt()
    // Najpierw ciemna otoczka całej podziałki, potem sama podziałka
    listOf(Color.Black.copy(alpha = 0.45f) to 1.dp.toPx(), Color.White to 0f).forEach { (color, grow) ->
        drawLine(color, Offset(inset - grow, lineY), Offset(size.width - inset + grow, lineY), stroke + 2 * grow)
        ticks.forEach { i ->
            val half = (if (i % STEPS_PER_UNIT == 0) 7.dp else 4.dp).toPx() + grow
            val at = x(MIN_SPEED + i / STEPS_PER_UNIT.toFloat())
            drawLine(color, Offset(at, lineY - half), Offset(at, lineY + half), stroke + 2 * grow)
        }
    }
    ticks.filter { it % STEPS_PER_UNIT == 0 }.forEach { i ->
        val whole = 1 + i / STEPS_PER_UNIT
        label("${whole}x", x(whole.toFloat()), 50.dp.toPx(), small)
    }
    val thumb = Offset(x(value), lineY)
    drawCircle(Color.Black.copy(alpha = 0.45f), 8.dp.toPx(), thumb)
    drawCircle(accent, 7.dp.toPx(), thumb)
    label(formatGestureNumber(value) + "x", thumb.x, 6.dp.toPx(), large)
}
