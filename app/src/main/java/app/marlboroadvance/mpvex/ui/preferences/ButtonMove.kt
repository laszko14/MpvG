package app.marlboroadvance.mpvex.ui.preferences

import kotlin.math.abs
import kotlin.math.hypot

/** Przycisk na ekranie: środek i rozmiar w dp. */
internal data class PlacedButton(val x: Float, val y: Float, val w: Float, val h: Float, val round: Boolean)

/** Wynik przesunięcia: nowy środek oraz linie, do których przycisk się wyrównał (null = brak). */
internal data class ButtonMove(val x: Float, val y: Float, val guideX: Float? = null, val guideY: Float? = null)

private const val ALIGN_DP = 5f

// Pozycje zapisujemy w pełnych dp, więc styk po zaokrągleniu nie jest jeszcze nakładaniem
private const val TOUCH_TOLERANCE_DP = 0.75f

internal fun buttonsOverlap(a: PlacedButton, b: PlacedButton): Boolean =
    if (a.round && b.round) {
        hypot(a.x - b.x, a.y - b.y) < (a.w + b.w) / 2f - TOUCH_TOLERANCE_DP
    } else {
        abs(a.x - b.x) < (a.w + b.w) / 2f - TOUCH_TOLERANCE_DP && abs(a.y - b.y) < (a.h + b.h) / 2f - TOUCH_TOLERANCE_DP
    }

private fun PlacedButton.clampedTo(x: Float, y: Float, screenW: Float, screenH: Float) = copy(
    x = x.coerceIn(w / 2f, (screenW - w / 2f).coerceAtLeast(w / 2f)),
    y = y.coerceIn(h / 2f, (screenH - h / 2f).coerceAtLeast(h / 2f)),
)

/** Odsuwa przycisk od [other] najkrótszą drogą, tak żeby tylko się stykały. */
private fun PlacedButton.pushedFrom(other: PlacedButton, from: PlacedButton): PlacedButton {
    var dx = x - other.x
    var dy = y - other.y
    if (dx == 0f && dy == 0f) {
        dx = from.x - other.x
        dy = from.y - other.y
        if (dx == 0f && dy == 0f) dy = 1f
    }
    if (round && other.round) {
        val k = (w + other.w) / 2f / hypot(dx, dy)
        return copy(x = other.x + dx * k, y = other.y + dy * k)
    }
    val needX = (w + other.w) / 2f
    val needY = (h + other.h) / 2f
    return if (needX - abs(dx) < needY - abs(dy)) {
        copy(x = other.x + if (dx < 0f) -needX else needX)
    } else {
        copy(y = other.y + if (dy < 0f) -needY else needY)
    }
}

/**
 * Przesuwa przycisk [index] jak najbliżej punktu ([toX], [toY]). Pozostałe przyciski stoją w miejscu,
 * a ten nie wychodzi poza ekran i na żaden nie nachodzi. Z [align] wyrównuje się do sąsiadów.
 */
internal fun moveButton(
    all: List<PlacedButton>,
    index: Int,
    toX: Float,
    toY: Float,
    screenW: Float,
    screenH: Float,
    align: Boolean,
): ButtonMove {
    val start = all[index]
    val others = all.filterIndexed { i, _ -> i != index }
    var b = start.clampedTo(toX, toY, screenW, screenH)
    var guideX: Float? = null
    var guideY: Float? = null
    if (align) {
        guideX = others.map { it.x }.filter { abs(it - b.x) <= ALIGN_DP }.minByOrNull { abs(it - b.x) }
        guideY = others.map { it.y }.filter { abs(it - b.y) <= ALIGN_DP }.minByOrNull { abs(it - b.y) }
        b = b.clampedTo(guideX ?: b.x, guideY ?: b.y, screenW, screenH)
    }
    for (o in others) {
        if (buttonsOverlap(b, o) && !buttonsOverlap(start, o)) {
            b = b.pushedFrom(o, start).let { it.clampedTo(it.x, it.y, screenW, screenH) }
        }
    }
    // Przyciski, które nachodziły na siebie już wcześniej, można tylko rozsuwać
    val allowed = others.all { o ->
        !buttonsOverlap(b, o) ||
            (buttonsOverlap(start, o) && hypot(b.x - o.x, b.y - o.y) >= hypot(start.x - o.x, start.y - o.y))
    }
    if (!allowed) return ButtonMove(start.x, start.y)
    return ButtonMove(b.x, b.y, guideX?.takeIf { it == b.x }, guideY?.takeIf { it == b.y })
}
