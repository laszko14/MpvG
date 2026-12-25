package app.marlboroadvance.mpvex.preferences

import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.preference.Preference
import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore

/** Corners of the screen a HUD item can be placed in. */
object HudCorner {
  const val TOP_LEFT = 0
  const val TOP_RIGHT = 1
  const val BOTTOM_LEFT = 2
  const val BOTTOM_RIGHT = 3
  val all = listOf(TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT)
  val arrows = listOf("\u2196", "\u2197", "\u2199", "\u2198")
}

/** Items shown by the corner HUD. Items placed in the same corner share one capsule. */
enum class HudItem(
  val key: String,
  val labelRes: Int,
  val defaultCorner: Int,
  val defaultColor: Long,
  val defaultEnabled: Boolean = true,
) {
  CLOCK("clock", R.string.hud_item_clock, HudCorner.TOP_LEFT, 0xFFFFFFFF),
  BATTERY("battery", R.string.hud_item_battery, HudCorner.TOP_LEFT, 0xFF4ADE80),
  SPEED("speed", R.string.hud_item_speed, HudCorner.TOP_RIGHT, 0xFF5CE1E6),
  DOWNLOAD("download", R.string.hud_item_download, HudCorner.BOTTOM_LEFT, 0xFFFFA94D),
  /** Up to four times in one or two rows, see [HudTime]. Shown when at least one of them is chosen. */
  TIME("time", R.string.hud_time_title, HudCorner.BOTTOM_RIGHT, 0xFFFFFFFF),
}

/** Times the user can add to [HudItem.TIME], in any order. */
enum class HudTime(val key: String, val labelRes: Int, val shortLabelRes: Int, val defaultColor: Long) {
  ELAPSED("elapsed", R.string.hud_time_elapsed, R.string.hud_time_elapsed_short, 0xFFC4B5FD),
  LENGTH("length", R.string.hud_time_length, R.string.hud_time_length_short, 0xFFFFFFFF),
  REMAINING("remaining", R.string.hud_time_remaining, R.string.hud_time_remaining_short, 0xFFFFFFFF),
  REMAINING_AT_SPEED("speed", R.string.hud_time_at_speed, R.string.hud_time_at_speed_short, 0xFF6EE7B7),
  ;

  companion object {
    /** Times of the first and the second row, e.g. "elapsed,length|remaining,speed". Always two rows, either may be empty. */
    fun parse(value: String): List<List<HudTime>> {
      val seen = mutableSetOf<HudTime>()
      val rows = value.split('|').map { row ->
        row.split(',').mapNotNull { key -> entries.firstOrNull { it.key == key } }.filter { seen.add(it) }
      }
      return List(ROWS) { rows.getOrElse(it) { emptyList() } }
    }

    fun encode(rows: List<List<HudTime>>): String = rows.joinToString("|") { row -> row.joinToString(",") { it.key } }

    const val ROWS = 2
  }
}

class HudItemPrefs(store: PreferenceStore, item: HudItem) {
  val enabled: Preference<Boolean> = store.getBoolean("hud_${item.key}_enabled", item.defaultEnabled)
  val corner: Preference<Int> = store.getInt("hud_${item.key}_corner", item.defaultCorner)
  val scalePercent: Preference<Int> = store.getInt("hud_${item.key}_scale", 100)
  val color: Preference<Int> = store.getInt("hud_${item.key}_color", item.defaultColor.toInt())
}

enum class HudFont(val labelRes: Int) {
  DEFAULT(R.string.hud_font_default),
  SANS(R.string.hud_font_sans),
  SERIF(R.string.hud_font_serif),
  MONO(R.string.hud_font_mono),
}

class HudPreferences(store: PreferenceStore) {
  val enabled = store.getBoolean("hud_enabled", true)

  /** Chosen times, row by row from left to right, see [HudTime.parse]. */
  val times = store.getString("hud_time_order", HudTime.encode(listOf(HudTime.entries)))
  val timeColors: Map<HudTime, Preference<Int>> =
    HudTime.entries.associateWith { store.getInt("hud_time_${it.key}_color", it.defaultColor.toInt()) }
  val items: Map<HudItem, HudItemPrefs> = HudItem.entries.associateWith { HudItemPrefs(store, it) }
  val bgColor = store.getInt("hud_bg_color", 0xFF0B1220.toInt())
  val bgOpacityPercent = store.getInt("hud_bg_opacity", 70)
  val spacingDp = store.getInt("hud_spacing_dp", 8)
  val bold = store.getBoolean("hud_bold", true)
  val textOpacityPercent = store.getInt("hud_contrast", 100)
  val outlineWidthDp = store.getInt("hud_outline_width", 0)
  val outlineColor = store.getInt("hud_outline_color", 0xFF000000.toInt())
  val font = store.getInt("hud_font", HudFont.DEFAULT.ordinal)
  // Fine position correction per corner (dp inward from the screen edge), for rounded screen corners
  val cornerOffsetX: List<Preference<Int>> = HudCorner.all.map { store.getInt("hud_corner_dx_$it", 0) }
  val cornerOffsetY: List<Preference<Int>> = HudCorner.all.map { store.getInt("hud_corner_dy_$it", 0) }

  init {
    migrateSeparateTimes(store)
  }

  /** Up to v0.59 the time left and the elapsed time were two separate items. */
  private fun migrateSeparateTimes(store: PreferenceStore) {
    val remainingOn = store.getBoolean("hud_remaining_enabled", true)
    val remainingCorner = store.getInt("hud_remaining_corner", HudCorner.BOTTOM_RIGHT)
    val remainingScale = store.getInt("hud_remaining_scale", 100)
    val remainingColor = store.getInt("hud_remaining_color", HudTime.REMAINING_AT_SPEED.defaultColor.toInt())
    val elapsedOn = store.getBoolean("hud_elapsed_enabled", false)
    val elapsedCorner = store.getInt("hud_elapsed_corner", HudCorner.TOP_RIGHT)
    val elapsedScale = store.getInt("hud_elapsed_scale", 100)
    val elapsedColor = store.getInt("hud_elapsed_color", HudTime.ELAPSED.defaultColor.toInt())
    val old = listOf(
      remainingOn, remainingCorner, remainingScale, remainingColor, elapsedOn, elapsedCorner, elapsedScale, elapsedColor,
    )
    if (old.none { it.isSet() }) return

    val onlyElapsed = elapsedOn.get() && !remainingOn.get()
    when {
      elapsedOn.get() && remainingOn.get() -> Unit // everything was on: start with all four times
      onlyElapsed -> times.set(HudTime.encode(listOf(listOf(HudTime.ELAPSED))))
      remainingOn.get() -> times.set(HudTime.encode(listOf(listOf(HudTime.REMAINING, HudTime.REMAINING_AT_SPEED))))
      else -> times.set("")
    }
    val time = items.getValue(HudItem.TIME)
    time.corner.set(if (onlyElapsed) elapsedCorner.get() else remainingCorner.get())
    time.scalePercent.set(if (onlyElapsed) elapsedScale.get() else remainingScale.get())
    timeColors.getValue(HudTime.ELAPSED).set(elapsedColor.get())
    timeColors.getValue(HudTime.REMAINING_AT_SPEED).set(remainingColor.get())
    old.forEach { it.delete() }
  }

  fun resetAll() {
    times.delete(); timeColors.values.forEach { it.delete() }
    enabled.delete(); bgColor.delete(); bgOpacityPercent.delete(); spacingDp.delete(); bold.delete()
    textOpacityPercent.delete(); outlineWidthDp.delete(); outlineColor.delete(); font.delete()
    cornerOffsetX.forEach { it.delete() }; cornerOffsetY.forEach { it.delete() }
    items.values.forEach { it.enabled.delete(); it.corner.delete(); it.scalePercent.delete(); it.color.delete() }
  }
}
