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
  REMAINING("remaining", R.string.hud_item_remaining, HudCorner.BOTTOM_RIGHT, 0xFF6EE7B7),
  ELAPSED("elapsed", R.string.hud_item_elapsed, HudCorner.TOP_RIGHT, 0xFFC4B5FD, defaultEnabled = false),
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
  val items: Map<HudItem, HudItemPrefs> = HudItem.entries.associateWith { HudItemPrefs(store, it) }
  val bgColor = store.getInt("hud_bg_color", 0xFF0B1220.toInt())
  val bgOpacityPercent = store.getInt("hud_bg_opacity", 70)
  val spacingDp = store.getInt("hud_spacing_dp", 8)
  val elapsedSeconds = store.getBoolean("hud_elapsed_seconds", false)
  val bold = store.getBoolean("hud_bold", true)
  val contrastPercent = store.getInt("hud_contrast", 100)
  val outlineWidthDp = store.getInt("hud_outline_width", 0)
  val outlineColor = store.getInt("hud_outline_color", 0xFF000000.toInt())
  val font = store.getInt("hud_font", HudFont.DEFAULT.ordinal)
  // Fine position correction per corner (dp inward from the screen edge), for rounded screen corners
  val cornerOffsetX: List<Preference<Int>> = HudCorner.all.map { store.getInt("hud_corner_dx_$it", 0) }
  val cornerOffsetY: List<Preference<Int>> = HudCorner.all.map { store.getInt("hud_corner_dy_$it", 0) }

  fun resetAll() {
    enabled.delete(); elapsedSeconds.delete(); bgColor.delete(); bgOpacityPercent.delete(); spacingDp.delete(); bold.delete()
    contrastPercent.delete(); outlineWidthDp.delete(); outlineColor.delete(); font.delete()
    cornerOffsetX.forEach { it.delete() }; cornerOffsetY.forEach { it.delete() }
    items.values.forEach { it.enabled.delete(); it.corner.delete(); it.scalePercent.delete(); it.color.delete() }
  }
}
