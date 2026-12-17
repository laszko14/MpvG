package app.marlboroadvance.mpvex.preferences

import androidx.annotation.StringRes
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.getEnum

/** HLS variant selection, mapped to mpv's `hls-bitrate` option. */
enum class HlsQuality(
  @StringRes val titleRes: Int,
  val mpvValue: String,
) {
  Max(R.string.pref_net_hls_max, "max"),
  High(R.string.pref_net_hls_high, "8000000"),
  Medium(R.string.pref_net_hls_medium, "4000000"),
  Low(R.string.pref_net_hls_low, "1500000"),
  Min(R.string.pref_net_hls_min, "min"),
}

/** How hard the parallel download pushes the server. */
enum class DownloadMode(
  @StringRes val titleRes: Int,
) {
  Careful(R.string.pref_net_mode_careful),
  Balanced(R.string.pref_net_mode_balanced),
  Aggressive(R.string.pref_net_mode_aggressive),
}

/**
 * Network stream options (http/https links from 1DM, BrowserG).
 * Applied by PlayerActivity.applyStreamOptions; values set in mpv.conf still win.
 * Risky options (forced seeking, fast probe, disk cache) are off by default.
 */
class NetworkPreferences(
  preferenceStore: PreferenceStore,
) {
  /** mpv `network-timeout`, seconds. */
  val timeoutSeconds = preferenceStore.getInt("net_timeout_seconds", 15)

  /** mpv `cache-pause-initial`: start only after the buffer has filled. */
  val bufferBeforeStart = preferenceStore.getBoolean("net_buffer_before_start", true)

  /**
   * Parallel connections of the local download proxy (many parts at once, like a download manager).
   * 1 = off, the player connects to the server directly.
   */
  val connections = preferenceStore.getInt("net_connections2", 1) // off by default (new key: earlier stored values are ignored)

  /** Careful: few connections, slow ramp. Balanced: start plain, then parallel. Aggressive: all connections at once. */
  val downloadMode = preferenceStore.getEnum("net_download_mode", DownloadMode.Balanced)

  /** Size of one downloaded part, MiB. Larger = fewer requests (better for servers that start slowly). */
  val chunkMiB = preferenceStore.getInt("net_chunk_mib", 4)

  /** Close connections much slower than the usual one and open new ones. */
  val replaceSlow = preferenceStore.getBoolean("net_replace_slow", false)

  /** Connections that worked per host, remembered between runs: "host=8;host2=4". Written by the player. */
  val hostLimits = preferenceStore.getString("net_host_limits", "")

  val hlsQuality = preferenceStore.getEnum("net_hls_quality", HlsQuality.Max)

  /** mpv `force-seekable`: allows seeking inside the cache on servers without Range support. */
  val forceSeekable = preferenceStore.getBoolean("net_force_seekable", false)

  /** mpv `stream-buffer-size=4MiB`, helps mp4 with many small seeks. */
  val largeStreamBuffer = preferenceStore.getBoolean("net_large_stream_buffer", false)

  /** Shorter probing (`demuxer-lavf-analyzeduration`, `demuxer-lavf-probesize`) for faster MKV/TS start. */
  val fastProbe = preferenceStore.getBoolean("net_fast_probe", false)

  /** mpv `cache-on-disk`: keep the stream cache in a temporary file instead of RAM. */
  val cacheOnDisk = preferenceStore.getBoolean("net_cache_on_disk", false)
}
