package it.kore.training.data.coach

import it.kore.training.FakeData
import it.kore.training.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Numeri inventati e calcolati a mano. */
class CompareTest {
    private val d0 = LocalDate.of(2026, 3, 2)
    private fun w(kg: Double, r: Int, rir: Int? = 2, drops: List<DropLog> = emptyList(), at: Long? = null) = SetLog(SetType.WORK, kg, r, rir, true, at, drops)
    private fun s(week: Long, vararg sets: SetLog, ex: String = "panca_piana", min: Int = 6, max: Int = 8, meso: Int = 2, tech: Technique = Technique.NESSUNA): Session {
        val b = FakeData.session(d0.plusWeeks(week), ex = ex, week = meso)
        return b.copy(exercises = listOf(b.exercises[0].copy(repMin = min, repMax = max, technique = tech, sets = listOf(SetLog(SetType.WARMUP, 200.0, 20, null, true)) + sets)))
    }
    private fun c(a: Session, b: Session, ex: String = "panca_piana") = Compare.forSession(listOf(a, b), b, ex)

    @Test fun formula_and_warmup_excluded() {
        val r = c(s(0, w(80.0, 6), w(80.0, 6)), s(1, w(80.0, 8), w(80.0, 7), w(80.0, 6)))
        assertEquals(960.0, r.volume.before!!, 0.0); assertEquals(1680.0, r.volume.now!!, 0.0)
        assertEquals(75.0, r.volume.pct!!, 1e-9)
        assertEquals("il riscaldamento da 200 kg non conta", 0.0, r.topLoad.pct!!, 0.0)
        assertEquals("prime 2 serie: 15 contro 12", 25.0, r.reps.pct!!, 1e-9); assertEquals(2, r.repsSets)
        assertEquals(Verdict.PROGRESSO, r.verdict); assertFalse(r.reason.lowercase().contains("forza"))
        assertTrue(r.notes.any { it.contains("3 contro 2") })
    }

    @Test fun negative_and_stable() {
        val down = c(s(0, w(100.0, 8)), s(1, w(90.0, 8)))
        assertEquals(-10.0, down.topLoad.pct!!, 1e-9); assertEquals(-10.0, down.volume.pct!!, 1e-9)
        assertNull("nessun carico in comune", down.reps.pct); assertEquals(Verdict.REGRESSIONE, down.verdict)
        assertEquals(Verdict.STABILE, c(s(0, w(80.0, 8)), s(1, w(80.0, 8))).verdict)
        assertEquals("segnali opposti", Verdict.STABILE, c(s(0, w(80.0, 8), w(90.0, 6)), s(1, w(80.0, 6), w(100.0, 6))).verdict)
    }

    @Test fun volume_alone_never_means_progress() {
        val r = c(s(0, w(80.0, 8)), s(1, w(80.0, 8), w(80.0, 8), w(80.0, 8)))
        assertEquals(200.0, r.volume.pct!!, 1e-9); assertEquals(Verdict.STABILE, r.verdict)
    }

    @Test fun missing_or_zero_previous_is_nd() {
        val one = s(1, w(80.0, 8))
        val r = Compare.forSession(listOf(one), one, "panca_piana")
        assertEquals(Verdict.ND, r.verdict); assertEquals("N/D", Compare.pct(r.volume.pct))
        assertNull(Delta(5.0, 0.0).pct); assertNull(Delta(5.0, null).pct); assertNull(Delta(null, 5.0).pct)
        val body = c(s(0, w(0.0, 8), ex = "trazioni"), s(1, w(0.0, 10), ex = "trazioni"), "trazioni")
        assertNull(body.volume.pct); assertNull(body.topLoad.pct); assertEquals(25.0, body.reps.pct!!, 1e-9); assertEquals(Verdict.PROGRESSO, body.verdict)
    }

    @Test fun incompatible_are_excluded() {
        assertEquals(Verdict.ND, c(s(0, w(80.0, 8)), s(1, w(60.0, 8), meso = 6)).verdict)
        assertNull(c(s(0, w(80.0, 8)), s(1, w(60.0, 8), meso = 6)).volume.pct)
        assertNull("carico non scritto", c(s(0, w(0.0, 8)), s(1, w(60.0, 8))).volume.pct)
        assertNull("attrezzo diverso", Compare.forSession(listOf(s(0, w(30.0, 8), ex = "panca_piana_man"), s(1, w(80.0, 8))), s(1, w(80.0, 8)), "panca_piana").previous)
        val range = c(s(0, w(80.0, 6), min = 6, max = 6), s(1, w(90.0, 4), min = 4, max = 4))
        assertEquals(12.5, range.topLoad.pct!!, 1e-9); assertEquals("fasce diverse", Verdict.ND, range.verdict)
    }

    @Test fun previous_is_the_last_one_really_done() {
        val a = s(0, w(70.0, 8)); val skipped = s(1, SetLog(SetType.WORK, 80.0, 8, 2, false)); val now = s(2, w(75.0, 8)); val later = s(3, w(99.0, 8))
        val p = Compare.previous(listOf(later, skipped, a, now), "panca_piana", now.startedAt)!!
        assertEquals(a.startedAt, p.startedAt); assertEquals(1, p.sets.size)
    }

    @Test fun stripping_counts_in_volume_and_is_kept() {
        val r = c(s(0, w(50.0, 10)), s(1, w(50.0, 10, drops = listOf(DropLog(40.0, 5), DropLog(30.0, 5)))))
        assertEquals(850.0, r.volume.now!!, 0.0); assertEquals(70.0, r.volume.pct!!, 1e-9); assertEquals(0.0, r.reps.pct!!, 0.0)
        val app = AppData(history = listOf(s(1, w(50.0, 10, drops = listOf(DropLog(40.0, 5)), at = 9L))))
        val back = Repository.json.decodeFromString(AppData.serializer(), Repository.json.encodeToString(AppData.serializer(), app))
        assertEquals(app, back)
        val old = "{\"type\":\"WORK\",\"weight\":50.0,\"reps\":10,\"rir\":null,\"done\":true}"
        assertEquals("i vecchi backup si leggono", SetLog(SetType.WORK, 50.0, 10, null, true), Repository.json.decodeFromString(SetLog.serializer(), old))
    }

    @Test fun intervals_and_live() {
        assertEquals(listOf(null, 200L, null), Compare.intervals(listOf(w(1.0, 1, at = 1_000), w(1.0, 1, at = 201_000), w(1.0, 1))))
        val prev = Compare.performed(s(0, w(80.0, 6), w(80.0, 5)), "panca_piana")
        val e = s(1, w(80.0, 7), SetLog(SetType.WORK, 80.0, 6, 2, false)).exercises[0]
        val l = Compare.live(e, prev)
        assertEquals(1, l.done); assertEquals(560.0, l.volumeNow, 0.0); assertEquals(480.0, l.volumeBefore!!, 0.0)
        assertNull(Compare.live(e, null).volumeBefore)
    }

    @Test fun rir_difference_is_declared() {
        assertTrue(c(s(0, w(80.0, 8, 3)), s(1, w(80.0, 9, 0))).notes.any { it.contains("RIR") })
    }

    private fun next(a: Session, b: Session, diary: DiaryEntry? = null, ex: String = "panca_piana") = Compare.next(AppData(history = listOf(a, b)), b, c(a, b, ex), diary)!!

    @Test fun next_goal_is_realistic() {
        val a = s(0, w(80.0, 7), w(80.0, 7))
        next(a, s(1, w(80.0, 8), w(80.0, 8))).goal!!.let { assertEquals(82.5, it.kg, 0.0); assertEquals(6, it.reps) }
        next(a, s(1, w(80.0, 8), w(80.0, 7))).goal!!.let { assertEquals(80.0, it.kg, 0.0); assertEquals(8, it.reps) }
        next(a, s(1, w(80.0, 8, 0), w(80.0, 8, 0))).goal!!.let { assertEquals("RIR sotto il previsto: nessun aumento", 80.0, it.kg, 0.0); assertEquals(8, it.reps) }
        next(a, s(1, w(80.0, 5), w(80.0, 5))).goal!!.let { assertEquals("dopo un calo si ripete", 5, it.reps) }
        next(a, s(1, w(80.0, 8), w(80.0, 8)), DiaryEntry(1, sleepHours = 4.0, recovery = 1)).goal!!.let { assertEquals(80.0, it.kg, 0.0); assertEquals(8, it.reps) }
        val l = "alzate_laterali"
        next(s(0, w(10.0, 8), ex = l), s(1, w(10.0, 8), ex = l), ex = l).goal!!.let { assertEquals("2 kg su 10 sono troppi", 10.0, it.kg, 0.0); assertEquals(9, it.reps) }
        assertNull("poi viene lo scarico", next(a, s(1, w(80.0, 8), meso = 5)).goal)
    }

    @Test fun goal_expires_after_the_next_session() {
        val b = s(1, w(80.0, 8)); val g = ExerciseGoal("panca_piana", b.startedAt + 1, 82.5, 6, "x"); val st = CoachStore(goals = listOf(g))
        assertEquals(g, Compare.activeGoal(st, listOf(b), "panca_piana")); assertNull(Compare.activeGoal(st, listOf(b, s(2, w(82.5, 6))), "panca_piana"))
    }

    @Test fun percent_text() {
        assertEquals("+12,5%", Compare.pct(12.5)); assertEquals("-3,3%", Compare.pct(-3.333)); assertEquals("0,0%", Compare.pct(-0.001)); assertEquals("N/D", Compare.pct(null))
    }
}
