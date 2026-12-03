package it.kore.training.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import it.kore.training.health.core.Bucket
import it.kore.training.health.core.ChartRange
import it.kore.training.health.core.HealthAggregations
import it.kore.training.health.core.HealthDataNormalizer
import it.kore.training.health.core.MetricType
import it.kore.training.health.core.Provenance
import it.kore.training.health.core.SourceKind
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId

/**
 * Android Health Connect: the preferred intermediary for watches, rings and fitness apps on Android.
 * Every vendor app that writes into Health Connect becomes readable by KORE without a dedicated integration.
 *
 *  - Read-only. KORE never writes into Health Connect.
 *  - Cumulative metrics use the platform aggregation API, which de-duplicates data written by
 *    several apps (phone + watch) according to the user's app priority in Health Connect.
 *  - Queries are foreground only (no background reads).
 */
class HealthConnectProvider(private val context: Context) : HealthDataProvider {

    override val kind = SourceKind.HEALTH_CONNECT

    private val client: HealthConnectClient? by lazy {
        if (sdkStatus() == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context) else null
    }

    private fun sdkStatus(): Int = try {
        HealthConnectClient.getSdkStatus(context)
    } catch (e: Exception) {
        HealthConnectClient.SDK_UNAVAILABLE
    }

    override fun availability(): SourceAvailability = when (sdkStatus()) {
        HealthConnectClient.SDK_AVAILABLE -> SourceAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> SourceAvailability.NEEDS_UPDATE
        else -> if (Build.VERSION.SDK_INT >= 28) SourceAvailability.NEEDS_INSTALL else SourceAvailability.NOT_SUPPORTED
    }

    /** Opens the Play Store page of Health Connect (Android 13 and lower) through the official onboarding deep link. */
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW).apply {
        setPackage("com.android.vending")
        data = Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding")
        putExtra("overlay", true)
        putExtra("callerId", context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Opens Health Connect settings, where the user can review or revoke KORE's permissions. */
    fun manageIntent(): Intent =
        Intent(if (Build.VERSION.SDK_INT >= 34) "android.health.connect.action.MANAGE_HEALTH_PERMISSIONS" else HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply {
            if (Build.VERSION.SDK_INT >= 34) putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    suspend fun grantedPermissions(): Set<String> = try {
        client?.permissionController?.getGrantedPermissions() ?: emptySet()
    } catch (e: Exception) {
        emptySet()
    }

    /** Revokes every Health Connect permission granted to KORE (used by "Cancella dati"). */
    suspend fun revokeAll() {
        try { client?.permissionController?.revokeAllPermissions() } catch (_: Exception) { }
    }

    // ------------------------------------------------------------------ aggregates

    private data class Spec(val type: MetricType, val metric: AggregateMetric<*>, val read: (AggregationResult) -> Double?)

    private val cumulativeSpecs = listOf(
        Spec(MetricType.STEPS, StepsRecord.COUNT_TOTAL) { r -> r[StepsRecord.COUNT_TOTAL]?.toDouble() },
        Spec(MetricType.DISTANCE, DistanceRecord.DISTANCE_TOTAL) { r -> r[DistanceRecord.DISTANCE_TOTAL]?.inMeters },
        Spec(MetricType.FLOORS, FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL) { r -> r[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL] },
        Spec(MetricType.ELEVATION, ElevationGainedRecord.ELEVATION_GAINED_TOTAL) { r -> r[ElevationGainedRecord.ELEVATION_GAINED_TOTAL]?.inMeters },
        Spec(MetricType.EXERCISE_TIME, ExerciseSessionRecord.EXERCISE_DURATION_TOTAL) { r -> r[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.toMinutes()?.toDouble() },
        Spec(MetricType.ACTIVE_ENERGY, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL) { r -> r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories },
        Spec(MetricType.SLEEP, SleepSessionRecord.SLEEP_DURATION_TOTAL) { r -> r[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes()?.toDouble() },
        Spec(MetricType.HEART_RATE, HeartRateRecord.BPM_AVG) { r -> r[HeartRateRecord.BPM_AVG]?.toDouble() },
        Spec(MetricType.RESTING_HEART_RATE, RestingHeartRateRecord.BPM_AVG) { r -> r[RestingHeartRateRecord.BPM_AVG]?.toDouble() }
    )

    private fun spec(type: MetricType) = cumulativeSpecs.firstOrNull { it.type == type }

    fun supportsChart(type: MetricType) = spec(type) != null

    /**
     * Aggregates [types] between [start] and [end]. One request per metric so that every value
     * carries its own data origins. Metrics without permission are skipped (never reported as zero).
     */
    suspend fun aggregate(types: Collection<MetricType>, start: Instant, end: Instant, granted: Set<String>): Map<MetricType, MetricValue> {
        val c = client ?: return emptyMap()
        val out = LinkedHashMap<MetricType, MetricValue>()
        for (t in types) {
            val sp = spec(t) ?: continue
            if (!HealthPermissionManager.granted(t, granted)) continue
            try {
                val r = c.aggregate(AggregateRequest(setOf(sp.metric), TimeRangeFilter.between(start, end)))
                val v = sp.read(r) ?: continue
                if (!HealthDataNormalizer.isPlausible(t, v)) continue
                out[t] = MetricValue(t, v, r.dataOrigins.map { OriginLabels.hc(it.packageName) }, t.defaultProvenance)
            } catch (e: Exception) {
                // SecurityException (permission revoked meanwhile), RemoteException, rate limiting: leave as "non disponibile".
            }
        }
        return out
    }

    /** Heart-rate statistics in a window (used for KORE workout summaries). */
    data class HrWindow(val avg: Int, val min: Int, val max: Int, val count: Long, val origins: List<String>)

    suspend fun heartRateWindow(start: Instant, end: Instant, granted: Set<String>): HrWindow? {
        val c = client ?: return null
        if (!HealthPermissionManager.granted(MetricType.HEART_RATE, granted)) return null
        return try {
            val r = c.aggregate(
                AggregateRequest(
                    setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX, HeartRateRecord.MEASUREMENTS_COUNT),
                    TimeRangeFilter.between(start, end)
                )
            )
            val avg = r[HeartRateRecord.BPM_AVG] ?: return null
            HrWindow(
                avg.toInt(), (r[HeartRateRecord.BPM_MIN] ?: avg).toInt(), (r[HeartRateRecord.BPM_MAX] ?: avg).toInt(),
                r[HeartRateRecord.MEASUREMENTS_COUNT] ?: 0L, r.dataOrigins.map { it.packageName }
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Chart buckets for one metric. Day = hourly buckets; week/month = daily; year = monthly. */
    suspend fun chart(type: MetricType, range: ChartRange, today: LocalDate, zone: ZoneId, granted: Set<String>): List<Bucket>? {
        val c = client ?: return null
        val sp = spec(type) ?: return null
        if (!HealthPermissionManager.granted(type, granted)) return null
        val starts = HealthAggregations.bucketStarts(range, today)
        val from = HealthAggregations.rangeStart(range, today)
        val to = HealthAggregations.rangeEnd(range, today)
        return try {
            val values = HashMap<LocalDateTime, Double>()
            if (range == ChartRange.DAY) {
                val res = c.aggregateGroupByDuration(
                    AggregateGroupByDurationRequest(setOf(sp.metric), TimeRangeFilter.between(from.atZone(zone).toInstant(), to.atZone(zone).toInstant()), Duration.ofHours(1))
                )
                res.forEach { g -> sp.read(g.result)?.let { values[LocalDateTime.ofInstant(g.startTime, zone)] = it } }
            } else {
                val slicer = if (range == ChartRange.YEAR) Period.ofMonths(1) else Period.ofDays(1)
                val res = c.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(sp.metric), TimeRangeFilter.between(from, to), slicer))
                res.forEach { g -> sp.read(g.result)?.let { values[g.startTime] = it } }
            }
            starts.map { s -> Bucket(s, values[s], if (values[s] != null) SourceKind.HEALTH_CONNECT else null) }
        } catch (e: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ latest instantaneous readings

    /** Latest SpO2, HRV and respiratory rate in the last [days] days. */
    suspend fun latestReadings(granted: Set<String>, now: Instant, days: Long = 7): Map<MetricType, MetricValue> {
        val c = client ?: return emptyMap()
        val filter = TimeRangeFilter.between(now.minus(Duration.ofDays(days)), now)
        val out = LinkedHashMap<MetricType, MetricValue>()
        if (HealthPermissionManager.granted(MetricType.SPO2, granted)) try {
            c.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class, filter, ascendingOrder = false, pageSize = 1)).records.firstOrNull()?.let { r ->
                val v = HealthDataNormalizer.spo2Percent(r.percentage.value)
                if (HealthDataNormalizer.isPlausible(MetricType.SPO2, v))
                    out[MetricType.SPO2] = MetricValue(MetricType.SPO2, v, listOf(OriginLabels.hc(r.metadata.dataOrigin.packageName)), Provenance.MEASURED, r.time)
            }
        } catch (_: Exception) { }
        if (HealthPermissionManager.granted(MetricType.HRV_RMSSD, granted)) try {
            c.readRecords(ReadRecordsRequest(HeartRateVariabilityRmssdRecord::class, filter, ascendingOrder = false, pageSize = 1)).records.firstOrNull()?.let { r ->
                val v = r.heartRateVariabilityMillis
                if (HealthDataNormalizer.isPlausible(MetricType.HRV_RMSSD, v))
                    out[MetricType.HRV_RMSSD] = MetricValue(MetricType.HRV_RMSSD, v, listOf(OriginLabels.hc(r.metadata.dataOrigin.packageName)), Provenance.DEVICE_ESTIMATE, r.time)
            }
        } catch (_: Exception) { }
        if (HealthPermissionManager.granted(MetricType.RESPIRATORY_RATE, granted)) try {
            c.readRecords(ReadRecordsRequest(RespiratoryRateRecord::class, filter, ascendingOrder = false, pageSize = 1)).records.firstOrNull()?.let { r ->
                if (HealthDataNormalizer.isPlausible(MetricType.RESPIRATORY_RATE, r.rate))
                    out[MetricType.RESPIRATORY_RATE] = MetricValue(MetricType.RESPIRATORY_RATE, r.rate, listOf(OriginLabels.hc(r.metadata.dataOrigin.packageName)), Provenance.DEVICE_ESTIMATE, r.time)
            }
        } catch (_: Exception) { }
        return out
    }

    // ------------------------------------------------------------------ sleep and activities

    data class SleepNight(
        val start: Instant,
        val end: Instant,
        val stageMinutes: Map<String, Long>,
        val origin: String
    )

    /** Last sleep session ending in the 36 hours before [now]. Stages are vendor estimates. */
    suspend fun lastSleep(granted: Set<String>, now: Instant): SleepNight? {
        val c = client ?: return null
        if (!HealthPermissionManager.granted(MetricType.SLEEP, granted)) return null
        return try {
            val r = c.readRecords(
                ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(now.minus(Duration.ofHours(36)), now), ascendingOrder = false, pageSize = 1)
            ).records.firstOrNull() ?: return null
            val stages = r.stages.groupBy { stageLabel(it.stage) }
                .mapValues { (_, l) -> l.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() } }
            SleepNight(r.startTime, r.endTime, stages, OriginLabels.forPackage(r.metadata.dataOrigin.packageName))
        } catch (e: Exception) {
            null
        }
    }

    data class ActivityItem(val label: String, val start: Instant, val end: Instant, val origin: String)

    suspend fun activities(granted: Set<String>, start: Instant, end: Instant): List<ActivityItem> {
        val c = client ?: return emptyList()
        if (!HealthPermissionManager.granted(MetricType.EXERCISE_TIME, granted)) return emptyList()
        return try {
            c.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(start, end), ascendingOrder = false, pageSize = 20))
                .records.map { r ->
                    ActivityItem(r.title?.takeIf { it.isNotBlank() } ?: exerciseLabel(r.exerciseType), r.startTime, r.endTime, OriginLabels.forPackage(r.metadata.dataOrigin.packageName))
                }
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        const val PROVIDER = "com.google.android.apps.healthdata"

        fun stageLabel(stage: Int): String = when (stage) {
            SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED -> "Sveglio"
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> "Fuori dal letto"
            SleepSessionRecord.STAGE_TYPE_LIGHT -> "Leggero"
            SleepSessionRecord.STAGE_TYPE_DEEP -> "Profondo"
            SleepSessionRecord.STAGE_TYPE_REM -> "REM"
            SleepSessionRecord.STAGE_TYPE_SLEEPING -> "Sonno"
            else -> "Non classificato"
        }

        fun exerciseLabel(type: Int): String = when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Camminata"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Corsa"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Corsa su tapis roulant"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Bicicletta"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Cyclette"
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Allenamento di forza"
            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Pesistica"
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Nuoto in piscina"
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Nuoto in acque libere"
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Escursione"
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Ellittica"
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Vogatore"
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING -> "Scale"
            else -> "Attività"
        }
    }
}
