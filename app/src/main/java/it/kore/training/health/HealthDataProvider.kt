package it.kore.training.health

import it.kore.training.health.core.DataOriginRef
import it.kore.training.health.core.MetricType
import it.kore.training.health.core.Provenance
import it.kore.training.health.core.SourceKind
import java.time.Instant

/** Availability of a data source on this phone. Shown as-is to the user, never faked. */
enum class SourceAvailability(val label: String) {
    AVAILABLE("Disponibile"),
    NEEDS_PERMISSION("Autorizzazione necessaria"),
    NEEDS_INSTALL("Da installare"),
    NEEDS_UPDATE("Da aggiornare"),
    DISABLED("Disattivata"),
    NOT_SUPPORTED("Non supportata su questo telefono")
}

/** A value ready for the dashboard, with where it comes from and how it was obtained. */
data class MetricValue(
    val type: MetricType,
    val value: Double,
    val origins: List<DataOriginRef>,
    val provenance: Provenance,
    /** Time of the reading for instantaneous values (latest SpO2, HRV...). */
    val at: Instant? = null
)

/** Common contract of every provider of health data (Health Connect, phone sensors, Bluetooth, HealthKit on iOS). */
interface HealthDataProvider {
    val kind: SourceKind
    fun availability(): SourceAvailability
}

/** Human labels for well-known data-origin packages. Unknown packages are shown by package name. Label only: not a compatibility claim. */
object OriginLabels {
    private val known = mapOf(
        "com.google.android.apps.healthdata" to "Health Connect",
        "android" to "Android",
        "com.sec.android.app.shealth" to "Samsung Health",
        "com.google.android.apps.fitness" to "Google Fit",
        "com.fitbit.FitbitMobile" to "Fitbit",
        "com.garmin.android.apps.connectmobile" to "Garmin Connect",
        "com.xiaomi.wearable" to "Mi Fitness",
        "com.mi.health" to "Mi Fitness",
        "com.huami.watch.hmwatchmanager" to "Zepp",
        "fi.polar.polarflow" to "Polar Flow",
        "com.stt.android.suunto" to "Suunto",
        "com.withings.wiscale2" to "Withings",
        "com.ouraring.oura" to "Oura",
        "com.whoop.android" to "WHOOP",
        "com.strava" to "Strava"
    )

    fun forPackage(pkg: String): String = known[pkg] ?: pkg

    fun hc(pkg: String) = DataOriginRef(SourceKind.HEALTH_CONNECT, pkg, forPackage(pkg))
}
