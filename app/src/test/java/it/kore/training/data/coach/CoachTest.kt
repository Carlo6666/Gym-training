package it.kore.training.data.coach

import it.kore.training.FakeData
import it.kore.training.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class CoachTest {
    private fun ok(t: String) = (HistoryImport.parse(t) as ParseResult.Ok).data
    private fun err(t: String) = (HistoryImport.parse(t) as ParseResult.Error).message
    private val day = LocalDate.of(2026, 3, 10)

    // ---------------------------------------------------------------- importazione

    @Test fun import_twice_adds_nothing_the_second_time() {
        val file = ok(FakeData.stableJson())
        val a = HistoryImport.merge(AppData(), CoachStore(), file)
        assertEquals(42, a.sessions.added); assertTrue(a.adoptsProfile); assertTrue(a.hasChanges)
        val b = HistoryImport.merge(a.app, a.coach, file)
        assertEquals(0, b.sessions.added); assertEquals(42, b.sessions.duplicates); assertEquals(0, b.sessions.conflicts)
        assertFalse(b.hasChanges); assertEquals(a.app, b.app)
    }

    @Test fun local_data_always_survive() {
        val local = AppData(profile = Profile(name = "Locale", onboarded = true, oneRm = mapOf("panca_piana" to 110.0)),
            program = ProgramState(1, 1, 3, 2, 5), swaps = mapOf("a" to "b"),
            history = listOf(FakeData.session(day, 60.0), FakeData.session(day.plusDays(1), 61.0)), bodyWeight = listOf(BodyWeightEntry(day.toEpochDay(), 70.0)))
        val file = AppData(profile = FakeData.profile.copy(oneRm = mapOf("panca_piana" to 90.0, "squat" to 120.0)),
            history = listOf(FakeData.session(day, 99.0), FakeData.session(day.plusDays(5))), bodyWeight = listOf(BodyWeightEntry(day.toEpochDay(), 80.0), BodyWeightEntry(day.toEpochDay() + 1, 71.0)))
        val p = HistoryImport.merge(local, CoachStore(), ok(FakeData.stableJson(file)))
        assertTrue(p.app.history.containsAll(local.history)); assertEquals(3, p.app.history.size)
        assertEquals(1, p.sessions.conflicts); assertEquals(1, p.weights.conflicts); assertEquals(2, p.conflicts.size)
        assertEquals("Locale", p.app.profile.name); assertEquals(local.program, p.app.program); assertEquals(local.swaps, p.app.swaps)
        assertEquals(mapOf("panca_piana" to 110.0, "squat" to 120.0), p.app.profile.oneRm)
        assertEquals(70.0, p.app.bodyWeight.first().kg, 0.0)
    }

    @Test fun same_id_different_session_is_kept_and_stable() {
        val local = AppData(history = listOf(FakeData.session(day, id = 7)))
        val file = ok(FakeData.stableJson(AppData(history = listOf(FakeData.session(day.plusDays(1), id = 7)))))
        val a = HistoryImport.merge(local, CoachStore(), file)
        assertEquals(2, a.app.history.map { it.id }.toSet().size)
        assertFalse(HistoryImport.merge(a.app, CoachStore(), file).hasChanges)
    }

    @Test fun near_duplicates_need_the_user() {
        val s = FakeData.session(day)
        val near = s.copy(id = 99, startedAt = s.startedAt + 60_000)
        val file = ok(FakeData.stableJson(AppData(history = listOf(near))))
        val a = HistoryImport.merge(AppData(history = listOf(s)), CoachStore(), file)
        assertEquals(1, a.suspects.size); assertFalse(a.hasChanges)
        val b = HistoryImport.merge(AppData(history = listOf(s)), CoachStore(), file, includeSuspects = true)
        assertEquals(2, b.app.history.size)
        assertFalse(HistoryImport.merge(b.app, CoachStore(), file, true).hasChanges)
    }

    @Test fun duplicates_inside_the_file_are_merged() {
        val s = FakeData.session(day)
        val p = HistoryImport.merge(AppData(), CoachStore(), ok(FakeData.stableJson(AppData(history = listOf(s, s)))))
        assertEquals(1, p.app.history.size); assertEquals(1, p.sessions.duplicates)
    }

    @Test fun measures_and_diary_fill_only_empty_fields() {
        val d = day.toEpochDay()
        val local = AppData(bodyChecks = listOf(BodyCheck(d, null, mapOf("vita" to 80.0))))
        val store = CoachStore(diary = listOf(DiaryEntry(d, sleepHours = 7.0)))
        val file = CoachBackup.encode(AppData(bodyChecks = listOf(BodyCheck(d, 75.0, mapOf("vita" to 90.0, "petto" to 100.0)))),
            CoachStore(diary = listOf(DiaryEntry(d, sleepHours = 5.0, energy = 4))))
        val p = HistoryImport.merge(local, store, ok(file))
        assertEquals(BodyCheck(d, 75.0, mapOf("vita" to 80.0, "petto" to 100.0)), p.app.bodyChecks.single())
        val e = p.coach.diary.single()
        assertEquals(7.0, e.sleepHours!!, 0.0); assertEquals(4, e.energy); assertNull(e.stress); assertNull(e.mood)
    }

    @Test fun broken_files_are_refused() {
        val good = FakeData.stableJson()
        assertTrue(err("").contains("vuoto"))
        listOf("ciao", good.dropLast(50), "[1,2]", "{}", "null", "42", "{\"profile\":{}}", "{\"history\":{}}", "{\"history\":[]}", "{\"history\":[{\"x\":1}]}",
            "{\"history\":\"x\"}", "{\"history\":[],\"bodyWeight\":5}").forEach { assertTrue(it.take(20), HistoryImport.parse(it) is ParseResult.Error) }
        assertTrue(HistoryImport.parse("\uFEFF$good") is ParseResult.Ok)
    }

    @Test fun bad_rows_are_reported_and_good_ones_kept() {
        val s = Repository.json.encodeToString(Session.serializer(), FakeData.session(day))
        val bad = s.replace("\"weight\":80.0", "\"weight\":-5")
        val old = s.replace(Regex("\"startedAt\":\\d+"), "\"startedAt\":5")
        val r = ok("{\"history\":[$s,$bad,$old,{\"id\":1},7]}")
        assertEquals(1, r.sessions.size); assertEquals(4, r.rejected.size)
    }

    @Test fun unknown_exercise_is_kept_with_a_warning() {
        val r = ok(FakeData.stableJson(AppData(history = listOf(FakeData.session(day, ex = "inventato")))))
        assertEquals(1, r.sessions.size); assertEquals(1, r.warnings.size)
    }

    /** Storico ricostruito (numeri inventati): solo sedute, senza profilo, con una seduta di sole note. */
    @Test fun rebuilt_history_file_merges_once_and_old_import_refuses_it() {
        val t = """{"version":"storico-solo-unione","history":[
            {"id":1780912800000,"title":"Storico X1","startedAt":1780912800000,"endedAt":null,"phase":0,"meso":0,"week":1,"dayIndex":0,"notes":"periodo","feeling":3,
             "exercises":[{"slotKey":"storico:X1","exerciseId":"squat","repMin":4,"repMax":5,"rir":0,"restSec":0,"tempo":"","note":"","sets":[
               {"type":"WORK","weight":60.0,"reps":5,"rir":null,"done":true},{"type":"WORK","weight":60.0,"reps":4,"rir":null,"done":true}]}]},
            {"id":1781517600000,"title":"Storico X2","startedAt":1781517600000,"endedAt":null,"phase":0,"meso":0,"week":1,"dayIndex":0,"exercises":[],"notes":"10,20,30","feeling":3}],
            "bodyWeight":[],"bodyChecks":[]}"""
        val local = FakeData.app()
        val a = HistoryImport.merge(local, CoachStore(), ok(t))
        assertEquals(2, a.sessions.added); assertTrue(a.app.history.containsAll(local.history)); assertEquals(local.profile, a.app.profile)
        assertFalse(HistoryImport.merge(a.app, CoachStore(), ok(t)).hasChanges)
        assertEquals(540.0, Stats.volumeSeries(a.app.history, "squat").single().value, 0.0)
        assertEquals(60.0, Compare.previous(a.app.history, "squat", Long.MAX_VALUE)!!.sets.first().weight, 0.0)
        val again = CoachBackup.encode(a.app, CoachStore())
        assertFalse("anche dall'export futuro nessun doppione", HistoryImport.merge(a.app, CoachStore(), ok(again)).hasChanges)
        assertThrows("la vecchia importazione sostitutiva lo rifiuta", Exception::class.java) { Repository.json.decodeFromString(AppData.serializer(), t) }
    }

    // ---------------------------------------------------------------- copie

    @Test fun backup_round_trip_and_stable_compatibility() {
        val app = FakeData.app(); val c = CoachStore(diary = FakeData.diary())
        val t = CoachBackup.encode(app, c)
        assertEquals(app to c, CoachBackup.decode(t))
        assertEquals("la stabile legge gli allenamenti", app, Repository.json.decodeFromString(AppData.serializer(), t))
        assertNull(CoachBackup.decode("{}")); assertNull(CoachBackup.decode(t.dropLast(3))); assertNull(CoachBackup.decode(FakeData.stableJson()))
    }

    @Test fun atomic_write_failure_keeps_old_file() {
        val dir = File.createTempFile("kore", "").let { it.delete(); it.mkdirs(); it }
        val f = File(dir, "a.json"); SafeFile.writeAtomic(f, "uno")
        File(dir, "a.json.tmp").mkdirs()
        assertThrows(Exception::class.java) { SafeFile.writeAtomic(f, "due") }
        assertEquals("uno", f.readText())
        assertEquals("uno", SafeFile.quarantine(f)!!.readText())
        dir.deleteRecursively()
    }

    // ---------------------------------------------------------------- diario

    @Test fun missing_diary_fields_stay_null() {
        val t = CoachRepository.json.encodeToString(DiaryEntry.serializer(), DiaryEntry(1, energy = 3))
        assertTrue(t.contains("\"sleepHours\":null")); assertTrue(t.contains("\"trained\":null"))
        val e = CoachRepository.json.decodeFromString(DiaryEntry.serializer(), t)
        assertNull(e.sleepHours); assertNull(e.walkMinutes); assertNull(e.rir); assertNull(e.notes)
        assertNull(DiaryEntry(1, energy = 9, sleepHours = 40.0).sanitized().energy)
        assertFalse("riposo dichiarato non è un campo vuoto", DiaryEntry(1, trained = false).isEmpty)
    }

    // ---------------------------------------------------------------- settimane

    @Test fun links_need_enough_weeks_and_are_hypotheses() {
        val all = CoachInsights.links(CoachInsights.weeks(FakeData.history(), FakeData.diary()))
        val sleep = all.first { it.a == "Sonno" && it.b == "Prestazione" }
        assertEquals(LinkState.IPOTESI, sleep.state); assertTrue(sleep.rho!! > 0); assertTrue(sleep.sentence.contains("ipotesi"))
        assertEquals("recupero costante: nessun legame", LinkState.NON_DISTINGUIBILE, all.first { it.a == "Recupero" }.state)
        assertEquals("stress mai inserito", LinkState.POCHI_DATI, all.first { it.a == "Stress" }.state)
        assertTrue(CoachInsights.links(CoachInsights.weeks(FakeData.history(4), FakeData.diary(4))).all { it.state == LinkState.POCHI_DATI })
    }

    @Test fun week_averages_ignore_missing_days() {
        val mon = LocalDate.of(2026, 3, 9)
        fun e(i: Long, s: Double?) = DiaryEntry(mon.plusDays(i).toEpochDay(), sleepHours = s, energy = 3)
        val w = CoachInsights.weeks(emptyList(), listOf(e(0, 6.0), e(1, 8.0), e(2, null), e(3, 7.0))).single()
        assertEquals(7.0, w.sleep!!, 1e-9); assertEquals(4, w.diaryDays); assertNull(w.stress); assertNull(w.performance)
        assertNull(CoachInsights.weeks(emptyList(), listOf(e(0, 6.0), e(1, 8.0))).single().sleep)
    }

    @Test fun deload_weeks_do_not_count_as_performance() {
        val mon = LocalDate.of(2026, 3, 9)
        val w = CoachInsights.weeks(listOf(FakeData.session(mon), FakeData.session(mon.plusWeeks(1), 60.0, week = 6)), emptyList())
        assertNull(w[1].performance)
    }

    @Test fun spearman_known_values() {
        assertEquals(1.0, CoachInsights.spearman(listOf(1.0, 2.0, 3.0), listOf(2.0, 4.0, 9.0))!!, 1e-9)
        assertEquals(-1.0, CoachInsights.spearman(listOf(1.0, 2.0, 3.0), listOf(9.0, 4.0, 2.0))!!, 1e-9)
        assertNull(CoachInsights.spearman(listOf(1.0, 1.0), listOf(1.0, 2.0)))
    }

    // ---------------------------------------------------------------- suggerimenti

    @Test fun suggestions_only_propose() {
        val app = FakeData.app()
        val before = app.copy()
        assertNull(CoachAdvisor.suggest(app, null).oneOff)
        assertNull(CoachAdvisor.suggest(app, DiaryEntry(1, energy = 1)).oneOff)
        assertNull(CoachAdvisor.suggest(app, DiaryEntry(1, energy = 4, sleepHours = 8.0)).oneOff)
        val s = CoachAdvisor.suggest(app, DiaryEntry(1, energy = 1, sleepHours = 4.5))
        assertNotNull(s.oneOff); assertEquals(before, app)
        val p0 = Program.plan(app); val p1 = Program.plan(app.copy(oneOff = s.oneOff))
        p0.items.zip(p1.items).forEach { (a, b) ->
            assertTrue(b.rx.sets <= a.rx.sets); assertTrue((b.suggestedKg ?: 0.0) <= (a.suggestedKg ?: 0.0)); assertTrue(b.rx.sets >= minOf(2, a.rx.sets))
        }
        assertTrue(p1.items.first().suggestedKg!! < p0.items.first().suggestedKg!!)
        assertEquals("solo quel giorno", Program.plan(app, 1), Program.plan(app.copy(oneOff = s.oneOff), 1))
    }

    @Test fun one_low_signal_only_lengthens_rest_and_deload_is_untouched() {
        val app = FakeData.app()
        val s = CoachAdvisor.suggest(app, DiaryEntry(1, energy = 2, sleepHours = 8.0))
        val p0 = Program.plan(app); val p1 = Program.plan(app.copy(oneOff = s.oneOff))
        assertEquals(p0.items.map { it.rx.sets to it.suggestedKg }, p1.items.map { it.rx.sets to it.suggestedKg })
        assertEquals(p0.items.first().rx.restSec + 30, p1.items.first().rx.restSec)
        assertNull(CoachAdvisor.suggest(app.copy(program = ProgramState(week = 6)), DiaryEntry(1, energy = 1, stress = 5)).oneOff)
    }
}
