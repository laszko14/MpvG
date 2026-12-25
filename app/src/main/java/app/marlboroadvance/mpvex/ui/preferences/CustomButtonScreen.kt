package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.UUID
import androidx.compose.ui.res.stringResource
import app.marlboroadvance.mpvex.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import app.marlboroadvance.mpvex.ui.player.controls.CustomButtonChip
import app.marlboroadvance.mpvex.ui.player.controls.customButtonCellCenter
import app.marlboroadvance.mpvex.ui.player.controls.customButtonIcons
import app.marlboroadvance.mpvex.ui.player.controls.customButtonRect
import app.marlboroadvance.mpvex.ui.player.controls.customButtonSizeDp
import app.marlboroadvance.mpvex.ui.player.controls.resolveButtonCenters
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalWindowInfo
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────────────────────
// Main Screen
// ─────────────────────────────────────────────────────────────────────────────

@Serializable
object CustomButtonScreen : Screen {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val backstack = LocalBackStack.current
        val preferences = koinInject<PlayerPreferences>()
        val editor = remember { CustomButtonsEditor(preferences) }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.cb_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.cb_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = backstack::removeLastOrNull) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            },
        ) { padding ->
            CustomButtonSettings(editor, contentPadding = padding)
        }
    }
}

/** Wszystkie ustawienia własnych przycisków. Z [inPlayer] w panelu podczas filmu, bez importu i eksportu pliku. */
@Composable
fun CustomButtonSettings(
    editor: CustomButtonsEditor,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    inPlayer: Boolean = false,
) {
    val context = LocalContext.current
    val buttonSlots = editor.slots
    var grid by editor::grid
    var profiles by editor::profiles

    // Import dialog state
    var showImportDialog by remember { mutableStateOf(false) }
    var importedSlots by remember { mutableStateOf<List<CustomButton?>>(emptyList()) }
    var importedGrid by remember { mutableStateOf<CustomButtonGrid?>(null) }
    var selectedImportSlots by remember { mutableStateOf<Set<Int>>(emptySet()) }

    // Profile dialogs
    var showNewProfile by remember { mutableStateOf(false) }
    var showDeleteProfile by remember { mutableStateOf(false) }
    var gridExpanded by remember { mutableStateOf(!inPlayer) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/xml")
    ) { uri ->
        uri?.let {
            runCatching {
                val xmlContent = buildXmlExport(buttonSlots.toList(), grid)
                context.contentResolver.openOutputStream(it)?.use { output ->
                    output.write(xmlContent.toByteArray())
                }
                Toast.makeText(context, context.getString(R.string.cb_export_success), Toast.LENGTH_SHORT).show()
            }.onFailure { e ->
                Toast.makeText(context, context.getString(R.string.advanced_export_failed, e.message.orEmpty()), Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            runCatching {
                val xmlContent = context.contentResolver.openInputStream(it)?.use { input ->
                    input.bufferedReader().readText()
                } ?: ""
                val (parsed, parsedGrid) = parseXmlImport(xmlContent)
                importedSlots = parsed
                importedGrid = parsedGrid
                selectedImportSlots = parsed.indices.filter { index -> parsed[index] != null }.toSet()
                showImportDialog = true
            }.onFailure { e ->
                Toast.makeText(context, context.getString(R.string.cb_read_failed, e.message.orEmpty()), Toast.LENGTH_LONG).show()
            }
        }
    }

    editor.AutoSave()

    val screen = landscapeScreenDp()

    // Rozmiar komórki zmienia też rozmiar przycisków: suwak staje, gdy ustawione przyciski zaczęłyby na siebie nachodzić
    fun changeCell(newGrid: CustomButtonGrid) {
        if (cellChangeFits(buttonSlots.toList(), grid, newGrid, screen)) grid = newGrid
    }

    // Miejsce dla nowego przycisku, gdy pozostałe są już rozstawione ręcznie
    fun CustomButton.inFreePlace(left: Boolean): CustomButton {
        val b = copy(col = -1, row = -1, posX = -1, posY = -1)
        if (b.isPill) return freeSpot(buttonSlots.toList(), b, left, grid, screen).let { (x, y) -> b.copy(posX = x, posY = y) }
        if (buttonSlots.none { it?.isFree == true }) return b
        return freeCell(buttonSlots.toList(), left, grid, screen).let { (col, row) -> b.copy(col = col, row = row) }
    }

    // Po zmianie ułożenia przycisk zajmuje inne miejsce i mógłby zakryć sąsiada
    fun turnedOntoOther(index: Int, updated: CustomButton): Boolean {
        val old = buttonSlots[index] ?: return false
        if (!old.isTriple || old.vertical == updated.vertical) return false
        val others = editor.shown(screen).filter { it.slot != index }.map { it.place }
        val center = resolveButtonCenters(listOf(updated to (index < CB_PER_SIDE)), grid, screen.width, screen.height, 1f).single()
        val size = customButtonSizeDp(grid, updated)
        return others.any { buttonsOverlap(it, PlacedButton(center.x, center.y, size.width, size.height, round = false)) }
    }

    fun saveButton(index: Int, updated: CustomButton) {
        val isNew = buttonSlots[index] == null
        // Potrójny i poczwórny nie pasują do komórki siatki, więc "automatycznie" znaczy dla nich: wolne miejsce
        val needsPlace = updated.isPill && !updated.isFree || turnedOntoOther(index, updated)
        if (needsPlace) buttonSlots[index] = null
        buttonSlots[index] = if (isNew || needsPlace) updated.inFreePlace(index < CB_PER_SIDE) else updated
    }

    /** Ułożenie, rozmiar i krycie jednego potrójnego przycisku dla wszystkich potrójnych. */
    fun applyTripleSizeToAll(from: CustomButton) {
        buttonSlots.indices.forEach { i ->
            val b = buttonSlots[i]
            if (b != null && b.isTriple) {
                saveButton(
                    i,
                    b.copy(
                        vertical = from.vertical,
                        widthDp = from.widthDp,
                        heightDp = from.heightDp,
                        opacityPercent = from.opacityPercent,
                        textOpacityPercent = from.textOpacityPercent,
                    ),
                )
            }
        }
    }

    fun noFreeSlot() = Toast.makeText(context, context.getString(R.string.cb_no_free_slot), Toast.LENGTH_SHORT).show()

    fun duplicate(index: Int) {
        val left = index < CB_PER_SIDE
        val b = buttonSlots[index]
        val target = editor.firstEmpty(left)
        if (b == null || target == null) {
            noFreeSlot()
            return
        }
        buttonSlots[target] = b.copy(
            id = UUID.randomUUID().toString(),
            title = context.getString(R.string.cb_copy_title, b.title),
        ).inFreePlace(left)
    }

    fun moveSide(index: Int) {
        val left = index < CB_PER_SIDE
        val b = buttonSlots[index]
        val target = editor.firstEmpty(!left)
        if (b == null || target == null) {
            noFreeSlot()
            return
        }
        buttonSlots[index] = null
        buttonSlots[target] = b.inFreePlace(!left)
    }

    val profilesItem: LazyListScope.() -> Unit = {
        item(key = "profiles") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.cb_profiles), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.cb_profiles_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        profiles.profiles.keys.forEach { name ->
                            FilterChip(
                                selected = name == profiles.active,
                                onClick = { if (name != profiles.active) editor.switchProfile(name) },
                                label = { Text(name) },
                            )
                        }
                        AssistChip(onClick = { showNewProfile = true }, label = { Text("+ " + stringResource(R.string.cb_profile_new)) })
                        if (profiles.profiles.size > 1) {
                            AssistChip(onClick = { showDeleteProfile = true }, label = { Text(stringResource(R.string.cb_profile_delete)) })
                        }
                    }
                }
            }
        }
    }

    LazyColumn(
        contentPadding = contentPadding,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (inPlayer) 4.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Spacer(Modifier.height(8.dp)) }

        // Podczas filmu najważniejszy jest układ, więc idzie na górę
        if (!inPlayer) profilesItem()

        // ── Podgląd układu ───────────────────────────────────────
        item(key = "preview") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.cb_preview_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    ButtonLayoutEditor(editor, screen)
                    val selected = editor.shown(screen).let { shown -> shown.getOrNull(editor.selectedIndex(shown)) }
                    if (selected != null) {
                        ButtonLookSettings(
                            button = selected.button,
                            isLeft = selected.slot < CB_PER_SIDE,
                            showAlwaysOnTop = true,
                            onStyleChange = { saveButton(selected.slot, it) },
                            onApplySizeToAll = { applyTripleSizeToAll(it) },
                            onDuplicate = { duplicate(selected.slot) },
                            onMoveSide = { moveSide(selected.slot) },
                        )
                    }
                }
            }
        }

        if (inPlayer) profilesItem()

        // ── Gotowe przyciski ─────────────────────────────────────
        item(key = "ready") {
            ReadyButtonsCard(
                slots = buttonSlots.toList(),
                grid = grid,
                onAdd = { kind ->
                    val b = readyButton(kind, context.getString(readyButtonTitle(kind)))
                    // Do przodu pod prawą ręką, reszta po lewej
                    val preferLeft = !b.isTripleForward
                    val target = editor.firstEmpty(preferLeft) ?: editor.firstEmpty(!preferLeft)
                    if (target == null) {
                        noFreeSlot()
                    } else {
                        val left = target < CB_PER_SIDE
                        buttonSlots[target] = if (b.isPill) {
                            b.inFreePlace(left)
                        } else {
                            freeCell(buttonSlots.toList(), left, grid, screen).let { (col, row) -> b.copy(col = col, row = row) }
                        }
                    }
                },
                onRemove = { kind ->
                    buttonSlots.indices.forEach { if (buttonSlots[it]?.kind == kind) buttonSlots[it] = null }
                },
            )
        }

        // ── Dymki ────────────────────────────────────────────────
        item(key = "bubbles") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val bubbleOpacity by editor.preferences.bubbleOpacityPercent.collectAsState()
                    val showButtonBubbles by editor.preferences.showButtonBubbles.collectAsState()
                    CbSwitchRow(
                        title = stringResource(R.string.cb_button_bubbles),
                        summary = stringResource(R.string.cb_button_bubbles_summary),
                        checked = showButtonBubbles,
                        onChange = editor.preferences.showButtonBubbles::set,
                    )
                    CbSliderRow(
                        stringResource(R.string.cb_bubble_opacity),
                        "$bubbleOpacity%",
                        bubbleOpacity,
                        10..100,
                        editor.preferences.bubbleOpacityPercent::set,
                    )
                    Text(
                        stringResource(R.string.cb_bubble_opacity_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ── Siatka i wygląd ──────────────────────────────────────
        item(key = "grid") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                onClick = { gridExpanded = !gridExpanded },
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.cb_grid_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.rotate(if (gridExpanded) 180f else 0f),
                        )
                    }
                    AnimatedVisibility(visible = gridExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                CustomButtonChip(
                                    button = CustomButton(title = "1,5", content = ""),
                                    grid = grid,
                                )
                            }
                            Text(stringResource(R.string.cb_bg_style), style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(CB_STYLE_FLAT to R.string.cb_style_flat, CB_STYLE_GLASS3D to R.string.cb_style_glass3d).forEach { (v, label) ->
                                    FilterChip(
                                        selected = grid.bgStyle == v,
                                        onClick = { grid = grid.copy(bgStyle = v) },
                                        label = { Text(stringResource(label)) },
                                    )
                                }
                            }
                            Text(stringResource(R.string.cb_shape), style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    CB_SHAPE_PILL to R.string.cb_shape_pill,
                                    CB_SHAPE_SQUARE to R.string.cb_shape_square,
                                    CB_SHAPE_CIRCLE to R.string.cb_shape_circle,
                                ).forEach { (v, label) ->
                                    FilterChip(
                                        selected = grid.shape == v,
                                        onClick = { grid = grid.copy(shape = v) },
                                        label = { Text(stringResource(label)) },
                                    )
                                }
                            }
                            CbSliderRow(stringResource(R.string.cb_size), "${grid.sizePercent}%", grid.sizePercent, 50..200) { grid = grid.copy(sizePercent = it) }
                            CbSwitchRow(
                                stringResource(R.string.cb_uniform_size),
                                stringResource(R.string.cb_uniform_size_summary),
                                grid.uniformSize,
                            ) { grid = grid.copy(uniformSize = it) }
                            CbSliderRow(stringResource(R.string.cb_opacity), "${grid.opacityPercent}%", grid.opacityPercent, 0..100) { grid = grid.copy(opacityPercent = it) }
                            if (grid.bgStyle == CB_STYLE_GLASS3D) {
                                CbSliderRow(stringResource(R.string.cb_edge_opacity), "${grid.edgeOpacityPercent}%", grid.edgeOpacityPercent, 0..100) { grid = grid.copy(edgeOpacityPercent = it) }
                            }
                            CbSliderRow(stringResource(R.string.cb_font_size), "${grid.fontSp} sp", grid.fontSp, 9..28) { grid = grid.copy(fontSp = it) }
                            CbSwitchRow(stringResource(R.string.cb_bold), null, grid.bold) { grid = grid.copy(bold = it) }
                            CbColorRow(stringResource(R.string.cb_bg_color), grid.bgColor) { grid = grid.copy(bgColor = it) }
                            CbColorRow(stringResource(R.string.cb_text_color), grid.textColor) { grid = grid.copy(textColor = it) }
                            CbSliderRow(stringResource(R.string.cb_border), "${grid.borderDp} dp", grid.borderDp, 0..3) { grid = grid.copy(borderDp = it) }
                            CbSliderRow(stringResource(R.string.cb_corner), "${grid.squareCornerDp} dp", grid.squareCornerDp, 4..24) { grid = grid.copy(squareCornerDp = it) }
                            HorizontalDividerWithLabel(stringResource(R.string.cb_section_grid))
                            CbSliderRow(stringResource(R.string.cb_cell_width), "${grid.cellWidthDp} dp", grid.cellWidthDp, 36..120) { changeCell(grid.copy(cellWidthDp = it)) }
                            CbSliderRow(stringResource(R.string.cb_cell_height), "${grid.cellHeightDp} dp", grid.cellHeightDp, 28..90) { changeCell(grid.copy(cellHeightDp = it)) }
                            CbSliderRow(stringResource(R.string.cb_margin_side), "${grid.marginSideDp} dp", grid.marginSideDp, 0..64) { grid = grid.copy(marginSideDp = it) }
                            CbSliderRow(stringResource(R.string.cb_margin_top), "${grid.marginTopDp} dp", grid.marginTopDp, 0..120) { grid = grid.copy(marginTopDp = it) }
                            TextButton(onClick = { grid = CustomButtonGrid(lookMigrated = true) }) { Text(stringResource(R.string.generic_reset)) }
                        }
                    }
                }
            }
        }

        // ── Lewa i prawa strona ──────────────────────────────────
        for (left in listOf(true, false)) {
            val range = if (left) 0 until CB_PER_SIDE else CB_PER_SIDE until CB_TOTAL
            val filled = range.filter { buttonSlots[it] != null }
            val shown = filled + listOfNotNull(editor.firstEmpty(left))
            item(key = if (left) "header_left" else "header_right") {
                Text(
                    text = stringResource(if (left) R.string.cb_left_side else R.string.cb_right_side, filled.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (left) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
            items(items = shown, key = { buttonSlots[it]?.id ?: if (left) "empty_left" else "empty_right" }) { index ->
                ButtonSlotCard(
                    slotLabel = sideLabel(index),
                    isLeft = left,
                    button = buttonSlots[index],
                    grid = grid,
                    onSave = { saveButton(index, it) },
                    onDelete = { buttonSlots[index] = null },
                    onDuplicate = { duplicate(index) },
                    onMoveSide = { moveSide(index) },
                    onApplySizeToAll = { applyTripleSizeToAll(it) },
                )
            }
        }

        // ── Import / eksport ─────────────────────────────────────
        if (!inPlayer) {
            item { Spacer(Modifier.height(8.dp)) }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cb_import_export),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.cb_import_export_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("text/xml", "application/xml")) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_import))
                            }
                            Button(
                                onClick = { exportLauncher.launch("custom_buttons_${System.currentTimeMillis()}.xml") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_export))
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    // Nowy profil
    if (showNewProfile) {
        var name by remember { mutableStateOf("") }
        val clean = name.trim()
        val taken = clean in profiles.profiles
        AlertDialog(
            onDismissRequest = { showNewProfile = false },
            title = { Text(stringResource(R.string.cb_profile_new)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text(stringResource(R.string.cb_profile_name)) },
                    singleLine = true,
                    isError = taken,
                )
            },
            confirmButton = {
                Row {
                    TextButton(
                        enabled = clean.isNotEmpty() && !taken,
                        onClick = {
                            val emptyJson = encodeCustomButtons(CustomButtonSlots(grid = grid))
                            profiles = profiles.copy(profiles = profiles.profiles + (clean to emptyJson))
                            showNewProfile = false
                            editor.switchProfile(clean)
                        },
                    ) { Text(stringResource(R.string.cb_profile_empty)) }
                    TextButton(
                        enabled = clean.isNotEmpty() && !taken,
                        onClick = {
                            val curJson = encodeCustomButtons(CustomButtonSlots(buttonSlots.toList(), grid = grid))
                            profiles = profiles.copy(profiles = profiles.profiles + (clean to curJson))
                            showNewProfile = false
                            editor.switchProfile(clean)
                        },
                    ) { Text(stringResource(R.string.cb_profile_copy)) }
                }
            },
            dismissButton = { TextButton(onClick = { showNewProfile = false }) { Text(stringResource(R.string.generic_cancel)) } },
        )
    }

    // Usuwanie profilu
    if (showDeleteProfile) {
        AlertDialog(
            onDismissRequest = { showDeleteProfile = false },
            title = { Text(stringResource(R.string.cb_profile_delete)) },
            text = { Text(stringResource(R.string.cb_profile_delete_confirm, profiles.active)) },
            confirmButton = {
                TextButton(onClick = {
                    val removed = profiles.active
                    val rest = profiles.profiles - removed
                    val next = rest.keys.first()
                    profiles = profiles.copy(profiles = rest, active = next)
                    showDeleteProfile = false
                    editor.switchProfile(next)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { showDeleteProfile = false }) { Text(stringResource(R.string.generic_cancel)) } },
        )
    }

    // Import selection dialog
    if (showImportDialog) {
        Dialog(
            onDismissRequest = { showImportDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ImportSelectionScreen(
                importedSlots = importedSlots,
                currentSlots = buttonSlots.toList(),
                selectedSlots = selectedImportSlots,
                onSlotToggle = { slotIndex ->
                    selectedImportSlots = if (selectedImportSlots.contains(slotIndex)) {
                        selectedImportSlots - slotIndex
                    } else {
                        selectedImportSlots + slotIndex
                    }
                },
                onConfirm = {
                    selectedImportSlots.forEach { slotIndex ->
                        if (slotIndex in importedSlots.indices) {
                            buttonSlots[slotIndex] = importedSlots[slotIndex]
                        }
                    }
                    importedGrid?.let { grid = it }
                    Toast.makeText(context, context.resources.getQuantityString(R.plurals.cb_imported_buttons, selectedImportSlots.size, selectedImportSlots.size), Toast.LENGTH_SHORT).show()
                    showImportDialog = false
                    selectedImportSlots = emptySet()
                },
                onDismiss = {
                    showImportDialog = false
                    selectedImportSlots = emptySet()
                }
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Gotowe przyciski i ich miejsce w układzie (edytor układu: ButtonLayoutEditor.kt)
// ─────────────────────────────────────────────────────────────────────────────

private fun readyButtonTitle(kind: String): Int = when (kind) {
    CB_KIND_SEEK_BACK -> R.string.cb_ready_seek_back
    CB_KIND_SEEK_FORWARD -> R.string.cb_ready_seek_forward
    CB_KIND_TRIPLE_BACK_LIGHT -> R.string.cb_triple_back_light
    CB_KIND_TRIPLE_BACK_DARK -> R.string.cb_triple_back_dark
    CB_KIND_TRIPLE_FORWARD_LIGHT -> R.string.cb_triple_forward_light
    CB_KIND_TRIPLE_FORWARD_DARK -> R.string.cb_triple_forward_dark
    CB_KIND_QUAD_SPEED -> R.string.cb_quad_speed
    else -> R.string.cb_ready_speed
}

private fun readyButtonSummary(kind: String): Int = when (kind) {
    CB_KIND_SEEK_BACK -> R.string.cb_ready_seek_back_summary
    CB_KIND_SEEK_FORWARD -> R.string.cb_ready_seek_forward_summary
    CB_KIND_TRIPLE_BACK_LIGHT, CB_KIND_TRIPLE_BACK_DARK -> R.string.cb_triple_back_summary
    CB_KIND_TRIPLE_FORWARD_LIGHT, CB_KIND_TRIPLE_FORWARD_DARK -> R.string.cb_triple_forward_summary
    CB_KIND_QUAD_SPEED -> R.string.cb_quad_speed_summary
    else -> R.string.cb_ready_speed_summary
}

private fun readyButton(kind: String, title: String): CustomButton {
    val b = CustomButton(title = title, content = "", kind = kind)
    return when (kind) {
        in CB_TRIPLE_KINDS -> b.copy(opacityPercent = 100)
        CB_KIND_QUAD_SPEED -> b.copy(opacityPercent = 100, heightDp = 30)
        CB_KIND_SEEK_BACK -> b.copy(icon = "rewind", iconOnly = true)
        CB_KIND_SEEK_FORWARD -> b.copy(icon = "forward", iconOnly = true)
        else -> b.copy(icon = "speed", iconOnly = true)
    }
}

/** Wolna komórka siatki najbliżej automatycznego rzędu, żeby nowy przycisk nie zakrył istniejącego. */
private fun freeCell(slots: List<CustomButton?>, isLeft: Boolean, grid: CustomButtonGrid, screen: Size): Pair<Int, Int> {
    val height = screen.height
    val items = slots.mapIndexedNotNull { i, b -> b?.let { it to (i < CB_PER_SIDE) } }
    val taken = takenRects(items, grid, screen)
    val maxRow = (floor((height - grid.marginTopDp) / grid.cellHeightDp).toInt() - 1).coerceAtLeast(0)
    val autoRow = floor((height * 0.65f - grid.marginTopDp) / grid.cellHeightDp).toInt().coerceIn(0, maxRow)
    val rows = (0..maxRow).sortedBy { abs(it - autoRow) }
    for (col in 0..5) {
        for (row in rows) {
            val (x, y) = customButtonCellCenter(isLeft, col, row, grid, screen.width, 1f)
            val cell = customButtonRect(Offset(x, y), CustomButton(title = "", content = ""), grid, 1f).deflate(0.5f)
            if (taken.none { it.overlaps(cell) }) return col to row
        }
    }
    return -1 to -1
}

/** Miejsca zajęte przez przyciski na ekranie (dp). */
private fun takenRects(items: List<Pair<CustomButton, Boolean>>, grid: CustomButtonGrid, screen: Size): List<Rect> =
    resolveButtonCenters(items, grid, screen.width, screen.height, 1f)
        .mapIndexed { i, center -> customButtonRect(center, items[i].first, grid, 1f) }

/** Wolne miejsce dla potrójnego albo poczwórnego przycisku (posX, posY), najbliżej 65% wysokości i krawędzi swojej strony. */
private fun freeSpot(
    slots: List<CustomButton?>,
    button: CustomButton,
    isLeft: Boolean,
    grid: CustomButtonGrid,
    screen: Size,
): Pair<Int, Int> {
    val taken = takenRects(slots.mapIndexedNotNull { i, b -> b?.let { it to (i < CB_PER_SIDE) } }, grid, screen)
    val size = customButtonRect(Offset.Zero, button, grid, 1f).size
    val preferredY = screen.height * 0.65f
    val minX = grid.marginSideDp + size.width / 2f
    val minY = size.height / 2f
    val rows = generateSequence(minY) { it + 8f }.takeWhile { it <= screen.height - size.height / 2f }.sortedBy { abs(it - preferredY) }.toList()
    var x = minX
    while (x <= screen.width - size.width / 2f) {
        val centerX = if (isLeft) x else screen.width - x
        for (y in rows) {
            val rect = Rect(Offset(centerX - size.width / 2f, y - size.height / 2f), size)
            if (taken.none { it.overlaps(rect) }) return x.roundToInt() to y.roundToInt()
        }
        x += 16f
    }
    return minX.roundToInt() to preferredY.roundToInt()
}

/** Ekran odtwarzacza (poziomo) w dp. */
@Composable
private fun landscapeScreenDp(): Size {
    val density = LocalDensity.current.density
    val window = LocalWindowInfo.current.containerSize
    return Size(maxOf(window.width, window.height) / density, minOf(window.width, window.height) / density)
}

/** Gotowe przyciski z gestem: dodawanie i usuwanie jednym dotknięciem. */
@Composable
private fun ReadyButtonsCard(
    slots: List<CustomButton?>,
    grid: CustomButtonGrid,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.cb_ready_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.cb_ready_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CB_READY_KINDS.forEach { kind ->
                val added = slots.any { it?.kind == kind }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val sample = readyButton(kind, "")
                    if (!sample.isPill) CustomButtonChip(button = sample, grid = grid, speed = 1.5f)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(readyButtonTitle(kind)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (sample.isPill) CustomButtonChip(sample, grid, Modifier.padding(vertical = 6.dp), speed = 1.5f)
                        Text(
                            stringResource(readyButtonSummary(kind)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (added) {
                        OutlinedButton(onClick = { onRemove(kind) }, shape = RoundedCornerShape(12.dp)) {
                            Text(stringResource(R.string.cb_ready_remove))
                        }
                    } else {
                        Button(onClick = { onAdd(kind) }, shape = RoundedCornerShape(12.dp)) {
                            Text(stringResource(R.string.cb_ready_add))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CbSliderRow(label: String, valueText: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(range.first, range.last)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

private val CB_COLOR_CHOICES = listOf(
    0xFF1E1E28.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF2962FF.toInt(), 0xFF00C853.toInt(),
    0xFFFF1744.toInt(), 0xFFFFAB00.toInt(), 0xFFAA00FF.toInt(), 0xFF00B8D4.toInt(),
)

@Composable
fun CbColorRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val selBorder = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            val idleBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(if (value == 0) selBorder else idleBorder, CircleShape)
                    .clickable { onChange(0) },
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.cb_color_auto), style = MaterialTheme.typography.labelSmall) }
            CB_COLOR_CHOICES.forEach { c ->
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .border(if (value == c) selBorder else idleBorder, CircleShape)
                        .clickable { onChange(c) },
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Slot card — always expandable; top bar is clean, all editing happens inline
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ButtonSlotCard(
    slotLabel: String,
    isLeft: Boolean,
    button: CustomButton?,
    grid: CustomButtonGrid,
    onSave: (CustomButton) -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveSide: () -> Unit,
    onApplySizeToAll: (CustomButton) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val buttonId  = button?.id ?: remember { java.util.UUID.randomUUID().toString() }
    var draftTitle     by remember(button?.id) { mutableStateOf(button?.title ?: "") }
    var draftContent   by remember(button?.id) { mutableStateOf(button?.content ?: "") }
    var draftLongPress by remember(button?.id) { mutableStateOf(button?.longPressContent ?: "") }
    var draftStartup   by remember(button?.id) { mutableStateOf(button?.onStartup ?: "") }
    var draftEnabled   by remember(button?.id) { mutableStateOf(button?.enabled ?: true) }
    var draftAlwaysOnTop by remember(button?.id, button?.alwaysOnTop) { mutableStateOf(button?.alwaysOnTop ?: false) }

    var activeLuaField by remember { mutableStateOf<String?>(null) }

    // Zachowuje pola wyglądu i pozycji z zapisanego przycisku; nadpisuje tylko pola tekstowe/Lua.
    fun buildButton(): CustomButton =
        (button ?: CustomButton(id = buttonId, title = "", content = "")).copy(
            title = draftTitle,
            content = draftContent,
            longPressContent = draftLongPress,
            onStartup = draftStartup,
            enabled = draftEnabled,
            alwaysOnTop = draftAlwaysOnTop,
        )

    val isPopulated = button != null
    val sideColor   = if (isLeft) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

    val cardColor by animateColorAsState(
        targetValue = when {
            expanded    -> MaterialTheme.colorScheme.surfaceContainerHigh
            isPopulated -> MaterialTheme.colorScheme.surfaceContainer
            else        -> MaterialTheme.colorScheme.surfaceContainerLowest
        },
        label = "cardColor",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape  = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        onClick = { expanded = !expanded },
    ) {
        Column(Modifier.fillMaxWidth()) {

            // ── Header row ────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(sideColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = slotLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = sideColor,
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    val titleAlpha = if (isPopulated && !draftEnabled) 0.4f else 1f
                    Text(
                        text = draftTitle.ifBlank { if (isPopulated) button!!.title else stringResource(R.string.cb_empty_slot) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isPopulated) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isPopulated)
                            MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha)
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                    val preview = draftContent.ifBlank { button?.content ?: "" }
                    if (button != null && button.isReady) {
                        Text(
                            text = stringResource(R.string.cb_ready_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                        )
                    } else if (preview.isNotBlank()) {
                        Text(
                            text = preview.lines().first().take(60),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                        )
                    }
                }

                if (isPopulated) {
                    FilledTonalIconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor   = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                }
            }

            // ── Expandable body ───────────────────────────────────────────────
            AnimatedVisibility(
                visible = expanded,
                enter   = expandVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeIn(),
                exit    = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
            ) {
                ButtonExpandedContent(
                    isPopulated    = isPopulated,
                    isLeft         = isLeft,
                    button         = button,
                    grid           = grid,
                    draftTitle     = draftTitle,
                    draftContent   = draftContent,
                    draftLongPress = draftLongPress,
                    draftStartup   = draftStartup,
                    draftEnabled   = draftEnabled,
                    draftAlwaysOnTop = draftAlwaysOnTop,
                    onAlwaysOnTopChange = { draftAlwaysOnTop = it },
                    onTitleChange   = { draftTitle   = it },
                    onEnabledChange = { draftEnabled = it },
                    onSave = {
                        onSave(buildButton())
                        expanded = false
                    },
                    onCollapse      = { expanded = false },
                    onOpenLuaEditor = { field -> activeLuaField = field },
                    onStyleChange   = { onSave(it) },
                    onDuplicate     = onDuplicate,
                    onMoveSide      = onMoveSide,
                    onApplySizeToAll = onApplySizeToAll,
                )
            }
        }
    }

    if (activeLuaField != null) {
        val fieldKey = activeLuaField!!
        val fieldLabel = when (fieldKey) {
            "content"   -> stringResource(R.string.cb_tap_action_at, slotLabel)
            "longPress" -> stringResource(R.string.cb_long_press_at, slotLabel)
            "startup"   -> stringResource(R.string.cb_on_startup_at, slotLabel)
            else        -> fieldKey
        }
        val fieldValue = when (fieldKey) {
            "content"   -> draftContent
            "longPress" -> draftLongPress
            "startup"   -> draftStartup
            else        -> ""
        }

        fun dismissAndSave() {
            // Save all drafts (including the field that was just edited) back to preferences
            if (draftTitle.isNotBlank()) {
                onSave(buildButton())
            }
            activeLuaField = null
        }

        Dialog(
            onDismissRequest = { dismissAndSave() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress      = true,
                dismissOnClickOutside   = false,
                decorFitsSystemWindows  = false,
            ),
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize()) {
                    TopAppBar(
                        title = {
                            Text(
                                text       = fieldLabel,
                                style      = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color      = MaterialTheme.colorScheme.primary,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { dismissAndSave() }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                            }
                        },
                        actions = {
                            IconButton(onClick = { dismissAndSave() }) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = stringResource(R.string.done),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                    val dialogScrollState = rememberScrollState()
                    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
                    
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .imePadding()
                    ) {
                        BasicTextField(
                            value         = fieldValue,
                            onValueChange = { newCode ->
                                when (fieldKey) {
                                    "content"   -> draftContent   = newCode
                                    "longPress" -> draftLongPress = newCode
                                    "startup"   -> draftStartup   = newCode
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(dialogScrollState)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}


// ─────────────────────────────────────────────────────────────────────────────
// Accordion body — works for empty AND populated slots
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ButtonExpandedContent(
    isPopulated: Boolean,
    isLeft: Boolean,
    button: CustomButton?,
    grid: CustomButtonGrid,
    draftTitle: String,
    draftContent: String,
    draftLongPress: String,
    draftStartup: String,
    draftEnabled: Boolean,
    draftAlwaysOnTop: Boolean,
    onAlwaysOnTopChange: (Boolean) -> Unit,
    onTitleChange: (String) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onCollapse: () -> Unit,
    onOpenLuaEditor: (String) -> Unit,
    onStyleChange: (CustomButton) -> Unit,
    onDuplicate: () -> Unit,
    onMoveSide: () -> Unit,
    onApplySizeToAll: (CustomButton) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalDividerWithLabel(stringResource(R.string.cb_section_button))

        OutlinedTextField(
            value         = draftTitle,
            onValueChange = onTitleChange,
            label         = { Text(stringResource(R.string.cb_title_field)) },
            modifier      = Modifier.fillMaxWidth(),
            singleLine    = true,
            shape         = RoundedCornerShape(12.dp),
        )

        val isReady = button?.isReady == true
        if (button != null && isReady) {
            Text(
                stringResource(readyButtonSummary(button.kind)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            HorizontalDividerWithLabel(stringResource(R.string.cb_section_lua))

            LuaEditorEntryCard(
                label      = stringResource(R.string.cb_tap_action),
                code       = draftContent,
                isRequired = true,
                onClick    = { onOpenLuaEditor("content") },
            )
            LuaEditorEntryCard(
                label   = stringResource(R.string.cb_long_press_action),
                code    = draftLongPress,
                onClick = { onOpenLuaEditor("longPress") },
            )
            LuaEditorEntryCard(
                label   = stringResource(R.string.cb_on_startup),
                code    = draftStartup,
                onClick = { onOpenLuaEditor("startup") },
            )
        }

        HorizontalDividerWithLabel(stringResource(R.string.settings))

        CbSwitchRow(
            title = stringResource(R.string.cb_enabled),
            summary = if (draftEnabled) stringResource(R.string.cb_enabled_summary_on) else stringResource(R.string.cb_enabled_summary_off),
            checked = draftEnabled,
            onChange = onEnabledChange,
        )
        CbSwitchRow(
            title = stringResource(R.string.cb_always_on_top),
            summary = stringResource(R.string.cb_always_on_top_summary),
            checked = draftAlwaysOnTop,
            onChange = onAlwaysOnTopChange,
        )

        Row(
            horizontalArrangement = Arrangement.End,
            modifier              = Modifier.fillMaxWidth(),
        ) {
            TextButton(onClick = onCollapse) { Text(stringResource(R.string.generic_cancel)) }
            Spacer(Modifier.width(8.dp))
            TextButton(
                onClick = onSave,
                enabled = draftTitle.isNotBlank(),
            ) {
                Text(if (isPopulated) stringResource(R.string.save) else stringResource(R.string.cb_add_button))
            }
        }

        if (button != null) {
            // Zmiany wyglądu i pozycji zapisują się od razu — podgląd na górze ekranu odświeża się na żywo.
            HorizontalDividerWithLabel(stringResource(R.string.cb_section_button_look))

            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                CustomButtonChip(button = button.copy(title = draftTitle.ifBlank { button.title }), grid = grid)
            }

            ButtonLookSettings(
                button = button,
                isLeft = isLeft,
                alwaysOnTop = draftAlwaysOnTop,
                onStyleChange = onStyleChange,
                onApplySizeToAll = onApplySizeToAll,
                onDuplicate = onDuplicate,
                onMoveSide = onMoveSide,
            )
        } else {
            Text(
                stringResource(R.string.cb_style_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Wygląd i pozycja jednego przycisku. Zmiany zapisują się od razu. */
@Composable
private fun ButtonLookSettings(
    button: CustomButton,
    isLeft: Boolean,
    onStyleChange: (CustomButton) -> Unit,
    onApplySizeToAll: (CustomButton) -> Unit,
    onDuplicate: () -> Unit,
    onMoveSide: () -> Unit,
    alwaysOnTop: Boolean = button.alwaysOnTop,
    showAlwaysOnTop: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (button.isTriple) {
            TripleLookSettings(button, onStyleChange, onApplySizeToAll)
        } else if (button.isQuad) {
            QuadLookSettings(button, onStyleChange)
        } else {
            CbSliderRow(stringResource(R.string.cb_hit_cols), "${button.hitCols}", button.hitCols, 1..6) {
                onStyleChange(button.copy(hitCols = it))
            }
            CbSliderRow(stringResource(R.string.cb_hit_rows), "${button.hitRows}", button.hitRows, 1..6) {
                onStyleChange(button.copy(hitRows = it))
            }
            Text(
                stringResource(R.string.cb_hit_area_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.cb_own_color_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CbColorRow(stringResource(R.string.cb_bg_color), button.bgColor) { onStyleChange(button.copy(bgColor = it)) }
            CbColorRow(stringResource(R.string.cb_text_color), button.textColor) { onStyleChange(button.copy(textColor = it)) }

            // Przycisk prędkości ma własną ikonę z bieżącą wartością
            if (button.kind != CB_KIND_SPEED) {
                Text(stringResource(R.string.cb_icon), style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = button.icon.isEmpty(),
                        onClick = { onStyleChange(button.copy(icon = "")) },
                        label = { Text(stringResource(R.string.cb_icon_none)) },
                    )
                    customButtonIcons.forEach { (key, vector) ->
                        val selected = button.icon == key
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                                .clickable { onStyleChange(button.copy(icon = key)) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(vector, contentDescription = key, modifier = Modifier.size(22.dp)) }
                    }
                }
                if (button.icon.isNotEmpty()) {
                    CbSwitchRow(
                        title = stringResource(R.string.cb_icon_only),
                        summary = null,
                        checked = button.iconOnly,
                        onChange = { onStyleChange(button.copy(iconOnly = it)) },
                    )
                }
            }
        }

        if (showAlwaysOnTop) {
            CbSwitchRow(
                title = stringResource(R.string.cb_always_on_top),
                summary = stringResource(R.string.cb_always_on_top_summary),
                checked = button.alwaysOnTop,
                onChange = { onStyleChange(button.copy(alwaysOnTop = it)) },
            )
        }
        if (alwaysOnTop) {
            CbSliderRow(
                stringResource(R.string.cb_auto_hide),
                if (button.autoHideSec == 0) stringResource(R.string.cb_auto_hide_off) else stringResource(R.string.cb_auto_hide_sec, button.autoHideSec),
                button.autoHideSec,
                0..30,
            ) { onStyleChange(button.copy(autoHideSec = it)) }
            Text(
                stringResource(R.string.cb_auto_hide_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HorizontalDividerWithLabel(stringResource(R.string.cb_position))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    button.isFree -> stringResource(R.string.cb_position_free, button.posX, button.posY)
                    button.col >= 0 && button.row >= 0 -> stringResource(R.string.cb_position_cell, button.col + 1, button.row + 1)
                    else -> stringResource(R.string.cb_position_auto)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (button.isFree || (button.col >= 0 && button.row >= 0)) {
                TextButton(onClick = { onStyleChange(button.copy(col = -1, row = -1, posX = -1, posY = -1)) }) {
                    Text(stringResource(R.string.cb_position_reset))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDuplicate, shape = RoundedCornerShape(12.dp)) { Text(stringResource(R.string.cb_duplicate)) }
            OutlinedButton(onClick = onMoveSide, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(if (isLeft) R.string.cb_move_right else R.string.cb_move_left))
            }
        }
    }
}

/** Rozmiar, krycie i kolory potrójnego przycisku. */
@Composable
private fun TripleLookSettings(button: CustomButton, onStyleChange: (CustomButton) -> Unit, onApplySizeToAll: (CustomButton) -> Unit) {
    Text(stringResource(R.string.cb_triple_direction), style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to R.string.cb_triple_horizontal, true to R.string.cb_triple_vertical).forEach { (vertical, label) ->
            FilterChip(
                selected = button.vertical == vertical,
                onClick = { if (button.vertical != vertical) onStyleChange(button.turned(vertical)) },
                label = { Text(stringResource(label)) },
            )
        }
    }
    CbSliderRow(stringResource(R.string.cb_triple_width), "${button.widthDp} dp", button.widthDp, tripleWidthRange(button.vertical)) {
        onStyleChange(button.copy(widthDp = it))
    }
    CbSliderRow(stringResource(R.string.cb_triple_height), "${button.heightDp} dp", button.heightDp, tripleHeightRange(button.vertical)) {
        onStyleChange(button.copy(heightDp = it))
    }
    CbSliderRow(stringResource(R.string.cb_opacity), "${button.opacityPercent}%", button.opacityPercent, 0..100) {
        onStyleChange(button.copy(opacityPercent = it))
    }
    CbSliderRow(stringResource(R.string.cb_triple_text_opacity), "${button.textOpacityPercent}%", button.textOpacityPercent, 20..100) {
        onStyleChange(button.copy(textOpacityPercent = it))
    }
    CbColorRow(stringResource(R.string.cb_bg_color), button.bgColor) { onStyleChange(button.copy(bgColor = it)) }
    CbColorRow(stringResource(R.string.cb_triple_flash_color), button.flashColor) { onStyleChange(button.copy(flashColor = it)) }
    CbColorRow(stringResource(R.string.cb_triple_arrow_color), button.arrowColor) { onStyleChange(button.copy(arrowColor = it)) }
    CbColorRow(stringResource(R.string.cb_text_color), button.textColor) { onStyleChange(button.copy(textColor = it)) }
    OutlinedButton(onClick = { onApplySizeToAll(button) }, shape = RoundedCornerShape(12.dp)) {
        Text(stringResource(R.string.cb_triple_apply_all))
    }
}

@Composable
private fun QuadLookSettings(button: CustomButton, onStyleChange: (CustomButton) -> Unit) {
    CbSliderRow(stringResource(R.string.cb_quad_gap), "${button.gapDp} dp", button.gapDp, CB_QUAD_GAP) {
        onStyleChange(button.copy(gapDp = it))
    }
    CbSliderRow(stringResource(R.string.cb_quad_label_size), "${button.labelDp} dp", button.labelDp, CB_QUAD_LABEL) {
        onStyleChange(button.copy(labelDp = it))
    }
    CbSliderRow(stringResource(R.string.cb_triple_height), "${button.heightDp} dp", button.heightDp, CB_QUAD_HEIGHT) {
        onStyleChange(button.copy(heightDp = it))
    }
    CbSliderRow(stringResource(R.string.cb_opacity), "${button.opacityPercent}%", button.opacityPercent, 0..100) {
        onStyleChange(button.copy(opacityPercent = it))
    }
    CbSliderRow(stringResource(R.string.cb_quad_text_opacity), "${button.textOpacityPercent}%", button.textOpacityPercent, 20..100) {
        onStyleChange(button.copy(textOpacityPercent = it))
    }
    CbSliderRow(stringResource(R.string.cb_quad_bar_opacity), "${button.barOpacityPercent}%", button.barOpacityPercent, 20..100) {
        onStyleChange(button.copy(barOpacityPercent = it))
    }
    CbColorRow(stringResource(R.string.cb_bg_color), button.bgColor) { onStyleChange(button.copy(bgColor = it)) }
    CbColorRow(stringResource(R.string.cb_triple_flash_color), button.flashColor) { onStyleChange(button.copy(flashColor = it)) }
    CbColorRow(stringResource(R.string.cb_quad_current_color), button.arrowColor) { onStyleChange(button.copy(arrowColor = it)) }
    CbColorRow(stringResource(R.string.cb_text_color), button.textColor) { onStyleChange(button.copy(textColor = it)) }
}

@Composable
fun CbSwitchRow(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier              = Modifier.fillMaxWidth(),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text  = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (summary != null) {
                Text(
                    text  = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun HorizontalDividerWithLabel(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        androidx.compose.material3.HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Text(
            text = " $label ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        androidx.compose.material3.HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Lua code entry card — tappable, shows preview
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LuaEditorEntryCard(
    label: String,
    code: String,
    isRequired: Boolean = false,
    onClick: () -> Unit,
) {
    val hasCode = code.isNotBlank()
    val borderColor = if (hasCode) 
        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    else 
        MaterialTheme.colorScheme.outlineVariant

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasCode)
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
            else
                MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        border = BorderStroke(1.5.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Code icon
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (hasCode) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Code,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (hasCode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                if (hasCode) {
                    Text(
                        text = code.lines().take(3).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.cb_tap_to_write_lua),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }

            // Arrow
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.rotate(-90f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Import Selection Screen
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSelectionScreen(
    importedSlots: List<CustomButton?>,
    currentSlots: List<CustomButton?>,
    selectedSlots: Set<Int>,
    onSlotToggle: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.cb_select_import_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.cb_select_import_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.generic_cancel),
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onConfirm,
                        enabled = selectedSlots.isNotEmpty(),
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(40.dp),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Icon(
                            Icons.Default.FileDownload,
                            contentDescription = stringResource(R.string.action_import),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            items(
                items = importedSlots.mapIndexedNotNull { index, button -> 
                    button?.let { index to it }
                },
                key = { (index, _) -> "import_button_$index" }
            ) { (index, button) ->
                val side = sideLabel(index)
                val isSelected = selectedSlots.contains(index)
                val willOverwrite = currentSlots.getOrNull(index) != null
                val sideColor = if (index < CB_PER_SIDE) 
                    MaterialTheme.colorScheme.primary 
                else 
                    MaterialTheme.colorScheme.tertiary

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected)
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else
                            MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = if (isSelected) 
                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    else null,
                    onClick = { onSlotToggle(index) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onSlotToggle(index) }
                        )
                        
                        Spacer(Modifier.width(12.dp))
                        
                        // Slot badge
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(sideColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = side,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = sideColor,
                            )
                        }
                        
                        Spacer(Modifier.width(16.dp))
                        
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = button.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            if (button.content.isNotBlank()) {
                                Text(
                                    text = button.content.lines().first().take(50),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (willOverwrite) {
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "⚠",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.cb_will_overwrite),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


// ─────────────────────────────────────────────────────────────────────────────
// XML Import/Export helpers
// ─────────────────────────────────────────────────────────────────────────────

private fun buildXmlExport(slots: List<CustomButton?>, grid: CustomButtonGrid): String {
    val sb = StringBuilder()
    sb.appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
    sb.appendLine("<customButtons version=\"$CB_SLOTS_VERSION\">")
    sb.appendLine(
        "  <grid cellWidth=\"${grid.cellWidthDp}\" cellHeight=\"${grid.cellHeightDp}\" marginSide=\"${grid.marginSideDp}\" " +
            "marginTop=\"${grid.marginTopDp}\" border=\"${grid.borderDp}\" corner=\"${grid.squareCornerDp}\" opacity=\"${grid.globalOpacityPercent}\" " +
            "style=\"${grid.bgStyle}\" uniform=\"${if (grid.uniformSize) 1 else 0}\" " +
            "look=\"1\" edge=\"${grid.edgeOpacityPercent}\" shape=\"${grid.shape}\" size=\"${grid.sizePercent}\" lookOpacity=\"${grid.opacityPercent}\" " +
            "font=\"${grid.fontSp}\" bold=\"${if (grid.bold) 1 else 0}\" bgColor=\"${grid.bgColor}\" textColor=\"${grid.textColor}\"/>"
    )

    slots.forEachIndexed { index, button ->
        if (button != null) {
            sb.appendLine("  <button slot=\"$index\">")
            sb.appendLine("    <id>${escapeXml(button.id)}</id>")
            sb.appendLine("    <title>${escapeXml(button.title)}</title>")
            sb.appendLine("    <enabled>${button.enabled}</enabled>")
            sb.appendLine("    <alwaysOnTop>${button.alwaysOnTop}</alwaysOnTop>")
            sb.appendLine("    <col>${button.col}</col>")
            sb.appendLine("    <row>${button.row}</row>")
            sb.appendLine("    <posX>${button.posX}</posX>")
            sb.appendLine("    <posY>${button.posY}</posY>")
            sb.appendLine("    <width>${button.widthDp}</width>")
            sb.appendLine("    <height>${button.heightDp}</height>")
            sb.appendLine("    <textOpacity>${button.textOpacityPercent}</textOpacity>")
            sb.appendLine("    <arrowColor>${button.arrowColor}</arrowColor>")
            sb.appendLine("    <flashColor>${button.flashColor}</flashColor>")
            sb.appendLine("    <vertical>${button.vertical}</vertical>")
            sb.appendLine("    <gap>${button.gapDp}</gap>")
            sb.appendLine("    <label>${button.labelDp}</label>")
            sb.appendLine("    <barOpacity>${button.barOpacityPercent}</barOpacity>")
            sb.appendLine("    <sizePercent>${button.sizePercent}</sizePercent>")
            sb.appendLine("    <opacityPercent>${button.opacityPercent}</opacityPercent>")
            sb.appendLine("    <shape>${button.shape}</shape>")
            sb.appendLine("    <fontSp>${button.fontSp}</fontSp>")
            sb.appendLine("    <bold>${button.bold}</bold>")
            sb.appendLine("    <bgColor>${button.bgColor}</bgColor>")
            sb.appendLine("    <textColor>${button.textColor}</textColor>")
            sb.appendLine("    <icon>${escapeXml(button.icon)}</icon>")
            sb.appendLine("    <iconOnly>${button.iconOnly}</iconOnly>")
            sb.appendLine("    <hitCols>${button.hitCols}</hitCols>")
            sb.appendLine("    <hitRows>${button.hitRows}</hitRows>")
            sb.appendLine("    <kind>${escapeXml(button.kind)}</kind>")
            sb.appendLine("    <autoHideSec>${button.autoHideSec}</autoHideSec>")
            sb.appendLine("    <content><![CDATA[${button.content}]]></content>")
            sb.appendLine("    <longPressContent><![CDATA[${button.longPressContent}]]></longPressContent>")
            sb.appendLine("    <onStartup><![CDATA[${button.onStartup}]]></onStartup>")
            sb.appendLine("  </button>")
        }
    }

    sb.appendLine("</customButtons>")
    return sb.toString()
}

/** Zwraca przyciski (24 miejsca) i ustawienia siatki, jeśli były w pliku. Stary plik (bez version) ma 8 miejsc. */
private fun parseXmlImport(xmlContent: String): Pair<List<CustomButton?>, CustomButtonGrid?> {
    val slots = MutableList<CustomButton?>(CB_TOTAL) { null }
    val isOld = !Regex("""<customButtons[^>]*\sversion="(\d+)"""").containsMatchIn(xmlContent)

    val buttonPattern = """<button\s+slot="(\d+)">(.*?)</button>""".toRegex(RegexOption.DOT_MATCHES_ALL)
    fun tag(xml: String, name: String): String? =
        """<$name>(.*?)</$name>""".toRegex(RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
    fun cdata(xml: String, name: String): String =
        """<$name><!\[CDATA\[(.*?)\]\]></$name>""".toRegex(RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1) ?: ""

    buttonPattern.findAll(xmlContent).forEach { buttonMatch ->
        val fileSlot = buttonMatch.groupValues[1].toIntOrNull() ?: return@forEach
        val slotIndex = if (isOld) {
            when (fileSlot) {
                in 0..3 -> fileSlot
                in 4..7 -> CB_PER_SIDE + (fileSlot - 4)
                else -> return@forEach
            }
        } else fileSlot
        if (slotIndex !in 0 until CB_TOTAL) return@forEach

        val x = buttonMatch.groupValues[2]
        val d = CustomButton(title = "", content = "")
        slots[slotIndex] = CustomButton(
            id = tag(x, "id")?.let { unescapeXml(it) } ?: UUID.randomUUID().toString(),
            title = tag(x, "title")?.let { unescapeXml(it) } ?: "",
            content = cdata(x, "content"),
            longPressContent = cdata(x, "longPressContent"),
            onStartup = cdata(x, "onStartup"),
            enabled = tag(x, "enabled")?.toBoolean() ?: true,
            alwaysOnTop = tag(x, "alwaysOnTop")?.toBoolean() ?: false,
            col = tag(x, "col")?.toIntOrNull() ?: d.col,
            row = tag(x, "row")?.toIntOrNull() ?: d.row,
            posX = (tag(x, "posX")?.toIntOrNull() ?: d.posX).coerceIn(-1, 4000),
            posY = (tag(x, "posY")?.toIntOrNull() ?: d.posY).coerceIn(-1, 4000),
            widthDp = (tag(x, "width")?.toIntOrNull() ?: d.widthDp).coerceIn(20, 340),
            heightDp = (tag(x, "height")?.toIntOrNull() ?: d.heightDp).coerceIn(18, 340),
            textOpacityPercent = (tag(x, "textOpacity")?.toIntOrNull() ?: d.textOpacityPercent).coerceIn(20, 100),
            arrowColor = tag(x, "arrowColor")?.toIntOrNull() ?: 0,
            flashColor = tag(x, "flashColor")?.toIntOrNull() ?: 0,
            vertical = tag(x, "vertical")?.toBoolean() ?: false,
            gapDp = (tag(x, "gap")?.toIntOrNull() ?: d.gapDp).coerceIn(CB_QUAD_GAP),
            labelDp = (tag(x, "label")?.toIntOrNull() ?: d.labelDp).coerceIn(CB_QUAD_LABEL),
            barOpacityPercent = (tag(x, "barOpacity")?.toIntOrNull() ?: d.barOpacityPercent).coerceIn(20, 100),
            sizePercent = (tag(x, "sizePercent")?.toIntOrNull() ?: d.sizePercent).coerceIn(50, 200),
            opacityPercent = (tag(x, "opacityPercent")?.toIntOrNull() ?: d.opacityPercent).coerceIn(0, 100),
            shape = (tag(x, "shape")?.toIntOrNull() ?: d.shape).coerceIn(0, 2),
            fontSp = (tag(x, "fontSp")?.toIntOrNull() ?: d.fontSp).coerceIn(8, 32),
            bold = tag(x, "bold")?.toBoolean() ?: d.bold,
            bgColor = tag(x, "bgColor")?.toIntOrNull() ?: 0,
            textColor = tag(x, "textColor")?.toIntOrNull() ?: 0,
            icon = tag(x, "icon")?.let { unescapeXml(it) } ?: "",
            iconOnly = tag(x, "iconOnly")?.toBoolean() ?: false,
            hitCols = (tag(x, "hitCols")?.toIntOrNull() ?: 1).coerceIn(1, 6),
            hitRows = (tag(x, "hitRows")?.toIntOrNull() ?: 1).coerceIn(1, 6),
            autoHideSec = (tag(x, "autoHideSec")?.toIntOrNull() ?: 0).coerceIn(0, 60),
            kind = tag(x, "kind")?.takeIf { it in CB_READY_KINDS } ?: CB_KIND_LUA,
        )
    }

    val grid = Regex("""<grid\s+([^>]*?)/>""").find(xmlContent)?.groupValues?.get(1)?.let { attrs ->
        fun attr(n: String) = Regex("""$n="(-?\d+)"""").find(attrs)?.groupValues?.get(1)?.toIntOrNull()
        val g = CustomButtonGrid()
        CustomButtonGrid(
            cellWidthDp = (attr("cellWidth") ?: g.cellWidthDp).coerceIn(36, 120),
            cellHeightDp = (attr("cellHeight") ?: g.cellHeightDp).coerceIn(28, 90),
            marginSideDp = (attr("marginSide") ?: g.marginSideDp).coerceIn(0, 64),
            marginTopDp = (attr("marginTop") ?: g.marginTopDp).coerceIn(0, 120),
            borderDp = (attr("border") ?: g.borderDp).coerceIn(0, 3),
            squareCornerDp = (attr("corner") ?: g.squareCornerDp).coerceIn(4, 24),
            globalOpacityPercent = (attr("opacity") ?: g.globalOpacityPercent).coerceIn(0, 100),
            bgStyle = (attr("style") ?: g.bgStyle).coerceIn(0, 1),
            uniformSize = (attr("uniform") ?: if (g.uniformSize) 1 else 0) == 1,
            edgeOpacityPercent = (attr("edge") ?: g.edgeOpacityPercent).coerceIn(0, 100),
            lookMigrated = attr("look") == 1,
            shape = (attr("shape") ?: g.shape).coerceIn(0, 2),
            sizePercent = (attr("size") ?: g.sizePercent).coerceIn(50, 200),
            opacityPercent = (attr("lookOpacity") ?: g.opacityPercent).coerceIn(0, 100),
            fontSp = (attr("font") ?: g.fontSp).coerceIn(8, 32),
            bold = (attr("bold") ?: if (g.bold) 1 else 0) == 1,
            bgColor = attr("bgColor") ?: 0,
            textColor = attr("textColor") ?: 0,
        )
    }
    val migrated = grid?.let { applyLookMigration(CustomButtonSlots(slots, CB_SLOTS_VERSION, it)) }
    return (migrated?.slots ?: slots) to migrated?.grid
}

private fun escapeXml(text: String): String {
    return text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

private fun unescapeXml(text: String): String {
    return text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}
