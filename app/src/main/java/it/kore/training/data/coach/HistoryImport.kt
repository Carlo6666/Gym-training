package it.kore.training.data.coach

import it.kore.training.data.AppData
import it.kore.training.data.BodyCheck
import it.kore.training.data.BodyWeightEntry
import it.kore.training.data.DayCustom
import it.kore.training.data.Exercises
import it.kore.training.data.Profile
import it.kore.training.data.ProgramState
import it.kore.training.data.Session
import it.kore.training.data.Stats
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs

/** Contenuto di un file letto e controllato, non ancora confrontato con i dati del telefono. */
data class ParsedImport(
    val sessions: List<Session>,
    val bodyWeight: List<BodyWeightEntry>,
    val bodyChecks: List<BodyCheck>,
    val diary: List<DiaryEntry>,
    val profile: Profile?,
    val program: ProgramState?,
    val swaps: Map<String, String>,
    val custom: Map<String, DayCustom>,
    /** Righe del file scartate, con il motivo. */
    val rejected: List<String>,
    val warnings: List<String>
)

sealed interface ParseResult {
    data class Ok(val data: ParsedImport) : ParseResult
    data class Error(val message: String) : ParseResult
}

data class SectionCount(val added: Int = 0, val completed: Int = 0, val duplicates: Int = 0, val conflicts: Int = 0)

/** Risultato del confronto: cosa succederebbe confermando. Calcolarlo non modifica nulla. */
data class MergePlan(
    val app: AppData,
    val coach: CoachStore,
    val sessions: SectionCount,
    val weights: SectionCount,
    val checks: SectionCount,
    val diary: SectionCount,
    /** Sedute quasi uguali ad altre già presenti: escluse finché l'utente non le include. */
    val suspects: List<Session>,
    val oneRmAdded: Int,
    val adoptsProfile: Boolean,
    val conflicts: List<String>,
    val firstDay: Long?,
    val lastDay: Long?,
    val hasChanges: Boolean
)

object HistoryImport {

    const val MAX_CHARS = 40_000_000
    private const val MIN_TIME = 946_684_800_000L // 1/1/2000
    private const val DAY_MS = 86_400_000L
    private const val SUSPECT_WINDOW_MS = 10 * 60_000L

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ------------------------------------------------------------------ lettura

    fun parse(raw: String, now: Long = System.currentTimeMillis()): ParseResult {
        val text = raw.removePrefix("\uFEFF")
        if (text.isBlank()) return ParseResult.Error("Il file è vuoto.")
        if (text.length > MAX_CHARS) return ParseResult.Error("Il file è troppo grande per essere uno storico di KORE.")
        val root = try {
            json.parseToJsonElement(text)
        } catch (e: Exception) {
            return ParseResult.Error("Il file non è un JSON leggibile: potrebbe essere incompleto o danneggiato.")
        } catch (e: StackOverflowError) {
            return ParseResult.Error("Il file ha una struttura non valida.")
        }
        val obj = root as? JsonObject ?: return ParseResult.Error("Il file non è un backup di KORE.")
        val coach = obj["coach"] as? JsonObject
        val known = listOf("history", "bodyWeight", "bodyChecks").any { obj[it] is JsonArray } || coach?.get("diary") is JsonArray
        if (!known) return ParseResult.Error("Nel file non c'è uno storico di KORE (sedute, pesi, misure o diario).")
        for (k in listOf("history", "bodyWeight", "bodyChecks")) {
            val v = obj[k]
            if (v != null && v !is JsonNull && v !is JsonArray) return ParseResult.Error("La sezione \"$k\" del file non è valida.")
        }

        val rejected = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val maxTime = now + DAY_MS
        val maxDay = maxTime / DAY_MS + 1

        val sessions = list(obj["history"], Session.serializer(), "Seduta", rejected) { checkSession(it, maxTime) }
        val weights = list(obj["bodyWeight"], BodyWeightEntry.serializer(), "Pesata", rejected) {
            if (it.kg.isFinite() && it.kg > 0 && it.kg < 500 && validDay(it.epochDay, maxDay)) null else "valore o data non validi"
        }
        val checks = list(obj["bodyChecks"], BodyCheck.serializer(), "Misura", rejected) {
            if (validDay(it.epochDay, maxDay)) null else "data non valida"
        }
        val diary = list(coach?.get("diary"), DiaryEntry.serializer(), "Diario", rejected) {
            if (validDay(it.epochDay, maxDay)) null else "data non valida"
        }.map { it.sanitized() }.filter { !it.isEmpty }

        val unknown = sessions.flatMap { it.exercises }.map { it.exerciseId }.filter { Exercises.find(it) == null }.toSet()
        if (unknown.isNotEmpty()) warnings += "Esercizi non presenti nella libreria (${unknown.size}): i dati vengono conservati, ma non entrano nei grafici."
        if (obj["active"] is JsonObject) warnings += "Nel file c'è una seduta ancora in corso: non viene importata."

        fun <T> opt(key: String, s: KSerializer<T>, label: String): T? {
            val e = obj[key]?.takeIf { it !is JsonNull } ?: return null
            return try { json.decodeFromJsonElement(s, e) } catch (x: Exception) { warnings += "$label nel file non leggibile: ignorato."; null }
        }
        val profile = opt("profile", Profile.serializer(), "Profilo")
        val program = opt("program", ProgramState.serializer(), "Programma")?.takeIf { it.phase in 0..2 && it.meso in 0..2 && it.week in 1..6 && it.dayIndex >= 0 }
        val swaps = opt("swaps", MapSerializer(String.serializer(), String.serializer()), "Elenco sostituzioni") ?: emptyMap()
        val custom = opt("custom", MapSerializer(String.serializer(), DayCustom.serializer()), "Schede personalizzate") ?: emptyMap()

        if (sessions.isEmpty() && weights.isEmpty() && checks.isEmpty() && diary.isEmpty()) {
            return ParseResult.Error(
                if (rejected.isEmpty()) "Il file non contiene sedute, pesi, misure o diario da importare."
                else "Nessun dato del file è utilizzabile. Primo problema: ${rejected.first()}"
            )
        }
        return ParseResult.Ok(ParsedImport(sessions, weights, checks, diary, profile, program, swaps, custom, rejected, warnings))
    }

    private fun validDay(d: Long, maxDay: Long) = d in (MIN_TIME / DAY_MS)..maxDay

    private fun checkSession(s: Session, maxTime: Long): String? = when {
        s.startedAt < MIN_TIME || s.startedAt > maxTime -> "data non valida"
        s.endedAt != null && s.endedAt < s.startedAt -> "la fine precede l'inizio"
        s.exercises.any { e -> e.sets.any { !it.weight.isFinite() || it.weight < 0 || it.weight > 2000 || it.reps < 0 || it.reps > 1000 ||
            it.drops.any { d -> !d.weight.isFinite() || d.weight < 0 || d.weight > 2000 || d.reps !in 0..1000 } } } ->
            "carico o ripetizioni non validi"
        else -> null
    }

    private fun <T> list(e: JsonElement?, s: KSerializer<T>, label: String, rejected: MutableList<String>, check: (T) -> String?): List<T> {
        val a = e as? JsonArray ?: return emptyList()
        return a.mapIndexedNotNull { i, x ->
            val v = try { json.decodeFromJsonElement(s, x) } catch (_: Exception) { rejected += "$label ${i + 1}: campi mancanti o non validi"; return@mapIndexedNotNull null }
            val why = check(v)
            if (why != null) { rejected += "$label ${i + 1}: $why"; null } else v
        }
    }

    // ------------------------------------------------------------------ confronto

    /** Le serie davvero fatte: due sedute con lo stesso lavoro nello stesso momento sono la stessa seduta. */
    private fun work(s: Session): String = s.exercises.joinToString("|") { e ->
        e.exerciseId + ":" + e.sets.filter { it.done }.joinToString(",") { "${it.type.name}/${it.weight}/${it.reps}" + it.drops.joinToString("") { d -> "+${d.weight}/${d.reps}" } }
    }

    private fun hasWork(s: Session) = s.exercises.any { e -> e.sets.any { it.done } }

    /**
     * Unione non distruttiva: quello che c'è sul telefono non viene mai tolto né cambiato.
     * Si aggiungono le voci nuove e si completano solo i campi vuoti.
     */
    fun merge(app: AppData, coach: CoachStore, inp: ParsedImport, includeSuspects: Boolean = false): MergePlan {
        val conflicts = mutableListOf<String>()

        // --- sedute
        val history = app.history.toMutableList()
        val ids = history.map { it.id }.toMutableSet()
        val byStart = history.groupBy { it.startedAt }.mapValues { it.value.toMutableList() }.toMutableMap()
        val byWork = history.filter { hasWork(it) }.groupBy { work(it) }.mapValues { it.value.toMutableList() }.toMutableMap()
        val suspects = mutableListOf<Session>()
        val addedSessions = mutableListOf<Session>()
        var dup = 0
        var conf = 0
        for (s in inp.sessions) {
            val same = byStart[s.startedAt]?.firstOrNull()
            if (same != null) {
                if (same.copy(id = 0, title = "") == s.copy(id = 0, title = "")) dup++
                else {
                    conf++
                    conflicts += "Seduta del ${dayLabel(Stats.day(s.startedAt).toEpochDay())} (${s.title}): diversa da quella sul telefono, che resta invariata"
                }
                continue
            }
            val w = work(s)
            val near = hasWork(s) && byWork[w]?.any { abs(it.startedAt - s.startedAt) <= SUSPECT_WINDOW_MS } == true
            if (near) {
                suspects += s
                if (!includeSuspects) continue
            }
            // stesso id ma seduta diversa: si tiene, con un id libero ricavato dalla data (stabile se si reimporta)
            var id = s.id
            if (id in ids) { id = s.startedAt; while (id in ids) id++ }
            val add = if (id == s.id) s else s.copy(id = id)
            ids += id
            history += add
            addedSessions += add
            byStart.getOrPut(s.startedAt) { mutableListOf() } += add
            if (hasWork(add)) byWork.getOrPut(w) { mutableListOf() } += add
        }

        // --- pesate
        val weights = app.bodyWeight.associateBy { it.epochDay }.toMutableMap()
        var wc = SectionCount()
        for (b in inp.bodyWeight) {
            val cur = weights[b.epochDay]
            wc = when {
                cur == null -> { weights[b.epochDay] = b; wc.copy(added = wc.added + 1) }
                abs(cur.kg - b.kg) < 0.005 -> wc.copy(duplicates = wc.duplicates + 1)
                else -> {
                    conflicts += "Peso del ${dayLabel(b.epochDay)}: resta quello sul telefono"
                    wc.copy(conflicts = wc.conflicts + 1)
                }
            }
        }

        // --- misure
        val checks = app.bodyChecks.associateBy { it.epochDay }.toMutableMap()
        var cc = SectionCount()
        for (b in inp.bodyChecks) {
            val cur = checks[b.epochDay]
            if (cur == null) { checks[b.epochDay] = b; cc = cc.copy(added = cc.added + 1); continue }
            val m = cur.copy(weightKg = cur.weightKg ?: b.weightKg, circ = b.circ + cur.circ, skin = b.skin + cur.skin)
            val differs = (cur.weightKg != null && b.weightKg != null && cur.weightKg != b.weightKg) ||
                b.circ.any { (k, v) -> cur.circ[k]?.let { it != v } == true } || b.skin.any { (k, v) -> cur.skin[k]?.let { it != v } == true }
            if (differs) conflicts += "Misure del ${dayLabel(b.epochDay)}: restano i valori sul telefono"
            checks[b.epochDay] = m
            cc = when {
                m != cur -> cc.copy(completed = cc.completed + 1, conflicts = cc.conflicts + if (differs) 1 else 0)
                differs -> cc.copy(conflicts = cc.conflicts + 1)
                else -> cc.copy(duplicates = cc.duplicates + 1)
            }
        }

        // --- diario
        val diary = coach.diary.associateBy { it.epochDay }.toMutableMap()
        var dc = SectionCount()
        for (b in inp.diary) {
            val cur = diary[b.epochDay]
            if (cur == null) { diary[b.epochDay] = b; dc = dc.copy(added = dc.added + 1); continue }
            val m = cur.copy(
                sleepHours = cur.sleepHours ?: b.sleepHours, energy = cur.energy ?: b.energy, stress = cur.stress ?: b.stress,
                mood = cur.mood ?: b.mood, walkMinutes = cur.walkMinutes ?: b.walkMinutes, trained = cur.trained ?: b.trained,
                rir = cur.rir ?: b.rir, recovery = cur.recovery ?: b.recovery, notes = cur.notes ?: b.notes
            )
            fun <T> d(x: T?, y: T?) = x != null && y != null && x != y
            val differs = d(cur.sleepHours, b.sleepHours) || d(cur.energy, b.energy) || d(cur.stress, b.stress) || d(cur.mood, b.mood) ||
                d(cur.walkMinutes, b.walkMinutes) || d(cur.trained, b.trained) || d(cur.rir, b.rir) || d(cur.recovery, b.recovery) || d(cur.notes, b.notes)
            if (differs) conflicts += "Diario del ${dayLabel(b.epochDay)}: restano i valori sul telefono"
            diary[b.epochDay] = m
            dc = when {
                m != cur -> dc.copy(completed = dc.completed + 1, conflicts = dc.conflicts + if (differs) 1 else 0)
                differs -> dc.copy(conflicts = dc.conflicts + 1)
                else -> dc.copy(duplicates = dc.duplicates + 1)
            }
        }

        // --- profilo: si prende dal file solo se sul telefono non è mai stato compilato
        val adopt = !app.profile.onboarded && inp.profile?.onboarded == true
        val fileRm = inp.profile?.oneRm?.filterValues { it.isFinite() && it > 0 } ?: emptyMap()
        val newRm = fileRm.filterKeys { it !in app.profile.oneRm }
        val profile = if (adopt) inp.profile!!.copy(oneRm = fileRm + app.profile.oneRm)
        else app.profile.copy(oneRm = app.profile.oneRm + newRm)

        val mergedApp = app.copy(
            profile = profile,
            program = if (adopt) inp.program ?: app.program else app.program,
            swaps = if (adopt) inp.swaps + app.swaps else app.swaps,
            custom = if (adopt) inp.custom + app.custom else app.custom,
            history = if (addedSessions.isEmpty()) app.history else history.sortedBy { it.startedAt },
            bodyWeight = if (wc.added == 0) app.bodyWeight else weights.values.sortedBy { it.epochDay },
            bodyChecks = if (cc.added + cc.completed == 0) app.bodyChecks else checks.values.sortedBy { it.epochDay }
        )
        val mergedCoach = if (dc.added + dc.completed == 0) coach else coach.copy(diary = diary.values.sortedBy { it.epochDay })
        val days = inp.sessions.map { Stats.day(it.startedAt).toEpochDay() }
        return MergePlan(
            app = mergedApp, coach = mergedCoach,
            sessions = SectionCount(added = addedSessions.size, duplicates = dup, conflicts = conf),
            weights = wc, checks = cc, diary = dc,
            suspects = suspects, oneRmAdded = if (adopt) 0 else newRm.size, adoptsProfile = adopt,
            conflicts = conflicts, firstDay = days.minOrNull(), lastDay = days.maxOrNull(),
            hasChanges = mergedApp != app || mergedCoach != coach
        )
    }

    private val fmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
    fun dayLabel(epochDay: Long): String = java.time.LocalDate.ofEpochDay(epochDay).format(fmt)
}
