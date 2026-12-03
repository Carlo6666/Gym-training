package it.kore.training.health

import android.content.Context
import it.kore.training.health.core.AgePolicy
import it.kore.training.health.core.BleProfile
import it.kore.training.health.core.Bucket
import it.kore.training.health.core.ChartRange
import it.kore.training.health.core.DataOriginRef
import it.kore.training.health.core.HealthAggregations
import it.kore.training.health.core.HealthDataDeduplicator
import it.kore.training.health.core.HealthSample
import it.kore.training.health.core.HealthSettings
import it.kore.training.health.core.HrSourcePreference
import it.kore.training.health.core.LocalActivity
import it.kore.training.health.core.MetricType
import it.kore.training.health.core.Provenance
import it.kore.training.health.core.SessionHealthSummary
import it.kore.training.health.core.SourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Live heart rate shown in the dashboard and during workouts. */
data class LiveHeartRate(val bpm: Int?, val origin: DataOriginRef, val battery: Int?, val linkLabel: String, val sensorContact: Boolean?)

/** Everything the dashboard needs, computed in one pass. */
data class DashboardState(
    val hcAvailability: SourceAvailability,
    val hcGranted: Set<String>,
    val today: Map<MetricType, MetricValue>,
    val latest: Map<MetricType, MetricValue>,
    val sleep: HealthConnectProvider.SleepNight?,
    val activities: List<HealthConnectProvider.ActivityItem>,
    val localToday: List<LocalActivity>,
    val chart: List<Bucket>,
    val chartMetric: MetricType,
    val chartRange: ChartRange,
    val updatedAt: Instant
)

/**
 * Composition root of the health module (one per process). Holds the providers, the local store,
 * the in-memory heart-rate buffer used for workout summaries, and the dashboard query logic.
 */
class HealthHub private constructor(context: Context) {

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val repo = HealthDataRepository(app)
    val healthConnect = HealthConnectProvider(app)
    val bluetooth = BluetoothDeviceProvider(app)
    val phone = PhoneSensorProvider(app)
    val devices = DeviceManager(repo, bluetooth)

    val settings: HealthSettings get() = repo.store.value.settings

    /** Bluetooth samples of the last hours, in memory only (never written to disk as a stream). */
    private val hrBuffer = ArrayDeque<HealthSample>()

    init {
        scope.launch {
            bluetooth.samples.collect { s ->
                if (s.type == MetricType.HEART_RATE && settings.moduleEnabled && settings.recordHrDuringWorkouts) {
                    hrBuffer.addLast(s)
                    val cutoff = System.currentTimeMillis() - BUFFER_MS
                    while (hrBuffer.isNotEmpty() && hrBuffer.first().startMs < cutoff) hrBuffer.removeFirst()
                }
            }
        }
    }

    /** Live heart rate from the preferred connected Bluetooth device (Health Connect is not real-time). */
    val liveHeartRate: StateFlow<LiveHeartRate?> = combine(bluetooth.live, repo.store) { live, store ->
        if (!store.settings.moduleEnabled || store.settings.hrSource == HrSourcePreference.HEALTH_CONNECT) return@combine null
        val hrDevices = store.devices.filter { BleProfile.HEART_RATE in it.profiles }
        val l = hrDevices.mapNotNull { live[it.address] }
            .sortedByDescending { it.link == BluetoothDeviceProvider.Link.CONNECTED }
            .firstOrNull { it.link == BluetoothDeviceProvider.Link.CONNECTED || it.link == BluetoothDeviceProvider.Link.RECONNECTING }
            ?: return@combine null
        LiveHeartRate(l.bpm, DataOriginRef(SourceKind.BLUETOOTH, l.address, l.name), l.battery, l.link.label, l.sensorContact)
    }.stateIn(scope, SharingStarted.Eagerly, null)

    // ------------------------------------------------------------------ lifecycle (battery)

    fun onForeground() {
        val s = settings
        if (s.moduleEnabled && s.useBluetooth && HealthPermissionManager.hasBluetoothConnect(app)) devices.connectSaved()
    }

    /** Leaves Bluetooth connected only while a workout or an activity recording is in progress. */
    fun onBackground(workoutInProgress: Boolean) {
        if (!workoutInProgress && phone.recording.value == null) devices.disconnectAll()
        bluetooth.stopScan()
    }

    // ------------------------------------------------------------------ workouts

    /** Builds the heart-rate summary of a finished KORE workout. Descriptive only, never used to change the programme. */
    fun onWorkoutFinished(sessionId: Long, startMs: Long, endMs: Long) {
        val s = settings
        if (!s.moduleEnabled) return
        val local = HealthAggregations.heartRateStats(hrBuffer.toList(), startMs, endMs)
        val origin = hrBuffer.lastOrNull { it.startMs in startMs..endMs }?.origin
        if (local != null && s.hrSource != HrSourcePreference.HEALTH_CONNECT) {
            repo.putSessionSummary(
                SessionHealthSummary(sessionId, startMs, endMs, local.avg, local.min, local.max, local.count, local.coverage, origin, updatedAt = System.currentTimeMillis())
            )
        } else if (s.useHealthConnect) {
            scope.launch { refreshSessionFromHealthConnect(sessionId, startMs, endMs) }
        }
    }

    /** Reads heart rate recorded by a watch into Health Connect during the workout (data may arrive minutes later). */
    suspend fun refreshSessionFromHealthConnect(sessionId: Long, startMs: Long, endMs: Long): Boolean {
        val s = settings
        if (!s.moduleEnabled || !s.useHealthConnect || s.hrSource == HrSourcePreference.BLUETOOTH) return false
        val granted = healthConnect.grantedPermissions()
        val w = healthConnect.heartRateWindow(Instant.ofEpochMilli(startMs), Instant.ofEpochMilli(endMs), granted) ?: return false
        val existing = repo.store.value.sessionSummaries.firstOrNull { it.sessionId == sessionId }
        // Bluetooth samples recorded by KORE win over Health Connect for the same session (no mixing)
        if (existing?.hrOrigin?.kind == SourceKind.BLUETOOTH) return false
        repo.putSessionSummary(
            SessionHealthSummary(
                sessionId, startMs, endMs, w.avg, w.min, w.max, w.count.toInt(), 0.0,
                w.origins.firstOrNull()?.let { OriginLabels.hc(it) } ?: DataOriginRef(SourceKind.HEALTH_CONNECT, "hc", "Health Connect"),
                updatedAt = System.currentTimeMillis()
            )
        )
        return true
    }

    /** Heart-rate statistics from the Bluetooth samples of the last hours (in memory). */
    fun heartRateStats(startMs: Long, endMs: Long) = HealthAggregations.heartRateStats(hrBuffer.toList(), startMs, endMs)

    fun sessionSummary(sessionId: Long): SessionHealthSummary? = repo.store.value.sessionSummaries.firstOrNull { it.sessionId == sessionId }

    // ------------------------------------------------------------------ dashboard

    private val dashboardMetrics = listOf(
        MetricType.STEPS, MetricType.DISTANCE, MetricType.FLOORS, MetricType.ELEVATION, MetricType.EXERCISE_TIME,
        MetricType.ACTIVE_ENERGY, MetricType.HEART_RATE, MetricType.RESTING_HEART_RATE
    )

    suspend fun loadDashboard(range: ChartRange, chartMetric: MetricType, zone: ZoneId = ZoneId.systemDefault()): DashboardState {
        val s = settings
        val now = Instant.now()
        val today = LocalDate.now(zone)
        val dayStart = today.atStartOfDay(zone).toInstant()
        val visible = dashboardMetrics.filter { AgePolicy.visible(it, s.ageBand, s.adultEnergyOptIn) }

        val hcAvail = healthConnect.availability()
        val useHc = s.useHealthConnect && hcAvail == SourceAvailability.AVAILABLE
        val granted = if (useHc) healthConnect.grantedPermissions() else emptySet()

        val hcToday = if (useHc) healthConnect.aggregate(visible, dayStart, now, granted) else emptyMap()
        val localToday = repo.store.value.activities.filter { it.endMs >= dayStart.toEpochMilli() }

        // merge KORE's local phone data with Health Connect without double counting (one source per metric per day)
        val merged = LinkedHashMap(hcToday)
        mergeLocal(merged, MetricType.STEPS, localToday.mapNotNull { a -> a.steps?.toDouble() }, s, "Contapassi del telefono", Provenance.MEASURED)
        mergeLocal(merged, MetricType.DISTANCE, localToday.mapNotNull { it.distanceM }, s, "GPS del telefono", Provenance.KORE_CALCULATED)
        mergeLocal(merged, MetricType.EXERCISE_TIME, localToday.map { (it.endMs - it.startMs) / 60_000.0 }, s, "KORE", Provenance.MEASURED)

        val latest = if (useHc) healthConnect.latestReadings(granted, now) else emptyMap()
        val sleep = if (useHc) healthConnect.lastSleep(granted, now) else null
        val activities = if (useHc) healthConnect.activities(granted, dayStart, now) else emptyList()

        val metric = if (AgePolicy.visible(chartMetric, s.ageBand, s.adultEnergyOptIn)) chartMetric else MetricType.STEPS
        val chart = buildChart(metric, range, today, zone, if (useHc) granted else null)

        return DashboardState(hcAvail, granted, merged, latest, sleep, activities, localToday, chart, metric, range, now)
    }

    /** Solo i valori di oggi, per la scheda della Home (niente grafici). */
    suspend fun loadToday(zone: ZoneId = ZoneId.systemDefault()): Map<MetricType, MetricValue> {
        val s = settings
        if (!s.moduleEnabled) return emptyMap()
        val now = Instant.now()
        val dayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant()
        val metrics = listOf(MetricType.STEPS, MetricType.DISTANCE, MetricType.EXERCISE_TIME, MetricType.RESTING_HEART_RATE)
        val useHc = s.useHealthConnect && healthConnect.availability() == SourceAvailability.AVAILABLE
        val merged = LinkedHashMap(if (useHc) healthConnect.aggregate(metrics, dayStart, now, healthConnect.grantedPermissions()) else emptyMap())
        val localToday = repo.store.value.activities.filter { it.endMs >= dayStart.toEpochMilli() }
        mergeLocal(merged, MetricType.STEPS, localToday.mapNotNull { a -> a.steps?.toDouble() }, s, "Contapassi del telefono", Provenance.MEASURED)
        mergeLocal(merged, MetricType.DISTANCE, localToday.mapNotNull { it.distanceM }, s, "GPS del telefono", Provenance.KORE_CALCULATED)
        mergeLocal(merged, MetricType.EXERCISE_TIME, localToday.map { (it.endMs - it.startMs) / 60_000.0 }, s, "KORE", Provenance.MEASURED)
        return merged
    }

    private fun mergeLocal(
        into: MutableMap<MetricType, MetricValue>,
        type: MetricType,
        values: List<Double>,
        s: HealthSettings,
        label: String,
        provenance: Provenance
    ) {
        if (values.isEmpty()) return
        val local = values.sum()
        val hc = into[type]?.value
        val bySource = buildMap {
            if (hc != null) put(SourceKind.HEALTH_CONNECT, mapOf(0L to hc))
            put(SourceKind.PHONE_SENSOR, mapOf(0L to local))
        }
        val (v, src) = HealthDataDeduplicator.mergeCumulativeBuckets(bySource, s.sourcePriority)[0L] ?: return
        if (src == SourceKind.PHONE_SENSOR) {
            into[type] = MetricValue(type, v, listOf(DataOriginRef(SourceKind.PHONE_SENSOR, "phone", label)), provenance)
        }
    }

    private suspend fun buildChart(type: MetricType, range: ChartRange, today: LocalDate, zone: ZoneId, granted: Set<String>?): List<Bucket> {
        val starts = HealthAggregations.bucketStarts(range, today)
        val hc = granted?.let { healthConnect.chart(type, range, today, zone, it) }
        val localSamples = localSamplesFor(type, zone)
        val localBuckets = if (localSamples.isEmpty()) emptyMap() else HealthAggregations.bucketCumulative(localSamples, starts, range, zone)
        if (hc == null && localBuckets.isEmpty()) return starts.map { Bucket(it, null) }
        val merged = HealthDataDeduplicator.mergeCumulativeBuckets(
            buildMap {
                hc?.let { l -> put(SourceKind.HEALTH_CONNECT, l.filter { it.value != null }.associate { epochKey(it.start, zone) to it.value!! }) }
                put(SourceKind.PHONE_SENSOR, localBuckets.mapKeys { epochKey(it.key, zone) })
            },
            settings.sourcePriority
        )
        return starts.map { st -> merged[epochKey(st, zone)]?.let { (v, src) -> Bucket(st, v, src) } ?: Bucket(st, null) }
    }

    private fun epochKey(t: java.time.LocalDateTime, zone: ZoneId) = t.atZone(zone).toInstant().toEpochMilli()

    private fun localSamplesFor(type: MetricType, zone: ZoneId): List<HealthSample> {
        val origin = DataOriginRef(SourceKind.PHONE_SENSOR, "phone", "Telefono")
        return repo.store.value.activities.mapNotNull { a ->
            val v = when (type) {
                MetricType.STEPS -> a.steps?.toDouble()
                MetricType.DISTANCE -> a.distanceM
                MetricType.EXERCISE_TIME -> (a.endMs - a.startMs) / 60_000.0
                else -> null
            } ?: return@mapNotNull null
            HealthSample(type, v, a.startMs, a.endMs, a.zoneOffsetSec, origin)
        }
    }

    // ------------------------------------------------------------------ privacy

    /** Deletes every health datum KORE stores, disconnects devices and revokes Health Connect access. */
    suspend fun deleteAllHealthData() {
        phone.cancel()
        bluetooth.stopScan()
        devices.disconnectAll()
        hrBuffer.clear()
        healthConnect.revokeAll()
        repo.clearAll()
    }

    companion object {
        private const val BUFFER_MS = 4 * 60 * 60 * 1000L

        @Volatile private var instance: HealthHub? = null

        fun get(context: Context): HealthHub = instance ?: synchronized(this) {
            instance ?: HealthHub(context).also { instance = it }
        }
    }
}
