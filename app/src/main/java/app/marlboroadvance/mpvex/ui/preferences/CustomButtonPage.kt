package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.player.controls.customButtonIcons
import app.marlboroadvance.mpvex.ui.player.controls.formatGestureNumber

/** Wszystkie ustawienia jednego przycisku. Każda zmiana zapisuje się od razu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomButtonPage(
    editor: CustomButtonsEditor,
    button: CustomButton,
    isLeft: Boolean,
    screen: Size,
    onChange: (CustomButton) -> Unit,
    onApplySizeToAll: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveSide: () -> Unit,
    onDelete: () -> Unit,
) {
    val pages = editor.pages
    val portrait = screen.isPortrait

    // Pusta nazwa ukryłaby przycisk w odtwarzaczu, więc zapisuje się dopiero niepusta
    var title by remember(button.id) { mutableStateOf(button.title) }
    OutlinedTextField(
        value = title,
        onValueChange = {
            title = it
            if (it.isNotBlank()) onChange(button.copy(title = it))
        },
        label = { Text(stringResource(R.string.cb_title_field)) },
        isError = title.isBlank(),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )

    if (button.isPill) {
        PillFieldsGroup(pages, button, onChange)
    } else if (button.isReady) {
        SettingsNote(stringResource(readyButtonSummary(button.kind)))
    } else {
        SettingsGroup(pages, "lua", Icons.Outlined.Code, stringResource(R.string.cb_group_lua), stringResource(R.string.cb_group_lua_summary)) {
            LuaField(button.id, stringResource(R.string.cb_tap_action), button.content) { onChange(button.copy(content = it)) }
            LuaField(button.id, stringResource(R.string.cb_long_press_action), button.longPressContent) { onChange(button.copy(longPressContent = it)) }
            LuaField(button.id, stringResource(R.string.cb_on_startup), button.onStartup) { onChange(button.copy(onStartup = it)) }
        }
    }

    SizeGroup(pages, button, onChange, onApplySizeToAll)
    ColorGroup(pages, button, onChange)
    OutlineGroup(pages, editor.grid) { editor.grid = it }

    SettingsGroup(
        pages,
        "visibility",
        Icons.Outlined.Visibility,
        stringResource(R.string.cb_group_visibility),
        stringResource(
            when {
                !button.enabled -> R.string.cb_enabled_summary_off
                button.alwaysOnTop -> R.string.cb_always_on_top
                else -> R.string.cb_visibility_normal
            },
        ),
    ) {
        CbSwitchRow(stringResource(R.string.cb_enabled), null, button.enabled) { onChange(button.copy(enabled = it)) }
        CbSwitchRow(stringResource(R.string.cb_always_on_top), stringResource(R.string.cb_always_on_top_summary), button.alwaysOnTop) {
            onChange(button.copy(alwaysOnTop = it))
        }
        if (button.alwaysOnTop) {
            CbSliderRow(
                stringResource(R.string.cb_auto_hide),
                if (button.autoHideSec == 0) stringResource(R.string.cb_auto_hide_off) else stringResource(R.string.cb_auto_hide_sec, button.autoHideSec),
                button.autoHideSec,
                0..30,
            ) { onChange(button.copy(autoHideSec = it)) }
            SettingsNote(stringResource(R.string.cb_auto_hide_note))
        }
    }

    SettingsGroup(
        pages,
        "position",
        Icons.Outlined.OpenWith,
        stringResource(R.string.cb_position),
        when {
            portrait && button.isFreeInPortrait -> stringResource(R.string.cb_position_free, button.portraitX, button.portraitY)
            portrait -> stringResource(R.string.cb_position_from_landscape)
            button.isFree -> stringResource(R.string.cb_position_free, button.posX, button.posY)
            button.col >= 0 && button.row >= 0 -> stringResource(R.string.cb_position_cell, button.col + 1, button.row + 1)
            else -> stringResource(R.string.cb_position_auto)
        },
    ) {
        ButtonMoveControls(editor, screen)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onMoveSide) { Text(stringResource(if (isLeft) R.string.cb_move_right else R.string.cb_move_left)) }
            if (portrait) {
                if (button.isFreeInPortrait) {
                    TextButton(onClick = { onChange(button.placedOn(portrait = true, -1, -1)) }) { Text(stringResource(R.string.cb_position_reset)) }
                }
            } else if (button.isFree || (button.col >= 0 && button.row >= 0)) {
                TextButton(onClick = { onChange(button.copy(col = -1, row = -1, posX = -1, posY = -1)) }) {
                    Text(stringResource(R.string.cb_position_reset))
                }
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onDuplicate) { Text(stringResource(R.string.cb_duplicate)) }
        OutlinedButton(onClick = onDelete, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Text(stringResource(R.string.cb_delete_button))
        }
    }
}

/** Rozmiar, a w zwykłym przycisku ikona i obszar dotyku (rozmiar zwykłych jest we wspólnym wyglądzie). */
@Composable
private fun SizeGroup(pages: SettingsPages, button: CustomButton, onChange: (CustomButton) -> Unit, onApplySizeToAll: () -> Unit) {
    val hasIcon = !button.isPill && button.kind != CB_KIND_SPEED
    SettingsGroup(
        pages,
        "size",
        Icons.Outlined.AspectRatio,
        stringResource(
            when {
                button.isTriple -> R.string.cb_group_triple_size
                button.isQuad -> R.string.cb_group_quad_size
                hasIcon -> R.string.cb_group_icon
                else -> R.string.cb_group_hit_area
            },
        ),
        when {
            button.isTriple -> stringResource(
                R.string.cb_triple_size_summary,
                button.widthDp,
                button.heightDp,
                stringResource(if (button.vertical) R.string.cb_triple_vertical else R.string.cb_triple_horizontal),
            )
            button.isQuad -> stringResource(R.string.cb_quad_size_summary, button.heightDp, button.gapDp)
            else -> stringResource(R.string.cb_hit_area_summary, button.hitCols, button.hitRows)
        },
    ) {
        when {
            button.isTriple -> {
                Text(stringResource(R.string.cb_triple_direction), style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to R.string.cb_triple_horizontal, true to R.string.cb_triple_vertical).forEach { (vertical, label) ->
                        FilterChip(
                            selected = button.vertical == vertical,
                            onClick = { onChange(button.turned(vertical)) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                CbSliderRow(stringResource(R.string.cb_triple_width), "${button.widthDp} dp", button.widthDp, tripleWidthRange(button.vertical)) {
                    onChange(button.copy(widthDp = it))
                }
                CbSliderRow(stringResource(R.string.cb_triple_height), "${button.heightDp} dp", button.heightDp, tripleHeightRange(button.vertical)) {
                    onChange(button.copy(heightDp = it))
                }
                CbSliderRow(stringResource(R.string.cb_triple_content_size), "${button.contentPercent}%", button.contentPercent, CB_CONTENT_PERCENT) {
                    onChange(button.copy(contentPercent = it))
                }
                OutlinedButton(onClick = onApplySizeToAll) { Text(stringResource(R.string.cb_triple_apply_all)) }
            }
            button.isQuad -> {
                CbSliderRow(stringResource(R.string.cb_quad_gap), "${button.gapDp} dp", button.gapDp, CB_QUAD_GAP) { onChange(button.copy(gapDp = it)) }
                CbSliderRow(stringResource(R.string.cb_quad_label_size), "${button.labelDp} dp", button.labelDp, CB_QUAD_LABEL) {
                    onChange(button.copy(labelDp = it))
                }
                CbSliderRow(stringResource(R.string.cb_triple_height), "${button.heightDp} dp", button.heightDp, CB_QUAD_HEIGHT) {
                    onChange(button.copy(heightDp = it))
                }
            }
            else -> {
                if (hasIcon) IconPicker(button, onChange)
                CbSliderRow(stringResource(R.string.cb_hit_cols), "${button.hitCols}", button.hitCols, 1..6) { onChange(button.copy(hitCols = it)) }
                CbSliderRow(stringResource(R.string.cb_hit_rows), "${button.hitRows}", button.hitRows, 1..6) { onChange(button.copy(hitRows = it)) }
                SettingsNote(stringResource(R.string.cb_hit_area_note))
            }
        }
    }
}

@Composable
private fun IconPicker(button: CustomButton, onChange: (CustomButton) -> Unit) {
    Text(stringResource(R.string.cb_icon), style = MaterialTheme.typography.bodyLarge)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = button.icon.isEmpty(),
            onClick = { onChange(button.copy(icon = "")) },
            label = { Text(stringResource(R.string.cb_icon_none)) },
        )
        customButtonIcons.forEach { (key, vector) ->
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (button.icon == key) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    .clickable { onChange(button.copy(icon = key)) },
                contentAlignment = Alignment.Center,
            ) { Icon(vector, contentDescription = key, modifier = Modifier.size(22.dp)) }
        }
    }
    if (button.icon.isNotEmpty()) {
        CbSwitchRow(stringResource(R.string.cb_icon_only), null, button.iconOnly) { onChange(button.copy(iconOnly = it)) }
    }
}

@Composable
private fun ColorGroup(pages: SettingsPages, button: CustomButton, onChange: (CustomButton) -> Unit) {
    val ownColors = button.bgColor != 0 || button.textColor != 0
    SettingsGroup(
        pages,
        "colors",
        Icons.Outlined.Palette,
        stringResource(R.string.cb_group_colors),
        when {
            button.isPill -> stringResource(R.string.cb_colors_summary, button.opacityPercent)
            ownColors -> stringResource(R.string.cb_colors_own)
            else -> stringResource(R.string.cb_colors_shared)
        },
    ) {
        CbColorRow(stringResource(R.string.cb_bg_color), button.bgColor) { onChange(button.copy(bgColor = it)) }
        CbColorRow(stringResource(R.string.cb_text_color), button.textColor) { onChange(button.copy(textColor = it)) }
        if (button.isPill) {
            CbColorRow(stringResource(if (button.isQuad) R.string.cb_quad_current_color else R.string.cb_triple_arrow_color), button.arrowColor) {
                onChange(button.copy(arrowColor = it))
            }
            CbColorRow(stringResource(R.string.cb_triple_flash_color), button.flashColor) { onChange(button.copy(flashColor = it)) }
            CbSliderRow(stringResource(R.string.cb_opacity), "${button.opacityPercent}%", button.opacityPercent, 0..100) {
                onChange(button.copy(opacityPercent = it))
            }
            CbSliderRow(
                stringResource(if (button.isQuad) R.string.cb_quad_text_opacity else R.string.cb_triple_text_opacity),
                "${button.textOpacityPercent}%",
                button.textOpacityPercent,
                20..100,
            ) { onChange(button.copy(textOpacityPercent = it)) }
            if (button.isQuad) {
                CbSliderRow(stringResource(R.string.cb_quad_bar_opacity), "${button.barOpacityPercent}%", button.barOpacityPercent, 20..100) {
                    onChange(button.copy(barOpacityPercent = it))
                }
            }
        } else {
            SettingsNote(stringResource(R.string.cb_own_color_note))
        }
    }
}

/** Kontur napisów i strzałek, wspólny dla wszystkich przycisków. */
@Composable
internal fun OutlineGroup(pages: SettingsPages, grid: CustomButtonGrid, onChange: (CustomButtonGrid) -> Unit) {
    val width = if (grid.outlineHalfDp == 0) stringResource(R.string.cb_auto_hide_off) else formatGestureNumber(grid.outlineHalfDp / 2f) + " dp"
    SettingsGroup(pages, "outline", Icons.Outlined.BorderColor, stringResource(R.string.hud_group_outline), width) {
        CbSliderRow(stringResource(R.string.hud_outline_width), width, grid.outlineHalfDp, CB_OUTLINE) { onChange(grid.copy(outlineHalfDp = it)) }
        CbColorRow(stringResource(R.string.hud_outline_color), grid.outlineColor) { onChange(grid.copy(outlineColor = it)) }
        SettingsNote(stringResource(R.string.cb_outline_note))
    }
}

/** Pole ze skryptem: dotknięcie otwiera edytor na cały ekran, zamknięcie zapisuje. */
@Composable
internal fun LuaField(buttonId: String, label: String, code: String, onSave: (String) -> Unit) {
    var editing by remember(buttonId) { mutableStateOf(false) }
    LuaEditorEntryCard(label = label, code = code, onClick = { editing = true })
    if (editing) {
        LuaEditorDialog(label, code) {
            editing = false
            if (it != code) onSave(it)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LuaEditorDialog(label: String, code: String, onClose: (String) -> Unit) {
    var draft by remember { mutableStateOf(code) }
    Dialog(
        onDismissRequest = { onClose(draft) },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    },
                    navigationIcon = {
                        IconButton(onClick = { onClose(draft) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                    },
                    actions = {
                        IconButton(onClick = { onClose(draft) }) {
                            Icon(Icons.Default.Check, stringResource(R.string.done), tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                )
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
