package wsbench

import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

/**
 * Lock-free-ish latency recorder. Stores raw samples in a bounded ring so we
 * can compute percentiles without pulling in HdrHistogram just for a demo.
 * When capacity is exceeded, new samples reservoir-sample over old ones.
 */
class LatencyRecorder(private val capacity: Int = 1_000_000) {
    private val samples = LongArray(capacity)
    private val count = AtomicLong(0)
    private val rand = java.util.concurrent.ThreadLocalRandom.current()

    fun record(nanos: Long) {
        val idx = count.getAndIncrement()
        if (idx < capacity) {
            samples[idx.toInt()] = nanos
        } else {
            // Reservoir sampling: replace with probability capacity/(idx+1).
            val r = java.util.concurrent.ThreadLocalRandom.current().nextLong(idx + 1)
            if (r < capacity) samples[r.toInt()] = nanos
        }
    }

    fun snapshot(): Snapshot {
        val n = count.get()
        val used = min(n, capacity.toLong()).toInt()
        if (used == 0) return Snapshot(0, 0, 0, 0, 0, 0)
        val copy = samples.copyOf(used)
        java.util.Arrays.sort(copy)
        fun q(p: Double): Long {
            val idx = min(used - 1, max(0, (p * used).toInt()))
            return copy[idx]
        }
        return Snapshot(
            total = n,
            p50Ns = q(0.50),
            p95Ns = q(0.95),
            p99Ns = q(0.99),
            maxNs = copy[used - 1],
            minNs = copy[0]
        )
    }

    data class Snapshot(
        val total: Long,
        val p50Ns: Long,
        val p95Ns: Long,
        val p99Ns: Long,
        val maxNs: Long,
        val minNs: Long
    ) {
        private fun fmt(ns: Long): String = "%.2f".format(ns / 1_000_000.0)
        fun p50Ms() = fmt(p50Ns)
        fun p95Ms() = fmt(p95Ns)
        fun p99Ms() = fmt(p99Ns)
        fun maxMs() = fmt(maxNs)
        fun minMs() = fmt(minNs)
    }
}
