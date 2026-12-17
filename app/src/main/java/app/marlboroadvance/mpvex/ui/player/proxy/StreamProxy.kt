package app.marlboroadvance.mpvex.ui.player.proxy

import android.util.Base64
import android.util.Log
import fi.iki.elonen.NanoHTTPD
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response as OkResponse
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Local multi-connection download proxy (like a download manager's "many parts at once").
 *
 * mpv plays `http://127.0.0.1:<port>/...` instead of the original link. The proxy fetches the original:
 *  - plain files (mp4, mkv...): many Range parts in parallel, delivered to mpv in order from the
 *    requested position to the end (a seek makes mpv open a new request, which starts there);
 *  - HLS (.m3u8): playlists are rewritten to point back here, and the next segments are prefetched in parallel;
 *  - servers without Range support: a single plain pass-through.
 * 429/5xx answers are retried with a back-off and temporarily lower the number of connections.
 * The original headers (Referer, cookies, User-Agent) are always sent. Bound to 127.0.0.1 only.
 */
object StreamProxy {
  private const val TAG = "StreamProxy"
  private const val CHUNK = 4L shl 20 // 4 MiB parts: fewer requests (some servers are slow to start each one)
  private const val HEAD_BYTES = 3L shl 20 // start of every request: one plain connection, like a direct play
  private const val FIRST_DATA_TIMEOUT_MS = 4000L // no first bytes by then: fall back to one connection
  private const val STALL_TIMEOUT_MS = 8000L // a part that late: fall back to one connection
  private const val MAX_WINDOW = 16 // parts in flight or waiting for mpv
  private const val SEGMENT_BUDGET = 160L shl 20 // prefetched HLS data kept in memory

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      // HTTP/1.1 so every request really uses its own TCP connection (HTTP/2 would share one)
      .protocols(listOf(Protocol.HTTP_1_1))
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
      .also {
        it.dispatcher.maxRequests = 256
        it.dispatcher.maxRequestsPerHost = 256
      }
  }

  /** Receives diagnostic lines (also written to the mpv log by the player). */
  @Volatile var logger: ((String) -> Unit)? = null

  private fun log(msg: String) {
    Log.i(TAG, msg)
    runCatching { logger?.invoke(msg) }
  }


  /** How hard the proxy pushes the server. */
  enum class Mode { Careful, Balanced, Aggressive }

  /**
   * Download settings for one link.
   * [learnedLimit]: connections that worked for this host last time (null = unknown).
   */
  class Config(
    val mode: Mode = Mode.Balanced,
    val chunkBytes: Long = CHUNK,
    val replaceSlow: Boolean = false,
    val learnedLimit: Int? = null,
  )

  /** Called with (host, connections) when the server pushed back (429/5xx) so the limit can be remembered. */
  @Volatile var limitSink: ((String, Int) -> Unit)? = null

  private val entries = ConcurrentHashMap<String, Entry>()
  @Volatile private var server: ProxyServer? = null

  /** Returns the local address that plays [url] through the proxy, or null when it cannot start. */
  @Synchronized
  fun urlFor(url: String, headers: Map<String, String>, userAgent: String?, connections: Int, config: Config = Config()): String? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    val srv = server ?: runCatching {
      ProxyServer().also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
    }.onFailure { Log.e(TAG, "Cannot start the proxy", it) }.getOrNull()?.also { server = it } ?: return null
    val id = java.lang.Long.toHexString(java.util.concurrent.ThreadLocalRandom.current().nextLong()) +
      java.lang.Long.toHexString(java.util.concurrent.ThreadLocalRandom.current().nextLong())
    if (entries.size > 20) entries.clear() // old links are never used again
    var conns = connections.coerceIn(2, 128)
    if (config.mode == Mode.Careful) conns = minOf(conns, 8)
    // Remembered limit of this host (not for aggressive mode, which always tries the full number)
    if (config.mode != Mode.Aggressive && config.learnedLimit != null) conns = conns.coerceAtMost(maxOf(2, config.learnedLimit))
    entries[id] = Entry(id, parsed, headers, userAgent?.takeIf { it.isNotBlank() } ?: "libmpv", conns, config)
    val name = parsed.encodedPathSegments.lastOrNull()?.takeIf { it.isNotBlank() } ?: "stream"
    return "http://127.0.0.1:${srv.listeningPort}/s/$id/$name"
  }

  // ---------------------------------------------------------------- model

  private class StatusException(val code: Int) : IOException("HTTP $code")

  private class Cancelable {
    val closed = AtomicBoolean(false)
    val calls: MutableSet<okhttp3.Call> = ConcurrentHashMap.newKeySet()
    fun cancel() {
      closed.set(true)
      calls.forEach { it.cancel() }
    }
  }

  /** Adaptive limit: halves on 429/5xx, grows back after a run of successes. */
  private class Gate(val max: Int, startAllowed: Int, private val growEvery: Int, private val onLimit: (Int) -> Unit) {
    private val lock = java.util.concurrent.locks.ReentrantLock()
    private val freed = lock.newCondition()
    // slow start: some servers drop a burst of connections, so open a few first and add more as they succeed
    private var allowed = minOf(max, maxOf(1, startAllowed))
    private var inUse = 0
    private var streak = 0

    fun acquire() {
      lock.lock()
      try {
        while (inUse >= allowed) freed.await()
        inUse++
      } catch (e: InterruptedException) {
        throw IOException("interrupted")
      } finally {
        lock.unlock()
      }
    }

    fun release() {
      lock.lock()
      try {
        inUse--
        freed.signalAll()
      } finally {
        lock.unlock()
      }
    }

    fun onSuccess() {
      lock.lock()
      try {
        if (++streak >= growEvery && allowed < max) {
          allowed++
          streak = 0
          freed.signalAll()
        }
      } finally {
        lock.unlock()
      }
    }

    fun onThrottle() {
      var now = 0
      lock.lock()
      try {
        allowed = maxOf(1, allowed / 2)
        streak = 0
        now = allowed
      } finally {
        lock.unlock()
      }
      onLimit(now)
    }
  }

  private class Probe(val total: Long, val contentType: String)

  private class Seg(val bytes: ByteArray, val type: String)

  private class SegTask(val owner: Cancelable, val future: FutureTask<Seg>)

  private class SegRef(val list: List<String>, val idx: Int)

  private class Entry(
    val id: String,
    val url: HttpUrl,
    val headers: Map<String, String>,
    val userAgent: String,
    val connections: Int,
    val config: Config,
  ) {
    val gate = Gate(
      connections,
      startAllowed = when (config.mode) {
        Mode.Careful -> 1
        Mode.Balanced -> 4
        Mode.Aggressive -> connections
      },
      growEvery = if (config.mode == Mode.Careful) 3 else 2,
      onLimit = { n -> limitSink?.invoke(url.host, n) },
    )
    /** Moving average of one part's download speed (bytes/s), used to spot slow connections. */
    @Volatile var speedEma = 0.0
    val replaceSlow get() = config.replaceSlow || config.mode == Mode.Aggressive
    @Volatile var probe: Probe? = null
    @Volatile var hls: Boolean? = null
    @Volatile var noRange = false
    /** Set when parallel parts did not deliver data in time: all requests then use one connection. */
    @Volatile var noParallel = false
    val logBudget = AtomicInteger(40)
    private val strikeCount = AtomicInteger(0)
    @Volatile var activeStream: InputStream? = null

    fun strike() {
      if (strikeCount.incrementAndGet() >= 2) noParallel = true
    }
    val segIndex = ConcurrentHashMap<String, SegRef>()
    val segCache = ConcurrentHashMap<String, SegTask>()
    val pool: ThreadPoolExecutor by lazy {
      ThreadPoolExecutor(
        connections, connections, 20, TimeUnit.SECONDS, LinkedBlockingQueue(),
        ThreadFactory { r -> Thread(r, "stream-proxy").apply { isDaemon = true } },
      ).apply { allowCoreThreadTimeOut(true) }
    }
  }

  private class St(val code: Int, val text: String) : NanoHTTPD.Response.IStatus {
    override fun getDescription() = "$code $text"
    override fun getRequestStatus() = code
  }

  // ---------------------------------------------------------------- origin requests

  private fun baseRequest(entry: Entry, url: HttpUrl): Request.Builder {
    val b = Request.Builder().url(url)
    entry.headers.forEach { (k, v) ->
      val key = k.lowercase()
      if (key !in setOf("range", "host", "content-length", "accept-encoding", "user-agent", "connection")) {
        runCatching { b.header(k, v) }
      }
    }
    b.header("User-Agent", entry.userAgent)
    b.header("Accept-Encoding", "identity")
    return b
  }

  private fun sleepChecked(ms: Long, owner: Cancelable) {
    var left = ms
    while (left > 0 && !owner.closed.get()) {
      val step = minOf(left, 200L)
      try {
        Thread.sleep(step)
      } catch (e: InterruptedException) {
        throw IOException("interrupted")
      }
      left -= step
    }
  }

  /**
   * Runs the request with retries. 429/5xx and network errors are retried with a back-off,
   * other 4xx answers are final ([StatusException]). [handle] gets a 2xx response.
   */
  private fun <T> withRetry(
    entry: Entry,
    owner: Cancelable,
    useGate: Boolean,
    maxAttempts: Int,
    request: () -> Request,
    handle: (OkResponse) -> T,
  ): T {
    var attempt = 0
    var last: Exception? = null
    while (true) {
      if (owner.closed.get()) throw IOException("closed")
      attempt++
      var delayMs = 0L
      if (useGate) entry.gate.acquire()
      try {
        val call = client.newCall(request())
        owner.calls.add(call)
        try {
          call.execute().use { resp ->
            val code = resp.code
            when {
              code in 200..299 -> {
                val r = handle(resp)
                entry.gate.onSuccess()
                return r
              }
              code == 429 || code >= 500 -> {
                log("origin answered $code (attempt $attempt), slowing down")
                entry.gate.onThrottle()
                val ra = resp.header("Retry-After")?.trim()?.toLongOrNull()?.let { it.coerceIn(1, 60) * 1000 }
                delayMs = ra ?: minOf(1000L shl minOf(attempt - 1, 4), 15000L)
                last = StatusException(code)
              }
              else -> {
                log("origin answered $code")
                throw StatusException(code)
              }
            }
            Unit
          }
        } catch (e: StatusException) {
          throw e
        } catch (e: IOException) {
          if (owner.closed.get()) throw e
          log("origin request failed (attempt $attempt): ${e.message}")
          last = e
          delayMs = minOf(500L shl minOf(attempt - 1, 4), 8000L)
        } finally {
          owner.calls.remove(call)
        }
      } finally {
        if (useGate) entry.gate.release()
      }
      if (attempt >= maxAttempts) throw last ?: IOException("failed")
      sleepChecked(delayMs, owner)
    }
  }

  private fun fetchRange(entry: Entry, owner: Cancelable, start: Long, end: Long, useGate: Boolean): ByteArray {
    val t0 = System.currentTimeMillis()
    var headersMs = 0L
    var slowAborts = 0
    val expected = (end - start + 1).toInt()
    val bytes = withRetry(entry, owner, useGate, 8, {
      baseRequest(entry, entry.url).header("Range", "bytes=$start-$end").build()
    }) { resp ->
      headersMs = System.currentTimeMillis() - t0
      if (resp.code != 206) throw IOException("server ignored the Range header")
      val src = resp.body.source()
      val buf = ByteArray(expected)
      var got = 0
      val r0 = System.currentTimeMillis()
      while (got < expected) {
        val n = src.read(buf, got, minOf(65536, expected - got))
        if (n < 0) break
        got += n
        if (entry.replaceSlow && slowAborts < 2) {
          val el = System.currentTimeMillis() - r0
          val ema = entry.speedEma
          // a connection far slower than the usual one: drop it and open a new one (servers often throttle at random)
          if (el >= 3000 && ema > 0 && got * 1000.0 / el < ema * 0.3 && got < expected) {
            slowAborts++
            log("slow connection (${got * 1000L / el / 1024} KiB/s vs usual ${(ema / 1024).toLong()}), replacing it")
            throw IOException("slow connection")
          }
        }
      }
      if (got != expected) throw IOException("short part $got")
      val el = maxOf(1L, System.currentTimeMillis() - r0)
      val sp = got * 1000.0 / el
      entry.speedEma = if (entry.speedEma == 0.0) sp else entry.speedEma * 0.7 + sp * 0.3
      buf
    }
    if (entry.logBudget.getAndDecrement() > 0) {
      log("part ${start shr 20}-${end shr 20} MiB: first byte after $headersMs ms, done after ${System.currentTimeMillis() - t0} ms")
    }
    return bytes
  }

  // ---------------------------------------------------------------- parallel ranges

  /** One plain connection streaming bytes [start]..[end] (fallback, and for servers that dislike parallel requests). */
  private fun openSingle(entry: Entry, start: Long, end: Long): InputStream {
    val req = baseRequest(entry, entry.url).header("Range", "bytes=$start-$end").build()
    val resp = client.newCall(req).execute()
    if (resp.code != 206 && !(resp.code == 200 && start == 0L)) {
      val code = resp.code
      resp.close()
      log("single connection: origin answered $code")
      throw if (code in 400..499) StatusException(code) else IOException("HTTP $code")
    }
    return object : FilterInputStream(resp.body.byteStream()) {
      override fun close() {
        super.close()
        resp.close()
      }
    }
  }

  /**
   * Delivers bytes [start]..[end] of the file, fetched as many parts at once, in order.
   * If the first bytes do not arrive within [FIRST_DATA_TIMEOUT_MS] (or a later part stalls),
   * it switches to one plain connection from the current position, so playback always starts.
   */
  private class ParallelRangeStream(
    private val entry: Entry,
    private val start: Long,
    private val end: Long,
  ) : InputStream() {
    private class Part(val from: Long, val to: Long, val future: Future<ByteArray>)

    private val owner = Cancelable()
    private val pool = ThreadPoolExecutor(
      entry.connections, entry.connections, 5, TimeUnit.SECONDS, LinkedBlockingQueue(),
      ThreadFactory { r -> Thread(r, "range-part").apply { isDaemon = true } },
    ).apply { allowCoreThreadTimeOut(true) }
    private val window = minOf(entry.connections * 2, MAX_WINDOW)
    private val pending = ArrayDeque<Part>()
    private var nextOffset = start
    private var buf: ByteArray = ByteArray(0)
    private var pos = 0
    private var delivered = 0L
    private var single: InputStream? = null
    private var headStream: InputStream? = null
    private var headLeft = 0L
    private val t0 = System.currentTimeMillis()

    init {
      if (end - start + 1 <= HEAD_BYTES * 2) {
        single = openSingle(entry, start, end)
      } else if (entry.config.mode == Mode.Aggressive) {
        log("start: ${entry.connections} parallel connections at once (aggressive mode)")
        fill()
      } else {
        // Like a direct play: one plain open-ended request for the start. Parallel parts follow after it.
        headStream = openSingle(entry, start, end)
        headLeft = HEAD_BYTES
        log("start: one plain connection for the first ${HEAD_BYTES shr 20} MiB, then up to ${entry.connections} parallel")
      }
    }

    private fun readHead(hs: InputStream, b: ByteArray, off: Int, len: Int): Int {
      val n = hs.read(b, off, minOf(len.toLong(), headLeft).toInt())
      if (n < 0) throw IOException("stream ended early")
      headLeft -= n
      delivered += n
      if (headLeft <= 0L) {
        runCatching { hs.close() }
        headStream = null
        val ms = System.currentTimeMillis() - t0
        log("start part done: ${HEAD_BYTES shr 20} MiB in $ms ms (${HEAD_BYTES * 8 / 1000 / maxOf(ms, 1)} Mb/s)")
        nextOffset = start + HEAD_BYTES
        fill()
      }
      return n
    }

    private fun fill() {
      while (pending.size < window && nextOffset <= end) {
        val s = nextOffset
        val e = minOf(s + entry.config.chunkBytes - 1, end)
        nextOffset = e + 1
        pending.addLast(Part(s, e, pool.submit(Callable { fetchRange(entry, owner, s, e, true) })))
      }
    }

    /** Stops the parallel download and continues on one connection from [from]. */
    private fun degrade(from: Long, why: String) {
      owner.cancel()
      pool.shutdownNow()
      pending.clear()
      entry.strike()
      log("parallel download failed ($why) at byte $from; using one connection" +
        if (entry.noParallel) " for the rest of this stream" else "")
      single = openSingle(entry, from, end)
    }

    private fun next(): Boolean {
      single?.let { return false }
      val part = pending.removeFirstOrNull() ?: return false
      val timeout = if (delivered == 0L) {
        if (entry.config.mode == Mode.Aggressive) 3000L else FIRST_DATA_TIMEOUT_MS
      } else {
        STALL_TIMEOUT_MS
      }
      try {
        buf = part.future.get(timeout, TimeUnit.MILLISECONDS)
      } catch (e: java.util.concurrent.TimeoutException) {
        degrade(part.from, "no data for ${timeout / 1000} s")
        buf = ByteArray(0)
        pos = 0
        return false
      } catch (e: ExecutionException) {
        val c = e.cause
        if (c is StatusException && c.code < 500 && c.code != 429) throw c
        degrade(part.from, c?.message ?: "error")
        buf = ByteArray(0)
        pos = 0
        return false
      } catch (e: InterruptedException) {
        throw IOException("interrupted")
      }
      if (delivered == 0L) {
        log("first bytes after ${System.currentTimeMillis() - t0} ms (${entry.connections} connections allowed)")
      }
      delivered += buf.size
      pos = 0
      fill()
      return true
    }

    override fun read(): Int {
      val one = ByteArray(1)
      return if (read(one, 0, 1) <= 0) -1 else one[0].toInt() and 0xff
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
      if (len == 0) return 0
      headStream?.let { return readHead(it, b, off, len) }
      if (owner.closed.get() && single == null) throw IOException("closed")
      if (pos >= buf.size) {
        if (single == null) {
          next()
        }
        val s = single
        if (s != null) return s.read(b, off, len)
        if (pos >= buf.size) return -1
      }
      val n = minOf(len, buf.size - pos)
      System.arraycopy(buf, pos, b, off, n)
      pos += n
      return n
    }

    override fun close() {
      owner.cancel()
      pool.shutdownNow()
      pending.clear()
      runCatching { headStream?.close() }
      runCatching { single?.close() }
      val ms = System.currentTimeMillis() - t0
      log("stream closed: ${delivered shr 10} KiB in $ms ms (${delivered * 8 / 1000 / maxOf(ms, 1)} Mb/s)")
    }
  }

  // ---------------------------------------------------------------- HLS

  private fun isPlaylistUrl(u: HttpUrl): Boolean {
    val p = u.encodedPath.lowercase()
    return p.endsWith(".m3u8") || p.endsWith(".m3u")
  }

  private fun encodeToken(u: HttpUrl): String =
    Base64.encodeToString(u.toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

  private fun decodeToken(t: String): HttpUrl? = runCatching {
    String(Base64.decode(t, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)).toHttpUrlOrNull()
  }.getOrNull()

  private fun localUrl(entry: Entry, u: HttpUrl, port: Int): String {
    val name = u.encodedPathSegments.lastOrNull()?.takeIf { it.isNotBlank() } ?: "x"
    return "http://127.0.0.1:$port/r/${entry.id}/${encodeToken(u)}/$name"
  }

  private val uriAttr = Regex("URI=\"([^\"]*)\"")

  /** Rewrites a playlist so that every link goes through the proxy; records the segment order. */
  private fun rewritePlaylist(entry: Entry, text: String, base: HttpUrl, port: Int): String {
    val lines = text.lines()
    val isMedia = lines.any { it.startsWith("#EXTINF") }
    val hasByteRange = lines.any { it.startsWith("#EXT-X-BYTERANGE") }
    val segUrls = ArrayList<String>()
    val out = StringBuilder(text.length + 256)
    for (raw in lines) {
      val line = raw.trimEnd('\r')
      when {
        line.isBlank() -> out.append(line)
        line.startsWith("#") -> out.append(
          uriAttr.replace(line) { m ->
            val target = base.resolve(m.groupValues[1].trim())
            if (target != null) "URI=\"${localUrl(entry, target, port)}\"" else m.value
          },
        )
        else -> {
          val target = base.resolve(line.trim())
          if (target != null) {
            if (isMedia) segUrls.add(target.toString())
            out.append(localUrl(entry, target, port))
          } else {
            out.append(line)
          }
        }
      }
      out.append('\n')
    }
    if (isMedia && !hasByteRange) {
      segUrls.forEachIndexed { i, u -> entry.segIndex[u] = SegRef(segUrls, i) }
    }
    return out.toString()
  }

  private fun newSegTask(entry: Entry, url: HttpUrl, useGate: Boolean): SegTask {
    val owner = Cancelable()
    val ft = FutureTask(Callable {
      withRetry(entry, owner, useGate = useGate, maxAttempts = 14, request = {
        baseRequest(entry, url).build()
      }) { resp ->
        Seg(resp.body.bytes(), resp.header("Content-Type") ?: "application/octet-stream")
      }
    })
    return SegTask(owner, ft)
  }

  private fun clearSegments(entry: Entry) {
    entry.pool.queue.clear()
    entry.segCache.values.forEach {
      it.owner.cancel()
      it.future.cancel(true)
    }
    entry.segCache.clear()
  }

  private fun schedulePrefetch(entry: Entry, key: String) {
    val ref = entry.segIndex[key] ?: return
    val k = entry.connections
    var bytes = 0L
    var count = 0
    for (t in entry.segCache.values) {
      count++
      if (t.future.isDone) bytes += runCatching { t.future.get().bytes.size.toLong() }.getOrDefault(0L)
    }
    var j = ref.idx + 1
    while (j < ref.list.size && j <= ref.idx + k && count <= k && bytes < SEGMENT_BUDGET) {
      val u = ref.list[j]
      if (!entry.segCache.containsKey(u)) {
        val url = u.toHttpUrlOrNull()
        if (url != null) {
          val task = newSegTask(entry, url, true)
          if (entry.segCache.putIfAbsent(u, task) == null) {
            count++
            entry.pool.execute {
              // takes a connection slot only while it really downloads
              task.future.run()
            }
          }
        }
      }
      j++
    }
  }

  // ---------------------------------------------------------------- server

  private class ProxyServer : NanoHTTPD("127.0.0.1", 0) {
    override fun serve(session: IHTTPSession): Response {
      return try {
        route(session)
      } catch (e: StatusException) {
        error(e.code)
      } catch (e: Exception) {
        Log.w(TAG, "Request failed: ${e.message}")
        error(502)
      }
    }

    private fun error(code: Int): Response =
      newFixedLengthResponse(St(code, "Error"), "text/plain", "")

    private fun route(session: IHTTPSession): Response {
      val parts = session.uri.split('/')
      // /s/<id>/<name>  or  /r/<id>/<token>/<name>
      if (parts.size < 4) return error(404)
      val entry = entries[parts[2]] ?: return error(404)
      return when (parts[1]) {
        "s" -> serveRoot(entry, session)
        "r" -> {
          val url = decodeToken(parts.getOrNull(3) ?: "") ?: return error(404)
          serveResource(entry, url, session)
        }
        else -> error(404)
      }
    }

    // ---- the link the player opened

    private fun serveRoot(entry: Entry, session: IHTTPSession): Response {
      if (entry.hls == null) {
        entry.hls = isPlaylistUrl(entry.url)
      }
      if (entry.hls == true) return servePlaylist(entry, entry.url)
      if (entry.noRange) return passthrough(entry, entry.url, null)
      val p = entry.probe ?: probe(entry)
      if (entry.hls == true) return servePlaylist(entry, entry.url)
      if (p == null) {
        entry.noRange = true
        return passthrough(entry, entry.url, null)
      }
      return serveRanges(entry, p, session)
    }

    /** Asks for byte 0 to learn the size and whether the server supports Range. */
    private fun probe(entry: Entry): Probe? {
      val owner = Cancelable()
      val t0 = System.currentTimeMillis()
      data class R(val code: Int, val total: Long, val type: String)
      val r = withRetry(entry, owner, false, 4, {
        baseRequest(entry, entry.url).header("Range", "bytes=0-0").build()
      }) { resp ->
        val type = resp.header("Content-Type") ?: "application/octet-stream"
        val total = if (resp.code == 206) {
          resp.header("Content-Range")?.substringAfter('/', "")?.trim()?.toLongOrNull() ?: -1L
        } else {
          -1L
        }
        R(resp.code, total, type)
      }
      if (r.type.lowercase().contains("mpegurl")) {
        entry.hls = true
        return null
      }
      log("probe: HTTP ${r.code}, size ${r.total}, type ${r.type} in ${System.currentTimeMillis() - t0} ms")
      if (r.code != 206 || r.total <= 0) return null
      return Probe(r.total, r.type).also { entry.probe = it }
    }

    private fun serveRanges(entry: Entry, p: Probe, session: IHTTPSession): Response {
      val total = p.total
      val header = session.headers["range"]
      var start = 0L
      var end = total - 1
      if (header != null && header.startsWith("bytes=")) {
        val spec = header.removePrefix("bytes=").substringBefore(',').trim()
        val a = spec.substringBefore('-').trim()
        val b = spec.substringAfter('-', "").trim()
        if (a.isEmpty()) {
          val n = b.toLongOrNull() ?: return error(416)
          start = maxOf(0L, total - n)
        } else {
          start = a.toLongOrNull() ?: return error(416)
          if (b.isNotEmpty()) end = minOf(end, b.toLongOrNull() ?: return error(416))
        }
        if (start > end || start >= total) {
          return newFixedLengthResponse(St(416, "Range Not Satisfiable"), "text/plain", "").apply {
            addHeader("Content-Range", "bytes */$total")
          }
        }
      }
      val length = end - start + 1
      val status: Response.IStatus = if (header != null) Response.Status.PARTIAL_CONTENT else Response.Status.OK
      if (session.method == NanoHTTPD.Method.HEAD) {
        return newFixedLengthResponse(status, p.contentType, ByteArrayInputStream(ByteArray(0)), 0).apply {
          addHeader("Content-Length", length.toString())
          addHeader("Accept-Ranges", "bytes")
        }
      }
      // The player reads one stream at a time: a new request (seek) replaces the previous one,
      // which frees its connections at once.
      runCatching { entry.activeStream?.close() }
      val stream: InputStream = if (entry.noParallel) {
        log("request bytes $start-$end: one connection (parallel download disabled for this link)")
        openSingle(entry, start, end)
      } else {
        log("request bytes $start-$end of $total: up to ${entry.connections} connections")
        ParallelRangeStream(entry, start, end)
      }
      entry.activeStream = stream
      return newFixedLengthResponse(status, p.contentType, stream, length).apply {
        addHeader("Accept-Ranges", "bytes")
        if (header != null) addHeader("Content-Range", "bytes $start-$end/$total")
      }
    }

    // ---- playlists, segments and other linked resources

    private fun serveResource(entry: Entry, url: HttpUrl, session: IHTTPSession): Response {
      if (isPlaylistUrl(url)) return servePlaylist(entry, url)
      val range = session.headers["range"]
      if (range != null) return passthrough(entry, url, range)
      return serveSegment(entry, url)
    }

    private fun servePlaylist(entry: Entry, url: HttpUrl): Response {
      val owner = Cancelable()
      val port = listeningPort
      var finalUrl = url
      val text = withRetry(entry, owner, false, 8, { baseRequest(entry, url).build() }) { resp ->
        finalUrl = resp.request.url
        resp.body.string()
      }
      val body = rewritePlaylist(entry, text, finalUrl, port)
      return newFixedLengthResponse(Response.Status.OK, "application/vnd.apple.mpegurl", body)
    }

    private fun serveSegment(entry: Entry, url: HttpUrl): Response {
      val key = url.toString()
      var demand = false
      val task = entry.segCache[key] ?: run {
        // Not prefetched: the player jumped (seek) or this is the first request. Drop the old prefetch.
        clearSegments(entry)
        demand = true
        newSegTask(entry, url, false).also { entry.segCache[key] = it }
      }
      schedulePrefetch(entry, key)
      try {
        if (demand) task.future.run()
        val seg = task.future.get(180, TimeUnit.SECONDS)
        entry.segCache.remove(key)
        return newFixedLengthResponse(Response.Status.OK, seg.type, ByteArrayInputStream(seg.bytes), seg.bytes.size.toLong())
      } catch (e: ExecutionException) {
        entry.segCache.remove(key)
        val cause = e.cause
        if (cause is StatusException) return error(cause.code)
        throw IOException(cause)
      } catch (e: java.util.concurrent.CancellationException) {
        entry.segCache.remove(key)
        return error(503)
      } catch (e: java.util.concurrent.TimeoutException) {
        entry.segCache.remove(key)
        return error(504)
      }
    }

    /** Single plain request (servers without Range support, byte-range playlists). */
    private fun passthrough(entry: Entry, url: HttpUrl, range: String?): Response {
      val b = baseRequest(entry, url)
      if (range != null) b.header("Range", range)
      val resp = client.newCall(b.build()).execute()
      if (resp.code >= 400) {
        val code = resp.code
        resp.close()
        return error(code)
      }
      val body = resp.body
      val stream = object : FilterInputStream(body.byteStream()) {
        override fun close() {
          super.close()
          resp.close()
        }
      }
      val status = St(resp.code, if (resp.code == 206) "Partial Content" else "OK")
      val type = resp.header("Content-Type") ?: "application/octet-stream"
      val len = body.contentLength()
      val out = if (len >= 0) newFixedLengthResponse(status, type, stream, len) else newChunkedResponse(status, type, stream)
      resp.header("Content-Range")?.let { out.addHeader("Content-Range", it) }
      resp.header("Accept-Ranges")?.let { out.addHeader("Accept-Ranges", it) }
      return out
    }
  }
}
