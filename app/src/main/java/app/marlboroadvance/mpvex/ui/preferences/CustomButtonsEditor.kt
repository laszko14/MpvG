package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.ui.player.controls.customButtonSizeDp
import app.marlboroadvance.mpvex.ui.player.controls.resolveButtonCenters
import kotlin.math.abs
import kotlin.math.roundToInt

private const val NUDGE_DP = 2f
private const val MAX_UNDO = 50
private const val BUTTON_PAGE = "button:"

private data class ButtonPlace(val col: Int, val row: Int, val posX: Int, val posY: Int, val portraitX: Int, val portraitY: Int)

private fun loadProfiles(preferences: PlayerPreferences, current: String): CustomButtonProfiles {
    var p = parseProfiles(preferences.customButtonProfiles.get())
    if (p.profiles.isEmpty()) {
        p = CustomButtonProfiles(CustomButtonProfiles.DEFAULT_PROFILE, mapOf(CustomButtonProfiles.DEFAULT_PROFILE to current))
    } else if (p.active !in p.profiles) {
        p = p.copy(profiles = p.profiles + (p.active to current))
    }
    return p
}

internal val Size.isPortrait: Boolean get() = height > width

/** Przycisk widoczny na ekranie: numer miejsca, dane i położenie. */
internal data class ShownButton(val slot: Int, val button: CustomButton, val place: PlacedButton)

/** Edytowane własne przyciski. Wspólne dla ekranu ustawień oraz panelu i podglądu w odtwarzaczu. */
class CustomButtonsEditor(internal val preferences: PlayerPreferences) {
    /** 24 miejsca: 0-11 lewa strona, 12-23 prawa strona. */
    val slots = mutableStateListOf<CustomButton?>()
    var grid by mutableStateOf(CustomButtonGrid())
    var profiles by mutableStateOf(CustomButtonProfiles())

    /** Otwarte ustawienia; dotknięcie przycisku na podglądzie albo na filmie otwiera jego stronę. */
    val pages = SettingsPages()

    val openButtonId: String? get() = pages.current.takeIf { it.startsWith(BUTTON_PAGE) }?.removePrefix(BUTTON_PAGE)

    /** Układ pokazywany na podglądzie w ustawieniach; podczas filmu decyduje położenie telefonu. */
    var previewPortrait by mutableStateOf(false)

    var selectedId by mutableStateOf<String?>(null)

    fun openButton(id: String) {
        selectedId = id
        if (openButtonId == null) pages.open(BUTTON_PAGE + id) else pages.replace(BUTTON_PAGE + id)
    }

    /** Chwycenie przycisku: gdy otwarte są ustawienia innego, przechodzą na ten chwycony. */
    internal fun grab(id: String) {
        if (openButtonId == null) selectedId = id else openButton(id)
    }

    /** Przesuwany przycisk; do [slots] trafia dopiero po puszczeniu palca. */
    internal var live by mutableStateOf<Pair<String, ButtonMove>?>(null)

    /** Prawdziwe rozmiary (dp): bez jednakowego rozmiaru szerokość zależy od napisu. */
    internal val sizes = mutableStateMapOf<String, Size>()

    private var undo by mutableStateOf<List<Map<String, ButtonPlace>>>(emptyList())
    private var initial by mutableStateOf<Map<String, ButtonPlace>>(emptyMap())

    init {
        val data = parseCustomButtons(preferences.customButtons.get())
        profiles = loadProfiles(preferences, preferences.customButtons.get().ifBlank { encodeCustomButtons(data) })
        load(data)
    }

    private fun load(data: CustomButtonSlots) {
        slots.clear()
        slots.addAll(data.slots)
        grid = data.grid
        live = null
        undo = emptyList()
        initial = places()
    }

    /** Zapis przy każdej zmianie (aktywny profil + ustawienia odtwarzacza). */
    @Composable
    fun AutoSave() {
        LaunchedEffect(this, slots.toList(), grid) {
            val json = encodeCustomButtons(CustomButtonSlots(slots.toList(), grid = grid))
            preferences.customButtons.set(json)
            profiles = profiles.copy(profiles = profiles.profiles + (profiles.active to json))
            preferences.customButtonProfiles.set(encodeProfiles(profiles))
        }
    }

    fun switchProfile(name: String) {
        val json = profiles.profiles[name] ?: return
        profiles = profiles.copy(active = name)
        load(parseCustomButtons(json))
    }

    fun firstEmpty(left: Boolean): Int? {
        val range = if (left) 0 until CB_PER_SIDE else CB_PER_SIDE until CB_TOTAL
        return range.firstOrNull { slots[it] == null }
    }

    // ── Położenie przycisków ────────────────────────────────────────────────

    private fun places(): Map<String, ButtonPlace> =
        slots.filterNotNull().associate { it.id to ButtonPlace(it.col, it.row, it.posX, it.posY, it.portraitX, it.portraitY) }

    /** Przyciski na ekranie [screen] (dp). Z [withLive] uwzględnia przesuwany właśnie przycisk. */
    internal fun shown(screen: Size, withLive: Boolean = true): List<ShownButton> {
        val visible = slots.mapIndexedNotNull { i, b -> if (b != null && b.enabled && b.title.isNotBlank()) i to b else null }
        val centers = resolveButtonCenters(visible.map { it.second to (it.first < CB_PER_SIDE) }, grid, screen.width, screen.height, 1f)
        return visible.mapIndexed { n, (slot, b) ->
            val s = if (b.isPill) customButtonSizeDp(grid, b) else sizes[b.id] ?: customButtonSizeDp(grid, b)
            val moved = live?.takeIf { withLive && it.first == b.id }?.second
            ShownButton(
                slot,
                b,
                PlacedButton(
                    x = moved?.x ?: centers[n].x,
                    y = moved?.y ?: centers[n].y,
                    w = s.width,
                    h = s.height,
                    round = !b.isPill && grid.shape == CB_SHAPE_CIRCLE && abs(s.width - s.height) < 1f,
                ),
            )
        }
    }

    internal fun selectedIndex(shown: List<ShownButton>): Int =
        shown.indexOfFirst { it.button.id == selectedId }

    internal fun drag(id: String, toX: Float, toY: Float, screen: Size) {
        val shown = shown(screen)
        val i = shown.indexOfFirst { it.button.id == id }
        if (i >= 0) live = id to moveButton(shown.map { it.place }, i, toX, toY, screen.width, screen.height, align = true)
    }

    internal fun nudge(dx: Float, dy: Float, screen: Size) {
        val shown = shown(screen)
        val i = selectedIndex(shown)
        if (i < 0) return
        val p = shown[i].place
        val m = moveButton(shown.map { it.place }, i, p.x + dx * NUDGE_DP, p.y + dy * NUDGE_DP, screen.width, screen.height, align = false)
        // Strzałka przesuwa tylko w swojej osi: przy sąsiedzie staje, zamiast go obchodzić
        if ((dx == 0f && m.x != p.x) || (dy == 0f && m.y != p.y)) return
        live = shown[i].button.id to m
    }

    internal fun commitMove(screen: Size) {
        val (id, move) = live ?: return
        val shown = shown(screen, withLive = false)
        live = null
        val target = shown.firstOrNull { it.button.id == id } ?: return
        if (move.x == target.place.x && move.y == target.place.y) return
        rememberForUndo()
        val portrait = screen.isPortrait
        // Pozostałe przyciski dostają na stałe miejsce, w którym stoją: inaczej automatyczne by się przesunęły
        shown.forEach { s ->
            val isTarget = s.button.id == id
            if (isTarget || !s.button.isFreeOn(portrait)) {
                val x = if (isTarget) move.x else s.place.x
                val y = if (isTarget) move.y else s.place.y
                slots[s.slot] = s.button.placedOn(
                    portrait,
                    x = (if (s.slot < CB_PER_SIDE) x else screen.width - x).roundToInt(),
                    y = y.roundToInt(),
                )
            }
        }
    }

    private fun rememberForUndo() {
        undo = (undo + places()).takeLast(MAX_UNDO)
    }

    private fun restore(saved: Map<String, ButtonPlace>) {
        slots.indices.forEach { i ->
            val b = slots[i] ?: return@forEach
            val p = saved[b.id] ?: return@forEach
            slots[i] = b.copy(col = p.col, row = p.row, posX = p.posX, posY = p.posY, portraitX = p.portraitX, portraitY = p.portraitY)
        }
    }

    val canUndo: Boolean get() = undo.isNotEmpty()

    fun undoMove() {
        restore(undo.lastOrNull() ?: return)
        undo = undo.dropLast(1)
    }

    val canResetPlaces: Boolean get() = places().any { (id, p) -> initial[id] != null && initial[id] != p }

    fun resetPlaces() {
        rememberForUndo()
        restore(initial)
    }
}
