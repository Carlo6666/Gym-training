package it.kore.training.data.coach

import it.kore.training.data.OneOff
import kotlinx.serialization.Serializable

/**
 * Un giorno di diario. Ogni valore non inserito resta null: mai zero, mai una stima.
 * Scale 1-5: 1 = molto basso, 5 = molto alto (per lo stress 5 = molto stressato).
 */
@Serializable
data class DiaryEntry(
    val epochDay: Long,
    val sleepHours: Double? = null,
    val energy: Int? = null,
    val stress: Int? = null,
    val mood: Int? = null,
    val walkMinutes: Int? = null,
    /** true = allenato, false = riposo dichiarato, null = non indicato. */
    val trained: Boolean? = null,
    /** Ripetizioni di margine percepite, in media, nella seduta del giorno. */
    val rir: Double? = null,
    val recovery: Int? = null,
    val notes: String? = null,
    val updatedAt: Long = 0
) {
    val isEmpty: Boolean
        get() = sleepHours == null && energy == null && stress == null && mood == null && walkMinutes == null &&
            trained == null && rir == null && recovery == null && notes.isNullOrBlank()

    /** Valori fuori scala diventano null (vengono scartati, non corretti). */
    fun sanitized(): DiaryEntry = copy(
        sleepHours = sleepHours?.takeIf { it in 0.0..24.0 },
        energy = energy?.takeIf { it in 1..5 },
        stress = stress?.takeIf { it in 1..5 },
        mood = mood?.takeIf { it in 1..5 },
        walkMinutes = walkMinutes?.takeIf { it in 0..1440 },
        rir = rir?.takeIf { it in 0.0..10.0 },
        recovery = recovery?.takeIf { it in 1..5 },
        notes = notes?.takeIf { it.isNotBlank() }
    )
}

/** Risposta dell'utente a un suggerimento. L'adattamento esiste solo se accepted = true. */
@Serializable
data class CoachDecision(
    val at: Long,
    val epochDay: Long,
    val dayKey: String,
    val title: String,
    val accepted: Boolean,
    val undone: Boolean = false,
    /** Valori "Solo oggi" presenti prima dell'adattamento, per poterlo annullare. */
    val previousOneOff: OneOff? = null,
    val appliedOneOff: OneOff? = null
)

/** Obiettivo confermato dall'utente per la prossima volta che fa l'esercizio. Non cambia i carichi da solo. */
@Serializable
data class ExerciseGoal(val exerciseId: String, val createdAt: Long, val kg: Double, val reps: Int, val text: String)

@Serializable
data class CoachStore(
    val version: Int = 1,
    val diary: List<DiaryEntry> = emptyList(),
    val decisions: List<CoachDecision> = emptyList(),
    val goals: List<ExerciseGoal> = emptyList()
) {
    fun entry(day: Long): DiaryEntry? = diary.firstOrNull { it.epochDay == day }
}
