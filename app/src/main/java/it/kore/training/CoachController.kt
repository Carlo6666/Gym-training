package it.kore.training

import android.app.Application
import android.net.Uri
import it.kore.training.data.coach.BackupInfo
import it.kore.training.data.coach.CoachRepository
import it.kore.training.data.coach.HistoryImport
import it.kore.training.data.coach.MergePlan
import it.kore.training.data.coach.ParseResult
import it.kore.training.data.coach.ParsedImport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ImportUi {
    data object Idle : ImportUi
    data object Working : ImportUi
    data class Problem(val message: String) : ImportUi
    data class Preview(val file: ParsedImport, val plan: MergePlan, val includeSuspects: Boolean) : ImportUi
    data class Done(val plan: MergePlan) : ImportUi
}

/** Stato della schermata di importazione: leggere un file mostra solo l'anteprima, salva solo [confirm]. */
class CoachController(private val app: Application, private val coach: CoachRepository, private val scope: CoroutineScope) {

    private val _import = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val import: StateFlow<ImportUi> = _import

    private val _backups = MutableStateFlow<List<BackupInfo>>(emptyList())
    val backups: StateFlow<List<BackupInfo>> = _backups

    fun open(uri: Uri) {
        _import.value = ImportUi.Working
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    app.contentResolver.openInputStream(uri)?.use { s ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(65536)
                        while (true) {
                            val n = s.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            if (out.size() > HistoryImport.MAX_CHARS) return@withContext null
                        }
                        out.toString("UTF-8")
                    }
                } catch (_: Exception) { null }
            }
            if (text == null) _import.value = ImportUi.Problem("Non riesco a leggere il file, oppure è troppo grande.") else preview(text)
        }
    }

    fun openText(text: String) { scope.launch { _import.value = ImportUi.Working; preview(text) } }

    private suspend fun preview(text: String) {
        _import.value = withContext(Dispatchers.Default) {
            when (val r = HistoryImport.parse(text)) {
                is ParseResult.Error -> ImportUi.Problem(r.message)
                is ParseResult.Ok -> ImportUi.Preview(r.data, coach.preview(r.data, false), false)
            }
        }
    }

    fun includeSuspects(on: Boolean) {
        val p = _import.value as? ImportUi.Preview ?: return
        _import.value = ImportUi.Preview(p.file, coach.preview(p.file, on), on)
    }

    fun confirm() {
        val p = _import.value as? ImportUi.Preview ?: return
        _import.value = ImportUi.Working
        scope.launch {
            _import.value = when (val r = coach.confirmImport(p.file, p.includeSuspects)) {
                is CoachRepository.Outcome.Done -> ImportUi.Done(r.plan!!)
                is CoachRepository.Outcome.Failed -> ImportUi.Problem(r.message)
            }
            refreshBackups()
        }
    }

    fun reset() { if (_import.value != ImportUi.Working) _import.value = ImportUi.Idle }

    fun refreshBackups() { scope.launch { _backups.value = coach.backups() } }

    fun restore(b: BackupInfo, onResult: (String) -> Unit) {
        scope.launch {
            val r = coach.restore(b)
            refreshBackups()
            onResult(if (r is CoachRepository.Outcome.Failed) r.message else "Copia ripristinata. Lo stato di prima è tra le copie.")
        }
    }
}
