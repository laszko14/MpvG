package app.marlboroadvance.mpvex.ui.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** 12 przycisków po każdej stronie: indeksy 0-11 = lewa, 12-23 = prawa. */
const val CB_PER_SIDE = 12
const val CB_TOTAL = CB_PER_SIDE * 2
const val CB_SLOTS_VERSION = 2

/** Kształt przycisku. */
const val CB_SHAPE_PILL = 0
const val CB_SHAPE_SQUARE = 1
const val CB_SHAPE_CIRCLE = 2

/** Styl tła (globalny). */
const val CB_STYLE_FLAT = 0
const val CB_STYLE_GLASS3D = 1

@Serializable
data class CustomButton(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val longPressContent: String = "",
    val onStartup: String = "",
    val enabled: Boolean = true,
    val alwaysOnTop: Boolean = false,
    // Pozycja w siatce (kolumna liczona od krawędzi swojej strony, rząd od góry). -1 = automatycznie.
    val col: Int = -1,
    val row: Int = -1,
    // Wygląd
    val sizePercent: Int = 100,      // 50..200
    val opacityPercent: Int = 55,    // przezroczystość tła 0..100 (100 = nieprzezroczyste)
    val shape: Int = CB_SHAPE_PILL,
    val fontSp: Int = 13,
    val bold: Boolean = true,
    val bgColor: Int = 0,            // 0 = domyślny (szkło)
    val textColor: Int = 0,          // 0 = domyślny
    val icon: String = "",           // klucz ikony, pusty = brak
    val iconOnly: Boolean = false,
    // Obszar kliknięcia w komórkach siatki: od komórki przycisku w stronę środka ekranu i w dół
    val hitCols: Int = 1,
    val hitRows: Int = 1,
    val autoHideSec: Int = 0,        // 0 = wyłączone; działa z "Zawsze na wierzchu"
)

/** Ustawienia całej siatki (wspólne dla wszystkich przycisków profilu). */
@Serializable
data class CustomButtonGrid(
    val cellWidthDp: Int = 56,
    val cellHeightDp: Int = 44,
    val marginSideDp: Int = 16,
    val marginTopDp: Int = 16,
    val borderDp: Int = 1,
    val squareCornerDp: Int = 12,
    // Mnożnik krycia tła wszystkich przycisków (100 = bez zmiany)
    val globalOpacityPercent: Int = 100,
    val bgStyle: Int = CB_STYLE_FLAT,   // CB_STYLE_FLAT / CB_STYLE_GLASS3D
    val uniformSize: Boolean = false,   // wszystkie przyciski o rozmiarze komórki siatki
)

@Serializable
data class CustomButtonSlots(
    val slots: List<CustomButton?> = List(CB_TOTAL) { null },
    val version: Int = 0,
    val grid: CustomButtonGrid = CustomButtonGrid(),
)

@Serializable
data class CustomButtonProfiles(
    val active: String = DEFAULT_PROFILE,
    val profiles: Map<String, String> = emptyMap(),
) {
    companion object {
        const val DEFAULT_PROFILE = "Domyślny"
    }
}

val customButtonJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun sideLabel(index: Int): String = if (index < CB_PER_SIDE) "L${index + 1}" else "P${index - CB_PER_SIDE + 1}"

private fun migrateOldSlots(old: List<CustomButton?>): List<CustomButton?> {
    // Stary układ: 8 miejsc (0-3 lewa, 4-7 prawa).
    val out = MutableList<CustomButton?>(CB_TOTAL) { null }
    old.forEachIndexed { i, b ->
        if (i < 4) out[i] = b else if (i < 8) out[CB_PER_SIDE + (i - 4)] = b
    }
    return out
}

/** Wczytuje zapisane przyciski (nowy, stary slotowy i najstarszy listowy format). */
fun parseCustomButtons(jsonString: String): CustomButtonSlots {
    if (jsonString.isBlank()) return CustomButtonSlots()
    runCatching {
        val d = customButtonJson.decodeFromString<CustomButtonSlots>(jsonString)
        val slots = if (d.version >= CB_SLOTS_VERSION) {
            d.slots.take(CB_TOTAL).let { it + List(CB_TOTAL - it.size) { null } }
        } else {
            migrateOldSlots(d.slots)
        }
        return d.copy(slots = slots, version = CB_SLOTS_VERSION)
    }
    runCatching {
        val old = customButtonJson.decodeFromString<List<CustomButton>>(jsonString)
        return CustomButtonSlots(migrateOldSlots(old), CB_SLOTS_VERSION)
    }
    return CustomButtonSlots(version = CB_SLOTS_VERSION)
}

fun encodeCustomButtons(data: CustomButtonSlots): String =
    customButtonJson.encodeToString(data.copy(version = CB_SLOTS_VERSION))

fun parseProfiles(jsonString: String): CustomButtonProfiles =
    runCatching { customButtonJson.decodeFromString<CustomButtonProfiles>(jsonString) }
        .getOrDefault(CustomButtonProfiles())

fun encodeProfiles(p: CustomButtonProfiles): String = customButtonJson.encodeToString(p)
