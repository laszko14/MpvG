package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.player.controls.CustomButtonChip
import app.marlboroadvance.mpvex.ui.player.controls.customButtonSizeDp
import app.marlboroadvance.mpvex.ui.player.controls.resolveButtonCenters
import app.marlboroadvance.mpvex.ui.player.controls.tripleCornerDp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PICK_RADIUS_DP = 30f
private const val PORTRAIT_PREVIEW_WIDTH = 0.42f

/** Czy po zmianie rozmiaru komórki przyciski, które na siebie nie nachodziły, nadal nie nachodzą. */
internal fun cellChangeFits(slots: List<CustomButton?>, old: CustomButtonGrid, new: CustomButtonGrid, screen: Size): Boolean {
    if (!old.uniformSize || slots.none { it?.isFreeOn(screen.isPortrait) == true }) return true
    val items = slots.mapIndexedNotNull { i, b -> b?.takeIf { it.enabled && it.title.isNotBlank() }?.let { it to (i < CB_PER_SIDE) } }
    fun placed(grid: CustomButtonGrid): List<PlacedButton> {
        return resolveButtonCenters(items, grid, screen.width, screen.height, 1f).mapIndexed { i, c ->
            val b = items[i].first
            val size = customButtonSizeDp(grid, b)
            PlacedButton(c.x, c.y, size.width, size.height, !b.isPill && grid.shape == CB_SHAPE_CIRCLE)
        }
    }
    val before = placed(old)
    val after = placed(new)
    for (i in after.indices) {
        for (j in 0 until i) {
            if (buttonsOverlap(after[i], after[j]) && !buttonsOverlap(before[i], before[j])) return false
        }
    }
    return true
}

/** Podgląd ekranu odtwarzacza, na którym każdy przycisk przesuwa się osobno: palcem albo strzałkami. */
@Composable
internal fun ButtonLayoutPreview(editor: CustomButtonsEditor, screen: Size) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to R.string.cb_screen_landscape, true to R.string.cb_screen_portrait).forEach { (portrait, label) ->
                FilterChip(
                    selected = editor.previewPortrait == portrait,
                    onClick = { editor.previewPortrait = portrait },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        // Pionowy ekran na całą szerokość byłby wyższy niż strona, więc ma podobną skalę co poziomy
        val fraction = if (screen.isPortrait) PORTRAIT_PREVIEW_WIDTH else 1f
        ButtonLayoutSurface(editor = editor, screen = screen, modifier = Modifier.fillMaxWidth(fraction).filmPreview(screen))
    }
}

/** Tło podglądu udające kadr filmu w proporcjach ekranu [screen]. */
internal fun Modifier.filmPreview(screen: Size): Modifier = this
    .fillMaxWidth()
    .aspectRatio(screen.width / screen.height)
    .clip(RoundedCornerShape(16.dp))
    .background(Brush.linearGradient(listOf(Color(0xFF2B3A55), Color(0xFF55402F), Color(0xFF1E2A2A))))

/** Strzałki przesuwające wybrany przycisk oraz cofanie przesunięć. */
@Composable
internal fun ButtonMoveControls(editor: CustomButtonsEditor, screen: Size) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (editor.selectedIndex(editor.shown(screen)) >= 0) {
            MoveRow(
                label = stringResource(R.string.cb_move_vertical),
                first = Icons.Filled.KeyboardArrowUp to stringResource(R.string.cb_move_btn_up),
                second = Icons.Filled.KeyboardArrowDown to stringResource(R.string.cb_move_btn_down),
                onMove = { editor.nudge(0f, it, screen) },
                onDone = { editor.commitMove(screen) },
            )
            MoveRow(
                label = stringResource(R.string.cb_move_horizontal),
                first = Icons.AutoMirrored.Filled.KeyboardArrowLeft to stringResource(R.string.cb_move_btn_left),
                second = Icons.AutoMirrored.Filled.KeyboardArrowRight to stringResource(R.string.cb_move_btn_right),
                onMove = { editor.nudge(it, 0f, screen) },
                onDone = { editor.commitMove(screen) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = editor.canUndo, onClick = { editor.undoMove() }) { Text(stringResource(R.string.cb_move_undo)) }
            OutlinedButton(enabled = editor.canResetPlaces, onClick = { editor.resetPlaces() }) { Text(stringResource(R.string.cb_move_reset)) }
        }
    }
}

/** Te same przyciski w prawdziwym rozmiarze na filmie, gdy otwarty jest panel ich ustawień. */
@Composable
fun ButtonLayoutOnVideo(editor: CustomButtonsEditor, speed: Float, onEmptyTap: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current.density
        val screen = Size(constraints.maxWidth / density, constraints.maxHeight / density)
        ButtonLayoutSurface(editor, screen, Modifier.fillMaxSize(), speed, onEmptyTap)
    }
}

/** Ekran [screen] (dp) przeskalowany do szerokości tego elementu, z przyciskami do przeciągania. */
@Composable
private fun ButtonLayoutSurface(
    editor: CustomButtonsEditor,
    screen: Size,
    modifier: Modifier,
    speed: Float = 1f,
    onEmptyTap: (() -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val grid = editor.grid
    val shown = editor.shown(screen)
    val current = shown.map { it.place }
    val selected = editor.selectedIndex(shown)
    val accent = MaterialTheme.colorScheme.primary
    val measurer = rememberTextMeasurer()
    val emptyTap by rememberUpdatedState(onEmptyTap)

    BoxWithConstraints(
        modifier = modifier
            .pointerInput(editor, screen) {
                val k = size.width / screen.width
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val at = down.position / k
                    val reach = PICK_RADIUS_DP * density / k
                    // Odległość od brzegu przycisku, bo potrójny jest dużo szerszy niż wyższy
                    fun gap(p: PlacedButton) =
                        Offset((abs(at.x - p.x) - p.w / 2f).coerceAtLeast(0f), (abs(at.y - p.y) - p.h / 2f).coerceAtLeast(0f)).getDistance()
                    val hit = editor.shown(screen)
                        .filter { abs(at.x - it.place.x) <= maxOf(it.place.w / 2f, reach) && abs(at.y - it.place.y) <= maxOf(it.place.h / 2f, reach) }
                        .minByOrNull { gap(it.place) }
                    if (hit == null) {
                        if (emptyTap != null && waitForUpOrCancellation() != null) emptyTap?.invoke()
                        return@awaitEachGesture
                    }
                    val id = hit.button.id
                    val grab = Offset(hit.place.x, hit.place.y) - at
                    fun moveTo(position: Offset) = (position / k + grab).let { editor.drag(id, it.x, it.y, screen) }
                    val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: run {
                        // Palec puszczony bez przesunięcia: dotknięcie otwiera ustawienia przycisku
                        if (currentEvent.changes.none { it.pressed || it.isConsumed }) editor.openButton(id)
                        return@awaitEachGesture
                    }
                    editor.grab(id)
                    try {
                        moveTo(start.position)
                        drag(start.id) { change ->
                            change.consume()
                            moveTo(change.position)
                        }
                    } finally {
                        editor.commitMove(screen)
                    }
                }
            }
            .drawWithContent {
                val k = size.width / screen.width
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                editor.live?.second?.let { m ->
                    m.guideX?.let { drawLine(accent, Offset(it * k, 0f), Offset(it * k, size.height), 1.dp.toPx(), pathEffect = dash) }
                    m.guideY?.let { drawLine(accent, Offset(0f, it * k), Offset(size.width, it * k), 1.dp.toPx(), pathEffect = dash) }
                }
                drawContent()
                if (selected >= 0) {
                    val s = current[selected]
                    val pad = 1.dp.toPx()
                    val w = s.w * k + 2 * pad
                    val h = s.h * k + 2 * pad
                    val b = shown[selected].button
                    val r = when {
                        b.isTriple -> tripleCornerDp(b) * k + pad
                        grid.shape == CB_SHAPE_SQUARE && !b.isPill -> 6.dp.toPx()
                        else -> h / 2f
                    }
                    drawRoundRect(accent, Offset(s.x * k - w / 2f, s.y * k - h / 2f), Size(w, h), CornerRadius(r, r), Stroke(1.5.dp.toPx()))
                    drawDistances(current, selected, k, measurer)
                }
            },
    ) {
        val kPx = constraints.maxWidth / screen.width
        val scale = kPx / density
        val boxW = grid.cellWidthDp * density
        val boxH = grid.cellHeightDp * density
        shown.forEach { (slot, b, p) ->
            key(b.id) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset((p.x * kPx - boxW / 2f).roundToInt(), (p.y * kPx - boxH / 2f).roundToInt()) }
                        .size(grid.cellWidthDp.dp, grid.cellHeightDp.dp)
                        .graphicsLayer(scaleX = scale, scaleY = scale)
                        .drawBehind { if (!b.isPill && (b.hitCols > 1 || b.hitRows > 1)) drawHitArea(b, slot < CB_PER_SIDE) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .wrapContentSize(unbounded = true)
                            .onSizeChanged { editor.sizes[b.id] = Size(it.width / density, it.height / density) },
                    ) {
                        CustomButtonChip(button = b, grid = grid, speed = speed)
                    }
                }
            }
        }
    }
}

/** Obszar kliknięcia większy niż sam przycisk. */
private fun DrawScope.drawHitArea(b: CustomButton, isLeft: Boolean) {
    val area = Size(size.width * b.hitCols.coerceIn(1, 6), size.height * b.hitRows.coerceIn(1, 6))
    val topLeft = Offset(if (isLeft) 0f else size.width - area.width, 0f)
    drawRect(Color.White.copy(alpha = 0.12f), topLeft, area)
    drawRect(
        Color.White.copy(alpha = 0.85f),
        topLeft,
        area,
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
    )
}

/** Odstęp (dp) od najbliższego przycisku w tej samej kolumnie i w tym samym rzędzie. */
private fun DrawScope.drawDistances(all: List<PlacedButton>, index: Int, k: Float, measurer: TextMeasurer) {
    val s = all[index]
    val others = all.filterIndexed { i, _ -> i != index }
    fun label(value: Float, at: Offset) {
        val text = measurer.measure("${value.roundToInt()}", TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold))
        val pad = 3.dp.toPx()
        val w = text.size.width + 2 * pad
        val x = (at.x - w / 2f).coerceIn(0f, size.width - w)
        val y = (at.y - text.size.height / 2f).coerceIn(0f, size.height - text.size.height)
        drawRoundRect(Color.Black.copy(alpha = 0.65f), Offset(x, y), Size(w, text.size.height.toFloat()), CornerRadius(pad, pad))
        drawText(text, topLeft = Offset(x + pad, y))
    }
    val side = 16.dp.toPx()
    others.filter { abs(it.x - s.x) < (it.w + s.w) / 4f && abs(it.y - s.y) >= (it.h + s.h) / 2f + 1f }
        .minByOrNull { abs(it.y - s.y) }?.let { o ->
            val (top, bottom) = if (o.y < s.y) o.y + o.h / 2f to s.y - s.h / 2f else s.y + s.h / 2f to o.y - o.h / 2f
            drawLine(Color.White, Offset(s.x * k, top * k), Offset(s.x * k, bottom * k), 1.dp.toPx())
            val dx = s.w * k / 2f + side
            label(bottom - top, Offset(s.x * k + if (s.x * k + dx + side > size.width) -dx else dx, (top + bottom) / 2f * k))
        }
    others.filter { abs(it.y - s.y) < (it.h + s.h) / 4f && abs(it.x - s.x) >= (it.w + s.w) / 2f + 1f }
        .minByOrNull { abs(it.x - s.x) }?.let { o ->
            val (left, right) = if (o.x < s.x) o.x + o.w / 2f to s.x - s.w / 2f else s.x + s.w / 2f to o.x - o.w / 2f
            drawLine(Color.White, Offset(left * k, s.y * k), Offset(right * k, s.y * k), 1.dp.toPx())
            val dy = s.h * k / 2f + side
            label(right - left, Offset((left + right) / 2f * k, s.y * k + if (s.y * k - dy < 0f) dy else -dy))
        }
}

@Composable
private fun MoveRow(
    label: String,
    first: Pair<ImageVector, String>,
    second: Pair<ImageVector, String>,
    onMove: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        MoveArrow(first.first, first.second, { onMove(-1f) }, onDone)
        MoveArrow(second.first, second.second, { onMove(1f) }, onDone)
    }
}

/** Dotknięcie przesuwa o krok, przytrzymanie przesuwa dalej. */
@Composable
private fun MoveArrow(icon: ImageVector, description: String, onStep: () -> Unit, onDone: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    val done by rememberUpdatedState(onDone)
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(56.dp, 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    scope.launch {
                        step()
                        delay(50)
                        done()
                    }
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        step()
                        val repeat = scope.launch {
                            delay(350)
                            while (true) {
                                step()
                                delay(45)
                            }
                        }
                        try {
                            tryAwaitRelease()
                        } finally {
                            repeat.cancel()
                            pressed = false
                            done()
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (pressed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
