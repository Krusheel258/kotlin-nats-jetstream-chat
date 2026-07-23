package wsbench

import okhttp3.OkHttpClient
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.exitProcess

fun main(argv: Array<String>) {
    if (argv.any { it == "-h" || it == "--help" }) {
        println(Args.usage())
        return
    }
    val args = Args(argv)
    val wsUrl = args.str("url", "ws://localhost:8080/api/ws")
    val tokenUrl = args.str("token-url", "http://localhost:8080/api/auth/mock-token")
    val topic = args.str("topic", "realtime.chat.bench")
    val clients = args.int("clients", 1000)
    val rate = args.int("rate", 100)
    val durationSec = args.int("duration", 30)
    val tailWaitSec = args.int("tail-wait", 5)
    val connectRate = args.int("connect-rate", 200)
    val outputPath = args.str("output", "bench/results/latest.txt")
    val userBase = args.long("user-base", 100_000)

    println("wsbench starting")
    println("  url=$wsUrl")
    println("  topic=$topic")
    println("  clients=$clients rate=$rate/s duration=${durationSec}s tail=${tailWaitSec}s")

    val http = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(10))
        .readTimeout(Duration.ZERO)
        .writeTimeout(Duration.ofSeconds(10))
        .pingInterval(Duration.ofSeconds(20))
        .build()
        .also {
            // OkHttp's dispatcher caps concurrent requests per host at 5 by
            // default, which chokes any test that opens thousands of WS to
            // localhost. Lift both caps well above --clients.
            it.dispatcher.maxRequests = Int.MAX_VALUE
            it.dispatcher.maxRequestsPerHost = Int.MAX_VALUE
        }

    val recorder = LatencyRecorder()
    val received = AtomicLong(0)
    val errors = AtomicInteger(0)
    val subscribed = CountDownLatch(clients)

    // Connect subscribers with a handshake rate cap so we don't nuke the
    // service on cold-start.
    val subs = ArrayList<SubscriberClient>(clients)
    val connectStart = System.nanoTime()
    val periodNanos = if (connectRate > 0) 1_000_000_000L / connectRate else 0L
    var nextConnect = System.nanoTime()
    for (i in 0 until clients) {
        val client = SubscriberClient(
            http = http,
            wsUrl = wsUrl,
            tokenUrl = tokenUrl,
            userId = userBase + i,
            topic = topic,
            subscribedLatch = subscribed,
            recorder = recorder,
            receivedCounter = received,
            errorCounter = errors
        )
        subs.add(client)
        client.connect()

        nextConnect += periodNanos
        val now = System.nanoTime()
        if (nextConnect > now) {
            val sleep = nextConnect - now
            try { Thread.sleep(sleep / 1_000_000, (sleep % 1_000_000).toInt()) } catch (_: InterruptedException) {}
        }
        if ((i + 1) % 500 == 0) println("  ...opened ${i + 1}/$clients handshakes")
    }

    // Give subscribes up to 60s to settle. Clients that fail also count down.
    val subOk = subscribed.await(60, TimeUnit.SECONDS)
    val connectionsEstablished = clients - errors.get()
    val connectMs = (System.nanoTime() - connectStart) / 1_000_000
    println("  subscribed_ok=$subOk connections_established=$connectionsEstablished errors=${errors.get()} in ${connectMs}ms")

    // Publisher connects and runs for durationSec.
    val pub = PublisherClient(
        http = http,
        wsUrl = wsUrl,
        tokenUrl = tokenUrl,
        userId = userBase - 1,
        topic = topic
    )
    val pubReady = pub.connectAndAwaitReady(15)
    if (!pubReady) {
        System.err.println("publisher failed to connect")
        exitProcess(2)
    }
    // Small quiesce before publishing.
    Thread.sleep(500)

    println("publishing $rate msg/s for ${durationSec}s...")
    val pubStart = System.nanoTime()
    pub.publish(rate, durationSec)
    val pubEnd = System.nanoTime()
    val pubElapsedSec = (pubEnd - pubStart) / 1_000_000_000.0
    val sent = pub.sent.get()
    println("published $sent messages in ${"%.2f".format(pubElapsedSec)}s")

    // Wait for tail messages to drain.
    println("draining for ${tailWaitSec}s...")
    Thread.sleep(tailWaitSec * 1000L)

    val snap = recorder.snapshot()
    val throughputInMsgsPerSec = if (pubElapsedSec > 0) sent / pubElapsedSec else 0.0
    val expectedReceives = sent * connectionsEstablished
    val deliveryRatio = if (expectedReceives > 0) 100.0 * received.get() / expectedReceives else 0.0

    val summary = buildString {
        appendLine("# wsbench results")
        appendLine("timestamp:               ${Instant.now()}")
        appendLine("target_url:              $wsUrl")
        appendLine("topic:                   $topic")
        appendLine("configured_clients:      $clients")
        appendLine("connections_established: $connectionsEstablished")
        appendLine("connection_errors:       ${errors.get()}")
        appendLine("connect_wall_ms:         $connectMs")
        appendLine("publish_rate_target:     $rate msg/s")
        appendLine("publish_duration_s:      ${"%.2f".format(pubElapsedSec)}")
        appendLine("messages_sent:           $sent")
        appendLine("publish_throughput:      ${"%.2f".format(throughputInMsgsPerSec)} msg/s")
        appendLine("messages_received:       ${received.get()}")
        appendLine("expected_deliveries:     $expectedReceives")
        appendLine("delivery_ratio:          ${"%.4f".format(deliveryRatio)} %")
        appendLine("latency_samples:         ${snap.total}")
        appendLine("latency_min_ms:          ${snap.minMs()}")
        appendLine("latency_p50_ms:          ${snap.p50Ms()}")
        appendLine("latency_p95_ms:          ${snap.p95Ms()}")
        appendLine("latency_p99_ms:          ${snap.p99Ms()}")
        appendLine("latency_max_ms:          ${snap.maxMs()}")
    }

    println()
    println(summary)

    val out = File(outputPath)
    out.parentFile?.mkdirs()
    out.writeText(summary)
    println("wrote $outputPath")

    // Tear down cleanly.
    println("closing sockets...")
    pub.close()
    val closeExec = Executors.newFixedThreadPool(32)
    subs.forEach { c -> closeExec.submit { c.close() } }
    closeExec.shutdown()
    closeExec.awaitTermination(20, TimeUnit.SECONDS)
    http.dispatcher.executorService.shutdown()
    http.connectionPool.evictAll()
    println("done.")
    exitProcess(0)
}
