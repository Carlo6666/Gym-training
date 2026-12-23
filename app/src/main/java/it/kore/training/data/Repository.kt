package it.kore.training.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/** All data lives in one JSON file in the app's private storage: fully offline. */
class Repository(context: Context) {

    private val file = File(context.filesDir, "kore_data.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data

    private fun load(): AppData = try {
        if (file.exists()) json.decodeFromString(AppData.serializer(), file.readText()) else AppData()
    } catch (e: Exception) {
        // file illeggibile: se ne tiene una copia, altrimenti il prossimo salvataggio lo cancellerebbe
        SafeFile.quarantine(file)
        AppData()
    }

    fun update(transform: (AppData) -> AppData) {
        synchronized(this) { _data.value = transform(_data.value) }
        scope.launch {
            // lo stato si legge dentro il lock: una scrittura in ritardo non può riportare dati vecchi
            mutex.withLock { runCatching { write(_data.value) } }
        }
    }

    private fun write(d: AppData) = SafeFile.writeAtomic(file, json.encodeToString(AppData.serializer(), d))

    /** Come [update], ma aspetta la scrittura su disco. False (e dati di prima) se non riesce. */
    suspend fun updateNow(transform: (AppData) -> AppData): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val (before, after) = synchronized(this@Repository) {
                val old = _data.value
                val new = transform(old)
                _data.value = new
                old to new
            }
            try {
                write(_data.value)
                true
            } catch (e: Exception) {
                synchronized(this@Repository) { if (_data.value === after) _data.value = before }
                false
            }
        }
    }

    fun exportJson(): String = json.encodeToString(AppData.serializer(), _data.value)

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = false
        }
    }
}
