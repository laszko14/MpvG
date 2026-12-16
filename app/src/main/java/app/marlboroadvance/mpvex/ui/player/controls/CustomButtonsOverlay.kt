package app.marlboroadvance.mpvex.ui.player.controls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.ui.player.CustomButtonManager.CustomButtonState
import app.marlboroadvance.mpvex.ui.preferences.CB_SHAPE_CIRCLE
import app.marlboroadvance.mpvex.ui.preferences.CB_SHAPE_SQUARE
import app.marlboroadvance.mpvex.ui.preferences.CustomButton
import app.marlboroadvance.mpvex.ui.preferences.CustomButtonGrid
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.roundToInt

/** Ikony do wyboru dla własnych przycisków (klucz zapisywany w ustawieniach). */
val customButtonIcons: Map<String, ImageVector> = linkedMapOf(
    "play" to Icons.Filled.PlayArrow,
    "pause" to Icons.Filled.Pause,
    "back10" to Icons.Filled.Replay10,
    "fwd10" to Icons.Filled.Forward10,
    "rewind" to Icons.Filled.FastRewind,
    "forward" to Icons.Filled.FastForward,
    "prev" to Icons.Filled.SkipPrevious,
    "next" to Icons.Filled.SkipNext,
    "vol" to Icons.Filled.VolumeUp,
    "mute" to Icons.Filled.VolumeOff,
    "speed" to Icons.Filled.Speed,
    "subs" to Icons.Filled.Subtitles,
    "audio" to Icons.Filled.Audiotrack,
    "eq" to Icons.Filled.Equalizer,
    "tune" to Icons.Filled.Tune,
    "fullscreen" to Icons.Filled.Fullscreen,
    "rotate" to Icons.Filled.ScreenRotation,
    "camera" to Icons.Filled.PhotoCamera,
    "repeat" to Icons.Filled.Repeat,
    "shuffle" to Icons.Filled.Shuffle,
    "timer" to Icons.Filled.Timer,
    "bookmark" to Icons.Filled.Bookmark,
    "star" to Icons.Filled.Star,
    "heart" to Icons.Filled.Favorite,
    "bolt" to Icons.Filled.Bolt,
    "movie" to Icons.Filled.Movie,
    "lock" to Icons.Filled.Lock,
    "settings" to Icons.Filled.Settings,
)

/** Pojedynczy przycisk w stylu "szkła": półprzezroczyste tło, jasna ramka, lekki połysk. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CustomButtonChip(
    button: CustomButton,
    grid: CustomButtonGrid,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    showHitArea: Boolean = false,
) {
    val s = button.sizePercent.coerceIn(50, 200) / 100f
    val a = button.opacityPercent.coerceIn(0, 100) / 100f
    val fontSp = button.fontSp.coerceIn(8, 32) * s
    val shape = when (button.shape) {
        CB_SHAPE_SQUARE -> RoundedCornerShape((grid.squareCornerDp.coerceIn(2, 30) * s).dp)
        CB_SHAPE_CIRCLE -> CircleShape
        else -> RoundedCornerShape(50)
    }
    val base = if (button.bgColor != 0) Color(button.bgColor) else Color(0xFF14141C)
    val textColor = if (button.textColor != 0) Color(button.textColor) else Color.White
    val icon = customButtonIcons[button.icon]
    val showText = icon == null || !button.iconOnly
    val minSide = (fontSp * 2.5f).dp

    val hit = button.hitPaddingDp.coerceIn(0, 60).dp
    val hitSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    var m = Modifier
        .clip(shape)
        .background(
            Brush.verticalGradient(listOf(base.copy(alpha = a), base.copy(alpha = a * 0.72f))),
            shape,
        )
        .background(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f * a.coerceAtLeast(0.35f)), Color.Transparent)),
            shape,
        )
    if (grid.borderDp > 0) {
        m = m.border(
            grid.borderDp.dp,
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.08f))),
            shape,
        )
    }
    if (onClick != null) m = m.indication(hitSource, ripple())
    var outer = modifier
    if (showHitArea && hit > 0.dp) {
        val dashColor = Color.White.copy(alpha = 0.8f)
        outer = outer.drawBehind {
            drawRoundRect(
                color = dashColor,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                ),
            )
        }
    }
    if (onClick != null) {
        outer = outer.combinedClickable(
            interactionSource = hitSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }
    Box(outer.padding(hit)) {
    Box(
        modifier = m.defaultMinSize(
            minWidth = if (button.shape == CB_SHAPE_CIRCLE || !showText) minSide else 0.dp,
            minHeight = minSide,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((4 * s).dp),
            modifier = Modifier.padding(horizontal = ((if (showText) 12 else 6) * s).dp, vertical = 4.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = button.title, tint = textColor, modifier = Modifier.size((fontSp * 1.4f).dp))
            }
            if (showText) {
                Text(
                    text = button.title,
                    color = textColor,
                    fontSize = fontSp.sp,
                    fontWeight = if (button.bold) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.labelLarge.copy(
                        shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 4f),
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.basicMarquee(),
                )
            }
        }
    }
    }
}

/** Położenie środka komórki siatki w pikselach. */
fun customButtonCellCenter(
    isLeft: Boolean,
    col: Int,
    row: Int,
    grid: CustomButtonGrid,
    widthPx: Float,
    density: Float,
): Pair<Float, Float> {
    val cw = grid.cellWidthDp * density
    val ch = grid.cellHeightDp * density
    val mx = grid.marginSideDp * density
    val my = grid.marginTopDp * density
    val x = if (isLeft) mx + (col + 0.5f) * cw else widthPx - mx - (col + 0.5f) * cw
    val y = my + (row + 0.5f) * ch
    return x to y
}

/**
 * Wylicza komórkę (kolumna, rząd) każdego przycisku. Przyciski bez ustawionej pozycji
 * układają się automatycznie w rzędzie na ok. 65% wysokości, od krawędzi swojej strony.
 */
fun resolveButtonCells(
    items: List<Pair<CustomButton, Boolean>>,
    grid: CustomButtonGrid,
    heightPx: Float,
    density: Float,
): List<Pair<Int, Int>> {
    val ch = grid.cellHeightDp * density
    val my = grid.marginTopDp * density
    val maxRow = (floor((heightPx - my) / ch).toInt() - 1).coerceAtLeast(0)
    val autoRow = floor((heightPx * 0.65f - my) / ch).toInt().coerceIn(0, maxRow)
    var autoLeft = 0
    var autoRight = 0
    return items.map { (b, isLeft) ->
        if (b.col >= 0 && b.row >= 0) {
            b.col to b.row.coerceIn(0, maxRow)
        } else {
            (if (isLeft) autoLeft++ else autoRight++) to autoRow
        }
    }
}

/** Przyciski na siatce (poziomo). Auto-pozycja: rząd na ok. 65% wysokości, kolejne kolumny. */
@Composable
fun CustomButtonsGridOverlay(
    buttons: List<CustomButtonState>,
    grid: CustomButtonGrid,
    controlsVisible: Boolean,
    allowAlwaysOnTop: Boolean,
    activityStamp: Long,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    BoxWithConstraints(modifier = modifier) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val ch = grid.cellHeightDp * density
        val cells = resolveButtonCells(buttons.map { it.button to it.isLeft }, grid, hPx, density)
        buttons.forEachIndexed { i, st ->
            val b = st.button
            val c = cells[i].first
            val r = cells[i].second
            val (cx, cy) = customButtonCellCenter(st.isLeft, c, r, grid, wPx, density)
            key(b.id) {
                var expired by remember { mutableStateOf(false) }
                LaunchedEffect(controlsVisible, activityStamp) {
                    expired = false
                    if (!controlsVisible && b.alwaysOnTop && b.autoHideSec > 0) {
                        delay(b.autoHideSec * 1000L)
                        expired = true
                    }
                }
                val visible = when {
                    controlsVisible -> true
                    !allowAlwaysOnTop || !b.alwaysOnTop -> false
                    else -> !expired
                }
                Box(
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset((cx - grid.cellWidthDp * density / 2).roundToInt(), (cy - ch / 2).roundToInt()) }
                        .size(grid.cellWidthDp.dp, grid.cellHeightDp.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
                        CustomButtonChip(
                            button = b,
                            grid = grid,
                            modifier = Modifier.wrapContentSize(unbounded = true),
                            onClick = { onClick(b.id) },
                            onLongClick = { onLongClick(b.id) },
                        )
                    }
                }
            }
        }
    }
}

/** Układ pionowy: wszystkie widoczne przyciski w zawijanym rzędzie nad paskiem postępu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomButtonsPortraitRow(
    buttons: List<CustomButtonState>,
    grid: CustomButtonGrid,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .heightIn(max = 150.dp)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
    ) {
        buttons.forEach { st ->
            key(st.button.id) {
                CustomButtonChip(
                    button = st.button,
                    grid = grid,
                    onClick = { onClick(st.button.id) },
                    onLongClick = { onLongClick(st.button.id) },
                )
            }
        }
    }
}
