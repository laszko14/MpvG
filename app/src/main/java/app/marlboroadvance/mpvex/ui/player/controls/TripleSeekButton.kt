package app.marlboroadvance.mpvex.ui.player.controls

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.preferences.CB_CONTENT_PERCENT
import app.marlboroadvance.mpvex.ui.preferences.CB_OUTLINE
import app.marlboroadvance.mpvex.ui.preferences.CustomButton
import app.marlboroadvance.mpvex.ui.preferences.CustomButtonGrid
import app.marlboroadvance.mpvex.ui.preferences.pillFields
import app.marlboroadvance.mpvex.ui.preferences.secondsLabel
import app.marlboroadvance.mpvex.ui.preferences.tripleHeightRange
import app.marlboroadvance.mpvex.ui.preferences.tripleWidthRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Cienki przycisk łapie dotyk także trochę obok siebie, żeby dało się w niego trafić. */
const val PILL_MIN_TOUCH_DP = 44f

private const val FLASH_MS = 350L

private const val ARROW_STEP = 1.18f
private const val ARROW_SIDE_EM = 0.55f
private const val ARROW_GAP_EM = 0.22f

// Szerokość "1 min"
private const val WIDEST_USUAL_EM = 2.75f

/** Szerokość rzędu strzałek w bokach jednej strzałki. */
private fun arrowsWidth(count: Int): Float = (count - 1) * ARROW_STEP + 1f

// Zawiera ASCII, polskie litery i kilka symboli; pozostałe znaki rysuje czcionka systemowa
internal val pillLabelFont = FontFamily(Font(R.font.montserrat_seek_labels, FontWeight.Bold))

// Szerokości znaków tej czcionki (1/1000 em), od spacji do "~". Rozmiar napisów musi być znany także poza rysowaniem.
private val ASCII_WIDTHS = intArrayOf(
    283, 289, 437, 720, 638, 877, 728, 230, 357, 358, 434, 599, 262, 386, 262, 392, 679, 392, 590, 592, 689, 595, 637, 620,
    660, 637, 262, 262, 599, 599, 599, 589, 1035, 766, 765, 724, 826, 671, 639, 771, 808, 328, 541, 740, 604, 955, 808, 844,
    732, 844, 735, 638, 618, 788, 746, 1163, 714, 676, 671, 368, 392, 368, 600, 500, 600, 617, 690, 591, 692, 631, 387, 700,
    691, 301, 307, 655, 301, 1049, 691, 655, 690, 690, 431, 531, 435, 687, 598, 937, 595, 598, 543, 391, 309, 391, 599,
)

/** Szerokość napisu w em; polskie litery liczone jak łacińskie, nieznane znaki z zapasem. */
internal fun pillTextWidthEm(text: String): Float = text.sumOf { c ->
    val i = c.code - 32
    if (i in ASCII_WIDTHS.indices) ASCII_WIDTHS[i] else if (c.isLetter()) 700 else 1000
} / 1000f

fun tripleSizeDp(button: CustomButton): Size = Size(
    button.widthDp.coerceIn(tripleWidthRange(button.vertical)).toFloat(),
    button.heightDp.coerceIn(tripleHeightRange(button.vertical)).toFloat(),
)

/** Promień rogów tła w dp; w pionie mniejszy niż połowa szerokości, żeby "1 min" zmieściło się na dole. */
fun tripleCornerDp(button: CustomButton): Float {
    val size = tripleSizeDp(button)
    return if (button.vertical) minOf(size.width * 0.36f, size.height / 2f) else size.height / 2f
}

/** Które pole jest teraz podświetlone; światło gaśnie chwilę po dotknięciu. */
class TripleFlash(private val scope: CoroutineScope) {
    var lit by mutableIntStateOf(-1)
        private set
    private var off: Job? = null

    fun press(field: Int) {
        off?.cancel()
        lit = field
    }

    fun release() {
        off?.cancel()
        off = scope.launch {
            delay(FLASH_MS)
            lit = -1
        }
    }
}

@Composable
fun rememberTripleFlash(): TripleFlash {
    val scope = rememberCoroutineScope()
    return remember { TripleFlash(scope) }
}

/**
 * Dotyk potrójnego przycisku. [start] i [length] to położenie przycisku (px) w obszarze dotyku wzdłuż jego pól
 * (w pionie od góry): obszar bywa mniejszy albo większy niż sam przycisk.
 */
fun Modifier.tripleSeekInput(
    button: CustomButton,
    start: Float,
    length: Float,
    flash: TripleFlash,
    onTap: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val count = button.pillFields.size
    pointerInput(button.id, button.vertical, count, start, length) {
        fun field(at: Offset) = (((if (button.vertical) at.y else at.x) - start) / length * count).toInt().coerceIn(0, count - 1)
        detectTapGestures(
            onPress = {
                flash.press(field(it))
                tryAwaitRelease()
                flash.release()
            },
            onLongPress = { longPress(field(it)) },
            onTap = { tap(field(it)) },
        )
    }
}

/** Wygląd potrójnego przycisku: pola na jednym tle, obok siebie albo jedno pod drugim. */
@Composable
fun TripleSeekPill(button: CustomButton, grid: CustomButtonGrid, modifier: Modifier = Modifier, lit: Int = -1) {
    val light = button.isTripleLight
    fun pick(own: Int, auto: Long) = if (own != 0) Color(own) else Color(auto)
    val background = pick(button.bgColor, if (light) 0xFFFFFFFF else 0xFF0B0B0D).copy(alpha = button.opacityPercent.coerceIn(0, 100) / 100f)
    val flashColor = pick(button.flashColor, if (light) 0xFF111113 else 0xFF3A3A40)
    val arrowColor = pick(button.arrowColor, if (light) 0xFFC0392B else 0xFF1ED760)
    val litArrowColor = pick(button.arrowColor, 0xFF1ED760)
    val textColor = pick(button.textColor, if (light) 0xFF111113 else 0xFFFFFFFF)
    val litTextColor = if (flashColor.luminance() > 0.5f) Color(0xFF111113) else Color.White
    val contentAlpha = button.textOpacityPercent.coerceIn(0, 100) / 100f

    val size = tripleSizeDp(button)
    val vertical = button.vertical
    val pillFields = button.pillFields
    val pad = maxOf(1.5f, minOf(size.width, size.height) * 0.08f)
    val fieldW = (size.width - 2 * pad) / if (vertical) 1 else pillFields.size
    val fieldH = (size.height - 2 * pad) / if (vertical) pillFields.size else 1
    val labels = pillFields.map { it.label.ifBlank { secondsLabel(it.value.roundToInt()) } }
    val maxArrows = pillFields.maxOf { it.arrows }
    val outline = outlineDp(grid)
    // Napisy i strzałki wypełniają pole; suwak wielkości może je tylko zmniejszyć
    val scale = button.contentPercent.coerceIn(CB_CONTENT_PERCENT) / 100f
    val room = (fieldW * 0.94f - 2 * outline).coerceAtLeast(1f)
    val rows = if (maxArrows > 0) 1f + ARROW_GAP_EM + ARROW_SIDE_EM else 1.2f
    // Zwykłe napisy mają jedną wielkość; wyjątkowo długi zmniejsza się sam, bez pozostałych
    val widest = labels.maxOf { pillTextWidthEm(it) }.coerceIn(0.1f, WIDEST_USUAL_EM)
    val fontDp = minOf(fieldH * 0.82f / rows, room / widest) * scale
    val arrowDp = minOf(fontDp * ARROW_SIDE_EM, room * scale / arrowsWidth(maxArrows.coerceAtLeast(1)))
    val fieldCorner = if (vertical) fieldH * 0.32f else minOf(fieldW, fieldH) / 2f
    val fields: @Composable () -> Unit = {
        pillFields.forEachIndexed { i, field ->
            val on = i == lit
            Column(
                modifier = Modifier
                    .size(fieldW.dp, fieldH.dp)
                    .drawBehind { if (on) drawRoundRect(flashColor, cornerRadius = CornerRadius(fieldCorner.dp.toPx())) }
                    // Krycie dla całości, żeby kontur nie prześwitywał przez napis
                    .graphicsLayer { alpha = contentAlpha },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((fontDp * ARROW_GAP_EM).dp, Alignment.CenterVertically),
            ) {
                if (field.arrows > 0) {
                    SeekArrows(
                        count = field.arrows,
                        forward = button.isTripleForward,
                        sideDp = arrowDp,
                        color = if (on) litArrowColor else arrowColor,
                        outline = outline,
                        outlineColor = outlineColor(grid, if (on) litTextColor else textColor),
                    )
                }
                OutlinedLabel(
                    text = labels[i],
                    color = if (on) litTextColor else textColor,
                    style = pillTextStyle(minOf(fontDp, room / pillTextWidthEm(labels[i]).coerceAtLeast(0.1f))),
                    grid = grid,
                )
            }
        }
    }
    val pill = modifier
        .size(size.width.dp, size.height.dp)
        .drawBehind { drawRoundRect(background, cornerRadius = CornerRadius(tripleCornerDp(button).dp.toPx())) }
        .padding(pad.dp)
    if (vertical) Column(pill) { fields() } else Row(pill) { fields() }
}

@Composable
private fun SeekArrows(count: Int, forward: Boolean, sideDp: Float, color: Color, outline: Float, outlineColor: Color) {
    Box(
        Modifier
            .size((sideDp * arrowsWidth(count)).dp, sideDp.dp)
            .drawBehind {
                val side = size.height
                val path = Path()
                for (i in 0 until count) {
                    val x = i * ARROW_STEP * side
                    val base = if (forward) x else x + side
                    path.moveTo(base, 0f)
                    path.lineTo(base, side)
                    path.lineTo(if (forward) x + side else x, side / 2f)
                    path.close()
                }
                if (outline > 0f) drawPath(path, outlineColor, style = Stroke(outline.dp.toPx() * 2f, join = StrokeJoin.Round))
                drawPath(path, color)
            },
    )
}

internal fun outlineDp(grid: CustomButtonGrid): Float = grid.outlineHalfDp.coerceIn(CB_OUTLINE) / 2f

/** Kolor konturu; automatyczny odcina się od koloru napisu [text]. */
internal fun outlineColor(grid: CustomButtonGrid, text: Color): Color = when {
    grid.outlineColor != 0 -> Color(grid.outlineColor)
    text.luminance() < 0.1f -> Color.White
    else -> Color.Black
}

/** Napis przycisku ze wspólnym konturem, jeśli jest włączony. */
@Composable
internal fun OutlinedLabel(text: String, color: Color, style: TextStyle, grid: CustomButtonGrid) {
    val outline = outlineDp(grid)
    Box {
        if (outline > 0f) {
            val stroke = Stroke(with(LocalDensity.current) { outline.dp.toPx() } * 2f, join = StrokeJoin.Round)
            Text(text, color = outlineColor(grid, color), maxLines = 1, softWrap = false, style = style.copy(drawStyle = stroke))
        }
        Text(text, color = color, maxLines = 1, softWrap = false, style = style)
    }
}
