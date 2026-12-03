package it.kore.training.health.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** All data in these tests is SYNTHETIC (flagged `synthetic = true` where samples are built). */
class HealthCoreTest {

    private val hc = DataOriginRef(SourceKind.HEALTH_CONNECT, "com.example.watch", "Watch app")
    private val phone = DataOriginRef(SourceKind.PHONE_SENSOR, "phone", "Telefono")
    private val strap = DataOriginRef(SourceKind.BLUETOOTH, "AA:BB", "Fascia")
    private val priority = listOf(SourceKind.HEALTH_CONNECT, SourceKind.BLUETOOTH, SourceKind.PHONE_SENSOR)

    private fun s(type: MetricType, v: Double, start: Long, end: Long = start, o: DataOriginRef = hc) =
        HealthSample(type, v, start, end, 3600, o, synthetic = true)

    // ---------------------------------------------------------------- normalizer

    @Test fun units_are_converted_to_canonical() {
        assertEquals(1500.0, HealthDataNormalizer.metres(1.5, HealthDataNormalizer.LengthUnit.KILOMETRE), 1e-9)
        assertEquals(1609.344, HealthDataNormalizer.metres(1.0, HealthDataNormalizer.LengthUnit.MILE), 1e-9)
        assertEquals(100.0, HealthDataNormalizer.kcal(418.4, HealthDataNormalizer.EnergyUnit.KJ), 1e-6)
        assertEquals(37.0, HealthDataNormalizer.celsius(98.6, HealthDataNormalizer.TempUnit.FAHRENHEIT), 1e-9)
        assertEquals(97.0, HealthDataNormalizer.spo2Percent(0.97), 1e-9)
        assertEquals(97.0, HealthDataNormalizer.spo2Percent(97.0), 1e-9)
    }

    @Test fun implausible_values_become_null_not_zero() {
        assertNull(HealthDataNormalizer.sample(MetricType.HEART_RATE, 0.0, 0, zoneOffsetSec = 0, origin = strap))
        assertNull(HealthDataNormalizer.sample(MetricType.HEART_RATE, 400.0, 0, zoneOffsetSec = 0, origin = strap))
        assertNull(HealthDataNormalizer.sample(MetricType.SPO2, 30.0, 0, zoneOffsetSec = 0, origin = strap))
        assertNull(HealthDataNormalizer.sample(MetricType.STEPS, Double.NaN, 0, zoneOffsetSec = 0, origin = phone))
        assertNull(HealthDataNormalizer.sample(MetricType.STEPS, 10.0, 100, 50, 0, phone))
        assertNull(HealthDataNormalizer.sample(MetricType.STEPS, 10.0, 0, 10, 20 * 3600, phone))
        val ok = HealthDataNormalizer.sample(MetricType.SPO2, 0.96, 0, zoneOffsetSec = 3600, origin = hc)
        assertNotNull(ok); assertEquals(96.0, ok!!.value, 1e-9)
        assertEquals("non disponibile", HealthDataNormalizer.formatValue(MetricType.SPO2, null))
    }

    @Test fun formatting_is_italian() {
        assertEquals("12.345", HealthDataNormalizer.formatValue(MetricType.STEPS, 12345.0))
        assertEquals("2,50 km", HealthDataNormalizer.formatValue(MetricType.DISTANCE, 2500.0))
        assertEquals("7 h 30 min", HealthDataNormalizer.formatValue(MetricType.SLEEP, 450.0))
    }

    // ---------------------------------------------------------------- deduplicator

    @Test fun cumulative_buckets_never_add_sources_together() {
        val merged = HealthDataDeduplicator.mergeCumulativeBuckets(
            mapOf(
                SourceKind.PHONE_SENSOR to mapOf(1L to 900.0, 2L to 300.0),
                SourceKind.HEALTH_CONNECT to mapOf(1L to 1000.0)
            ),
            priority
        )
        assertEquals(1000.0 to SourceKind.HEALTH_CONNECT, merged[1L])
        assertEquals(300.0 to SourceKind.PHONE_SENSOR, merged[2L])
    }

    @Test fun overlapping_intervals_are_counted_once() {
        // watch: 1000 steps 10:00-10:10 ; phone: 1200 steps 10:00-10:20 (overlaps the first 10 minutes)
        val m = 60_000L
        val total = HealthDataDeduplicator.cumulativeTotal(
            listOf(s(MetricType.STEPS, 1000.0, 0, 10 * m, hc), s(MetricType.STEPS, 1200.0, 0, 20 * m, phone)),
            priority
        )
        // 1000 from the watch + half of the phone interval (10 free minutes of 20) = 1600
        assertEquals(1600.0, total, 1e-6)
    }

    @Test fun same_heart_rate_reading_from_two_sources_is_kept_once() {
        val out = HealthDataDeduplicator.dedupeInstant(
            listOf(
                s(MetricType.HEART_RATE, 120.0, 10_000, o = strap),
                s(MetricType.HEART_RATE, 118.0, 10_400, o = hc),
                s(MetricType.HEART_RATE, 121.0, 15_000, o = strap),
                s(MetricType.HEART_RATE, 121.0, 15_000, o = strap)
            ),
            listOf(SourceKind.BLUETOOTH, SourceKind.HEALTH_CONNECT)
        )
        assertEquals(listOf(120.0, 121.0), out.map { it.value })
        assertTrue(out.all { it.origin == strap })
    }

    // ---------------------------------------------------------------- GATT

    @Test fun heart_rate_uint8_with_contact() {
        val m = GattParsers.parseHeartRate(byteArrayOf(0x06, 72))!!
        assertEquals(72, m.bpm); assertEquals(true, m.sensorContact); assertTrue(m.rrIntervalsMs.isEmpty())
    }

    @Test fun heart_rate_uint16_energy_and_rr() {
        // flags: 16-bit HR, energy, RR ; HR=300? no: 0x012C would be implausible, use 0x0096=150
        val data = byteArrayOf(0x19, 0x96.toByte(), 0x00, 0x10, 0x00, 0x00, 0x04, 0x00, 0x02)
        val m = GattParsers.parseHeartRate(data)!!
        assertEquals(150, m.bpm)
        assertNull(m.sensorContact)
        assertEquals(16, m.energyExpendedKj)
        assertEquals(listOf(1000.0, 500.0), m.rrIntervalsMs)
    }

    @Test fun truncated_packets_are_rejected() {
        assertNull(GattParsers.parseHeartRate(byteArrayOf()))
        assertNull(GattParsers.parseHeartRate(byteArrayOf(0x01, 0x10)))
        assertNull(GattParsers.parseBattery(byteArrayOf(0xC8.toByte())))
        assertEquals(87, GattParsers.parseBattery(byteArrayOf(87)))
    }

    @Test fun sfloat_and_plx() {
        // SpO2 = 97 (exp 0), PR = 72 (exp 0)
        val plx = GattParsers.parsePlxContinuous(byteArrayOf(0x00, 97, 0x00, 72, 0x00))!!
        assertEquals(97.0, plx.spo2!!, 1e-9); assertEquals(72.0, plx.pulseRate!!, 1e-9)
        // 975 * 10^-1 = 97.5 -> raw = 0xF3CF
        assertEquals(97.5, GattParsers.sfloat(byteArrayOf(0xCF.toByte(), 0xF3.toByte()), 0)!!, 1e-9)
        // NaN special value
        assertNull(GattParsers.sfloat(byteArrayOf(0xFF.toByte(), 0x07), 0))
    }

    // ---------------------------------------------------------------- aggregations

    @Test fun buckets_cover_each_range() {
        val today = LocalDate.of(2026, 3, 29) // DST change day in Europe/Rome
        assertEquals(24, HealthAggregations.bucketStarts(ChartRange.DAY, today).size)
        assertEquals(7, HealthAggregations.bucketStarts(ChartRange.WEEK, today).size)
        assertEquals(30, HealthAggregations.bucketStarts(ChartRange.MONTH, today).size)
        val year = HealthAggregations.bucketStarts(ChartRange.YEAR, today)
        assertEquals(12, year.size); assertEquals(LocalDateTime.of(2025, 4, 1, 0, 0), year.first())
    }

    @Test fun cumulative_bucketing_splits_across_days_and_respects_dst() {
        val zone = ZoneId.of("Europe/Rome")
        val today = LocalDate.of(2026, 3, 29)
        val starts = HealthAggregations.bucketStarts(ChartRange.WEEK, today)
        // 23:00 on 28/3 to 01:00 on 29/3 local time, 200 steps evenly -> 100 per day
        val a = LocalDateTime.of(2026, 3, 28, 23, 0).atZone(zone).toInstant().toEpochMilli()
        val b = LocalDateTime.of(2026, 3, 29, 1, 0).atZone(zone).toInstant().toEpochMilli()
        val out = HealthAggregations.bucketCumulative(listOf(s(MetricType.STEPS, 200.0, a, b, phone)), starts, ChartRange.WEEK, zone)
        assertEquals(100.0, out[LocalDateTime.of(2026, 3, 28, 0, 0)]!!, 1e-6)
        assertEquals(100.0, out[LocalDateTime.of(2026, 3, 29, 0, 0)]!!, 1e-6)
        assertFalse(out.containsKey(LocalDateTime.of(2026, 3, 27, 0, 0))) // no data = absent, not zero
    }

    @Test fun heart_rate_stats_and_coverage() {
        val samples = (0 until 60).map { s(MetricType.HEART_RATE, 100.0 + it % 3, it * 5_000L, o = strap) }
        val st = HealthAggregations.heartRateStats(samples, 0, 600_000)!!
        assertEquals(101, st.avg); assertEquals(100, st.min); assertEquals(102, st.max)
        assertEquals(0.5, st.coverage, 1e-9)
        assertNull(HealthAggregations.heartRateStats(emptyList(), 0, 1000))
    }

    @Test fun gps_filters_jitter_inaccuracy_and_jumps() {
        val fixes = listOf(
            HealthAggregations.GpsFix(0, 45.0, 9.0, 5.0, 100.0),
            HealthAggregations.GpsFix(1_000, 45.000005, 9.0, 5.0, 100.0),      // ~0.5 m jitter: ignored
            HealthAggregations.GpsFix(10_000, 45.0003, 9.0, 5.0, 103.0),      // ~33 m in 10 s: ok
            HealthAggregations.GpsFix(11_000, 45.01, 9.0, 5.0, 103.0),        // ~1 km in 1 s: jump, ignored
            HealthAggregations.GpsFix(20_000, 45.0006, 9.0, 80.0, 103.0)      // inaccurate: ignored
        )
        val t = HealthAggregations.gpsTrack(fixes)
        assertEquals(33.4, t.distanceM, 0.5)
        assertEquals(3.0, t.elevationGainM!!, 1e-9)
    }

    // ---------------------------------------------------------------- minors

    @Test fun energy_is_hidden_unless_adult_and_opted_in() {
        assertFalse(AgePolicy.visible(MetricType.ACTIVE_ENERGY, AgeBand.UNDECLARED, true))
        assertFalse(AgePolicy.visible(MetricType.ACTIVE_ENERGY, AgeBand.MINOR, true))
        assertFalse(AgePolicy.visible(MetricType.ACTIVE_ENERGY, AgeBand.ADULT, false))
        assertTrue(AgePolicy.visible(MetricType.ACTIVE_ENERGY, AgeBand.ADULT, true))
        assertTrue(AgePolicy.visible(MetricType.STEPS, AgeBand.MINOR, false))
    }

    @Test fun gps_detail_route_splits_and_pause_gap() {
        // 2 tratti in linea retta verso nord, ~11 m ogni 5 s (circa 8 km/h)
        fun seg(t0: Long, lat0: Double, n: Int) = (0 until n).map { HealthAggregations.GpsFix(t0 + it * 5_000L, lat0 + it * 0.0001, 9.0, 5.0, null) }
        val a = seg(0, 45.0, 120)          // ~1,32 km
        val b = seg(1_000_000, 45.02, 80)  // dopo la pausa, ~0,88 km: il salto tra i tratti non conta
        val d = HealthAggregations.gpsDetail(listOf(a, b))
        assertEquals(2200.0, d.distanceM, 40.0)
        assertEquals(2, d.splitsSec.size)
        assertTrue(d.splitsSec.all { it in 420..480 })   // ~450 s per km
        assertTrue(d.route.count { it.gap } == 1)
        assertTrue(d.maxSpeedMs!! < 2.5)
    }
}
