package it.kore.training.health.core

import kotlinx.serialization.Serializable

/*
 * Pure Kotlin model of the KORE Health & Activity module.
 * No Android imports here: everything in `core` is unit-tested on the JVM.
 */

/** How a value was obtained. Always shown to the user next to the value. */
@Serializable
enum class Provenance(val label: String) {
    /** Read directly from a sensor (e.g. BLE chest strap heart rate, phone step counter). */
    MEASURED("Misurato"),
    /** Computed by the device / vendor algorithm (sleep stages, recovery, HRV from optical sensor, calories). */
    DEVICE_ESTIMATE("Stimato dal dispositivo"),
    /** Computed by KORE from other values (e.g. GPS distance, average of samples). */
    KORE_CALCULATED("Calcolato da KORE")
}

@Serializable
enum class SourceKind(val label: String) {
    HEALTH_CONNECT("Health Connect"),
    BLUETOOTH("Bluetooth"),
    PHONE_SENSOR("Sensori del telefono"),
    HEALTHKIT("Apple Salute")
}

/** Cumulative metrics are summed over time (risk of double counting), instantaneous ones are samples. */
enum class MetricKind { CUMULATIVE, INSTANT, DURATION }

@Serializable
enum class MetricType(
    val label: String,
    val unit: String,
    val kind: MetricKind,
    val defaultProvenance: Provenance,
    /** Only shown in the optional adult mode (see [AgePolicy]). */
    val adultOnly: Boolean = false
) {
    STEPS("Passi", "passi", MetricKind.CUMULATIVE, Provenance.MEASURED),
    DISTANCE("Distanza", "m", MetricKind.CUMULATIVE, Provenance.DEVICE_ESTIMATE),
    FLOORS("Piani saliti", "piani", MetricKind.CUMULATIVE, Provenance.DEVICE_ESTIMATE),
    ELEVATION("Dislivello positivo", "m", MetricKind.CUMULATIVE, Provenance.DEVICE_ESTIMATE),
    ACTIVE_ENERGY("Dispendio energetico stimato", "kcal", MetricKind.CUMULATIVE, Provenance.DEVICE_ESTIMATE, adultOnly = true),
    EXERCISE_TIME("Durata attività", "min", MetricKind.DURATION, Provenance.MEASURED),
    SLEEP("Sonno", "min", MetricKind.DURATION, Provenance.DEVICE_ESTIMATE),
    HEART_RATE("Frequenza cardiaca", "bpm", MetricKind.INSTANT, Provenance.MEASURED),
    RESTING_HEART_RATE("Frequenza a riposo", "bpm", MetricKind.INSTANT, Provenance.DEVICE_ESTIMATE),
    HRV_RMSSD("Variabilità cardiaca (RMSSD)", "ms", MetricKind.INSTANT, Provenance.DEVICE_ESTIMATE),
    SPO2("Saturazione SpO2", "%", MetricKind.INSTANT, Provenance.MEASURED),
    RESPIRATORY_RATE("Frequenza respiratoria", "atti/min", MetricKind.INSTANT, Provenance.DEVICE_ESTIMATE),
    SPEED("Velocità", "m/s", MetricKind.INSTANT, Provenance.KORE_CALCULATED),
    SKIN_TEMPERATURE_DELTA("Variazione temperatura cutanea", "°C", MetricKind.INSTANT, Provenance.DEVICE_ESTIMATE),
    BATTERY("Batteria dispositivo", "%", MetricKind.INSTANT, Provenance.MEASURED)
}

/** Identifies where a value comes from: kind + app package / device name. */
@Serializable
data class DataOriginRef(
    val kind: SourceKind,
    /** Package name for Health Connect data, device name for Bluetooth, "phone" for phone sensors. */
    val id: String,
    val label: String = id
) {
    val display: String get() = if (label.isBlank() || label == kind.label) kind.label else "${kind.label} · $label"
}

/**
 * One normalised value in canonical units:
 * steps, metres, floors, kcal, minutes, bpm, ms, percent, breaths/min, m/s, °C.
 * Times are epoch milliseconds (UTC) plus the zone offset in force at the start.
 */
@Serializable
data class HealthSample(
    val type: MetricType,
    val value: Double,
    val startMs: Long,
    val endMs: Long = startMs,
    val zoneOffsetSec: Int = 0,
    val origin: DataOriginRef,
    val provenance: Provenance = type.defaultProvenance,
    /** true only for synthetic data used by tests and the demo preview: never mixed with real data. */
    val synthetic: Boolean = false
)

/** Optional, self-declared age band. Not an age verification. */
@Serializable
enum class AgeBand(val label: String) {
    UNDECLARED("Preferisco non dirlo"),
    MINOR("Minore di 18 anni"),
    ADULT("Adulto (18+)")
}

/** Rules that protect minors and users who did not declare their age (protective default). */
object AgePolicy {
    fun energyAllowed(band: AgeBand, adultEnergyOptIn: Boolean): Boolean = band == AgeBand.ADULT && adultEnergyOptIn

    fun visible(type: MetricType, band: AgeBand, adultEnergyOptIn: Boolean): Boolean =
        !type.adultOnly || energyAllowed(band, adultEnergyOptIn)
}

@Serializable
enum class BleProfile(val label: String) {
    HEART_RATE("Cardiofrequenzimetro"),
    PULSE_OXIMETER("Pulsossimetro")
}

/** A Bluetooth device the user explicitly associated with KORE. */
@Serializable
data class SavedDevice(
    val address: String,
    val name: String,
    val profiles: Set<BleProfile>,
    val autoReconnect: Boolean = true,
    val addedAt: Long
)

@Serializable
enum class HrSourcePreference(val label: String) {
    AUTO("Automatica (Bluetooth se collegato, poi Health Connect)"),
    BLUETOOTH("Solo dispositivo Bluetooth"),
    HEALTH_CONNECT("Solo Health Connect")
}

@Serializable
data class HealthSettings(
    val moduleEnabled: Boolean = false,
    val ageBand: AgeBand = AgeBand.UNDECLARED,
    val adultEnergyOptIn: Boolean = false,
    val useHealthConnect: Boolean = false,
    val usePhoneSensors: Boolean = false,
    val useGps: Boolean = false,
    val useBluetooth: Boolean = false,
    val recordHrDuringWorkouts: Boolean = true,
    val hrSource: HrSourcePreference = HrSourcePreference.AUTO,
    /** Source ids in priority order used by the deduplicator for cumulative metrics. */
    val sourcePriority: List<SourceKind> = listOf(SourceKind.HEALTH_CONNECT, SourceKind.BLUETOOTH, SourceKind.PHONE_SENSOR)
)

/** Heart-rate summary of a KORE workout. Descriptive only: never used to prescribe loads. */
@Serializable
data class SessionHealthSummary(
    val sessionId: Long,
    val startMs: Long,
    val endMs: Long,
    val hrAvg: Int? = null,
    val hrMin: Int? = null,
    val hrMax: Int? = null,
    val hrSamples: Int = 0,
    /** Share of the session covered by heart-rate samples, 0..1. */
    val hrCoverage: Double = 0.0,
    val hrOrigin: DataOriginRef? = null,
    val steps: Long? = null,
    val stepsOrigin: DataOriginRef? = null,
    val updatedAt: Long = 0
)

/** Free activity recorded with the phone sensors (walk, run, bike...). */
@Serializable
data class LocalActivity(
    val id: Long,
    val type: String,
    val startMs: Long,
    val endMs: Long,
    val zoneOffsetSec: Int,
    val steps: Long? = null,
    val distanceM: Double? = null,
    val avgSpeedMs: Double? = null,
    val elevationGainM: Double? = null,
    val hrAvg: Int? = null,
    val hrMax: Int? = null,
    val origins: List<DataOriginRef> = emptyList(),
    /** Percorso GPS semplificato, salvato solo sul telefono (mai inviato). */
    val route: List<RoutePt> = emptyList(),
    /** Secondi impiegati per ogni chilometro completo. */
    val splitsSec: List<Int> = emptyList(),
    val maxSpeedMs: Double? = null,
    val hrMin: Int? = null
)

/** Punto del percorso (gradi). Un punto con [gap] = true inizia un nuovo tratto, dopo una pausa. */
@Serializable
data class RoutePt(val lat: Double, val lon: Double, val gap: Boolean = false)

/** Everything the health module stores, in its own file, outside the generic KORE backup. */
@Serializable
data class HealthStore(
    val settings: HealthSettings = HealthSettings(),
    val devices: List<SavedDevice> = emptyList(),
    val sessionSummaries: List<SessionHealthSummary> = emptyList(),
    val activities: List<LocalActivity> = emptyList(),
    val version: Int = 1
)
