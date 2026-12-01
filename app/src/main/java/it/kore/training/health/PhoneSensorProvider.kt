package it.kore.training.health

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import it.kore.training.health.core.DataOriginRef
import it.kore.training.health.core.HealthAggregations
import it.kore.training.health.core.LocalActivity
import it.kore.training.health.core.SourceKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId

/**
 * Phone-only mode: KORE works without any wearable.
 *
 *  - Steps from the hardware step counter (low power, batched every 10 s), or the step detector as fallback.
 *  - Optional GPS (only if the user switches it on for that activity) for distance and speed.
 *  - Duration of the activity.
 *
 * Sensors are active ONLY while the user records an activity: nothing runs in the background,
 * so battery use is limited to the recording itself. Heart rate, SpO2 and similar values are never
 * simulated: without a wearable they are simply "non disponibile".
 */
@SuppressLint("MissingPermission")
class PhoneSensorProvider(private val context: Context) : HealthDataProvider {

    override val kind = SourceKind.PHONE_SENSOR

    private val sensors = context.getSystemService(SensorManager::class.java)
    private val location = context.getSystemService(LocationManager::class.java)

    private val stepCounter: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val stepDetector: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)

    val hasStepSensor: Boolean get() = stepCounter != null || stepDetector != null
    val hasAccelerometer: Boolean get() = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
    val hasGps: Boolean get() = location?.allProviders?.contains(LocationManager.GPS_PROVIDER) == true

    override fun availability(): SourceAvailability = when {
        !hasStepSensor && !hasGps -> SourceAvailability.NOT_SUPPORTED
        !HealthPermissionManager.hasActivityRecognition(context) -> SourceAvailability.NEEDS_PERMISSION
        else -> SourceAvailability.AVAILABLE
    }

    data class Recording(
        val type: String,
        val startMs: Long,
        val steps: Long? = null,
        val distanceM: Double? = null,
        val speedMs: Double? = null,
        val gpsActive: Boolean = false,
        val gpsAccuracyM: Double? = null,
        val elevationGainM: Double? = null
    )

    private val _recording = MutableStateFlow<Recording?>(null)
    val recording: StateFlow<Recording?> = _recording

    private var stepBase: Float? = null
    private var detectorSteps = 0L
    private val fixes = mutableListOf<HealthAggregations.GpsFix>()

    private val stepListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val r = _recording.value ?: return
            when (e.sensor.type) {
                Sensor.TYPE_STEP_COUNTER -> {
                    val v = e.values.firstOrNull() ?: return
                    val base = stepBase ?: v.also { stepBase = it }
                    _recording.value = r.copy(steps = (v - base).toLong().coerceAtLeast(0))
                }
                Sensor.TYPE_STEP_DETECTOR -> {
                    detectorSteps += 1
                    _recording.value = r.copy(steps = detectorSteps)
                }
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private val locationListener = LocationListener { loc: Location ->
        val r = _recording.value ?: return@LocationListener
        fixes += HealthAggregations.GpsFix(
            loc.time, loc.latitude, loc.longitude,
            if (loc.hasAccuracy()) loc.accuracy.toDouble() else 999.0,
            if (loc.hasAltitude()) loc.altitude else null
        )
        val track = HealthAggregations.gpsTrack(fixes)
        _recording.value = r.copy(
            distanceM = track.distanceM,
            speedMs = if (loc.hasSpeed()) loc.speed.toDouble() else null,
            gpsAccuracyM = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null,
            elevationGainM = track.elevationGainM
        )
    }

    /** Starts a recording. Returns false if only the duration can be measured (no permission or no sensor). */
    fun start(type: String, useGps: Boolean): Boolean {
        if (_recording.value != null) return true
        stepBase = null
        detectorSteps = 0
        fixes.clear()
        var anything = false
        _recording.value = Recording(type, System.currentTimeMillis())
        if (HealthPermissionManager.hasActivityRecognition(context)) {
            val s = stepCounter ?: stepDetector
            if (s != null) {
                // batching: the sensor hub wakes the CPU at most every 10 s
                anything = sensors?.registerListener(stepListener, s, SensorManager.SENSOR_DELAY_NORMAL, 10_000_000) == true
            }
        }
        if (useGps && hasGps && HealthPermissionManager.hasFineLocation(context)) {
            try {
                location?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2_000L, 0f, locationListener, Looper.getMainLooper())
                _recording.value = _recording.value?.copy(gpsActive = true)
                anything = true
            } catch (_: SecurityException) { }
        }
        // even with no sensor at all the duration is still recorded
        return anything
    }

    /** Stops the recording and returns the activity (or null if it lasted less than 30 seconds). */
    fun stop(): LocalActivity? {
        val r = _recording.value ?: return null
        sensors?.unregisterListener(stepListener)
        try { location?.removeUpdates(locationListener) } catch (_: Exception) { }
        _recording.value = null
        val end = System.currentTimeMillis()
        if (end - r.startMs < 30_000) return null
        val track = if (r.gpsActive) HealthAggregations.gpsTrack(fixes) else null
        val origins = buildList {
            if (r.steps != null) add(DataOriginRef(SourceKind.PHONE_SENSOR, "phone", "Contapassi del telefono"))
            if (track != null) add(DataOriginRef(SourceKind.PHONE_SENSOR, "gps", "GPS del telefono"))
        }
        val offset = ZoneId.systemDefault().rules.getOffset(java.time.Instant.ofEpochMilli(r.startMs)).totalSeconds
        return LocalActivity(
            id = r.startMs,
            type = r.type,
            startMs = r.startMs,
            endMs = end,
            zoneOffsetSec = offset,
            steps = r.steps,
            distanceM = track?.distanceM?.takeIf { it > 0 },
            avgSpeedMs = track?.let { if (it.movingTimeMs > 0) it.distanceM / (it.movingTimeMs / 1000.0) else null },
            elevationGainM = track?.elevationGainM,
            origins = origins
        )
    }

    fun cancel() {
        sensors?.unregisterListener(stepListener)
        try { location?.removeUpdates(locationListener) } catch (_: Exception) { }
        _recording.value = null
    }
}
