package app.marlboroadvance.mpvex.ui.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToInt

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

/** Potrójny przycisk przewijania: 10 s, 30 s i 1 min w jednym. */
const val CB_KIND_TRIPLE_BACK_LIGHT = "triple_back_light"
const val CB_KIND_TRIPLE_BACK_DARK = "triple_back_dark"
const val CB_KIND_TRIPLE_FORWARD_LIGHT = "triple_forward_light"
const val CB_KIND_TRIPLE_FORWARD_DARK = "triple_forward_dark"
val CB_TRIPLE_KINDS = listOf(
    CB_KIND_TRIPLE_BACK_LIGHT,
    CB_KIND_TRIPLE_FORWARD_LIGHT,
    CB_KIND_TRIPLE_BACK_DARK,
    CB_KIND_TRIPLE_FORWARD_DARK,
)

/** Poczwórny przycisk prędkości: 1x, 1,25x, 1,5x i 2x w jednym, po przytrzymaniu pasek 1x-4x. */
const val CB_KIND_QUAD_SPEED = "quad_speed"
val CB_QUAD_GAP = 2..40
val CB_QUAD_LABEL = 7..28
val CB_QUAD_HEIGHT = 18..90

val CB_CONTENT_PERCENT = 40..100
val CB_OUTLINE = 0..8

fun tripleWidthRange(vertical: Boolean): IntRange = if (vertical) 20..120 else 60..340
fun tripleHeightRange(vertical: Boolean): IntRange = if (vertical) 54..340 else 18..90

/** Przyciski z opcjami rozkładanymi po przytrzymaniu. */
val CB_GESTURE_KINDS = listOf(CB_KIND_SEEK_BACK, CB_KIND_SEEK_FORWARD, CB_KIND_SPEED)
val CB_READY_KINDS = CB_GESTURE_KINDS + CB_TRIPLE_KINDS + CB_KIND_QUAD_SPEED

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
    // Dowolna pozycja środka w dp: od krawędzi swojej strony i od góry. -1 = według siatki (col/row).
    val posX: Int = -1,
    val posY: Int = -1,
    // To samo dla ekranu w pionie. -1 = według układu poziomego.
    val portraitX: Int = -1,
    val portraitY: Int = -1,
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
    // Tylko potrójny i poczwórny przycisk (razem z opacityPercent, bgColor i textColor); kolor 0 = domyślny
    val widthDp: Int = 170,
    val heightDp: Int = 36,
    val textOpacityPercent: Int = 100,
    val arrowColor: Int = 0,         // w poczwórnym: kolor bieżącej prędkości
    val flashColor: Int = 0,
    val vertical: Boolean = false,   // tylko potrójny: pola jedno pod drugim
    val contentPercent: Int = 100,   // tylko potrójny: wielkość napisów i strzałek, 100 = całe pole
    // Tylko poczwórny: szerokość wynika z odstępu i wielkości napisów
    val gapDp: Int = 10,
    val labelDp: Int = 14,
    val barOpacityPercent: Int = 60,
    val fields: List<PillField> = emptyList(), // potrójny i poczwórny; puste = domyślne, patrz pillFields
) {
    val isReady: Boolean get() = kind in CB_READY_KINDS
    val hasGestureMenu: Boolean get() = kind in CB_GESTURE_KINDS
    val isTriple: Boolean get() = kind in CB_TRIPLE_KINDS
    val isQuad: Boolean get() = kind == CB_KIND_QUAD_SPEED

    /** Kilka pól na jednym tle; rozmiar ma własny, niezależny od siatki. */
    val isPill: Boolean get() = isTriple || isQuad
    val isTripleLight: Boolean get() = kind == CB_KIND_TRIPLE_BACK_LIGHT || kind == CB_KIND_TRIPLE_FORWARD_LIGHT
    val isTripleForward: Boolean get() = kind == CB_KIND_TRIPLE_FORWARD_LIGHT || kind == CB_KIND_TRIPLE_FORWARD_DARK
    val isFree: Boolean get() = posX >= 0 && posY >= 0
    val isFreeInPortrait: Boolean get() = portraitX >= 0 && portraitY >= 0

    /** Czy przycisk ma własną pozycję w danym układzie ekranu. */
    fun isFreeOn(portrait: Boolean): Boolean = if (portrait) isFreeInPortrait else isFree

    fun placedOn(portrait: Boolean, x: Int, y: Int): CustomButton =
        if (portrait) copy(portraitX = x, portraitY = y) else copy(posX = x, posY = y)

    /** Zmiana ułożenia potrójnego przycisku: 170 x 36 odpowiada 50 x 126, inne rozmiary w tej samej proporcji. */
    fun turned(toVertical: Boolean): CustomButton {
        if (toVertical == vertical) return this
        val w = if (toVertical) heightDp * 50f / 36f else heightDp * 170f / 126f
        val h = if (toVertical) widthDp * 126f / 170f else widthDp * 36f / 50f
        return copy(
            vertical = toVertical,
            widthDp = w.roundToInt().coerceIn(tripleWidthRange(toVertical)),
            heightDp = h.roundToInt().coerceIn(tripleHeightRange(toVertical)),
        )
    }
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
    // Kontur napisów i strzałek wszystkich przycisków, także potrójnych i poczwórnego
    val outlineHalfDp: Int = 0,         // grubość co 0,5 dp, 0 = bez konturu
    val outlineColor: Int = 0,          // 0 = automatyczny: czarny, a przy ciemnym napisie biały
)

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
