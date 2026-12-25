package app.marlboroadvance.mpvex.ui.player.controls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.indication
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.ui.player.CustomButtonManager.CustomButtonState
import app.marlboroadvance.mpvex.ui.preferences.CB_KIND_SPEED
import app.marlboroadvance.mpvex.ui.preferences.CB_SHAPE_CIRCLE
import app.marlboroadvance.mpvex.ui.preferences.CB_STYLE_GLASS3D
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
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
    speed: Float = 1f,
) {
    if (button.isTriple) {
        TripleSeekPill(button, modifier)
        return
    }
    if (button.isQuad) {
        QuadSpeedPill(button, speed, modifier)
        return
    }
    val s = grid.sizePercent.coerceIn(50, 200) / 100f
    val a = grid.opacityPercent.coerceIn(0, 100) / 100f
    val fontSp = grid.fontSp.coerceIn(8, 32) * s
    val shapeType = grid.shape
    val shape = when (shapeType) {
        CB_SHAPE_SQUARE -> RoundedCornerShape((grid.squareCornerDp.coerceIn(2, 30) * s).dp)
        CB_SHAPE_CIRCLE -> CircleShape
        else -> RoundedCornerShape(50)
    }
    val bgInt = if (button.bgColor != 0) button.bgColor else grid.bgColor
    val textInt = if (button.textColor != 0) button.textColor else grid.textColor
    val base = if (bgInt != 0) Color(bgInt) else Color(0xFF14141C)
    val textColor = if (textInt != 0) Color(textInt) else Color.White
    val icon = customButtonIcons[button.icon]
    val isSpeed = button.kind == CB_KIND_SPEED
    val showText = !isSpeed && (icon == null || !button.iconOnly)
    val minSide = (fontSp * 2.5f).dp
    val glass = grid.bgStyle == CB_STYLE_GLASS3D
    val glassBase = if (bgInt != 0) base else Color(0xFF2A2D38)
    val uniform = grid.uniformSize
    val uW = ((grid.cellWidthDp - 4).coerceAtLeast(16) * s).dp
    val uH = ((grid.cellHeightDp - 4).coerceAtLeast(16) * s).dp
    val uMin = if (uW < uH) uW else uH

    val src = interactionSource ?: remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    var m = modifier
    // Szkło 3D: połysk, obwódka, poświata i cień skalują się z kryciem tła i osobnym kryciem krawędzi
    val edge = (grid.edgeOpacityPercent.coerceIn(0, 100) / 100f) * (0.4f + 0.6f * a)
    if (glass && edge > 0.05f) {
        m = m.shadow(4.dp * edge, shape, ambientColor = Color.Black.copy(alpha = edge), spotColor = Color.Black.copy(alpha = edge))
    }
    m = m.clip(shape)
    m = if (glass) {
        m.background(
            Brush.verticalGradient(
                listOf(
                    androidx.compose.ui.graphics.lerp(glassBase, Color.White, 0.22f).copy(alpha = a),
                    glassBase.copy(alpha = a),
                    androidx.compose.ui.graphics.lerp(glassBase, Color.Black, 0.40f).copy(alpha = a),
                ),
            ),
            shape,
        ).drawBehind {
            // jasny połysk u góry
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.34f * edge), Color.White.copy(alpha = 0.04f * edge), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.55f,
                ),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.55f),
            )
            // delikatna poświata przy dolnej krawędzi
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xFF9CC8E0).copy(alpha = 0.16f * edge)),
                    startY = size.height * 0.8f,
                    endY = size.height,
                ),
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * 0.8f),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.2f),
            )
        }
    } else {
        m.background(
            Brush.verticalGradient(listOf(base.copy(alpha = a), base.copy(alpha = a * 0.72f))),
            shape,
        )
            .background(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f * a.coerceAtLeast(0.35f)), Color.Transparent)),
                shape,
            )
    }
    if (grid.borderDp > 0 || glass) {
        val bw = if (glass) grid.borderDp.coerceAtLeast(1).dp else grid.borderDp.dp
        m = m.border(
            bw,
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (glass) 0.6f * edge else 0.45f),
                    Color.White.copy(alpha = if (glass) 0.12f * edge else 0.08f),
                ),
            ),
            shape,
        )
    }
    if (onClick != null) {
        m = m.combinedClickable(
            interactionSource = src,
            indication = ripple(),
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else if (interactionSource != null) {
        m = m.indication(src, ripple())
    }
    val sizeMod = when {
        uniform && shapeType == CB_SHAPE_CIRCLE -> Modifier.size(uMin)
        uniform -> Modifier.size(uW, uH)
        else -> Modifier.defaultMinSize(
            minWidth = if (shapeType == CB_SHAPE_CIRCLE || !showText) minSide else 0.dp,
            minHeight = minSide,
        )
    }
    var textScale by remember(button.title, fontSp, uniform) { mutableStateOf(1f) }
    val iconSize = if (uniform) minOf(fontSp * 1.4f, (if (shapeType == CB_SHAPE_CIRCLE) uMin else uH).value * 0.6f).dp
    else (fontSp * 1.4f).dp
    Box(modifier = m.then(sizeMod), contentAlignment = Alignment.Center) {
        if (isSpeed) {
            SpeedGauge(speed = speed, side = customButtonMinSideDp(grid), color = textColor)
            return@Box
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((4 * s).dp),
            modifier = Modifier.padding(horizontal = ((if (uniform) 4 else if (showText) 12 else 6) * s).dp, vertical = if (uniform) 2.dp else 4.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = button.title, tint = textColor, modifier = Modifier.size(iconSize))
            }
            if (showText) {
                Text(
                    text = button.title,
                    color = textColor,
                    fontSize = (fontSp * textScale).sp,
                    fontWeight = if (grid.bold) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.labelLarge.copy(
                        shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 4f),
                    ),
                    maxLines = 1,
                    softWrap = false,
                    onTextLayout = { r ->
                        if (uniform && r.hasVisualOverflow && textScale > 0.4f) textScale *= 0.9f
                    },
                    modifier = if (uniform) Modifier else Modifier.basicMarquee(),
                )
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

/** Rozmiar przycisku w dp. Bez jednakowego rozmiaru szerokość zależy od napisu, więc to najmniejszy rozmiar. */
fun customButtonSizeDp(grid: CustomButtonGrid, button: CustomButton): Size {
    if (button.isTriple) return tripleSizeDp(button)
    if (button.isQuad) return quadSizeDp(button)
    val min = customButtonMinSideDp(grid)
    if (!grid.uniformSize || grid.shape == CB_SHAPE_CIRCLE) return Size(min, min)
    val s = grid.sizePercent.coerceIn(50, 200) / 100f
    return Size((grid.cellWidthDp - 4).coerceAtLeast(16) * s, (grid.cellHeightDp - 4).coerceAtLeast(16) * s)
}

/**
 * Środek każdego przycisku w pikselach: własna pozycja (posX/posY) albo komórka siatki.
 * Własna pozycja jest ograniczona do ekranu, bo mogła powstać na większym.
 */
fun resolveButtonCenters(
    items: List<Pair<CustomButton, Boolean>>,
    grid: CustomButtonGrid,
    widthPx: Float,
    heightPx: Float,
    density: Float,
): List<Offset> {
    val cells = resolveButtonCells(items, grid, heightPx, density)
    return items.mapIndexed { i, (b, isLeft) ->
        val size = customButtonSizeDp(grid, b) * density
        val (x, y) = if (b.isFree) {
            (if (isLeft) b.posX * density else widthPx - b.posX * density) to b.posY * density
        } else {
            customButtonCellCenter(isLeft, cells[i].first, cells[i].second, grid, widthPx, density)
        }
        if (b.isFree || b.isPill) {
            Offset(
                x.coerceIn(size.width / 2f, (widthPx - size.width / 2f).coerceAtLeast(size.width / 2f)),
                y.coerceIn(size.height / 2f, (heightPx - size.height / 2f).coerceAtLeast(size.height / 2f)),
            )
        } else {
            Offset(x, y)
        }
    }
}

/** Obszar przycisku w pikselach: prostokąt wokół jego środka, wielkości komórki siatki, a potrójny i poczwórny własnej. */
fun customButtonRect(center: Offset, button: CustomButton, grid: CustomButtonGrid, density: Float): Rect {
    val pill = if (button.isPill) customButtonSizeDp(grid, button) else null
    val w = (pill?.width?.coerceAtLeast(if (button.vertical) PILL_MIN_TOUCH_DP else 0f) ?: grid.cellWidthDp.toFloat()) * density
    val h = (pill?.height?.coerceAtLeast(if (button.vertical) 0f else PILL_MIN_TOUCH_DP) ?: grid.cellHeightDp.toFloat()) * density
    return Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f)
}

/**
 * Obszar kliknięcia każdego przycisku jako lista prostokątów wielkości komórki: od przycisku w stronę środka
 * ekranu (hitCols) i w dół (hitRows). Gdy obszary się nakładają, miejsce należy do najbliższego przycisku.
 */
fun resolveHitCells(
    items: List<Pair<CustomButton, Boolean>>,
    own: List<Rect>,
    widthPx: Float,
    heightPx: Float,
): List<List<Rect>> {
    val all = items.mapIndexed { i, (b, isLeft) ->
        val list = ArrayList<Rect>()
        for (dc in 0 until if (b.isPill) 1 else b.hitCols.coerceIn(1, 6)) {
            for (dr in 0 until if (b.isPill) 1 else b.hitRows.coerceIn(1, 6)) {
                val r = own[i].translate(own[i].width * if (isLeft) dc else -dc, own[i].height * dr)
                val c = r.center
                if (c.x in 0f..widthPx && c.y in 0f..heightPx) list.add(r)
            }
        }
        if (list.isEmpty()) list.add(own[i])
        list as List<Rect>
    }
    fun dist(a: Offset, b: Offset) = (a - b).getDistance()
    val nearest = items.indices.map { i ->
        all[i].filter { cell ->
            val q = cell.center
            var best = i
            var bestD = dist(q, own[i].center)
            for (j in items.indices) {
                if (j == i || all[j].none { it.contains(q) }) continue
                val d = dist(q, own[j].center)
                if (d < bestD - 0.5f || (kotlin.math.abs(d - bestD) <= 0.5f && j < best)) {
                    best = j
                    bestD = d
                }
            }
            best == i
        }.ifEmpty { listOf(own[i]) }
    }
    // Przyciski poza siatką mogą stać bliżej niż jedna komórka: granicą jest wtedy środek między nimi
    return items.indices.map { i ->
        nearest[i].mapNotNull { rect ->
            var r: Rect = rect
            for (j in items.indices) {
                if (j == i) continue
                for (o in nearest[j]) r = trimHitRect(r, rect == own[i], o, o == own[j])
            }
            r.takeIf { it.width > 1f && it.height > 1f }
        }.ifEmpty { listOf(own[i]) }
    }
}

/** Część [r] po odjęciu nakładania z [o]. Obszar samego przycisku ma pierwszeństwo przed powiększeniem sąsiada. */
private fun trimHitRect(r: Rect, rIsButton: Boolean, o: Rect, oIsButton: Boolean): Rect {
    val overlap = r.intersect(o)
    if (overlap.width <= 0.5f || overlap.height <= 0.5f) return r
    if (rIsButton && !oIsButton) return r
    val share = if (oIsButton && !rIsButton) 1f else 0.5f
    return if (overlap.width / r.width <= overlap.height / r.height) {
        val cut = overlap.width * share
        if (r.center.x < o.center.x) r.copy(right = r.right - cut) else r.copy(left = r.left + cut)
    } else {
        val cut = overlap.height * share
        if (r.center.y < o.center.y) r.copy(bottom = r.bottom - cut) else r.copy(top = r.top + cut)
    }
}

private class CellsShape(private val rects: List<Rect>) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply { rects.forEach { addRect(it) } })
}

/** Własne przyciski na ekranie (poziomo). Dotyk w obszar kliknięcia uruchamia przycisk. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CustomButtonsGridOverlay(
    buttons: List<CustomButtonState>,
    grid: CustomButtonGrid,
    controlsVisible: Boolean,
    allowAlwaysOnTop: Boolean,
    activityStamp: Long,
    onClick: (String) -> Unit,
    onLongClick: (String) -> Unit,
    speed: Float,
    onGestureTap: (CustomButton) -> Unit,
    onGestureChoose: (CustomButton, Float) -> Unit,
    onMenuOpenChange: (Boolean) -> Unit,
    onTripleTap: (CustomButton, Int) -> Unit,
    onFieldLongPress: (CustomButton, Int) -> Unit,
    onSpeedChoose: (Float, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val d = density.density
    val menu = remember { GestureMenuState() }
    val speedBar = rememberSpeedBarState()
    val openId = menu.id ?: speedBar.id
    LaunchedEffect(openId) { onMenuOpenChange(openId != null) }
    LaunchedEffect(controlsVisible, allowAlwaysOnTop) {
        // blokada ekranu albo suwak głośności/jasności zamyka opcje
        if (!controlsVisible && !allowAlwaysOnTop) {
            menu.close()
            speedBar.close()
        }
    }
    BoxWithConstraints(modifier = modifier) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val items = buttons.map { it.button to it.isLeft }
        val centers = resolveButtonCenters(items, grid, wPx, hPx, d)
        val rects = centers.mapIndexed { i, c -> customButtonRect(c, buttons[i].button, grid, d) }
        val hits = resolveHitCells(items, rects, wPx, hPx)
        val buttonPx = customButtonMinSideDp(grid) * d
        val optionPx = gestureOptionSizeDp(grid) * d
        fun menuLayout(i: Int): GestureMenuLayout = gestureMenuLayout(
            kind = buttons[i].button.kind,
            center = centers[i],
            buttonSize = buttonPx,
            optionSize = optionPx,
            widthPx = wPx,
            heightPx = hPx,
            marginPx = 4f * d,
        )
        if (menu.waitingSince != 0L) {
            // dotknięcie obrazu zamyka opcje
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { menu.close() } })
        }
        if (speedBar.id != null) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { speedBar.close() } })
        }
        buttons.forEachIndexed { i, st ->
            val b = st.button
            val own = rects[i]
            val area = hits[i]
            val bounds = Rect(area.minOf { it.left }, area.minOf { it.top }, area.maxOf { it.right }, area.maxOf { it.bottom })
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
                    openId != null -> openId == b.id
                    controlsVisible -> true
                    !allowAlwaysOnTop || !b.alwaysOnTop -> false
                    else -> !expired
                }
                val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                if (b.hasGestureMenu) {
                    DisposableEffect(Unit) { onDispose { if (menu.id == b.id) menu.close() } }
                }
                if (b.isQuad) {
                    DisposableEffect(Unit) { onDispose { if (speedBar.id == b.id) speedBar.close() } }
                }
                // Przy krawędzi otwarty przycisk odsuwa się od niej, żeby opcje zmieściły się po obu stronach
                val shift = if (b.hasGestureMenu) menuLayout(i).let { it.center - it.anchor } else Offset.Zero
                val shiftProgress by animateFloatAsState(if (menu.id == b.id) 1f else 0f, tween(130), label = "gestureShift")
                val flash = rememberTripleFlash()
                val local = area.map { it.translate(-bounds.left, -bounds.top) }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
                        .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() }),
                ) {
                    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize()) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        clip = true
                                        shape = CellsShape(local)
                                    }
                                    .then(
                                        if (b.isTriple) {
                                            Modifier.tripleSeekInput(
                                                button = b,
                                                start = if (b.vertical) own.top - bounds.top else own.left - bounds.left,
                                                length = if (b.vertical) own.height else own.width,
                                                flash = flash,
                                                onTap = { onTripleTap(b, it) },
                                                onLongPress = { onFieldLongPress(b, it) },
                                            )
                                        } else if (b.isQuad) {
                                            Modifier.quadSpeedInput(
                                                button = b,
                                                start = own.left - bounds.left,
                                                areaX = bounds.left,
                                                widthPx = wPx,
                                                bar = speedBar,
                                                flash = flash,
                                                speed = speed,
                                                onChoose = onSpeedChoose,
                                                onFieldLongPress = { onFieldLongPress(b, it) },
                                            )
                                        } else if (b.hasGestureMenu) {
                                            Modifier.gestureButtonInput(
                                                buttonId = b.id,
                                                kind = b.kind,
                                                menu = menu,
                                                layout = menuLayout(i),
                                                areaOrigin = bounds.topLeft,
                                                interactionSource = src,
                                                onTap = { onGestureTap(b) },
                                                onChoose = { onGestureChoose(b, it) },
                                            )
                                        } else {
                                            Modifier.combinedClickable(
                                                interactionSource = src,
                                                indication = null,
                                                onClick = { onClick(b.id) },
                                                onLongClick = { onLongClick(b.id) },
                                            )
                                        },
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (own.left - bounds.left + shift.x * shiftProgress).roundToInt(),
                                            (own.top - bounds.top + shift.y * shiftProgress).roundToInt(),
                                        )
                                    }
                                    .size(with(density) { own.width.toDp() }, with(density) { own.height.toDp() }),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (b.isTriple) {
                                    TripleSeekPill(b, lit = flash.lit)
                                } else if (b.isQuad) {
                                    QuadSpeedPill(b, speed, lit = flash.lit)
                                } else {
                                    CustomButtonChip(
                                        button = b,
                                        grid = grid,
                                        modifier = Modifier.wrapContentSize(unbounded = true),
                                        interactionSource = src,
                                        speed = speed,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        val barIndex = buttons.indexOfFirst { it.id == speedBar.id }
        if (barIndex >= 0) {
            val b = buttons[barIndex].button
            val barW = minOf(SPEED_BAR_MAX_WIDTH_DP * d, wPx - 24 * d)
            val barH = SPEED_BAR_HEIGHT_DP * d
            val halfPill = quadSizeDp(b).height * d / 2f
            val above = centers[barIndex].y - halfPill - 4 * d - barH
            val top = if (above >= 0f) above else (centers[barIndex].y + halfPill + 4 * d).coerceAtMost(hPx - barH)
            val left = (centers[barIndex].x - barW / 2f).coerceAtMost(wPx - barW - 12 * d).coerceAtLeast(12 * d)
            SpeedBar(
                button = b,
                bar = speedBar,
                onChoose = { onSpeedChoose(it, false) },
                modifier = Modifier
                    .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(with(density) { barW.toDp() }, SPEED_BAR_HEIGHT_DP.dp),
            )
        }
        val openIndex = buttons.indexOfFirst { it.id == menu.id }
        if (openIndex >= 0) {
            val b = buttons[openIndex].button
            key(b.id) {
                GestureMenuLayer(
                    kind = b.kind,
                    menu = menu,
                    layout = menuLayout(openIndex),
                    heightPx = hPx,
                    currentSpeed = speed,
                    onTap = { onGestureTap(b) },
                    onChoose = { onGestureChoose(b, it) },
                )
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
    speed: Float,
    onGestureTap: (CustomButton) -> Unit,
    onGestureChoose: (CustomButton, Float) -> Unit,
    onTripleTap: (CustomButton, Int) -> Unit,
    onFieldLongPress: (CustomButton, Int) -> Unit,
    onSpeedChoose: (Float, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // W pionie nie ma miejsca na łuk: długie naciśnięcie pokazuje opcje w rzędzie, zaraz za przyciskiem.
    var expandedId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(expandedId) {
        if (expandedId != null) {
            delay(3000)
            expandedId = null
        }
    }
    val speedBar = rememberSpeedBarState()
    val barButton = buttons.firstOrNull { it.id == speedBar.id }?.button
    Column(modifier) {
        // Pasek prędkości nad rzędem: rząd stoi na dole ekranu, więc przyciski zostają pod palcem
        if (barButton != null) {
            SpeedBar(
                button = barButton,
                bar = speedBar,
                onChoose = { onSpeedChoose(it, false) },
                modifier = Modifier.fillMaxWidth().height(SPEED_BAR_HEIGHT_DP.dp),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .heightIn(max = 150.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
        ) {
            buttons.forEach { st ->
                key(st.button.id) {
                    if (st.button.isTriple) {
                        TripleSeekButton(st.button, onTap = { onTripleTap(st.button, it) }, onLongPress = { onFieldLongPress(st.button, it) })
                    } else if (st.button.isQuad) {
                        QuadSpeedButton(st.button, speed, speedBar, onChoose = onSpeedChoose, onFieldLongPress = { onFieldLongPress(st.button, it) })
                    } else {
                        CustomButtonChip(
                            button = st.button,
                            grid = grid,
                            onClick = {
                                if (st.button.hasGestureMenu) {
                                    expandedId = null
                                    onGestureTap(st.button)
                                } else {
                                    onClick(st.button.id)
                                }
                            },
                            onLongClick = {
                                if (st.button.hasGestureMenu) expandedId = st.button.id else onLongClick(st.button.id)
                            },
                            speed = speed,
                        )
                        if (expandedId == st.button.id) {
                            gestureOptions(st.button.kind).forEach { value ->
                                CustomButtonChip(
                                    button = CustomButton(id = "option", title = gestureValueLabel(st.button.kind, value), content = ""),
                                    grid = grid,
                                    onClick = {
                                        expandedId = null
                                        onGestureChoose(st.button, value)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
