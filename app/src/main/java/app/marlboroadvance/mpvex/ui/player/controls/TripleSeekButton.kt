package app.marlboroadvance.mpvex.ui.player.controls

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import app.marlboroadvance.mpvex.ui.preferences.CB_TRIPLE_HEIGHT
import app.marlboroadvance.mpvex.ui.preferences.CB_TRIPLE_WIDTH
import app.marlboroadvance.mpvex.ui.preferences.CustomButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pola potrójnego przycisku, w sekundach. */
val TRIPLE_SECONDS = listOf(10, 30, 60)

private val TRIPLE_LABELS = listOf("10 s", "30 s", "1 min")

/** Niski przycisk łapie dotyk trochę nad sobą i pod sobą, żeby dało się w niego trafić. */
const val TRIPLE_MIN_TOUCH_DP = 44f

private const val FLASH_MS = 350L

// Poniżej tej wielkości napisów (dp) zostają same liczby
private const val MIN_LABEL_DP = 8.5f

// Zawiera tylko znaki z etykiet pól
private val labelFont = FontFamily(Font(R.font.montserrat_seek_labels, FontWeight.Bold))

fun tripleSizeDp(button: CustomButton): Size = Size(
    button.widthDp.coerceIn(CB_TRIPLE_WIDTH).toFloat(),
    button.heightDp.coerceIn(CB_TRIPLE_HEIGHT).toFloat(),
)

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
 * Dotyk potrójnego przycisku. [left] i [width] to położenie przycisku (px) w obszarze dotyku,
 * który bywa węższy albo wyższy niż sam przycisk.
 */
fun Modifier.tripleSeekInput(
    button: CustomButton,
    left: Float,
    width: Float,
    flash: TripleFlash,
    onTap: (Int) -> Unit,
    onLongPress: () -> Unit,
): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    pointerInput(button.id, button.kind, left, width) {
        fun field(at: Offset) = ((at.x - left) / width * TRIPLE_SECONDS.size).toInt().coerceIn(TRIPLE_SECONDS.indices)
        detectTapGestures(
            onPress = {
                flash.press(field(it))
                tryAwaitRelease()
                flash.release()
            },
            // Długie naciśnięcie ma własne działanie tylko na polu −10 s, na pozostałych jest zwykłym dotknięciem
            onLongPress = { if (!button.isTripleForward && field(it) == 0) longPress() else tap(field(it)) },
            onTap = { tap(field(it)) },
        )
    }
}

/** Potrójny przycisk z własną obsługą dotyku, do zwykłego układu (ekran pionowy). */
@Composable
fun TripleSeekButton(button: CustomButton, onTap: (Int) -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    val flash = rememberTripleFlash()
    val width = with(LocalDensity.current) { tripleSizeDp(button).width.dp.toPx() }
    Box(
        modifier = modifier
            .heightIn(min = TRIPLE_MIN_TOUCH_DP.dp)
            .tripleSeekInput(button, 0f, width, flash, onTap, onLongPress),
        contentAlignment = Alignment.Center,
    ) {
        TripleSeekPill(button, lit = flash.lit)
    }
}

/** Wygląd potrójnego przycisku: trzy pola na jednym tle. */
@Composable
fun TripleSeekPill(button: CustomButton, modifier: Modifier = Modifier, lit: Int = -1) {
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
    val pad = maxOf(1.5f, size.height * 0.08f)
    val fieldW = (size.width - 2 * pad) / TRIPLE_SECONDS.size
    val fieldH = size.height - 2 * pad
    val full = minOf(fieldH * 0.4f, fieldW * 0.27f)
    val numbersOnly = full < MIN_LABEL_DP
    val fontDp = if (numbersOnly) minOf(fieldH * 0.72f, fieldW * 0.5f) else full
    // Napis ma pasować do wymiarów przycisku, więc nie zależy od systemowej wielkości czcionki
    val fontSize = with(LocalDensity.current) { fontDp.dp.toSp() }

    Row(
        modifier = modifier
            .size(size.width.dp, size.height.dp)
            .drawBehind { drawRoundRect(background, cornerRadius = CornerRadius(this.size.height / 2f)) }
            .padding(pad.dp),
    ) {
        TRIPLE_SECONDS.forEachIndexed { i, seconds ->
            val on = i == lit
            Column(
                modifier = Modifier
                    .width(fieldW.dp)
                    .fillMaxHeight()
                    .drawBehind { if (on) drawRoundRect(flashColor, cornerRadius = CornerRadius(minOf(this.size.width, this.size.height) / 2f)) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((fontDp * 0.45f).dp, Alignment.CenterVertically),
            ) {
                if (!numbersOnly) {
                    SeekArrows(
                        count = i + 2,
                        forward = button.isTripleForward,
                        sideDp = fontDp * 0.42f,
                        color = (if (on) litArrowColor else arrowColor).copy(alpha = contentAlpha),
                    )
                }
                Text(
                    text = if (numbersOnly) "$seconds" else TRIPLE_LABELS[i],
                    color = (if (on) litTextColor else textColor).copy(alpha = contentAlpha),
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        fontFamily = labelFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = fontSize,
                        lineHeight = fontSize,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                    ),
                )
            }
        }
    }
}

@Composable
private fun SeekArrows(count: Int, forward: Boolean, sideDp: Float, color: Color) {
    val step = 1.18f
    Box(
        Modifier
            .size((sideDp * ((count - 1) * step + 1f)).dp, sideDp.dp)
            .drawBehind {
                val side = size.height
                val path = Path()
                for (i in 0 until count) {
                    val x = i * step * side
                    val base = if (forward) x else x + side
                    path.moveTo(base, 0f)
                    path.lineTo(base, side)
                    path.lineTo(if (forward) x + side else x, side / 2f)
                    path.close()
                }
                drawPath(path, color)
            },
    )
}
