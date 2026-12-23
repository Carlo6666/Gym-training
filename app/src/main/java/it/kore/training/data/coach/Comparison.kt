package it.kore.training.data.coach

import it.kore.training.data.AppData
import it.kore.training.data.Calc
import it.kore.training.data.Equipment
import it.kore.training.data.Exercises
import it.kore.training.data.Program
import it.kore.training.data.Session
import it.kore.training.data.SessionExercise
import it.kore.training.data.SetLog
import it.kore.training.data.SetType
import it.kore.training.data.Stats
import it.kore.training.data.Technique

/** Un esercizio come è stato fatto in una seduta (l'esercizio identifica anche l'attrezzo). */
data class Performed(
    val exerciseId: String,
    val startedAt: Long,
    val deload: Boolean,
    val repMin: Int,
    val repMax: Int,
    val plannedRestSec: Int,
    val targetRir: Int,
    val technique: Technique,
    /** Solo serie completate, senza riscaldamento. */
    val sets: List<SetLog>
)

enum class Verdict(val label: String) { PROGRESSO("Progresso"), STABILE("Stabile"), REGRESSIONE("Regressione"), ND("N/D") }

/** Un valore prima e adesso. pct = (adesso − prima) / prima × 100, null (N/D) se prima manca o è zero. */
data class Delta(val now: Double?, val before: Double?) {
    val pct: Double? get() = if (now == null || before == null || before == 0.0) null else (now - before) / before * 100
}

data class Comparison(
    val current: Performed?,
    val previous: Performed?,
    val volume: Delta,
    val topLoad: Delta,
    val reps: Delta,
    /** Carico e numero di serie su cui sono confrontate le ripetizioni. */
    val repsAtKg: Double?,
    val repsSets: Int,
    val verdict: Verdict,
    val reason: String,
    val notes: List<String>
)

object Compare {
    /** Sotto questa variazione si parla di stabilità. */
    const val STABLE_PCT = 2.5

    fun performed(s: Session, exerciseId: String): Performed? {
        val list = s.exercises.filter { it.exerciseId == exerciseId }
        val sets = list.flatMap { Stats.workSets(it) }.filter { it.reps > 0 }
        if (sets.none { it.type == SetType.WORK }) return null
        val e = list.first { x -> Stats.workSets(x).any { it.reps > 0 } }
        return of(e, sets, s.startedAt, s.week >= Program.WEEKS_PER_MESO)
    }

    private fun of(e: SessionExercise, sets: List<SetLog>, at: Long, deload: Boolean) =
        Performed(e.exerciseId, at, deload, e.repMin, e.repMax, e.restSec, e.rir, e.technique, sets)

    /** L'ultima seduta salvata, precedente a [before], in cui l'esercizio è stato davvero fatto. */
    fun previous(history: List<Session>, exerciseId: String, before: Long): Performed? =
        history.filter { it.startedAt < before }.sortedByDescending { it.startedAt }.firstNotNullOfOrNull { performed(it, exerciseId) }

    /** Confronto finale. */
    fun compare(cur: Performed?, prev: Performed?): Comparison {
        val none = Delta(null, null)
        fun nd(why: String) = Comparison(cur, prev, none, none, none, null, 0, Verdict.ND, why, emptyList())
        if (cur == null) return nd("Nessuna serie allenante completata.")
        if (prev == null) return nd("Nessuna seduta precedente con questo esercizio.")
        if (cur.exerciseId != prev.exerciseId || Exercises.find(cur.exerciseId) == null) return nd("Esercizio o attrezzo diverso: confronto non valido.")
        if (cur.deload != prev.deload) return nd("Una delle due sedute è di scarico: confronto non valido.")

        val body = Exercises.get(cur.exerciseId).equipment == Equipment.CORPO_LIBERO
        fun missingKg(p: Performed) = !body && p.sets.any { it.weight <= 0 }
        if (missingKg(cur) || missingKg(prev)) return nd("In alcune serie manca il carico: confronto non valido.")

        val volume = Delta(cur.sets.sumOf { Stats.setVolume(it) }, prev.sets.sumOf { Stats.setVolume(it) })
        fun work(p: Performed) = p.sets.filter { it.type == SetType.WORK }
        val top = Delta(work(cur).maxOf { it.weight }, work(prev).maxOf { it.weight })

        // ripetizioni: carico più alto in comune, stesso numero di serie da una parte e dall'altra
        val kg = work(cur).map { it.weight }.toSet().intersect(work(prev).map { it.weight }.toSet()).maxOrNull()
        val a = work(cur).filter { it.weight == kg }
        val b = work(prev).filter { it.weight == kg }
        val k = minOf(a.size, b.size)
        val reps = if (kg == null) none else Delta(a.take(k).sumOf { it.reps }.toDouble(), b.take(k).sumOf { it.reps }.toDouble())

        val sameRange = cur.repMin == prev.repMin && cur.repMax == prev.repMax
        val notes = mutableListOf<String>()
        if (!sameRange) notes += "Fascia di ripetizioni diversa: il carico massimo non entra nel giudizio."
        if (cur.sets.size != prev.sets.size) notes += "Serie completate: ${cur.sets.size} contro ${prev.sets.size}. Il volume dipende anche da questo."
        fun rir(l: List<SetLog>) = l.map { it.rir }.takeIf { r -> r.isNotEmpty() && r.all { it != null } }?.map { it!! }?.average()
        val ra = rir(if (k > 0) a.take(k) else work(cur)); val rb = rir(if (k > 0) b.take(k) else work(prev))
        if (ra != null && rb != null && ra != rb) notes += "RIR medio ${Calc.fmt(ra)} contro ${Calc.fmt(rb)}: lo sforzo non era uguale."

        val load = if (sameRange) sign(top.pct) else null
        val rep = sign(reps.pct)
        val signals = listOfNotNull(load, rep)
        val up = signals.any { it > 0 }; val down = signals.any { it < 0 }
        val (v, why) = when {
            signals.isEmpty() -> Verdict.ND to "Nessun carico in comune da confrontare."
            up && down -> Verdict.STABILE to "Segnali opposti tra carico e ripetizioni."
            up -> Verdict.PROGRESSO to if ((load ?: 0) > 0 && (rep ?: 0) > 0) "Più carico e più ripetizioni a parità di carico." else if ((load ?: 0) > 0) "Carico massimo più alto." else "Più ripetizioni a parità di carico."
            down -> Verdict.REGRESSIONE to if ((load ?: 0) < 0) "Carico massimo più basso." else "Meno ripetizioni a parità di carico."
            else -> Verdict.STABILE to "Carico e ripetizioni in linea con la volta precedente."
        }
        return Comparison(cur, prev, volume, top, reps, kg.takeIf { k > 0 }, k, v, why, notes)
    }

    private fun sign(p: Double?): Int? = p?.let { if (it >= STABLE_PCT) 1 else if (it <= -STABLE_PCT) -1 else 0 }

    fun forSession(history: List<Session>, s: Session, exerciseId: String): Comparison =
        compare(performed(s, exerciseId), previous(history, exerciseId, s.startedAt))

    /** Durante l'allenamento: le serie fatte finora contro le stesse prime serie della volta precedente. */
    data class Live(val done: Int, val volumeNow: Double, val volumeBefore: Double?)

    fun live(e: SessionExercise, prev: Performed?): Live {
        val now = Stats.workSets(e).filter { it.reps > 0 }
        val before = prev?.sets?.take(now.size)?.takeIf { it.size == now.size && now.isNotEmpty() }
        return Live(now.size, now.sumOf { Stats.setVolume(it) }, before?.sumOf { Stats.setVolume(it) })
    }

    fun pct(v: Double?): String = v?.let {
        val r = Math.round(it * 10) / 10.0
        (if (r > 0) "+" else "") + String.format(java.util.Locale.ITALIAN, "%.1f", if (r == 0.0) 0.0 else r) + "%"
    } ?: "N/D"

    fun setText(x: SetLog): String = "${Calc.fmt(x.weight)} kg × ${x.reps}" + (x.rir?.let { ", RIR $it" } ?: "")

    /** Secondi tra la spunta di una serie e quella della successiva (comprende l'esecuzione). */
    fun intervals(sets: List<SetLog>): List<Long?> = sets.mapIndexed { i, x ->
        val p = sets.getOrNull(i - 1)?.doneAt
        if (p == null || x.doneAt == null || x.doneAt <= p) null else ((x.doneAt - p) / 1000).takeIf { it <= 3600 }
    }

    // ------------------------------------------------------------------ prossima volta

    /** goal null = nessun aumento proposto. */
    data class Next(val text: String, val why: String, val goal: ExerciseGoal?)

    fun next(app: AppData, s: Session, c: Comparison, diary: DiaryEntry?, now: Long = System.currentTimeMillis()): Next? {
        val p = c.current ?: return null
        if (p.deload) return Next("Riprendi dai carichi del programma", "Questa era una seduta di scarico.", null)
        if (s.week + 1 >= Program.WEEKS_PER_MESO) return Next("Segui i carichi ridotti", "La prossima volta è settimana di scarico: niente aumenti.", null)
        val ex = Exercises.find(p.exerciseId) ?: return null
        val work = p.sets.filter { it.type == SetType.WORK }
        val top = work.maxOf { it.weight }
        val atTop = work.filter { it.weight == top }
        val minReps = atTop.minOf { it.reps }
        fun goal(kg: Double, reps: Int, why: String): Next {
            val t = "${if (kg > 0) "${Calc.fmt(kg)} kg" else "Corpo libero"} × $reps per serie"
            return Next(t, why, ExerciseGoal(p.exerciseId, now, kg, reps, t))
        }
        if (lowRecovery(diary)) return goal(top, minReps, "Oggi più segnali del diario sono bassi: consolida questi valori prima di aumentare.")
        if (c.verdict == Verdict.REGRESSIONE) return goal(top, minReps, "Dopo un calo conviene ripetere gli stessi valori, non aumentare.")
        val effortOk = atTop.all { it.rir == null || it.rir >= p.targetRir }
        val closed = work.all { it.weight == top && it.reps >= p.repMax } && effortOk
        val step = ex.equipment.step
        return when {
            closed && top > 0 && step / top <= 0.05 -> goal(top + step, p.repMin, "Hai chiuso tutte le serie a ${p.repMax}: l'aumento minimo è ${Calc.fmt(step)} kg.")
            closed -> goal(top, minReps + 1, if (top > 0) "Con questo carico l'aumento minimo supererebbe il 5%: meglio una ripetizione in più." else "Hai chiuso tutte le serie: prova una ripetizione in più.")
            !effortOk -> goal(top, minReps, "Hai lavorato più vicino al cedimento del previsto: stessi valori, con più margine.")
            minReps < p.repMax -> goal(top, minReps + 1, "Stesso carico, una ripetizione in più nella serie più debole.")
            else -> goal(top, minReps, "Porta tutte le serie a questo carico.")
        }
    }

    fun lowRecovery(d: DiaryEntry?): Boolean = d != null && listOf(
        d.sleepHours?.let { it < 6.0 }, d.energy?.let { it <= 2 }, d.stress?.let { it >= 4 }, d.recovery?.let { it <= 2 }
    ).count { it == true } >= 2

    /** Obiettivo confermato e non ancora superato da una seduta successiva. */
    fun activeGoal(store: CoachStore, history: List<Session>, exerciseId: String): ExerciseGoal? =
        store.goals.firstOrNull { it.exerciseId == exerciseId }?.takeIf { g -> history.none { it.startedAt > g.createdAt && performed(it, exerciseId) != null } }
}
