package it.kore.training.health

import android.content.Context
import it.kore.training.health.core.HealthSettings
import it.kore.training.health.core.HealthStore
import it.kore.training.health.core.LocalActivity
import it.kore.training.health.core.SavedDevice
import it.kore.training.health.core.SessionHealthSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Local store of the health module, in its OWN file (`kore_health.json`) in the app's private storage.
 *  - It is NOT part of the generic KORE backup (Profilo → Backup exports only `kore_data.json`).
 *  - It is excluded from Android automatic cloud backup and device transfer
 *    (res/xml/backup_rules.xml and data_extraction_rules.xml).
 *  - Raw sensor streams are never stored: only user settings, associated devices,
 *    per-workout summaries and activities recorded by the phone.
 *  - Nothing here is ever sent over the network (the app has no INTERNET permission).
 */
class HealthDataRepository(context: Context) {

    private val file = File(context.filesDir, FILE_NAME)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _store = MutableStateFlow(load())
    val store: StateFlow<HealthStore> = _store

    private fun load(): HealthStore = try {
        if (file.exists()) json.decodeFromString(HealthStore.serializer(), file.readText()) else HealthStore()
    } catch (e: Exception) {
        HealthStore()
    }

    fun update(transform: (HealthStore) -> HealthStore) {
        synchronized(this) { _store.value = transform(_store.value) }
        val snapshot = _store.value
        scope.launch {
            mutex.withLock {
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(json.encodeToString(HealthStore.serializer(), snapshot))
                tmp.renameTo(file)
            }
        }
    }

    fun updateSettings(f: (HealthSettings) -> HealthSettings) = update { it.copy(settings = f(it.settings)) }

    fun saveDevice(d: SavedDevice) = update { s -> s.copy(devices = s.devices.filter { it.address != d.address } + d) }

    fun forgetDevice(address: String) = update { s -> s.copy(devices = s.devices.filter { it.address != address }) }

    fun putSessionSummary(sum: SessionHealthSummary) = update { s ->
        s.copy(sessionSummaries = (s.sessionSummaries.filter { it.sessionId != sum.sessionId } + sum).takeLast(MAX_SUMMARIES))
    }

    fun addActivity(a: LocalActivity) = update { s -> s.copy(activities = (s.activities + a).takeLast(MAX_ACTIVITIES)) }

    fun deleteActivity(id: Long) = update { s -> s.copy(activities = s.activities.filter { it.id != id }) }

    /** Deletes every piece of data of the health module stored by KORE. Settings go back to defaults (module off). */
    fun clearAll() {
        synchronized(this) { _store.value = HealthStore() }
        scope.launch {
            mutex.withLock {
                file.delete()
                File(file.parentFile, "$FILE_NAME.tmp").delete()
            }
        }
    }

    companion object {
        const val FILE_NAME = "kore_health.json"
        private const val MAX_SUMMARIES = 1000
        private const val MAX_ACTIVITIES = 2000
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
