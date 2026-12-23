package it.kore.training.data.coach

import it.kore.training.data.AppData
import it.kore.training.data.Calc
import it.kore.training.data.Category
import it.kore.training.data.OneOff
import it.kore.training.data.PlannedDay
import it.kore.training.data.Program
import it.kore.training.data.RxOverride

data class ExerciseChange(val name: String, val before: String, val after: String)

/** Una proposta. Finché l'utente non conferma è solo testo: [oneOff] non viene scritto da nessuna parte. */
data class Suggestion(
    val title: String,
    val message: String,
    /** Dati del diario su cui si basa. */
    val facts: List<String>,
    val changes: List<ExerciseChange>,
    val oneOff: OneOff?
)

object CoachAdvisor {

    fun suggest(app: AppData, today: DiaryEntry?): Suggestion {
        val dayIndex = app.program.dayIndex.coerceIn(0, Program.templates(app.profile.split).lastIndex)
        val plan = Program.plan(app, dayIndex)
        val known = listOfNotNull(today?.sleepHours, today?.energy, today?.stress, today?.recovery).size
        if (today == null || known == 0) {
            return Suggestion("Mancano i dati di oggi", "Compila almeno due tra sonno, energia, stress e recupero per ricevere un suggerimento.", emptyList(), emptyList(), null)
        }
        val low = mutableListOf<String>()
        val ok = mutableListOf<String>()
        fun put(isLow: Boolean, t: String) { if (isLow) low += t else ok += t }
        today.sleepHours?.let { put(it < 6.0, "Sonno: ${Calc.fmt(it)} ore") }
        today.energy?.let { put(it <= 2, "Energia: $it su 5") }
        today.stress?.let { put(it >= 4, "Stress: $it su 5") }
        today.recovery?.let { put(it <= 2, "Recupero: $it su 5") }
        val facts = low + ok
        return when {
            plan.deload -> Suggestion("Settimana di scarico", "Il programma prevede già carichi e serie ridotti: non propongo altre riduzioni.", facts, emptyList(), null)
            known < 2 -> Suggestion("Dati insufficienti", "Con un solo valore non propongo modifiche. Aggiungine almeno un altro.", facts, emptyList(), null)
            low.size >= 2 -> build(app, plan, dayIndex, facts, "Seduta alleggerita",
                "Più segnali sono bassi. Ipotesi: oggi potresti gestire meglio una serie in meno per esercizio e il 10% di carico in meno.", cut = true)
            low.size == 1 -> build(app, plan, dayIndex, facts, "Recuperi più lunghi",
                "Un segnale è basso. Ipotesi: stessi carichi e serie, con 30 secondi di recupero in più su fondamentali e complementari.", cut = false)
            else -> Suggestion("Seduta come da programma", "Nessun segnale basso tra quelli inseriti: non propongo modifiche.", facts, emptyList(), null)
        }
    }

    private fun build(app: AppData, plan: PlannedDay, dayIndex: Int, facts: List<String>, title: String, msg: String, cut: Boolean): Suggestion {
        val key = Program.dayKey(app.profile.split, dayIndex)
        val rx = app.oneOff?.takeIf { it.dayKey == key }?.rx.orEmpty().toMutableMap()
        val changes = mutableListOf<ExerciseChange>()
        plan.items.forEach { pe ->
            val cur = rx[pe.slot.key] ?: RxOverride()
            var sets = pe.rx.sets
            var kg = pe.suggestedKg
            var rest = pe.rx.restSec
            if (cut) {
                if (sets > 2) sets--
                kg = kg?.takeIf { it > 0 }?.let { k ->
                    val step = pe.exercise.equipment.step
                    val r = Calc.round(k * 0.9, step)
                    if (r <= 0) k else minOf(k, r)
                } ?: kg
            } else if (pe.slot.category != Category.ISOLAMENTO) rest += 30
            if (sets == pe.rx.sets && kg == pe.suggestedKg && rest == pe.rx.restSec) return@forEach
            rx[pe.slot.key] = cur.copy(
                sets = if (sets != pe.rx.sets) sets else cur.sets,
                restSec = if (rest != pe.rx.restSec) rest else cur.restSec,
                kg = if (kg != pe.suggestedKg) kg else cur.kg,
                exerciseId = if (kg != pe.suggestedKg) pe.exercise.id else cur.exerciseId
            )
            changes += ExerciseChange(pe.exercise.name, label(pe.rx.sets, pe.suggestedKg, pe.rx.restSec, cut), label(sets, kg, rest, cut))
        }
        if (changes.isEmpty()) return Suggestion("Seduta come da programma", "La seduta è già al minimo previsto: non propongo modifiche.", facts, emptyList(), null)
        return Suggestion(title, msg, facts, changes, OneOff(key, rx))
    }

    private fun label(sets: Int, kg: Double?, rest: Int, cut: Boolean): String =
        if (cut) "$sets serie" + (kg?.takeIf { it > 0 }?.let { " × ${Calc.fmt(it)} kg" } ?: "") else "recupero $rest s"
}
