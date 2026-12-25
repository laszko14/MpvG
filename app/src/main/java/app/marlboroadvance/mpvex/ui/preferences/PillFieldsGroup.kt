package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.player.controls.formatGestureNumber
import app.marlboroadvance.mpvex.ui.player.controls.speedFieldLabel
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DEFAULT_LONG_SECONDS = 5f
private const val DEFAULT_LONG_SPEED = 3f

/** Napis, który pole dostaje samo, gdy użytkownik nie wpisał własnego. */
private fun autoLabel(button: CustomButton, field: PillField): String =
    if (button.isQuad) speedFieldLabel(field.value) + "x" else secondsLabel(field.value.roundToInt())

/** Edycja pól potrójnego i poczwórnego przycisku: wartość, napis, strzałki i przytrzymanie, każde pole osobno. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PillFieldsGroup(pages: SettingsPages, button: CustomButton, onChange: (CustomButton) -> Unit) {
    val fields = button.pillFields
    var selected by remember(button.id) { mutableIntStateOf(0) }
    // Dodanie, usunięcie i przywrócenie pól zaczyna wpisywanie od nowa
    var revision by remember(button.id) { mutableIntStateOf(0) }
    val index = selected.coerceIn(fields.indices)

    fun save(new: List<PillField>) = onChange(button.withPillFields(new))

    SettingsGroup(
        pages,
        "fields",
        Icons.Outlined.TouchApp,
        stringResource(if (button.isQuad) R.string.cb_fields_speed else R.string.cb_fields_seek),
        fields.joinToString(" · ") { it.label.ifBlank { autoLabel(button, it) } },
    ) {
        Text(stringResource(R.string.cb_fields_pick), style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fields.forEachIndexed { i, f ->
                FilterChip(selected = i == index, onClick = { selected = i }, label = { Text(f.label.ifBlank { autoLabel(button, f) }) })
            }
            if (fields.size < PILL_MAX_FIELDS) {
                AssistChip(
                    onClick = {
                        save(fields + fields.last().copy(label = "", longMode = PILL_LONG_DEFAULT, longValue = 0f, longLua = ""))
                        selected = fields.size
                        revision++
                    },
                    label = { Text(stringResource(R.string.cb_field_add)) },
                    leadingIcon = { Icon(Icons.Outlined.Add, null) },
                )
            }
        }
        HorizontalDivider()

        key(button.id, index, revision) {
            FieldEditor(button, index, fields[index]) { new -> save(fields.mapIndexed { i, f -> if (i == index) new else f }) }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fields.size > 1) {
                OutlinedButton(
                    onClick = {
                        save(fields.filterIndexed { i, _ -> i != index })
                        selected = (index - 1).coerceAtLeast(0)
                        revision++
                    },
                ) { Text(stringResource(R.string.cb_field_remove)) }
            }
            if (button.fields.isNotEmpty()) {
                TextButton(
                    onClick = {
                        val defaults = button.copy(fields = emptyList()).pillFields
                        onChange(button.withPillFields(defaults).copy(fields = emptyList()))
                        selected = 0
                        revision++
                    },
                ) { Text(stringResource(R.string.cb_fields_reset)) }
            }
        }
    }
}

@Composable
private fun FieldEditor(button: CustomButton, index: Int, field: PillField, onChange: (PillField) -> Unit) {
    val speed = button.isQuad
    NumberField(
        label = stringResource(
            when {
                speed -> R.string.cb_field_speed
                button.isTripleForward -> R.string.cb_field_forward
                else -> R.string.cb_field_back
            },
        ),
        value = field.value,
        range = if (speed) PILL_SPEED else PILL_SECONDS,
        whole = !speed,
    ) { onChange(field.copy(value = it)) }

    OutlinedTextField(
        value = field.label,
        onValueChange = { onChange(field.copy(label = it.replace("\n", "").take(PILL_MAX_LABEL))) },
        label = { Text(stringResource(R.string.cb_field_label)) },
        placeholder = { Text(autoLabel(button, field)) },
        supportingText = { Text(stringResource(R.string.cb_field_label_note, autoLabel(button, field))) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )

    if (!speed) {
        CbSliderRow(
            stringResource(R.string.cb_field_arrows),
            if (field.arrows == 0) stringResource(R.string.cb_field_arrows_none) else "${field.arrows}",
            field.arrows,
            0..PILL_MAX_ARROWS,
        ) { if (it != field.arrows) onChange(field.copy(arrows = it)) }
    }
    LongPressEditor(button, index, field, onChange)
}

/** Opcja przytrzymania; [sign] rozróżnia przewijanie do tyłu i do przodu. */
private class LongChoice(val mode: Int, val label: Int, val sign: Int = 1, val start: Float = 0f)

private val SEEK_CHOICES = listOf(
    LongChoice(PILL_LONG_DEFAULT, R.string.cb_long_same),
    LongChoice(PILL_LONG_VALUE, R.string.cb_long_back, sign = -1, start = DEFAULT_LONG_SECONDS),
    LongChoice(PILL_LONG_VALUE, R.string.cb_long_forward, start = DEFAULT_LONG_SECONDS),
    LongChoice(PILL_LONG_UNDO, R.string.cb_long_undo, start = 2f),
    LongChoice(PILL_LONG_LUA, R.string.cb_long_lua),
)
private val SPEED_CHOICES = listOf(
    LongChoice(PILL_LONG_DEFAULT, R.string.cb_long_bar),
    LongChoice(PILL_LONG_VALUE, R.string.cb_long_speed, start = DEFAULT_LONG_SPEED),
    LongChoice(PILL_LONG_LUA, R.string.cb_long_lua),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LongPressEditor(button: CustomButton, index: Int, field: PillField, onChange: (PillField) -> Unit) {
    val choices = if (button.isQuad) SPEED_CHOICES else SEEK_CHOICES
    val sign = if (field.longMode == PILL_LONG_VALUE && field.longValue < 0f) -1 else 1
    val current = choices.firstOrNull { it.mode == field.longMode && it.sign == sign } ?: choices.first()

    Text(stringResource(R.string.cb_field_long_press), style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { choice ->
            FilterChip(
                selected = choice === current,
                onClick = { if (choice !== current) onChange(field.copy(longMode = choice.mode, longValue = choice.sign * choice.start)) },
                label = { Text(stringResource(choice.label)) },
            )
        }
    }
    key(current.mode, current.sign) {
        when (current.mode) {
            PILL_LONG_VALUE -> NumberField(
                label = stringResource(if (button.isQuad) R.string.cb_field_speed else if (sign < 0) R.string.cb_field_back else R.string.cb_field_forward),
                value = abs(field.longValue),
                range = if (button.isQuad) PILL_SPEED else PILL_SECONDS,
                whole = !button.isQuad,
            ) { onChange(field.copy(longValue = sign * it)) }
            PILL_LONG_UNDO -> NumberField(
                label = stringResource(R.string.cb_long_undo_extra),
                value = field.longValue,
                range = 0f..PILL_SECONDS.endInclusive,
                whole = true,
            ) { onChange(field.copy(longValue = it)) }
            PILL_LONG_LUA -> LuaField("${button.id}/$index", stringResource(R.string.cb_long_press_action), field.longLua) {
                onChange(field.copy(longLua = it))
            }
        }
    }
}

/** Liczba wpisywana z klawiatury; zapisuje się dopiero, gdy jest poprawna. */
@Composable
private fun NumberField(label: String, value: Float, range: ClosedFloatingPointRange<Float>, whole: Boolean, onChange: (Float) -> Unit) {
    fun text(v: Float) = if (whole) "${v.roundToInt()}" else formatGestureNumber(v)
    var draft by remember { mutableStateOf(text(value)) }
    val wrong = parsePillValue(draft, range, whole) == null
    OutlinedTextField(
        value = draft,
        onValueChange = { input ->
            draft = input
            parsePillValue(input, range, whole)?.let { if (it != value) onChange(it) }
        },
        label = { Text(label) },
        isError = wrong,
        supportingText = if (wrong) {
            { Text(stringResource(R.string.cb_field_range, text(range.start), text(range.endInclusive))) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = if (whole) KeyboardType.Number else KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
