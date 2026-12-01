package it.kore.training.health

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.health.connect.client.permission.HealthPermission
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
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsRecord
import it.kore.training.health.core.AgePolicy
import it.kore.training.health.core.HealthSettings
import it.kore.training.health.core.MetricType

/**
 * Central list of every permission the health module can ask for.
 * All Health Connect permissions are READ-only: KORE never writes health data.
 * Every permission is optional, granular and revocable; the app works with none of them.
 */
object HealthPermissionManager {

    /** Optional: lets KORE read Health Connect data older than 30 days (for monthly / yearly charts). */
    const val READ_HISTORY = "android.permission.health.READ_HEALTH_DATA_HISTORY"

    /** Health Connect read permission for each metric KORE can show. */
    val hcPermissionByMetric: Map<MetricType, String> = mapOf(
        MetricType.STEPS to HealthPermission.getReadPermission(StepsRecord::class),
        MetricType.DISTANCE to HealthPermission.getReadPermission(DistanceRecord::class),
        MetricType.FLOORS to HealthPermission.getReadPermission(FloorsClimbedRecord::class),
        MetricType.ELEVATION to HealthPermission.getReadPermission(ElevationGainedRecord::class),
        MetricType.EXERCISE_TIME to HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        MetricType.SLEEP to HealthPermission.getReadPermission(SleepSessionRecord::class),
        MetricType.HEART_RATE to HealthPermission.getReadPermission(HeartRateRecord::class),
        MetricType.RESTING_HEART_RATE to HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        MetricType.HRV_RMSSD to HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        MetricType.SPO2 to HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        MetricType.RESPIRATORY_RATE to HealthPermission.getReadPermission(RespiratoryRateRecord::class),
        MetricType.SPEED to HealthPermission.getReadPermission(SpeedRecord::class),
        MetricType.ACTIVE_ENERGY to HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    )

    /** Permissions to request according to the user's settings (energy only in the optional adult mode). */
    fun healthConnectRequest(settings: HealthSettings, includeHistory: Boolean): Set<String> = buildSet {
        hcPermissionByMetric.forEach { (type, perm) ->
            if (AgePolicy.visible(type, settings.ageBand, settings.adultEnergyOptIn)) add(perm)
        }
        if (includeHistory) add(READ_HISTORY)
    }

    fun granted(type: MetricType, grantedSet: Set<String>): Boolean = hcPermissionByMetric[type]?.let { it in grantedSet } == true

    // ------------------------------------------------------------------ runtime (non Health Connect) permissions

    private fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    /** Step counter / step detector need ACTIVITY_RECOGNITION from Android 10. */
    fun activityRecognitionPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 29) arrayOf(Manifest.permission.ACTIVITY_RECOGNITION) else emptyArray()

    fun hasActivityRecognition(ctx: Context): Boolean = activityRecognitionPermissions().all { has(ctx, it) }

    fun locationPermissions(): Array<String> =
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun hasFineLocation(ctx: Context): Boolean = has(ctx, Manifest.permission.ACCESS_FINE_LOCATION)

    /** Android 12+: nearby-devices permissions (scan declared "neverForLocation"). Android 8-11: location is required by the OS for BLE scans. */
    fun bluetoothPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasBluetooth(ctx: Context): Boolean = bluetoothPermissions().all { has(ctx, it) }

    fun hasBluetoothConnect(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 31) has(ctx, Manifest.permission.BLUETOOTH_CONNECT) else true

    fun hasBluetoothScan(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 31) has(ctx, Manifest.permission.BLUETOOTH_SCAN) else has(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
}
