package wsbench

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

private val mapper: ObjectMapper = jacksonObjectMapper()

/**
 * Fetches a JWT via the service's mock-token endpoint. Kept trivially simple —
 * the endpoint returns { "token": "..." }.
 */
fun fetchToken(tokenUrl: String, userId: Long): String {
    val u = URI(tokenUrl + "?userId=" + userId + "&username=bench" + userId).toURL()
    val conn = u.openConnection() as HttpURLConnection
    conn.requestMethod = "GET"
    conn.connectTimeout = 5000
    conn.readTimeout = 5000
    val code = conn.responseCode
    if (code !in 200..299) {
        conn.errorStream?.use { it.readBytes() }
        throw IOException("token endpoint returned HTTP $code (userId=$userId)")
    }
    val body = conn.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
    val node = mapper.readTree(body)
    return node.get("token").asText()
}

/**
 * A single subscriber client. Opens the WS, sends SUBSCRIBE, records
 * publish-timestamp → receive-timestamp latency using the `ts` field embedded
 * in each payload.
 */
class SubscriberClient(
    private val http: OkHttpClient,
    private val wsUrl: String,
    private val tokenUrl: String,
    private val userId: Long,
    private val topic: String,
    private val subscribedLatch: CountDownLatch,
    private val recorder: LatencyRecorder,
    private val receivedCounter: AtomicLong,
    private val errorCounter: AtomicInteger
) : WebSocketListener() {
    @Volatile private var ws: WebSocket? = null

    fun connect() {
        try {
            val token = fetchToken(tokenUrl, userId)
            val req = Request.Builder()
                .url("$wsUrl?token=$token")
                .build()
            ws = http.newWebSocket(req, this)
        } catch (ex: Exception) {
            errorCounter.incrementAndGet()
            // Still count down so main doesn't hang forever; downstream check
            // uses connections_established for the actual established count.
            subscribedLatch.countDown()
        }
    }

    fun close() {
        try { ws?.close(1000, "bench-done") } catch (_: Exception) {}
    }

    override fun onOpen(webSocket: WebSocket, response: Response) {
        val sub = """{"action":"SUBSCRIBE","topic":"$topic"}"""
        val ok = webSocket.send(sub)
        if (!ok) {
            errorCounter.incrementAndGet()
            subscribedLatch.countDown()
        }
        // SUBSCRIBE ack arrives via onMessage below.
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        val recvNanos = System.nanoTime()
        // Fast-path: look for a "ts" field. Everything without one is either
        // a SUBSCRIBED ack or a PING; we treat SUBSCRIBED as the "ready" gate.
        if (text.contains("\"status\"") && text.contains("subscribed")) {
            subscribedLatch.countDown()
            return
        }
        if (text.contains("\"action\":\"PING\"")) return
        try {
            val node = mapper.readTree(text)
            val ts = node.get("ts")?.asLong() ?: return
            val latency = recvNanos - ts
            if (latency in 0..(60L * 1_000_000_000L)) {
                recorder.record(latency)
                receivedCounter.incrementAndGet()
            }
        } catch (_: Exception) {
            // ignore malformed frames
        }
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        errorCounter.incrementAndGet()
        // If we failed before subscribing, unblock the latch.
        if (subscribedLatch.count > 0) subscribedLatch.countDown()
    }
}

/**
 * A single publisher client. Sends PUBLISH commands at a fixed rate for the
 * requested duration. Payloads contain { seq, ts } so subscribers can compute
 * end-to-end latency.
 */
class PublisherClient(
    private val http: OkHttpClient,
    private val wsUrl: String,
    private val tokenUrl: String,
    private val userId: Long,
    private val topic: String
) {
    private val ready = CountDownLatch(1)
    @Volatile private var ws: WebSocket? = null
    val sent = AtomicLong(0)

    fun connectAndAwaitReady(timeoutSeconds: Long): Boolean {
        val token = fetchToken(tokenUrl, userId)
        val req = Request.Builder().url("$wsUrl?token=$token").build()
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                ready.countDown()
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                ready.countDown()
            }
        })
        return ready.await(timeoutSeconds, TimeUnit.SECONDS) && ws != null
    }

    /**
     * Publishes msgsPerSec for durationSec seconds. Best-effort pacing using a
     * per-second budget window; drift is tolerated over long runs.
     */
    fun publish(msgsPerSec: Int, durationSec: Int) {
        val w = ws ?: throw IllegalStateException("publisher not connected")
        val periodNanos = if (msgsPerSec > 0) 1_000_000_000L / msgsPerSec else 0L
        val end = System.nanoTime() + durationSec * 1_000_000_000L
        var seq = 0L
        var nextSend = System.nanoTime()
        while (System.nanoTime() < end) {
            val now = System.nanoTime()
            if (now < nextSend) {
                val sleepNs = nextSend - now
                if (sleepNs > 500_000) {
                    val ms = sleepNs / 1_000_000
                    val rem = (sleepNs % 1_000_000).toInt()
                    try { Thread.sleep(ms, rem) } catch (_: InterruptedException) { return }
                }
                continue
            }
            seq++
            val ts = System.nanoTime()
            val body = """{"action":"PUBLISH","subject":"$topic","payload":{"seq":$seq,"ts":$ts}}"""
            val ok = w.send(body)
            if (ok) sent.incrementAndGet()
            nextSend += periodNanos
        }
    }

    fun close() {
        try { ws?.close(1000, "bench-done") } catch (_: Exception) {}
    }
}
