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

/** Rodzaj przycisku: zwykły (Lua) albo gotowy przycisk z gestem. */
const val CB_KIND_LUA = ""
const val CB_KIND_SEEK_BACK = "seek_back"
const val CB_KIND_SEEK_FORWARD = "seek_forward"
const val CB_KIND_SPEED = "speed"
val CB_READY_KINDS = listOf(CB_KIND_SEEK_BACK, CB_KIND_SEEK_FORWARD, CB_KIND_SPEED)

const val CB_MAX_GAP = 60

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
    val kind: String = CB_KIND_LUA,  // CB_KIND_*; gotowe przyciski nie używają kodu Lua
) {
    val isReady: Boolean get() = kind in CB_READY_KINDS
}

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
    // Globalny wygląd wszystkich przycisków (kolor można nadpisać w pojedynczym przycisku)
    val edgeOpacityPercent: Int = 100,  // Szkło 3D: krycie obwódki, połysku i cienia 0..100
    val lookMigrated: Boolean = false,  // false = stare dane: wygląd przejęty z przycisków przy wczytaniu
    val shape: Int = CB_SHAPE_PILL,
    val sizePercent: Int = 100,         // 50..200
    val opacityPercent: Int = 55,       // 0..100
    val fontSp: Int = 13,
    val bold: Boolean = true,
    val bgColor: Int = 0,               // 0 = domyślny
    val textColor: Int = 0,             // 0 = domyślny
    // Odstęp między przyciskami: rozsuwa komórki siatki, nie zmienia rozmiaru przycisków
    val gapXDp: Int = 0,                // 0..CB_MAX_GAP
    val gapYDp: Int = 0,
) {
    /** Odległość między środkami sąsiednich przycisków. */
    val stepXDp: Int get() = cellWidthDp + gapXDp
    val stepYDp: Int get() = cellHeightDp + gapYDp
}

private fun <T> mostCommon(values: List<T>, default: T): T =
    values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: default

/** Migruje wygląd i zdejmuje z przycisków kolory równe globalnym (żeby zmiana globalna działała na wszystkie). */
fun applyLookMigration(d: CustomButtonSlots): CustomButtonSlots {
    if (d.grid.lookMigrated) return d
    val g = migrateLook(d.slots, d.grid)
    val slots = d.slots.map { b ->
        b?.copy(
            bgColor = if (b.bgColor == g.bgColor) 0 else b.bgColor,
            textColor = if (b.textColor == g.textColor) 0 else b.textColor,
        )
    }
    return d.copy(slots = slots, grid = g)
}

/** Stare dane miały wygląd w każdym przycisku osobno: globalnie przejmujemy najczęstsze wartości. */
fun migrateLook(slots: List<CustomButton?>, grid: CustomButtonGrid): CustomButtonGrid {
    if (grid.lookMigrated) return grid
    val b = slots.filterNotNull()
    val d = CustomButtonGrid()
    if (b.isEmpty()) return grid.copy(lookMigrated = true)
    val op = mostCommon(b.map { it.opacityPercent }, d.opacityPercent) * grid.globalOpacityPercent / 100
    return grid.copy(
        lookMigrated = true,
        shape = mostCommon(b.map { it.shape }, d.shape),
        sizePercent = mostCommon(b.map { it.sizePercent }, d.sizePercent),
        opacityPercent = op.coerceIn(0, 100),
        globalOpacityPercent = 100,
        fontSp = mostCommon(b.map { it.fontSp }, d.fontSp),
        bold = mostCommon(b.map { it.bold }, d.bold),
        bgColor = mostCommon(b.map { it.bgColor }, 0),
        textColor = mostCommon(b.map { it.textColor }, 0),
    )
}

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
        return applyLookMigration(d.copy(slots = slots, version = CB_SLOTS_VERSION))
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
