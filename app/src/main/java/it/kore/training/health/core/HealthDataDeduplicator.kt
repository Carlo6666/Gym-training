package it.kore.training.health.core

/**
 * Prevents the same activity, recorded by phone, watch and other apps, from being counted more than once.
 *
 * Health Connect aggregate queries already de-duplicate between the apps that write to it
 * (that is why KORE uses them for steps, distance, sleep...). This class handles what is left:
 * merging KORE's own local sources (phone sensors, Bluetooth) with Health Connect results.
 *
 * Rules:
 *  - Cumulative metrics (steps, distance, floors, energy): within each time bucket only ONE source is used,
 *    the first available in the priority list. Values from different sources are never added together.
 *  - Instantaneous metrics (heart rate, SpO2...): samples of the same type closer than [instantToleranceMs]
 *    are considered the same reading; the one from the preferred source is kept.
 */
object HealthDataDeduplicator {

    const val instantToleranceMs = 1_000L

    /** Picks, for each bucket, the value of the highest-priority source that has data in that bucket. */
    fun mergeCumulativeBuckets(
        bySource: Map<SourceKind, Map<Long, Double>>,
        priority: List<SourceKind>
    ): Map<Long, Pair<Double, SourceKind>> {
        val ordered = priority + bySource.keys.filter { it !in priority }
        val buckets = bySource.values.flatMap { it.keys }.toSortedSet()
        val out = LinkedHashMap<Long, Pair<Double, SourceKind>>()
        for (b in buckets) {
            for (src in ordered) {
                val v = bySource[src]?.get(b) ?: continue
                out[b] = v to src
                break
            }
        }
        return out
    }

    /**
     * Total of a cumulative metric over overlapping interval samples from several origins.
     * Overlapping intervals from different origins are resolved by priority: the time covered by a
     * higher-priority origin is removed from lower-priority samples (value pro-rated by time).
     */
    fun cumulativeTotal(samples: List<HealthSample>, priority: List<SourceKind>): Double {
        if (samples.isEmpty()) return 0.0
        val rank = { s: HealthSample -> priority.indexOf(s.origin.kind).let { if (it < 0) Int.MAX_VALUE else it } }
        val sorted = samples.sortedWith(compareBy<HealthSample>(rank).thenBy { it.startMs })
        val covered = mutableListOf<LongRange>()
        var total = 0.0
        for (s in sorted) {
            val len = (s.endMs - s.startMs).coerceAtLeast(0)
            if (len == 0L) {
                if (covered.none { s.startMs in it }) total += s.value
                continue
            }
            val free = subtract(s.startMs until s.endMs, covered)
            val freeLen = free.sumOf { it.last - it.first + 1 }
            total += s.value * freeLen.toDouble() / len.toDouble()
            covered += s.startMs until s.endMs
        }
        return total
    }

    /** De-duplicates instantaneous samples of the same type that are within [toleranceMs] of each other. */
    fun dedupeInstant(
        samples: List<HealthSample>,
        priority: List<SourceKind>,
        toleranceMs: Long = instantToleranceMs
    ): List<HealthSample> {
        val rank = { s: HealthSample -> priority.indexOf(s.origin.kind).let { if (it < 0) Int.MAX_VALUE else it } }
        val out = mutableListOf<HealthSample>()
        samples.groupBy { it.type }.forEach { (_, list) ->
            val kept = mutableListOf<HealthSample>()
            for (s in list.sortedWith(compareBy<HealthSample>(rank).thenBy { it.startMs })) {
                val clash = kept.any { k -> k.origin != s.origin && kotlin.math.abs(k.startMs - s.startMs) < toleranceMs }
                val dup = kept.any { k -> k.origin == s.origin && k.startMs == s.startMs }
                if (!clash && !dup) kept += s
            }
            out += kept.sortedBy { it.startMs }
        }
        return out.sortedBy { it.startMs }
    }

    private fun subtract(range: LongRange, covered: List<LongRange>): List<LongRange> {
        var parts = listOf(range)
        for (c in covered) {
            parts = parts.flatMap { p ->
                if (c.last < p.first || c.first > p.last) listOf(p)
                else buildList {
                    if (c.first > p.first) add(p.first until c.first)
                    if (c.last < p.last) add((c.last + 1)..p.last)
                }
            }
        }
        return parts.filter { !it.isEmpty() }
    }
}
