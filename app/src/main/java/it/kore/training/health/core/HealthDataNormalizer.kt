package it.kore.training.health.core

/**
 * Converts raw values from any provider into KORE canonical units and rejects implausible values.
 * Invalid values become `null` (shown as "non disponibile"), never zero.
 */
object HealthDataNormalizer {

    enum class LengthUnit(val toMetres: Double) { METRE(1.0), KILOMETRE(1000.0), MILE(1609.344), FOOT(0.3048) }
    enum class EnergyUnit(val toKcal: Double) { KCAL(1.0), KJ(1 / 4.184), CAL(0.001) }
    enum class TempUnit { CELSIUS, FAHRENHEIT }

    /** Plausibility ranges in canonical units (inclusive). They filter sensor glitches, not clinical thresholds. */
    private val ranges: Map<MetricType, ClosedFloatingPointRange<Double>> = mapOf(
        MetricType.STEPS to 0.0..200_000.0,
        MetricType.DISTANCE to 0.0..500_000.0,
        MetricType.FLOORS to 0.0..2_000.0,
        MetricType.ELEVATION to 0.0..20_000.0,
        MetricType.ACTIVE_ENERGY to 0.0..20_000.0,
        MetricType.EXERCISE_TIME to 0.0..1_440.0,
        MetricType.SLEEP to 0.0..1_440.0,
        MetricType.HEART_RATE to 25.0..250.0,
        MetricType.RESTING_HEART_RATE to 25.0..150.0,
        MetricType.HRV_RMSSD to 1.0..400.0,
        MetricType.SPO2 to 50.0..100.0,
        MetricType.RESPIRATORY_RATE to 3.0..70.0,
        MetricType.SPEED to 0.0..60.0,
        MetricType.SKIN_TEMPERATURE_DELTA to -10.0..10.0,
        MetricType.BATTERY to 0.0..100.0
    )

    fun isPlausible(type: MetricType, value: Double): Boolean {
        if (value.isNaN() || value.isInfinite()) return false
        return value in (ranges[type] ?: return true)
    }

    fun metres(value: Double, unit: LengthUnit): Double = value * unit.toMetres
    fun kcal(value: Double, unit: EnergyUnit): Double = value * unit.toKcal
    fun celsius(value: Double, unit: TempUnit): Double = if (unit == TempUnit.CELSIUS) value else (value - 32.0) * 5.0 / 9.0

    /** SpO2 may arrive as a fraction (0.97) or a percentage (97). */
    fun spo2Percent(value: Double): Double = if (value in 0.0..1.0) value * 100.0 else value

    /** Speed in m/s to pace in seconds per km (null when not moving). */
    fun paceSecPerKm(speedMs: Double): Double? = if (speedMs > 0.2) 1000.0 / speedMs else null

    /**
     * Builds a sample in canonical units or returns null when the value is not plausible
     * or the time interval is inverted.
     */
    fun sample(
        type: MetricType,
        value: Double,
        startMs: Long,
        endMs: Long = startMs,
        zoneOffsetSec: Int,
        origin: DataOriginRef,
        provenance: Provenance = type.defaultProvenance,
        synthetic: Boolean = false
    ): HealthSample? {
        val v = if (type == MetricType.SPO2) spo2Percent(value) else value
        if (!isPlausible(type, v)) return null
        if (endMs < startMs) return null
        if (zoneOffsetSec !in -18 * 3600..18 * 3600) return null
        return HealthSample(type, v, startMs, endMs, zoneOffsetSec, origin, provenance, synthetic)
    }

    fun formatValue(type: MetricType, value: Double?): String {
        if (value == null) return "non disponibile"
        return when (type) {
            MetricType.STEPS, MetricType.FLOORS -> "%,d".format(Math.round(value)).replace(',', '.')
            MetricType.DISTANCE -> if (value >= 1000) "%.2f km".format(value / 1000).replace('.', ',') else "${Math.round(value)} m"
            MetricType.ELEVATION -> "${Math.round(value)} m"
            MetricType.SLEEP, MetricType.EXERCISE_TIME -> {
                val m = Math.round(value)
                if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
            }
            MetricType.SPEED -> "%.1f km/h".format(value * 3.6).replace('.', ',')
            MetricType.SKIN_TEMPERATURE_DELTA -> "%+.1f °C".format(value).replace('.', ',')
            MetricType.SPO2, MetricType.BATTERY -> "${Math.round(value)} %"
            else -> "${Math.round(value)} ${type.unit}"
        }
    }
}
