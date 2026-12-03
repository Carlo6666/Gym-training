package it.kore.training.health.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Chart ranges of the dashboard. */
enum class ChartRange(val label: String) { DAY("Giorno"), WEEK("Settimana"), MONTH("Mese"), YEAR("Anno") }

/** One bar of a chart: start of the bucket in local time, value (null = no data), and source used. */
data class Bucket(val start: LocalDateTime, val value: Double?, val source: SourceKind? = null)

object HealthAggregations {

    /** Bucket starts (local time) for a chart range ending on [today]. */
    fun bucketStarts(range: ChartRange, today: LocalDate): List<LocalDateTime> = when (range) {
        ChartRange.DAY -> (0 until 24).map { today.atStartOfDay().plusHours(it.toLong()) }
        ChartRange.WEEK -> (6 downTo 0).map { today.minusDays(it.toLong()).atStartOfDay() }
        ChartRange.MONTH -> (29 downTo 0).map { today.minusDays(it.toLong()).atStartOfDay() }
        ChartRange.YEAR -> (11 downTo 0).map { today.withDayOfMonth(1).minusMonths(it.toLong()).atStartOfDay() }
    }

    fun bucketEnd(range: ChartRange, start: LocalDateTime): LocalDateTime = when (range) {
        ChartRange.DAY -> start.plusHours(1)
        ChartRange.WEEK, ChartRange.MONTH -> start.plusDays(1)
        ChartRange.YEAR -> start.plusMonths(1)
    }

    fun rangeStart(range: ChartRange, today: LocalDate): LocalDateTime = bucketStarts(range, today).first()
    fun rangeEnd(range: ChartRange, today: LocalDate): LocalDateTime = bucketEnd(range, bucketStarts(range, today).last())

    fun label(range: ChartRange, start: LocalDateTime): String = when (range) {
        ChartRange.DAY -> if (start.hour % 6 == 0) "${start.hour}" else ""
        ChartRange.WEEK -> listOf("L", "M", "M", "G", "V", "S", "D")[start.dayOfWeek.value - 1]
        ChartRange.MONTH -> if (start.dayOfMonth == 1 || start.dayOfMonth % 7 == 0) "${start.dayOfMonth}" else ""
        ChartRange.YEAR -> listOf("G", "F", "M", "A", "M", "G", "L", "A", "S", "O", "N", "D")[start.monthValue - 1]
    }

    /**
     * Sums local interval samples (e.g. phone steps recorded by KORE) into buckets.
     * A sample spanning several buckets is split pro-rata by time.
     */
    fun bucketCumulative(samples: List<HealthSample>, starts: List<LocalDateTime>, range: ChartRange, zone: ZoneId): Map<LocalDateTime, Double> {
        val out = LinkedHashMap<LocalDateTime, Double>()
        for (b in starts) {
            val bs = b.atZone(zone).toInstant().toEpochMilli()
            val be = bucketEnd(range, b).atZone(zone).toInstant().toEpochMilli()
            var sum = 0.0
            var any = false
            for (s in samples) {
                val len = s.endMs - s.startMs
                if (len <= 0) {
                    if (s.startMs in bs until be) { sum += s.value; any = true }
                    continue
                }
                val ov = minOf(be, s.endMs) - maxOf(bs, s.startMs)
                if (ov > 0) { sum += s.value * ov / len; any = true }
            }
            if (any) out[b] = sum
        }
        return out
    }

    data class HrStats(val avg: Int, val min: Int, val max: Int, val count: Int, val coverage: Double)

    /** Descriptive heart-rate statistics in a time window. Coverage = share of 5-second slots with at least one sample. */
    fun heartRateStats(samples: List<HealthSample>, startMs: Long, endMs: Long): HrStats? {
        val hr = samples.filter { it.type == MetricType.HEART_RATE && it.startMs in startMs..endMs }
        if (hr.isEmpty() || endMs <= startMs) return null
        val slots = ((endMs - startMs) / 5_000L).coerceAtLeast(1)
        val covered = hr.map { (it.startMs - startMs) / 5_000L }.toSet().size
        return HrStats(
            avg = Math.round(hr.map { it.value }.average()).toInt(),
            min = hr.minOf { it.value }.toInt(),
            max = hr.maxOf { it.value }.toInt(),
            count = hr.size,
            coverage = (covered.toDouble() / slots).coerceAtMost(1.0)
        )
    }

    /** Great-circle distance in metres (haversine). */
    fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_008.8
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    data class GpsFix(val timeMs: Long, val lat: Double, val lon: Double, val accuracyM: Double, val altitudeM: Double?)

    data class GpsTrackStats(val distanceM: Double, val elevationGainM: Double?, val movingTimeMs: Long)

    /**
     * Distance from GPS fixes, ignoring inaccurate fixes and jitter while standing still,
     * and implausible jumps (> 15 m/s = 54 km/h for walking/running/cycling use).
     */
    fun gpsTrack(fixes: List<GpsFix>, maxAccuracyM: Double = 25.0, minStepM: Double = 3.0, maxSpeedMs: Double = 15.0): GpsTrackStats {
        val good = fixes.filter { it.accuracyM <= maxAccuracyM }.sortedBy { it.timeMs }
        var dist = 0.0
        var gain = 0.0
        var anyAlt = false
        var moving = 0L
        var last: GpsFix? = null
        for (f in good) {
            val p = last
            if (p == null) { last = f; continue }
            val d = haversineM(p.lat, p.lon, f.lat, f.lon)
            val dt = (f.timeMs - p.timeMs).coerceAtLeast(1)
            if (d < minStepM) continue
            if (d / (dt / 1000.0) > maxSpeedMs) continue
            dist += d
            moving += dt
            if (p.altitudeM != null && f.altitudeM != null) {
                anyAlt = true
                val dh = f.altitudeM - p.altitudeM
                if (dh > 1.0) gain += dh
            }
            last = f
        }
        return GpsTrackStats(dist, if (anyAlt) gain else null, moving)
    }

    /** Percorso, tempi per km e velocità massima da più tratti (uno per ogni ripresa dopo una pausa). */
    data class GpsDetail(val distanceM: Double, val elevationGainM: Double?, val movingTimeMs: Long, val route: List<RoutePt>, val splitsSec: List<Int>, val maxSpeedMs: Double?)

    fun gpsDetail(segments: List<List<GpsFix>>, maxAccuracyM: Double = 25.0, minStepM: Double = 3.0, maxSpeedMs: Double = 15.0, maxPoints: Int = 800): GpsDetail {
        var dist = 0.0; var gain = 0.0; var anyAlt = false; var moving = 0L; var vmax: Double? = null
        val route = mutableListOf<RoutePt>(); val splits = mutableListOf<Int>()
        var nextKm = 1000.0; var lastSplitMs = 0L
        for (seg in segments) {
            val good = seg.filter { it.accuracyM <= maxAccuracyM }.sortedBy { it.timeMs }
            var last: GpsFix? = null
            for (f in good) {
                val p = last
                if (p == null) { last = f; route += RoutePt(f.lat, f.lon, gap = route.isNotEmpty()); continue }
                val d = haversineM(p.lat, p.lon, f.lat, f.lon)
                val dt = (f.timeMs - p.timeMs).coerceAtLeast(1)
                if (d < minStepM) continue
                val v = d / (dt / 1000.0)
                if (v > maxSpeedMs) continue
                // tempo per km: interpolato dentro il passo che supera il chilometro
                while (dist + d >= nextKm) {
                    val frac = (nextKm - dist) / d
                    val at = moving + (dt * frac).toLong()
                    splits += ((at - lastSplitMs) / 1000).toInt(); lastSplitMs = at; nextKm += 1000.0
                }
                dist += d; moving += dt
                if (dt >= 2000) vmax = maxOf(vmax ?: 0.0, v)
                if (p.altitudeM != null && f.altitudeM != null) { anyAlt = true; val dh = f.altitudeM - p.altitudeM; if (dh > 1.0) gain += dh }
                route += RoutePt(f.lat, f.lon)
                last = f
            }
        }
        val step = if (route.size > maxPoints) (route.size + maxPoints - 1) / maxPoints else 1
        val thin = if (step == 1) route else route.filterIndexed { i, pt -> pt.gap || i % step == 0 || i == route.lastIndex }
        return GpsDetail(dist, if (anyAlt) gain else null, moving, thin, splits, vmax)
    }

    fun epochDayLocal(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun startOfWeek(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

    fun minutesBetween(a: Instant, b: Instant): Long = ChronoUnit.MINUTES.between(a, b)
}
