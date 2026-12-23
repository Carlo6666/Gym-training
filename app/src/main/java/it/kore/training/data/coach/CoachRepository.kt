package it.kore.training.data.coach

import android.content.Context
import it.kore.training.data.AppData
import it.kore.training.data.Repository
import it.kore.training.data.SafeFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

data class BackupInfo(val file: File, val at: Long, val sessions: Int, val diaryDays: Int)

/**
 * Diario e decisioni del Personal Coach, in un file proprio nella memoria privata dell'app.
 * Niente rete: l'app non ha il permesso INTERNET. Il file è escluso dal backup automatico di Android.
 */
class CoachRepository(context: Context, private val repo: Repository) {

    private val file = File(context.filesDir, FILE)
    val backupDir = File(context.filesDir, BACKUPS)
    private val mutex = Mutex()

    private val _store = MutableStateFlow(load())
    val store: StateFlow<CoachStore> = _store

    private fun load(): CoachStore = try {
        if (file.exists()) json.decodeFromString(CoachStore.serializer(), file.readText()) else CoachStore()
    } catch (e: Exception) {
        SafeFile.quarantine(file)
        CoachStore()
    }

    private fun write(s: CoachStore) {
        SafeFile.writeAtomic(file, json.encodeToString(CoachStore.serializer(), s))
        _store.value = s
    }

    private suspend fun edit(f: (CoachStore) -> CoachStore): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock { try { write(f(_store.value)); true } catch (e: Exception) { false } }
    }

    // ------------------------------------------------------------------ diario

    suspend fun saveEntry(e: DiaryEntry): Boolean = edit { s ->
        val c = e.sanitized().copy(updatedAt = System.currentTimeMillis())
        val rest = s.diary.filter { it.epochDay != e.epochDay }
        s.copy(diary = (if (c.isEmpty) rest else rest + c).sortedBy { it.epochDay })
    }

    // ------------------------------------------------------------------ obiettivi

    suspend fun confirmGoal(g: ExerciseGoal): Boolean = edit { s -> s.copy(goals = s.goals.filter { it.exerciseId != g.exerciseId } + g) }
    suspend fun removeGoal(exerciseId: String): Boolean = edit { s -> s.copy(goals = s.goals.filter { it.exerciseId != exerciseId }) }

    // ------------------------------------------------------------------ copie di sicurezza

    fun exportAll(): String = CoachBackup.encode(repo.data.value, _store.value)

    /** Scrive una copia e la rilegge: se non torna identica, l'operazione che la richiede si ferma. */
    private fun makeBackup(app: AppData, coach: CoachStore): File? = try {
        backupDir.mkdirs()
        var at = System.currentTimeMillis()
        while (File(backupDir, "kore-$at.json").exists()) at++
        val f = File(backupDir, "kore-$at.json")
        SafeFile.writeAtomic(f, CoachBackup.encode(app, coach))
        if (CoachBackup.decode(f.readText()) == (app to coach)) f else { f.delete(); null }
    } catch (e: Exception) {
        null
    }

    suspend fun backups(): List<BackupInfo> = withContext(Dispatchers.IO) {
        backupDir.listFiles { f -> f.name.startsWith("kore-") && f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            val at = f.name.removePrefix("kore-").removeSuffix(".json").toLongOrNull() ?: return@mapNotNull null
            val d = CoachBackup.decode(f.readText()) ?: return@mapNotNull null
            BackupInfo(f, at, d.first.history.size, d.second.diary.size)
        }.sortedByDescending { it.at }
    }

    // ------------------------------------------------------------------ importazione

    sealed interface Outcome {
        data class Done(val plan: MergePlan?) : Outcome
        data class Failed(val message: String) : Outcome
    }

    fun preview(inp: ParsedImport, includeSuspects: Boolean): MergePlan =
        HistoryImport.merge(repo.data.value, _store.value, inp, includeSuspects)

    /** Copia di sicurezza verificata, poi unione ricalcolata sui dati del momento. Se la copia fallisce non cambia nulla. */
    suspend fun confirmImport(inp: ParsedImport, includeSuspects: Boolean): Outcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            val coach = _store.value
            makeBackup(repo.data.value, coach)
                ?: return@withLock Outcome.Failed("Non riesco a creare la copia di sicurezza: non ho importato nulla.")
            var plan: MergePlan? = null
            val ok = repo.updateNow { app -> HistoryImport.merge(app, coach, inp, includeSuspects).also { plan = it }.app }
            if (!ok) return@withLock Outcome.Failed("Salvataggio non riuscito: i dati di prima sono rimasti com'erano.")
            try { write(plan!!.coach) } catch (e: Exception) {
                return@withLock Outcome.Failed("Sedute importate, ma il diario no. Ripeti l'importazione: non creerà doppioni.")
            }
            Outcome.Done(plan)
        }
    }

    /** Torna a una copia creata dall'app. Prima salva anche lo stato attuale, quindi è reversibile. */
    suspend fun restore(b: BackupInfo): Outcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            val d = (try { CoachBackup.decode(b.file.readText()) } catch (e: Exception) { null })
                ?: return@withLock Outcome.Failed("Questa copia non è leggibile: non ho cambiato nulla.")
            makeBackup(repo.data.value, _store.value)
                ?: return@withLock Outcome.Failed("Non riesco a salvare lo stato attuale: non ho ripristinato nulla.")
            if (!repo.updateNow { d.first }) return@withLock Outcome.Failed("Ripristino non riuscito: i dati di prima sono rimasti com'erano.")
            try { write(d.second) } catch (e: Exception) { return@withLock Outcome.Failed("Allenamenti ripristinati, diario no. Riprova.") }
            Outcome.Done(null)
        }
    }

    // ------------------------------------------------------------------ suggerimenti

    /** Unico punto in cui un suggerimento modifica la seduta: va chiamato solo dopo la conferma dell'utente. */
    suspend fun accept(s: Suggestion, epochDay: Long): Boolean = withContext(Dispatchers.IO) {
        val oneOff = s.oneOff ?: return@withContext false
        var applied = false
        var before = repo.data.value.oneOff
        val ok = repo.updateNow { d ->
            before = d.oneOff
            applied = d.active == null
            if (applied) d.copy(oneOff = oneOff) else d
        }
        if (!ok || !applied) return@withContext false
        edit { it.copy(decisions = it.decisions + CoachDecision(System.currentTimeMillis(), epochDay, oneOff.dayKey, s.title, true, false, before, oneOff)) }
        true
    }

    suspend fun decline(s: Suggestion, epochDay: Long): Boolean = edit {
        it.copy(decisions = it.decisions + CoachDecision(System.currentTimeMillis(), epochDay, s.oneOff?.dayKey ?: "", s.title, false))
    }

    /** Annulla l'ultimo adattamento, se non è già stato usato in una seduta o cambiato a mano. */
    suspend fun undo(dec: CoachDecision): Boolean = withContext(Dispatchers.IO) {
        var done = false
        val ok = repo.updateNow { d ->
            done = dec.appliedOneOff != null && d.oneOff == dec.appliedOneOff
            if (done) d.copy(oneOff = dec.previousOneOff) else d
        }
        if (ok && done) edit { s -> s.copy(decisions = s.decisions.map { if (it.at == dec.at) it.copy(undone = true) else it }) }
        ok && done
    }

    companion object {
        const val FILE = "kore_coach.json"
        const val BACKUPS = "kore_backups"
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
