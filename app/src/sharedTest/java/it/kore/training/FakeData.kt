package it.kore.training

import it.kore.training.data.*
import it.kore.training.data.coach.*
import java.time.LocalDate
import java.time.ZoneId

/** Dati inventati per i test. Nessun dato reale. */
object FakeData {
    private fun ms(d: LocalDate, h: Int = 18) = d.atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun session(day: LocalDate, kg: Double = 80.0, ex: String = "panca_piana", id: Long = ms(day), week: Int = 2, notes: String = "") = Session(
        id = id, title = "Petto", startedAt = ms(day), endedAt = ms(day) + 3_600_000, phase = 0, meso = 0, week = week, dayIndex = 0, notes = notes,
        exercises = listOf(SessionExercise("A1_base", ex, 6, 6, 2, 180, "2-0-1-0",
            sets = listOf(SetLog(SetType.WARMUP, 40.0, 8, null, true), SetLog(SetType.WORK, kg, 6, 2, true), SetLog(SetType.WORK, kg, 6, null, true))))
    )

    val today: LocalDate get() = LocalDate.now()

    /** 14 settimane, 3 sedute a settimana: carichi e sonno salgono e scendono insieme. */
    fun history(weeks: Int = 14): List<Session> {
        val mon = Stats.weekStart(today).minusWeeks(weeks.toLong())
        return (0 until weeks).flatMap { w -> listOf(0L, 2L, 4L).map { session(mon.plusWeeks(w.toLong()).plusDays(it), 80.0 + bump(w) * 2) } }
    }

    private fun bump(w: Int) = listOf(0, 3, 1, 5, 2, 6, 1, 4, 0, 5, 2, 7, 3, 6)[w % 14]

    fun diary(weeks: Int = 14): List<DiaryEntry> {
        val mon = Stats.weekStart(today).minusWeeks(weeks.toLong())
        return (0 until weeks).flatMap { w -> (0L..4L).map { DiaryEntry(mon.plusWeeks(w.toLong()).plusDays(it).toEpochDay(), sleepHours = 5.0 + bump(w) * 0.4, recovery = 3) } }
    }

    val profile = Profile(name = "Utente di prova", onboarded = true, oneRm = mapOf("panca_piana" to 100.0))

    fun app(h: List<Session> = history()) = AppData(
        profile = profile, program = ProgramState(startedAt = 1_700_000_000_000), history = h,
        bodyWeight = listOf(BodyWeightEntry(today.toEpochDay() - 10, 75.0), BodyWeightEntry(today.toEpochDay() - 3, 75.4)),
        bodyChecks = listOf(BodyCheck(today.toEpochDay() - 10, 75.0, mapOf("vita" to 82.0)))
    )

    /** Come lo esporta la versione stabile. */
    fun stableJson(a: AppData = app()): String = Repository.json.encodeToString(AppData.serializer(), a)
}
