package it.kore.training.data.coach

import it.kore.training.data.Exercises
import it.kore.training.data.Program
import it.kore.training.data.Session
import it.kore.training.data.Stats
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Dati di una settimana (da lunedì). Le medie sono null se i giorni compilati sono meno di [CoachInsights.MIN_DAYS]. */
data class WeekFacts(
    val start: LocalDate,
    val sessions: Int,
    val sets: Int,
    val tonnage: Double,
    /** Variazione % del massimale stimato rispetto alle ultime 3 settimane dello stesso esercizio. */
    val performance: Double?,
    val diaryDays: Int,
    val sleep: Double?,
    val energy: Double?,
    val stress: Double?,
    val mood: Double?,
    val recovery: Double?,
    val rir: Double?,
    val walkMinutes: Double?
)

enum class LinkState { POCHI_DATI, NON_DISTINGUIBILE, IPOTESI }

data class WeekLink(val a: String, val b: String, val weeks: Int, val rho: Double?, val p: Double?, val state: LinkState) {
    val sentence: String
        get() = when (state) {
            LinkState.POCHI_DATI -> "Servono almeno ${CoachInsights.MIN_WEEKS} settimane con entrambi i dati: ora sono $weeks."
            LinkState.NON_DISTINGUIBILE -> "Nessun legame distinguibile dal caso in $weeks settimane."
            LinkState.IPOTESI -> "In $weeks settimane, con più ${a.lowercase()} hai avuto ${if (rho!! > 0) "più" else "meno"} ${b.lowercase()}. È un'ipotesi: non dimostra che uno causi l'altro."
        }
}

object CoachInsights {
    const val MIN_DAYS = 3
    const val MIN_WEEKS = 6
    private const val MAX_P = 0.05

    fun weeks(history: List<Session>, diary: List<DiaryEntry>): List<WeekFacts> {
        val s = history.groupBy { Stats.weekStart(Stats.day(it.startedAt)) }
        val d = diary.filter { !it.isEmpty }.groupBy { Stats.weekStart(LocalDate.ofEpochDay(it.epochDay)) }
        val perf = performance(history)
        return (s.keys + d.keys).sorted().map { w ->
            val ss = s[w].orEmpty()
            val dd = d[w].orEmpty()
            fun avg(f: (DiaryEntry) -> Double?): Double? = dd.mapNotNull(f).takeIf { it.size >= MIN_DAYS }?.average()
            WeekFacts(
                w, ss.size, ss.sumOf { Stats.setCount(it) }, ss.sumOf { Stats.volume(it) }, perf[w], dd.size,
                avg { it.sleepHours }, avg { it.energy?.toDouble() }, avg { it.stress?.toDouble() }, avg { it.mood?.toDouble() },
                avg { it.recovery?.toDouble() },
                // il RIR riguarda solo i giorni di allenamento: basta un valore
                dd.mapNotNull { it.rir }.takeIf { it.isNotEmpty() }?.average(),
                avg { it.walkMinutes?.toDouble() }
            )
        }
    }

    /** Le settimane di scarico non contano: lì i carichi scendono per programma. */
    private fun performance(history: List<Session>): Map<LocalDate, Double> {
        val best = mutableMapOf<String, java.util.TreeMap<LocalDate, Double>>()
        history.filter { it.week < Program.WEEKS_PER_MESO }.forEach { s ->
            val w = Stats.weekStart(Stats.day(s.startedAt))
            s.exercises.forEach { e ->
                val v = Stats.bestE1rm(e)
                if (v > 0 && Exercises.find(e.exerciseId) != null) best.getOrPut(e.exerciseId) { java.util.TreeMap() }.merge(w, v) { x, y -> maxOf(x, y) }
            }
        }
        val out = mutableMapOf<LocalDate, MutableList<Double>>()
        best.values.forEach { m ->
            val l = m.entries.toList()
            for (i in 1 until l.size) {
                val base = l.subList(maxOf(0, i - 3), i).map { it.value }.average()
                out.getOrPut(l[i].key) { mutableListOf() } += (l[i].value - base) / base * 100
            }
        }
        return out.mapValues { it.value.average() }
    }

    fun links(weeks: List<WeekFacts>): List<WeekLink> {
        // la settimana in corso è incompleta: la si guarda nella tabella, non nelle correlazioni
        val current = Stats.weekStart(LocalDate.now())
        val w = weeks.filter { it.start.isBefore(current) }
        val pairs: List<Triple<String, String, Pair<(WeekFacts) -> Double?, (WeekFacts) -> Double?>>> = listOf(
            Triple("Sonno", "Prestazione", Pair({ x -> x.sleep }, { x -> x.performance })),
            Triple("Recupero", "Prestazione", Pair({ x -> x.recovery }, { x -> x.performance })),
            Triple("Stress", "Prestazione", Pair({ x -> x.stress }, { x -> x.performance })),
            Triple("Energia", "Prestazione", Pair({ x -> x.energy }, { x -> x.performance })),
            Triple("Camminata", "Recupero", Pair({ x -> x.walkMinutes }, { x -> x.recovery })),
            Triple("Serie allenanti", "Recupero", Pair({ x -> x.sets.toDouble() }, { x -> x.recovery })),
            Triple("Sonno", "Recupero", Pair({ x -> x.sleep }, { x -> x.recovery }))
        )
        return pairs.map { (a, b, f) ->
            val xy = w.mapNotNull { k -> f.first(k)?.let { x -> f.second(k)?.let { y -> x to y } } }
            link(a, b, xy.map { it.first }, xy.map { it.second })
        }
    }

    fun link(a: String, b: String, x: List<Double>, y: List<Double>): WeekLink {
        if (x.size < MIN_WEEKS) return WeekLink(a, b, x.size, null, null, LinkState.POCHI_DATI)
        val rho = spearman(x, y) ?: return WeekLink(a, b, x.size, null, null, LinkState.NON_DISTINGUIBILE)
        val p = permutationP(x, y, rho)
        return WeekLink(a, b, x.size, rho, p, if (p < MAX_P) LinkState.IPOTESI else LinkState.NON_DISTINGUIBILE)
    }

    private fun ranks(v: List<Double>): List<Double> {
        val idx = v.indices.sortedBy { v[it] }
        val r = DoubleArray(v.size)
        var i = 0
        while (i < idx.size) {
            var j = i
            while (j + 1 < idx.size && v[idx[j + 1]] == v[idx[i]]) j++
            for (k in i..j) r[idx[k]] = (i + j) / 2.0 + 1
            i = j + 1
        }
        return r.toList()
    }

    private fun pearson(x: List<Double>, y: List<Double>): Double? {
        val mx = x.average(); val my = y.average()
        var n = 0.0; var dx = 0.0; var dy = 0.0
        x.indices.forEach { n += (x[it] - mx) * (y[it] - my); dx += (x[it] - mx) * (x[it] - mx); dy += (y[it] - my) * (y[it] - my) }
        return if (dx <= 1e-12 || dy <= 1e-12) null else n / sqrt(dx * dy)
    }

    fun spearman(x: List<Double>, y: List<Double>): Double? = pearson(ranks(x), ranks(y))

    /** Quanto spesso il solo caso darebbe un legame almeno così forte (seme fisso: stesso dato, stesso risultato). */
    private fun permutationP(x: List<Double>, y: List<Double>, rho: Double, n: Int = 4000): Double {
        val rx = ranks(x); val ry = ranks(y).toMutableList(); val rnd = Random(20261223)
        var hit = 0
        repeat(n) { ry.shuffle(rnd); if (abs(pearson(rx, ry) ?: 0.0) >= abs(rho) - 1e-9) hit++ }
        return (hit + 1.0) / (n + 1)
    }
}
