package app.marlboroadvance.mpvex.utils.media

import org.json.JSONObject

/**
 * Metadata sent by BrowserG in the "browserg_stream_info" intent extra (JSON, no cookies or headers).
 * Every field is optional; unknown fields are ignored.
 */
data class BrowserGStreamInfo(
  val type: String?,
  val height: Int?,
  val bandwidth: Long?,
  val isMaster: Boolean,
  val isLive: Boolean,
  val durationSeconds: Double?,
  val expiresAtMillis: Long?,
) {
  /** True when BrowserG sent a master playlist / MPD and the user had picked a specific quality. */
  val wantsQualitySelection: Boolean
    get() = isMaster && (type == "hls" || type == "dash") && (height != null || bandwidth != null)

  companion object {
    fun parse(json: String?): BrowserGStreamInfo? {
      if (json.isNullOrBlank()) return null
      return try {
        val o = JSONObject(json)
        BrowserGStreamInfo(
          type = o.optString("type").takeIf { it.isNotBlank() }?.lowercase(),
          height = o.optString("resolution").substringAfter('x', "").toIntOrNull(),
          bandwidth = o.optLong("bandwidth", -1L).takeIf { it > 0L },
          isMaster = o.optBoolean("isMaster", false),
          isLive = o.optBoolean("isLive", false),
          durationSeconds = o.optDouble("durationSeconds", Double.NaN).takeIf { !it.isNaN() },
          expiresAtMillis = o.optLong("expiresAtMillis", -1L).takeIf { it > 0L },
        )
      } catch (_: Exception) {
        null
      }
    }
  }
}
