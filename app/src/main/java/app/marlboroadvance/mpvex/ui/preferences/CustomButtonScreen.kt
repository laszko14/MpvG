package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SmartButton
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.marlboroadvance.mpvex.preferences.AdvancedPreferences
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import androidx.compose.foundation.rememberScrollState
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import java.util.UUID
import androidx.compose.ui.res.stringResource
import app.marlboroadvance.mpvex.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import app.marlboroadvance.mpvex.ui.player.controls.CustomButtonChip
import app.marlboroadvance.mpvex.ui.player.controls.customButtonCellCenter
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
                        Text(
                            text = customButtonsTitle(editor),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (editor.pages.isRoot) backstack.removeLastOrNull() else editor.pages.back() }) {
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
            CustomButtonSettings(editor, Modifier.fillMaxSize(), contentPadding = padding)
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
    val portraitScreen = Size(screen.height, screen.width)
    // Układ, który widać i który przesuwa się teraz na podglądzie albo na filmie
    val editedScreen = if (if (inPlayer) !isLandscape() else editor.previewPortrait) portraitScreen else screen

    // Rozmiar komórki zmienia też rozmiar przycisków: suwak staje, gdy ustawione przyciski zaczęłyby na siebie nachodzić
    fun changeCell(newGrid: CustomButtonGrid) {
        if (listOf(screen, portraitScreen).all { cellChangeFits(buttonSlots.toList(), grid, newGrid, it) }) grid = newGrid
    }

    // Miejsce dla nowego przycisku, gdy pozostałe są już rozstawione ręcznie
    fun CustomButton.inFreePlace(left: Boolean): CustomButton {
        val b = copy(col = -1, row = -1, posX = -1, posY = -1)
        if (b.isPill) return freeSpot(buttonSlots.toList(), b, left, grid, screen).let { (x, y) -> b.copy(posX = x, posY = y) }
        if (buttonSlots.none { it?.isFree == true }) return b
        return freeCell(buttonSlots.toList(), left, grid, screen).let { (col, row) -> b.copy(col = col, row = row) }
    }

    // Po zmianie ułożenia przycisk zajmuje inne miejsce i mógłby zakryć sąsiada
    fun turnedOntoOther(index: Int, updated: CustomButton, screen: Size): Boolean {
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
        val needsPlace = updated.isPill && !updated.isFree || turnedOntoOther(index, updated, screen)
        val button = if (updated.isFreeInPortrait && turnedOntoOther(index, updated, portraitScreen)) updated.placedOn(portrait = true, -1, -1) else updated
        if (needsPlace) buttonSlots[index] = null
        buttonSlots[index] = if (isNew || needsPlace) button.inFreePlace(index < CB_PER_SIDE) else button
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
                        contentPercent = from.contentPercent,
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
        val copy = b.copy(
            id = UUID.randomUUID().toString(),
            title = context.getString(R.string.cb_copy_title, b.title),
            portraitX = -1,
            portraitY = -1,
        ).inFreePlace(left)
        buttonSlots[target] = copy
        editor.openButton(copy.id)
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
        buttonSlots[target] = b.placedOn(portrait = true, -1, -1).inFreePlace(!left)
    }

    // Strona przycisku zostaje przy tym samym przycisku, a po jego zniknięciu (np. zmiana profilu) wraca do listy
    val pages = editor.pages
    val openSlot = editor.openButtonId?.let { id -> buttonSlots.indexOfFirst { it?.id == id } } ?: -1
    LaunchedEffect(pages.current, openSlot) {
        if (editor.openButtonId != null && openSlot < 0) pages.back()
        editor.selectedId = editor.openButtonId
    }

    fun addButton(b: CustomButton, preferLeft: Boolean): Boolean {
        val target = editor.firstEmpty(preferLeft) ?: editor.firstEmpty(!preferLeft)
        if (target == null) {
            noFreeSlot()
            return false
        }
        val left = target < CB_PER_SIDE
        buttonSlots[target] = if (b.isPill) {
            b.inFreePlace(left)
        } else {
            freeCell(buttonSlots.toList(), left, grid, screen).let { (col, row) -> b.copy(col = col, row = row) }
        }
        return true
    }

    PagedSettings(
        pages = pages,
        modifier = modifier,
        contentPadding = contentPadding,
        // Podczas filmu podglądem jest sam film
        preview = if (inPlayer) null else ({ ButtonLayoutPreview(editor, editedScreen) }),
    ) {
        when (pages.current) {
            "" -> FolderList(editor, portraitFilm = inPlayer && editedScreen.isPortrait)
            PAGE_MINE -> ButtonList(editor)
            PAGE_ADD -> AddButtonPage(
                slots = buttonSlots.toList(),
                grid = grid,
                onAdd = { kind ->
                    val b = readyButton(kind, context.getString(readyButtonTitle(kind)))
                    // Do przodu pod prawą ręką, reszta po lewej
                    addButton(b, preferLeft = !b.isTripleForward)
                },
                onRemove = { kind ->
                    buttonSlots.indices.forEach { if (buttonSlots[it]?.kind == kind) buttonSlots[it] = null }
                },
                onAddLua = {
                    val b = CustomButton(title = context.getString(R.string.cb_new_button), content = "")
                    if (addButton(b, preferLeft = true)) editor.openButton(b.id)
                },
            )
            PAGE_LOOK -> SharedLookPage(pages, grid, onChange = { grid = it }, onCellChange = { changeCell(it) })
            PAGE_BUBBLES -> BubblesPage(editor.preferences)
            PAGE_BACKUP -> BackupPage(
                editor = editor,
                showFiles = !inPlayer,
                onNewProfile = { showNewProfile = true },
                onDeleteProfile = { showDeleteProfile = true },
                onImport = { importLauncher.launch(arrayOf("text/xml", "application/xml")) },
                onExport = { exportLauncher.launch("custom_buttons_${System.currentTimeMillis()}.xml") },
            )
            else -> buttonSlots.getOrNull(openSlot)?.let { button ->
                CustomButtonPage(
                    editor = editor,
                    button = button,
                    isLeft = openSlot < CB_PER_SIDE,
                    screen = editedScreen,
                    onChange = { saveButton(openSlot, it) },
                    onApplySizeToAll = { applyTripleSizeToAll(button) },
                    onDuplicate = { duplicate(openSlot) },
                    onMoveSide = { moveSide(openSlot) },
                    onDelete = {
                        buttonSlots[openSlot] = null
                        pages.back()
                    },
                )
            }
        }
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

internal fun readyButtonSummary(kind: String): Int = when (kind) {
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
internal fun landscapeScreenDp(): Size {
    val density = LocalDensity.current.density
    val window = LocalWindowInfo.current.containerSize
    return Size(maxOf(window.width, window.height) / density, minOf(window.width, window.height) / density)
}
private const val PAGE_MINE = "mine"
private const val PAGE_ADD = "add"
private const val PAGE_LOOK = "look"
private const val PAGE_BUBBLES = "bubbles"
private const val PAGE_BACKUP = "backup"

/** Tytuł otwartej strony ustawień. */
@Composable
fun customButtonsTitle(editor: CustomButtonsEditor): String = when (editor.pages.current) {
    "" -> stringResource(R.string.cb_title)
    PAGE_MINE -> stringResource(R.string.cb_folder_mine)
    PAGE_ADD -> stringResource(R.string.cb_folder_add)
    PAGE_LOOK -> stringResource(R.string.cb_folder_look)
    PAGE_BUBBLES -> stringResource(R.string.cb_folder_bubbles)
    PAGE_BACKUP -> stringResource(R.string.cb_folder_backup)
    else -> editor.slots.firstOrNull { it?.id == editor.openButtonId }?.title.orEmpty()
}

@Composable
private fun isLandscape(): Boolean = LocalWindowInfo.current.containerSize.let { it.width > it.height }

@Composable
private fun shapeName(shape: Int): String = stringResource(
    when (shape) {
        CB_SHAPE_SQUARE -> R.string.cb_shape_square
        CB_SHAPE_CIRCLE -> R.string.cb_shape_circle
        else -> R.string.cb_shape_pill
    },
)

@Composable
private fun styleName(style: Int): String = stringResource(if (style == CB_STYLE_GLASS3D) R.string.cb_style_glass3d else R.string.cb_style_flat)

@Composable
private fun FolderList(editor: CustomButtonsEditor, portraitFilm: Boolean) {
    val pages = editor.pages
    val grid = editor.grid
    val bubbles by editor.preferences.showButtonBubbles.collectAsState()
    val bubbleOpacity by editor.preferences.bubbleOpacityPercent.collectAsState()
    val luaEnabled by koinInject<AdvancedPreferences>().enableLuaScripts.collectAsState()
    if (!luaEnabled) Text(stringResource(R.string.cb_lua_off_note), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    SettingsNote(stringResource(R.string.cb_preview_hint))
    if (portraitFilm) SettingsNote(stringResource(R.string.cb_portrait_hint))
    FolderRow(
        Icons.AutoMirrored.Outlined.FormatListBulleted,
        stringResource(R.string.cb_folder_mine),
        stringResource(R.string.cb_folder_mine_summary, editor.slots.count { it != null }),
    ) { pages.open(PAGE_MINE) }
    FolderRow(Icons.Outlined.Add, stringResource(R.string.cb_folder_add), stringResource(R.string.cb_folder_add_summary)) { pages.open(PAGE_ADD) }
    FolderRow(
        Icons.Outlined.Palette,
        stringResource(R.string.cb_folder_look),
        stringResource(R.string.cb_folder_look_summary, styleName(grid.bgStyle), shapeName(grid.shape), grid.sizePercent),
    ) { pages.open(PAGE_LOOK) }
    FolderRow(
        Icons.Outlined.ChatBubbleOutline,
        stringResource(R.string.cb_folder_bubbles),
        stringResource(if (bubbles) R.string.cb_folder_bubbles_on else R.string.cb_folder_bubbles_off, bubbleOpacity),
    ) { pages.open(PAGE_BUBBLES) }
    FolderRow(
        Icons.Outlined.FolderOpen,
        stringResource(R.string.cb_folder_backup),
        stringResource(R.string.cb_folder_backup_summary, editor.profiles.active),
    ) { pages.open(PAGE_BACKUP) }
}

/** Przyciski z lewej i prawej strony; dotknięcie otwiera ustawienia przycisku. */
@Composable
private fun ButtonList(editor: CustomButtonsEditor) {
    listOf(R.string.cb_left_side to (0 until CB_PER_SIDE), R.string.cb_right_side to (CB_PER_SIDE until CB_TOTAL)).forEach { (label, range) ->
        val buttons = range.mapNotNull { editor.slots[it] }
        SettingsLabel(stringResource(label, buttons.size))
        buttons.forEach { b ->
            val kind = stringResource(if (b.isReady) R.string.cb_ready_label else R.string.cb_section_lua)
            val state = when {
                !b.enabled -> stringResource(R.string.cb_state_hidden)
                b.alwaysOnTop -> stringResource(R.string.cb_always_on_top)
                else -> null
            }
            FolderRow(
                if (b.isReady) Icons.Outlined.SmartButton else Icons.Outlined.Code,
                b.title,
                listOfNotNull(kind, state).joinToString(" · "),
            ) { editor.openButton(b.id) }
        }
    }
    Button(onClick = { editor.pages.open(PAGE_ADD) }) { Text(stringResource(R.string.cb_folder_add)) }
}

/** Gotowe przyciski dodawane i usuwane jednym dotknięciem oraz pusty na własny skrypt. */
@Composable
private fun AddButtonPage(
    slots: List<CustomButton?>,
    grid: CustomButtonGrid,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAddLua: () -> Unit,
) {
    val groups = listOf(
        R.string.cb_add_back to listOf(CB_KIND_TRIPLE_BACK_LIGHT, CB_KIND_TRIPLE_BACK_DARK, CB_KIND_SEEK_BACK),
        R.string.cb_add_forward to listOf(CB_KIND_TRIPLE_FORWARD_LIGHT, CB_KIND_TRIPLE_FORWARD_DARK, CB_KIND_SEEK_FORWARD),
        R.string.cb_add_speed to listOf(CB_KIND_QUAD_SPEED, CB_KIND_SPEED),
    )
    groups.forEach { (label, kinds) ->
        SettingsLabel(stringResource(label))
        kinds.forEach { kind ->
            val sample = readyButton(kind, "")
            val added = slots.any { it?.kind == kind }
            AddRow(
                title = stringResource(readyButtonTitle(kind)),
                summary = stringResource(readyButtonSummary(kind)),
                sample = { CustomButtonChip(sample, grid, speed = 1.5f) },
                wideSample = sample.isPill,
            ) {
                if (added) {
                    OutlinedButton(onClick = { onRemove(kind) }) { Text(stringResource(R.string.cb_ready_remove)) }
                } else {
                    Button(onClick = { onAdd(kind) }) { Text(stringResource(R.string.cb_ready_add)) }
                }
            }
        }
    }
    SettingsLabel(stringResource(R.string.cb_add_own))
    AddRow(stringResource(R.string.cb_add_lua), stringResource(R.string.cb_add_lua_summary)) {
        Button(onClick = onAddLua) { Text(stringResource(R.string.cb_ready_add)) }
    }
}

@Composable
private fun AddRow(
    title: String,
    summary: String,
    sample: (@Composable () -> Unit)? = null,
    wideSample: Boolean = false,
    action: @Composable () -> Unit,
) {
    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!wideSample) sample?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (wideSample) sample?.invoke()
                SettingsNote(summary)
            }
            action()
        }
    }
}

/** Wygląd wspólny dla zwykłych przycisków i siatka. */
@Composable
private fun SharedLookPage(
    pages: SettingsPages,
    grid: CustomButtonGrid,
    onChange: (CustomButtonGrid) -> Unit,
    onCellChange: (CustomButtonGrid) -> Unit,
) {
    SettingsNote(stringResource(R.string.cb_look_note))
    SettingsGroup(
        pages,
        "style",
        Icons.Outlined.Category,
        stringResource(R.string.cb_group_style),
        "${styleName(grid.bgStyle)}, ${shapeName(grid.shape).lowercase()}",
    ) {
        Text(stringResource(R.string.cb_bg_style), style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CB_STYLE_FLAT, CB_STYLE_GLASS3D).forEach { v ->
                FilterChip(selected = grid.bgStyle == v, onClick = { onChange(grid.copy(bgStyle = v)) }, label = { Text(styleName(v)) })
            }
        }
        Text(stringResource(R.string.cb_shape), style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CB_SHAPE_PILL, CB_SHAPE_SQUARE, CB_SHAPE_CIRCLE).forEach { v ->
                FilterChip(selected = grid.shape == v, onClick = { onChange(grid.copy(shape = v)) }, label = { Text(shapeName(v)) })
            }
        }
        if (grid.shape == CB_SHAPE_SQUARE) {
            CbSliderRow(stringResource(R.string.cb_corner), "${grid.squareCornerDp} dp", grid.squareCornerDp, 4..24) { onChange(grid.copy(squareCornerDp = it)) }
        }
        CbSliderRow(stringResource(R.string.cb_border), "${grid.borderDp} dp", grid.borderDp, 0..3) { onChange(grid.copy(borderDp = it)) }
    }
    SettingsGroup(
        pages,
        "size",
        Icons.Outlined.AspectRatio,
        stringResource(R.string.cb_group_size),
        stringResource(R.string.cb_size_summary, grid.sizePercent, grid.fontSp),
    ) {
        CbSliderRow(stringResource(R.string.cb_size), "${grid.sizePercent}%", grid.sizePercent, 50..200) { onChange(grid.copy(sizePercent = it)) }
        CbSwitchRow(stringResource(R.string.cb_uniform_size), stringResource(R.string.cb_uniform_size_summary), grid.uniformSize) {
            onChange(grid.copy(uniformSize = it))
        }
        CbSliderRow(stringResource(R.string.cb_font_size), "${grid.fontSp} sp", grid.fontSp, 9..28) { onChange(grid.copy(fontSp = it)) }
        CbSwitchRow(stringResource(R.string.cb_bold), null, grid.bold) { onChange(grid.copy(bold = it)) }
    }
    SettingsGroup(
        pages,
        "colors",
        Icons.Outlined.Palette,
        stringResource(R.string.cb_group_colors),
        stringResource(R.string.cb_colors_summary, grid.opacityPercent),
    ) {
        CbColorRow(stringResource(R.string.cb_bg_color), grid.bgColor) { onChange(grid.copy(bgColor = it)) }
        CbColorRow(stringResource(R.string.cb_text_color), grid.textColor) { onChange(grid.copy(textColor = it)) }
        CbSliderRow(stringResource(R.string.cb_opacity), "${grid.opacityPercent}%", grid.opacityPercent, 0..100) { onChange(grid.copy(opacityPercent = it)) }
        if (grid.bgStyle == CB_STYLE_GLASS3D) {
            CbSliderRow(stringResource(R.string.cb_edge_opacity), "${grid.edgeOpacityPercent}%", grid.edgeOpacityPercent, 0..100) {
                onChange(grid.copy(edgeOpacityPercent = it))
            }
        }
    }
    OutlineGroup(pages, grid, onChange)
    SettingsGroup(
        pages,
        "grid",
        Icons.Outlined.GridOn,
        stringResource(R.string.cb_section_grid),
        stringResource(R.string.cb_grid_summary, grid.cellWidthDp, grid.cellHeightDp),
    ) {
        CbSliderRow(stringResource(R.string.cb_cell_width), "${grid.cellWidthDp} dp", grid.cellWidthDp, 36..120) { onCellChange(grid.copy(cellWidthDp = it)) }
        CbSliderRow(stringResource(R.string.cb_cell_height), "${grid.cellHeightDp} dp", grid.cellHeightDp, 28..90) { onCellChange(grid.copy(cellHeightDp = it)) }
        CbSliderRow(stringResource(R.string.cb_margin_side), "${grid.marginSideDp} dp", grid.marginSideDp, 0..64) { onChange(grid.copy(marginSideDp = it)) }
        CbSliderRow(stringResource(R.string.cb_margin_top), "${grid.marginTopDp} dp", grid.marginTopDp, 0..120) { onChange(grid.copy(marginTopDp = it)) }
    }
    OutlinedButton(onClick = { onChange(CustomButtonGrid(lookMigrated = true)) }) { Text(stringResource(R.string.cb_look_reset)) }
}

@Composable
private fun BubblesPage(preferences: PlayerPreferences) {
    val opacity by preferences.bubbleOpacityPercent.collectAsState()
    val shown by preferences.showButtonBubbles.collectAsState()
    SettingsCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CbSwitchRow(
                stringResource(R.string.cb_button_bubbles),
                stringResource(R.string.cb_button_bubbles_summary),
                shown,
                preferences.showButtonBubbles::set,
            )
            CbSliderRow(stringResource(R.string.cb_bubble_opacity), "$opacity%", opacity, 10..100, preferences.bubbleOpacityPercent::set)
            SettingsNote(stringResource(R.string.cb_bubble_opacity_note))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupPage(
    editor: CustomButtonsEditor,
    showFiles: Boolean,
    onNewProfile: () -> Unit,
    onDeleteProfile: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
) {
    val profiles = editor.profiles
    SettingsLabel(stringResource(R.string.cb_profiles))
    SettingsNote(stringResource(R.string.cb_profiles_desc))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        profiles.profiles.keys.forEach { name ->
            FilterChip(selected = name == profiles.active, onClick = { if (name != profiles.active) editor.switchProfile(name) }, label = { Text(name) })
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onNewProfile) { Text(stringResource(R.string.cb_profile_new)) }
        if (profiles.profiles.size > 1) OutlinedButton(onClick = onDeleteProfile) { Text(stringResource(R.string.cb_profile_delete)) }
    }
    if (showFiles) {
        SettingsLabel(stringResource(R.string.cb_backup))
        SettingsNote(stringResource(R.string.cb_import_export_desc))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onImport) { Text(stringResource(R.string.action_import)) }
            Button(onClick = onExport) { Text(stringResource(R.string.action_export)) }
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
            "font=\"${grid.fontSp}\" bold=\"${if (grid.bold) 1 else 0}\" bgColor=\"${grid.bgColor}\" textColor=\"${grid.textColor}\" outline=\"${grid.outlineHalfDp}\" outlineColor=\"${grid.outlineColor}\"/>"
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
            sb.appendLine("    <portraitX>${button.portraitX}</portraitX>")
            sb.appendLine("    <portraitY>${button.portraitY}</portraitY>")
            sb.appendLine("    <width>${button.widthDp}</width>")
            sb.appendLine("    <height>${button.heightDp}</height>")
            sb.appendLine("    <textOpacity>${button.textOpacityPercent}</textOpacity>")
            sb.appendLine("    <arrowColor>${button.arrowColor}</arrowColor>")
            sb.appendLine("    <flashColor>${button.flashColor}</flashColor>")
            sb.appendLine("    <vertical>${button.vertical}</vertical>")
            sb.appendLine("    <contentPercent>${button.contentPercent}</contentPercent>")
            sb.appendLine("    <gap>${button.gapDp}</gap>")
            sb.appendLine("    <label>${button.labelDp}</label>")
            sb.appendLine("    <barOpacity>${button.barOpacityPercent}</barOpacity>")
            if (button.fields.isNotEmpty()) sb.appendLine("    <fields><![CDATA[${encodePillFields(button.fields)}]]></fields>")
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
        val kind = tag(x, "kind")?.takeIf { it in CB_READY_KINDS } ?: CB_KIND_LUA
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
            portraitX = (tag(x, "portraitX")?.toIntOrNull() ?: d.portraitX).coerceIn(-1, 4000),
            portraitY = (tag(x, "portraitY")?.toIntOrNull() ?: d.portraitY).coerceIn(-1, 4000),
            widthDp = (tag(x, "width")?.toIntOrNull() ?: d.widthDp).coerceIn(20, 340),
            heightDp = (tag(x, "height")?.toIntOrNull() ?: d.heightDp).coerceIn(18, 340),
            textOpacityPercent = (tag(x, "textOpacity")?.toIntOrNull() ?: d.textOpacityPercent).coerceIn(20, 100),
            arrowColor = tag(x, "arrowColor")?.toIntOrNull() ?: 0,
            flashColor = tag(x, "flashColor")?.toIntOrNull() ?: 0,
            vertical = tag(x, "vertical")?.toBoolean() ?: false,
            contentPercent = (tag(x, "contentPercent")?.toIntOrNull() ?: d.contentPercent).coerceIn(CB_CONTENT_PERCENT),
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
            kind = kind,
            fields = if (kind in CB_TRIPLE_KINDS || kind == CB_KIND_QUAD_SPEED) decodePillFields(cdata(x, "fields"), kind == CB_KIND_QUAD_SPEED) else emptyList(),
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
            outlineHalfDp = (attr("outline") ?: g.outlineHalfDp).coerceIn(CB_OUTLINE),
            outlineColor = attr("outlineColor") ?: 0,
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
