package app.marlboroadvance.mpvex.ui.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlin.math.abs
import kotlin.math.roundToInt

/** Co robi przytrzymanie pola w potrójnym i poczwórnym przycisku. */
const val PILL_LONG_DEFAULT = 0  // przewijanie: to samo co dotknięcie, prędkość: pasek 1x-4x
const val PILL_LONG_VALUE = 1    // przewinięcie o longValue sekund (ujemne = do tyłu) albo prędkość longValue
const val PILL_LONG_UNDO = 2     // cofnięcie ostatniego przewinięcia i jeszcze longValue sekund (tylko przewijanie)
const val PILL_LONG_LUA = 3      // skrypt longLua

const val PILL_MAX_FIELDS = 6
const val PILL_MAX_ARROWS = 6
const val PILL_MAX_LABEL = 12
val PILL_SECONDS = 1f..7200f
val PILL_SPEED = 0.25f..6f

/** Jedno pole przycisku. [value] to sekundy przewinięcia (kierunek ma cały przycisk) albo prędkość. */
@Serializable
data class PillField(
    val value: Float,
    val label: String = "",      // pusty = napis z wartości
    val arrows: Int = 0,         // tylko przewijanie
    val longMode: Int = PILL_LONG_DEFAULT,
    val longValue: Float = 0f,
    val longLua: String = "",
)

private val SPEED_FIELDS = listOf(1f, 1.25f, 1.5f, 2f).map { PillField(it) }
private val FORWARD_FIELDS = listOf(10f, 30f, 60f).mapIndexed { i, s -> PillField(s, arrows = i + 2) }
private val BACK_FIELDS = FORWARD_FIELDS.mapIndexed { i, f -> if (i == 0) f.copy(longMode = PILL_LONG_UNDO, longValue = 2f) else f }

/** Pola przycisku: własne albo, gdy nic nie zmieniono, domyślne dla jego rodzaju. */
val CustomButton.pillFields: List<PillField>
    get() = fields.ifEmpty {
        when {
            isQuad -> SPEED_FIELDS
            isTripleForward -> FORWARD_FIELDS
            else -> BACK_FIELDS
        }
    }

/** Zmiana liczby pól potrójnego przycisku zmienia też jego długość, żeby pola zachowały swój rozmiar. */
fun CustomButton.withPillFields(new: List<PillField>): CustomButton {
    val old = pillFields.size
    if (!isTriple || new.size == old) return copy(fields = new)
    fun scaled(length: Int, range: IntRange) = (length * new.size / old.toFloat()).roundToInt().coerceIn(range)
    return if (vertical) {
        copy(fields = new, heightDp = scaled(heightDp, tripleHeightRange(true)))
    } else {
        copy(fields = new, widthDp = scaled(widthDp, tripleWidthRange(false)))
    }
}

/** Napis z liczby sekund: 45 s, 2 min, 1:30. */
fun secondsLabel(seconds: Int): String = when {
    seconds < 60 -> "$seconds s"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

fun encodePillFields(fields: List<PillField>): String =
    // "]]>" w skrypcie zakończyłoby sekcję CDATA
    customButtonJson.encodeToString(fields).replace("]]>", "]]\\u003e")

/** Pola z importowanego pliku, sprowadzone do dozwolonych wartości; uszkodzone = domyślne. */
fun decodePillFields(json: String, speed: Boolean): List<PillField> {
    if (json.isBlank()) return emptyList()
    val range = if (speed) PILL_SPEED else PILL_SECONDS
    return runCatching { customButtonJson.decodeFromString<List<PillField>>(json) }.getOrDefault(emptyList())
        .take(PILL_MAX_FIELDS)
        .map { f ->
            f.copy(
                value = f.value.coerceIn(range),
                label = f.label.take(PILL_MAX_LABEL),
                arrows = f.arrows.coerceIn(0, PILL_MAX_ARROWS),
                longMode = f.longMode.takeIf { it in PILL_LONG_DEFAULT..PILL_LONG_LUA && !(speed && it == PILL_LONG_UNDO) } ?: PILL_LONG_DEFAULT,
                longValue = if (f.longMode == PILL_LONG_VALUE && speed) f.longValue.coerceIn(range) else f.longValue.coerceIn(-PILL_SECONDS.endInclusive, PILL_SECONDS.endInclusive),
            )
        }
}

/** Liczba wpisana z klawiatury (przecinek lub kropka) albo null, gdy jest spoza zakresu. */
fun parsePillValue(text: String, range: ClosedFloatingPointRange<Float>, whole: Boolean): Float? {
    val value = text.trim().replace(',', '.').toFloatOrNull() ?: return null
    if (whole && abs(value - value.roundToInt()) > 0.001f) return null
    return value.takeIf { it in range }
}
