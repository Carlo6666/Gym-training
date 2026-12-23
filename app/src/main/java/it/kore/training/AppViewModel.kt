package it.kore.training

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.kore.training.data.AppData
import it.kore.training.data.BodyCheck
import it.kore.training.data.BodyWeightEntry
import it.kore.training.data.DayCustom
import it.kore.training.data.OneOff
import it.kore.training.data.RxOverride
import it.kore.training.data.Calc
import it.kore.training.data.Category
import it.kore.training.data.DropLog
import it.kore.training.data.Exercises
import it.kore.training.data.Profile
import it.kore.training.data.Program
import it.kore.training.data.ProgramState
import it.kore.training.data.Repository
import it.kore.training.data.Session
import it.kore.training.data.SessionExercise
import it.kore.training.data.SetLog
import it.kore.training.data.SetType
import it.kore.training.data.Stats
import it.kore.training.data.Technique
import it.kore.training.data.coach.CoachRepository
import it.kore.training.voice.Trainer
import it.kore.training.voice.VoiceCoach
import it.kore.training.voice.VoiceCommand
import it.kore.training.voice.VoiceParser
import it.kore.training.voice.VoiceScript
import it.kore.training.voice.VoiceUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class RestTimer(val endAt: Long, val total: Int, val label: String)

data class FinishSummary(
    val title: String,
    val minutes: Int,
    val sets: Int,
    val tonnage: Double,
    val records: List<String>
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val repo = Repository(app)
    val data: StateFlow<AppData> = repo.data
    val coach = CoachRepository(app, repo)
    val coachUi = CoachController(app, coach, viewModelScope)

    private val _timer = MutableStateFlow<RestTimer?>(null)
    val timer: StateFlow<RestTimer?> = _timer
    private var timerJob: Job? = null

    private val _summary = MutableStateFlow<FinishSummary?>(null)
    val summary: StateFlow<FinishSummary?> = _summary

    // ------------------------------------------------------------ profile

    fun saveProfile(p: Profile) = repo.update { it.copy(profile = p) }

    fun setOneRm(exerciseId: String, kg: Double?) = repo.update {
        val m = it.profile.oneRm.toMutableMap()
        if (kg == null || kg <= 0) m.remove(exerciseId) else m[exerciseId] = kg
        it.copy(profile = it.profile.copy(oneRm = m))
    }

    fun setProgram(st: ProgramState) = repo.update { it.copy(program = st) }

    fun resetSwap(slotKey: String) = repo.update { it.copy(swaps = it.swaps - slotKey) }

    fun setSwap(slotKey: String, exerciseId: String) = repo.update { it.copy(swaps = it.swaps + (slotKey to exerciseId)) }

    // ------------------------------------------------------------ session

    fun startSession(dayIndex: Int) = repo.update { d ->
        if (d.active != null) return@update d
        val plan = Program.plan(d, dayIndex)
        val exercises = plan.items.map { pe ->
            val sets = mutableListOf<SetLog>()
            val kg = pe.suggestedKg ?: 0.0
            if (pe.slot.category == Category.BASE && kg > 0 && !plan.deload) {
                Calc.warmup(kg, d.profile.barKg, pe.exercise.equipment.step).forEach { (w, r) ->
                    sets += SetLog(SetType.WARMUP, w, r)
                }
            }
            repeat(pe.rx.sets) { sets += SetLog(SetType.WORK, kg, pe.rx.repMax, pe.rx.rir) }
            if (pe.rx.technique == Technique.BACK_OFF && kg > 0) {
                sets += SetLog(SetType.EXTRA, Calc.round(kg * 0.8, pe.exercise.equipment.step), pe.rx.repMax + 4, 1)
            }
            SessionExercise(
                slotKey = pe.slot.key,
                exerciseId = pe.exercise.id,
                repMin = pe.rx.repMin,
                repMax = pe.rx.repMax,
                rir = pe.rx.rir,
                restSec = pe.rx.restSec,
                tempo = pe.rx.tempo,
                technique = pe.rx.technique,
                note = pe.rx.note,
                sets = sets
            )
        }
        val st = d.program
        d.copy(
            active = Session(
                id = System.currentTimeMillis(),
                title = plan.template.name + if (plan.deload) " · Scarico" else "",
                startedAt = System.currentTimeMillis(),
                phase = st.phase, meso = st.meso, week = st.week, dayIndex = dayIndex,
                exercises = exercises
            ),
            oneOff = if (d.oneOff?.dayKey == Program.dayKey(d.profile.split, dayIndex)) null else d.oneOff
        )
    }

    /** Salva la scheda modificata di un giorno: null = torna a quella del programma. */
    fun saveDay(dayIndex: Int, custom: DayCustom?, once: Map<String, RxOverride>, swaps: Map<String, String>) = repo.update { d ->
        val key = Program.dayKey(d.profile.split, dayIndex)
        d.copy(
            custom = if (custom == null) d.custom - key else d.custom + (key to custom),
            oneOff = when {
                once.isNotEmpty() -> OneOff(key, once)
                d.oneOff?.dayKey == key -> null
                else -> d.oneOff
            },
            swaps = swaps
        )
    }

    /** + / − sulla serie corrente: le serie successive ancora da fare con lo stesso valore lo seguono. */
    fun stepSet(ei: Int, si: Int, weight: Boolean, delta: Int) = updateExercise(ei) { e ->
        val step = Exercises.get(e.exerciseId).equipment.step
        val x = e.sets[si]
        val old = if (weight) x.weight else x.reps.toDouble()
        val nv = if (weight) maxOf(0.0, Calc.round(old + delta * step, step)) else maxOf(0.0, old + delta)
        e.copy(sets = e.sets.mapIndexed { i, y ->
            val same = if (weight) y.weight == old else y.reps.toDouble() == old
            when {
                i == si || (i > si && !y.done && y.type == x.type && same) ->
                    if (weight) y.copy(weight = nv) else y.copy(reps = nv.toInt())
                else -> y
            }
        })
    }

    private fun updateActive(f: (Session) -> Session) = repo.update { d -> d.active?.let { d.copy(active = f(it)) } ?: d }

    private fun updateExercise(ei: Int, f: (SessionExercise) -> SessionExercise) = updateActive { s ->
        s.copy(exercises = s.exercises.mapIndexed { i, e -> if (i == ei) f(e) else e })
    }

    fun updateSet(ei: Int, si: Int, set: SetLog) = updateExercise(ei) { e ->
        e.copy(sets = e.sets.mapIndexed { i, x -> if (i == si) set else x })
    }

    fun toggleDone(ei: Int, si: Int) {
        val nowDone = markDone(ei, si)
        // con la modalità vocale attiva il coach annuncia la serie dopo anche quando la spunti a mano
        if (nowDone && voice.ui.value.active) voice.say(afterDoneText(ei, si))
    }

    /** Spunta/toglie la spunta alla serie; true se ora è fatta. Fa partire il recupero. */
    private fun markDone(ei: Int, si: Int): Boolean {
        val s = data.value.active ?: return false
        val e = s.exercises.getOrNull(ei) ?: return false
        val set = e.sets.getOrNull(si) ?: return false
        val nowDone = !set.done
        updateSet(ei, si, set.copy(done = nowDone, doneAt = if (nowDone) System.currentTimeMillis() else null))
        if (nowDone) {
            val isLast = e.sets.drop(si + 1).none { !it.done }
            val rest = if (set.type == SetType.WARMUP) 60 else e.restSec
            if (!isLast || ei < s.exercises.lastIndex) {
                startRest(rest, Exercises.get(e.exerciseId).name)
            }
        }
        return nowDone
    }

    fun addSet(ei: Int) = updateExercise(ei) { e ->
        val last = e.sets.lastOrNull { it.type != SetType.WARMUP } ?: e.sets.lastOrNull()
        e.copy(sets = e.sets + SetLog(SetType.WORK, last?.weight ?: 0.0, last?.reps ?: e.repMax, e.rir))
    }

    fun removeSet(ei: Int, si: Int) = updateExercise(ei) { e ->
        e.copy(sets = e.sets.filterIndexed { i, _ -> i != si })
    }

    fun addDrop(ei: Int, si: Int, drop: DropLog) = updateExercise(ei) { e ->
        e.copy(sets = e.sets.mapIndexed { i, x -> if (i == si) x.copy(drops = x.drops + drop) else x })
    }

    fun removeDrop(ei: Int, si: Int, di: Int) = updateExercise(ei) { e ->
        e.copy(sets = e.sets.mapIndexed { i, x -> if (i == si) x.copy(drops = x.drops.filterIndexed { k, _ -> k != di }) else x })
    }

    /** L'utente porta l'obiettivo confermato nelle serie ancora da fare. */
    fun useGoal(ei: Int, kg: Double, reps: Int) = updateExercise(ei) { e ->
        e.copy(sets = e.sets.map { if (it.type == SetType.WORK && !it.done) it.copy(weight = kg, reps = reps) else it })
    }

    fun swapInSession(ei: Int, exerciseId: String, permanent: Boolean) {
        val slot = data.value.active?.exercises?.getOrNull(ei)?.slotKey
        updateExercise(ei) { e ->
            e.copy(exerciseId = exerciseId, sets = e.sets.filter { it.type != SetType.WARMUP }
                .map { it.copy(weight = 0.0, done = false, doneAt = null, drops = emptyList()) })
        }
        if (permanent && slot != null) setSwap(slot, exerciseId)
    }

    fun setSessionNotes(notes: String, feeling: Int) = updateActive { it.copy(notes = notes, feeling = feeling) }

    fun discardSession() {
        skipRest()
        repo.update { it.copy(active = null) }
    }

    /** Chiude la seduta in corso senza salvarla e inizia quella del giorno [dayIndex]. */
    fun switchSession(dayIndex: Int) {
        discardSession()
        startSession(dayIndex)
    }

    fun finishSession() {
        skipRest()
        val d = data.value
        val s = d.active ?: return
        val finished = s.copy(endedAt = System.currentTimeMillis())
        val records = mutableListOf<String>()
        val newOneRm = d.profile.oneRm.toMutableMap()
        val previous = Stats.records(d.history).associateBy { it.exercise.id }
        finished.exercises.forEach { e ->
            val best = Stats.bestE1rm(e)
            if (best <= 0) return@forEach
            val ex = Exercises.get(e.exerciseId)
            val prev = previous[ex.id]?.bestE1rm ?: 0.0
            if (prev > 0 && best > prev + 0.01) records += "${ex.name}: nuovo record stimato ${Calc.fmt(Calc.round(best, 0.5))} kg"
            if (ex.tracksOneRm) {
                val cur = newOneRm[ex.id] ?: 0.0
                if (best > cur) {
                    newOneRm[ex.id] = Calc.round(best, 0.5)
                    if (cur > 0) records += "${ex.name}: massimale aggiornato a ${Calc.fmt(Calc.round(best, 0.5))} kg"
                }
            }
        }
        repo.update {
            it.copy(
                active = null,
                history = it.history + finished,
                // si riparte dal giorno dopo quello appena fatto (anche se l'utente ha scelto un altro giorno)
                program = Program.advance(it.program.copy(dayIndex = s.dayIndex), it.profile.split),
                profile = it.profile.copy(oneRm = newOneRm)
            )
        }
        // Salute e attività: riepilogo del battito della seduta (solo descrittivo, non cambia il programma)
        try {
            it.kore.training.health.HealthHub.get(getApplication()).onWorkoutFinished(finished.id, finished.startedAt, finished.endedAt!!)
        } catch (_: Exception) {
        }
        _summary.value = FinishSummary(
            s.title,
            ((finished.endedAt!! - s.startedAt) / 60000).toInt(),
            Stats.setCount(finished),
            Stats.volume(finished),
            records.distinct()
        )
    }

    fun clearSummary() { _summary.value = null }

    fun skipScheduled() = repo.update { it.copy(program = Program.advance(it.program, it.profile.split)) }

    fun deleteSession(id: Long) = repo.update { d -> d.copy(history = d.history.filter { it.id != id }) }

    // ------------------------------------------------------------ body weight

    fun addBodyWeight(kg: Double, day: LocalDate = LocalDate.now()) = repo.update { d ->
        val list = d.bodyWeight.filter { it.epochDay != day.toEpochDay() } + BodyWeightEntry(day.toEpochDay(), kg)
        d.copy(bodyWeight = list.sortedBy { it.epochDay }, profile = d.profile.copy(weightKg = kg))
    }

    /** Salva un controllo delle misure (sostituisce quello dello stesso giorno); il peso va anche nello storico del peso. */
    fun saveBodyCheck(c: BodyCheck) = repo.update { d ->
        val checks = (d.bodyChecks.filter { it.epochDay != c.epochDay } + c).sortedBy { it.epochDay }
        val w = c.weightKg
        if (w == null) d.copy(bodyChecks = checks)
        else d.copy(
            bodyChecks = checks,
            bodyWeight = (d.bodyWeight.filter { it.epochDay != c.epochDay } + BodyWeightEntry(c.epochDay, w)).sortedBy { it.epochDay },
            profile = if (c.epochDay >= (d.bodyWeight.maxOfOrNull { it.epochDay } ?: 0L)) d.profile.copy(weightKg = w) else d.profile
        )
    }

    fun deleteBodyCheck(epochDay: Long) = repo.update { d -> d.copy(bodyChecks = d.bodyChecks.filter { it.epochDay != epochDay }) }

    fun deleteBodyWeight(epochDay: Long) = repo.update { d -> d.copy(bodyWeight = d.bodyWeight.filter { it.epochDay != epochDay }) }

    // ------------------------------------------------------------ rest timer

    fun startRest(seconds: Int, label: String = "Recupero") {
        _timer.value = RestTimer(System.currentTimeMillis() + seconds * 1000L, seconds, label)
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val t = _timer.value ?: break
                if (System.currentTimeMillis() >= t.endAt) {
                    _timer.value = null
                    alertRestOver()
                    if (voice.ui.value.active) voice.say("Recupero finito! " + voiceStatus())
                    break
                }
                delay(250)
            }
        }
    }

    fun addRest(delta: Int) {
        val t = _timer.value ?: return
        val end = t.endAt + delta * 1000L
        if (end <= System.currentTimeMillis()) skipRest() else _timer.value = t.copy(endAt = end, total = (t.total + delta).coerceAtLeast(1))
    }

    fun skipRest() {
        timerJob?.cancel()
        _timer.value = null
    }

    private fun alertRestOver() {
        val ctx = getApplication<Application>()
        try {
            val vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1))
        } catch (_: Exception) {
        }
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Timer di recupero", NotificationManager.IMPORTANCE_HIGH))
            }
            val granted = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                val n = NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Recupero finito")
                    .setContentText("Prossima serie: si parte!")
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .build()
                NotificationManagerCompat.from(ctx).notify(1001, n)
            }
        } catch (_: SecurityException) {
        }
    }

    // ------------------------------------------------------------ modalità vocale

    val voice = VoiceCoach(app) { alternatives -> handleVoice(alternatives) }
    val voiceUi: StateFlow<VoiceUi> = voice.ui

    /** Esercizio scelto a voce ("passiamo allo stacco"): il coach parte da lì. */
    private var voiceFocus: Int? = null

    /** Seduta prima dell'ultima modifica fatta a voce, per "annulla". */
    private var voiceUndo: Session? = null

    fun startVoice() {
        if (data.value.active == null) return
        voiceFocus = null
        val t = voice.ui.value.trainer
        voice.start("${t.intro} ${voiceStatus()} Quando finisci una serie di' fatto. Per sentire i comandi di' aiuto.")
    }

    fun stopVoice() = voice.stop()
    fun pauseVoice() = voice.pause()
    fun resumeVoice() = voice.resume(voiceStatus())
    fun setTrainer(t: Trainer) = voice.setTrainer(t)
    fun nextTrainerVoice() {
        voice.nextVoice()
        if (voice.ui.value.active) voice.say("Ti piace questa voce? ${voiceStatus()}")
    }

    override fun onCleared() {
        voice.release()
        super.onCleared()
    }

    private fun restLeftSec(): Int? = _timer.value?.let { ((it.endAt - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0) }

    /** "Panca piana bilanciere. Serie 2 di 4: 6 ripetizioni con 100 chili." (+ recupero se in corso). */
    private fun voiceStatus(): String {
        val s = data.value.active ?: return "Non c'è un allenamento in corso."
        val c = VoiceScript.current(s, voiceFocus)
            ?: return "Hai completato tutte le serie. Quando vuoi tocca Termina allenamento per salvare."
        val rest = restLeftSec()?.let { "Sei in recupero, mancano ${VoiceScript.restPhrase(it)}. Poi: " } ?: ""
        return rest + VoiceScript.setLine(s, c)
    }

    private fun afterDoneText(ei: Int, si: Int): String {
        val s = data.value.active ?: return ""
        val next = VoiceScript.current(s, voiceFocus)
        return VoiceScript.afterDone(s, it.kore.training.voice.Cursor(ei, si), _timer.value?.total, next)
    }

    private fun handleVoice(alternatives: List<String>): String {
        val s = data.value.active ?: run { voice.sayAndStop("Non c'è un allenamento in corso."); return "" }
        val prefer = s.exercises.map { it.exerciseId }
        val cmd = alternatives.asSequence().map { VoiceParser.parse(it, prefer) }.firstOrNull { it !is VoiceCommand.Unknown }
            ?: VoiceCommand.Unknown(alternatives.first())
        return when (cmd) {
            is VoiceCommand.Done -> voiceDone(s, cmd)
            is VoiceCommand.Log -> voiceLog(s, cmd)
            VoiceCommand.Repeat -> voiceStatus()
            VoiceCommand.SkipRest -> { skipRest(); voiceStatus() }
            VoiceCommand.RestLeft -> restLeftSec()?.let { "Mancano ${VoiceScript.restPhrase(it)} di recupero." }
                ?: ("Non sei in recupero. " + voiceStatus())
            VoiceCommand.NextExercise -> {
                val cur = VoiceScript.current(s, voiceFocus)?.ei ?: -1
                val n = s.exercises.size
                val next = (1..n).map { (cur + it) % n }.firstOrNull { i -> i != cur && s.exercises[i].sets.any { !it.done } }
                if (next == null) "Non ci sono altri esercizi da fare. " + voiceStatus()
                else { voiceFocus = next; skipRest(); "Passiamo a " + voiceStatus() }
            }
            VoiceCommand.AddSet -> {
                val ei = VoiceScript.current(s, voiceFocus)?.ei ?: s.exercises.lastIndex
                if (ei < 0) return "Non ci sono esercizi."
                voiceUndo = s
                addSet(ei)
                val e = data.value.active!!.exercises[ei]
                "Aggiunta una serie a ${VoiceScript.exName(e)}: ora sono ${e.sets.count { it.type == SetType.WORK }}."
            }
            VoiceCommand.Undo -> voiceUndo?.let { prev ->
                voiceUndo = null
                skipRest()
                repo.update { d -> if (d.active?.id == prev.id) d.copy(active = prev) else d }
                "Ho annullato l'ultima modifica. " + voiceStatus()
            } ?: "Non c'è niente da annullare."
            VoiceCommand.Help -> VoiceScript.HELP
            VoiceCommand.Finish -> "Per salvare la seduta tocca Termina allenamento, così puoi anche dire come ti sei sentito."
            VoiceCommand.Stop -> { voice.sayAndStop("Modalità vocale disattivata. Buon allenamento!"); "" }
            is VoiceCommand.Unknown -> "Non ho capito: ${cmd.text}. Di' aiuto per sentire i comandi."
        }
    }

    private fun voiceDone(s: Session, cmd: VoiceCommand.Done): String {
        val c = VoiceScript.current(s, voiceFocus) ?: return "Hai già completato tutte le serie. Tocca Termina allenamento per salvare."
        voiceUndo = s
        val e = s.exercises[c.ei]
        val x = e.sets[c.si]
        if (cmd.weight != null || cmd.reps != null) {
            // i valori detti valgono per questa serie; il nuovo carico passa anche alle serie dopo con lo stesso peso
            updateExercise(c.ei) { ex ->
                ex.copy(sets = ex.sets.mapIndexed { i, y ->
                    when {
                        i == c.si -> y.copy(weight = cmd.weight ?: y.weight, reps = cmd.reps ?: y.reps)
                        cmd.weight != null && i > c.si && !y.done && y.type == x.type && y.weight == x.weight -> y.copy(weight = cmd.weight)
                        else -> y
                    }
                })
            }
        }
        markDone(c.ei, c.si)
        return afterDoneText(c.ei, c.si)
    }

    private fun voiceLog(s: Session, cmd: VoiceCommand.Log): String {
        voiceUndo = s
        var ei = cmd.exerciseId?.let { id -> s.exercises.indexOfFirst { it.exerciseId == id }.takeIf { it >= 0 } }
        if (cmd.exerciseId != null && ei == null) ei = addExerciseToSession(cmd.exerciseId, cmd.sets)
        ei = ei ?: VoiceScript.current(s, voiceFocus)?.ei ?: return "Dimmi anche l'esercizio, per esempio: panca piana, 100 chili, 6 ripetizioni."
        voiceFocus = ei
        val name = VoiceScript.exName(data.value.active!!.exercises[ei])

        if (cmd.sets.isEmpty() && cmd.weight == null) {
            voiceUndo = null
            return if (data.value.active!!.exercises[ei].sets.all { it.done }) "Hai già completato $name. " + run { voiceFocus = null; voiceStatus() }
            else "Ok, " + voiceStatus()
        }
        if (cmd.sets.isEmpty()) {
            val w = cmd.weight!!
            updateExercise(ei) { e -> e.copy(sets = e.sets.map { if (!it.done && it.type != SetType.WARMUP) it.copy(weight = w) else it }) }
            return "Ok, ${VoiceScript.kg(w)} chili sulle prossime serie di $name. " + voiceStatus()
        }

        val applied = mutableListOf<SetLog>()
        updateExercise(ei) { e ->
            applied.clear()
            val sets = e.sets.toMutableList()
            // "fatto panca: 6, 4, 3, 2" descrive l'esercizio dall'inizio; altrimenti si riempiono le serie ancora da fare
            val fromStart = cmd.done && cmd.sets.size > 1
            val targets = sets.indices.filter { (fromStart || !sets[it].done) && sets[it].type != SetType.WARMUP }
            var lastW = targets.firstOrNull()?.let { sets[it].weight } ?: (sets.lastOrNull()?.weight ?: 0.0)
            cmd.sets.forEachIndexed { k, sp ->
                val base = targets.getOrNull(k)?.let { sets[it] } ?: SetLog(SetType.WORK, lastW, sp.reps, e.rir)
                val w = sp.weight ?: base.weight.takeIf { it > 0 } ?: lastW
                lastW = w
                val y = base.copy(weight = w, reps = sp.reps, rir = sp.rir ?: base.rir, done = cmd.done)
                applied += y
                if (k < targets.size) sets[targets[k]] = y else sets += y
            }
            // se dici di aver fatto le serie, anche il riscaldamento prima di loro è passato
            if (cmd.done) sets.indices.filter { sets[it].type == SetType.WARMUP && !sets[it].done }.forEach { sets[it] = sets[it].copy(done = true) }
            e.copy(sets = sets)
        }
        val summary = VoiceScript.setsSummary(applied)
        return if (cmd.done) {
            if (data.value.active!!.exercises[ei].sets.all { it.done }) voiceFocus = null
            "Registrato $name: $summary. " + voiceStatus()
        } else {
            "Ho impostato $name: $summary. " + voiceStatus() + " Di' fatto alla fine di ogni serie."
        }
    }

    /** Esercizio nominato a voce che non è nella seduta: lo aggiunge in fondo. */
    private fun addExerciseToSession(exerciseId: String, sets: List<it.kore.training.voice.SpokenSet>, slotPrefix: String = "voce"): Int {
        val ex = Exercises.get(exerciseId)
        val reps = sets.map { it.reps }.ifEmpty { listOf(10) }
        val base = ex.category == Category.BASE
        updateActive { s ->
            s.copy(exercises = s.exercises + SessionExercise(
                slotKey = "$slotPrefix:$exerciseId",
                exerciseId = exerciseId,
                repMin = reps.min(), repMax = reps.max(), rir = 2,
                restSec = if (base) 150 else 90,
                tempo = "2-0-1-0",
                sets = if (sets.isEmpty()) List(3) { SetLog(SetType.WORK, 0.0, 10, 2) } else emptyList()
            ))
        }
        return data.value.active!!.exercises.lastIndex
    }

    /**
     * "Fotografa il macchinario": aggiunge l'esercizio in fondo all'allenamento in corso.
     * Se non c'è un allenamento aperto, avvia prima quello di oggi. Restituisce false se era già presente.
     */
    fun addExerciseFromPhoto(exerciseId: String): Boolean {
        if (data.value.active == null) startSession(data.value.program.dayIndex)
        val s = data.value.active ?: return false
        if (s.exercises.any { it.exerciseId == exerciseId }) return false
        addExerciseToSession(exerciseId, emptyList(), slotPrefix = "foto")
        return true
    }

    companion object {
        const val CHANNEL = "rest_timer"
    }
}
