package it.kore.training.voice

import it.kore.training.data.Calc
import it.kore.training.data.Equipment
import it.kore.training.data.Exercises
import it.kore.training.data.Session
import it.kore.training.data.SessionExercise
import it.kore.training.data.SetLog
import it.kore.training.data.SetType

/** Le due voci del coach. L'immagine è un'illustrazione nell'app, la voce è quella di sintesi del telefono. */
enum class Trainer(val displayName: String, val female: Boolean, val tagline: String) {
    LORA("Lora", true, "La tua personal trainer"),
    CARLO("Carlo", false, "Il tuo personal trainer");

    val intro: String
        get() = if (female) "Ciao, sono Lora, la tua personal trainer." else "Ciao, sono Carlo, il tuo personal trainer."
}

/** Posizione nella seduta: esercizio [ei], serie [si]. */
data class Cursor(val ei: Int, val si: Int)

/** Frasi che il coach pronuncia. Tutto testo puro, così si prova senza telefono. */
object VoiceScript {

    /** La prossima serie da fare: prima nell'esercizio [focus] (se scelto a voce), poi la prima non fatta. */
    fun current(s: Session, focus: Int? = null): Cursor? {
        focus?.let { f ->
            val si = s.exercises.getOrNull(f)?.sets?.indexOfFirst { !it.done } ?: -1
            if (si >= 0) return Cursor(f, si)
        }
        s.exercises.forEachIndexed { ei, e ->
            val si = e.sets.indexOfFirst { !it.done }
            if (si >= 0) return Cursor(ei, si)
        }
        return null
    }

    fun kg(w: Double): String = Calc.fmt(w).replace('.', ',')

    fun exName(e: SessionExercise): String = Exercises.get(e.exerciseId).name

    /** "Serie 2 di 4" / "Riscaldamento" / "Serie extra". */
    fun setLabel(e: SessionExercise, si: Int): String {
        val x = e.sets[si]
        return when (x.type) {
            SetType.WARMUP -> "Riscaldamento"
            SetType.EXTRA -> "Serie extra"
            SetType.WORK -> "Serie ${e.sets.take(si + 1).count { it.type == SetType.WORK }} di ${e.sets.count { it.type == SetType.WORK }}"
        }
    }

    /** "6 ripetizioni con 100 chili" (o a corpo libero). */
    fun target(e: SessionExercise, x: SetLog): String {
        val reps = when {
            x.reps == 1 -> "1 ripetizione"
            x.reps > 0 -> "${x.reps} ripetizioni"
            e.repMin == e.repMax -> "${e.repMax} ripetizioni"
            else -> "da ${e.repMin} a ${e.repMax} ripetizioni"
        }
        val load = when {
            x.weight > 0 -> " con ${kg(x.weight)} chili"
            Exercises.get(e.exerciseId).equipment == Equipment.CORPO_LIBERO -> " a corpo libero"
            else -> ""
        }
        return reps + load
    }

    /** "Panca piana bilanciere. Serie 2 di 4: 6 ripetizioni con 100 chili." */
    fun setLine(s: Session, c: Cursor, withName: Boolean = true): String {
        val e = s.exercises[c.ei]
        val x = e.sets[c.si]
        val name = if (withName) "${exName(e)}. " else ""
        return "$name${setLabel(e, c.si)}: ${target(e, x)}."
    }

    fun restPhrase(sec: Int): String {
        val m = sec / 60
        val r = sec % 60
        return when {
            sec < 60 -> "$sec secondi"
            r == 0 -> if (m == 1) "1 minuto" else "$m minuti"
            else -> "${if (m == 1) "1 minuto" else "$m minuti"} e $r"
        }
    }

    /** "100 per 6, 100 per 4, 110 per 2". */
    fun setsSummary(sets: List<SetLog>): String = sets.joinToString(", ") { x ->
        if (x.weight > 0) "${kg(x.weight)} per ${x.reps}" else "${x.reps} ripetizioni"
    }

    /** Cosa dire dopo che una serie è stata segnata come fatta. */
    fun afterDone(s: Session, done: Cursor, restSec: Int?, next: Cursor?): String {
        val sb = StringBuilder("Serie registrata.")
        if (next == null) {
            sb.append(" Hai completato tutte le serie, grande lavoro! Quando vuoi tocca Termina allenamento per salvare la seduta.")
            return sb.toString()
        }
        if (restSec != null && restSec > 0) sb.append(" Recupero ${restPhrase(restSec)}.")
        if (next.ei != done.ei) {
            sb.append(" Esercizio completato. Il prossimo è ${setLine(s, next)}")
        } else {
            sb.append(" Poi ${setLine(s, next, withName = false).replaceFirstChar { it.lowercase() }}")
        }
        return sb.toString()
    }

    const val HELP = "Puoi dire: fatto, quando finisci una serie, anche con i numeri, per esempio fatto 8 con 100. " +
        "Oppure detta un esercizio intero: panca piana, 100 chili, 6 ripetizioni, poi 4, poi 3 con 110. " +
        "Poi ci sono: ripeti, salta recupero, quanto manca, prossimo esercizio, aggiungi serie, annulla, e stop per uscire."
}
