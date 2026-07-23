package wsbench

/**
 * Parses CLI flags of the form --key=value or --key value.
 * Provides typed accessors with defaults.
 */
class Args(argv: Array<String>) {
    private val map: Map<String, String>

    init {
        val m = mutableMapOf<String, String>()
        var i = 0
        while (i < argv.size) {
            val a = argv[i]
            if (!a.startsWith("--")) {
                i++; continue
            }
            val body = a.removePrefix("--")
            val eq = body.indexOf('=')
            if (eq >= 0) {
                m[body.substring(0, eq)] = body.substring(eq + 1)
                i++
            } else if (i + 1 < argv.size && !argv[i + 1].startsWith("--")) {
                m[body] = argv[i + 1]
                i += 2
            } else {
                m[body] = "true"
                i++
            }
        }
        map = m.toMap()
    }

    fun str(key: String, default: String): String = map[key] ?: default
    fun int(key: String, default: Int): Int = map[key]?.toIntOrNull() ?: default
    fun long(key: String, default: Long): Long = map[key]?.toLongOrNull() ?: default
    fun bool(key: String, default: Boolean): Boolean = map[key]?.toBooleanStrictOrNull() ?: default

    companion object {
        fun usage() = """
            wsbench — WebSocket fanout benchmark
            
            --url            WebSocket base URL           (default: ws://localhost:8080/api/ws)
            --token-url      Mock-token endpoint          (default: http://localhost:8080/api/auth/mock-token)
            --topic          Subject clients subscribe to (default: realtime.chat.bench)
            --clients        Number of subscriber clients (default: 1000)
            --rate           Messages/sec published       (default: 100)
            --duration       Publish duration in seconds  (default: 30)
            --tail-wait      Extra receive window seconds (default: 5)
            --connect-rate   Handshakes/sec cap           (default: 200)
            --output         Path for summary file        (default: bench/results/latest.txt)
            --user-base      Starting userId              (default: 100000)
        """.trimIndent()
    }
}
