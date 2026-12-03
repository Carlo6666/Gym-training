package it.kore.training.voice

import it.kore.training.data.Equipment
import it.kore.training.data.Exercise
import it.kore.training.data.Exercises
import java.text.Normalizer

/** Una serie capita dalla voce. [weight] null = lascia il carico che c'è già. */
data class SpokenSet(val weight: Double?, val reps: Int, val rir: Int? = null)

/** Cosa ha chiesto l'utente a voce. */
sealed class VoiceCommand {
    /** "Fatto" sulla serie corrente, con eventuali kg/ripetizioni effettivi ("fatto, 8 con 100"). */
    data class Done(val weight: Double? = null, val reps: Int? = null) : VoiceCommand()

    /**
     * Dettatura: esercizio (se nominato), serie con kg e ripetizioni. [done] = l'utente dice di averle già fatte
     * ("fatto panca piana..."). [weight] = solo un carico senza ripetizioni ("metti 100 chili").
     */
    data class Log(
        val exerciseId: String?,
        val sets: List<SpokenSet>,
        val done: Boolean,
        val weight: Double? = null
    ) : VoiceCommand()

    object Repeat : VoiceCommand()
    object SkipRest : VoiceCommand()
    object RestLeft : VoiceCommand()
    object NextExercise : VoiceCommand()
    object AddSet : VoiceCommand()
    object Undo : VoiceCommand()
    object Help : VoiceCommand()
    object Finish : VoiceCommand()
    object Stop : VoiceCommand()
    data class Unknown(val text: String) : VoiceCommand()
}

/**
 * Trasforma una frase in italiano in un comando per l'allenamento. Funziona solo sul testo, senza rete.
 *
 * Esempio: "fatto panca piana, 100 kg bilanciere, 6 ripetizioni, poi 4, poi 3, poi 2 con 110"
 * → Panca piana bilanciere: 100×6, 100×4, 100×3, 110×2 (fatte).
 * Il carico detto vale anche per le serie successive finché non ne dici un altro.
 */
object VoiceParser {

    private val KG = setOf("kg", "k", "chili", "chilo", "kili", "kilo", "chilogrammi", "chilogrammo", "kilogrammi", "kilogrammo", "kgs")
    private val REPS = setOf("ripetizioni", "ripetizione", "rip", "reps", "rep", "volte", "colpi", "ripetute")
    private val SETS = setOf("serie", "set")
    private val SEP = setOf(",", "poi", "dopo", "quindi", "successivamente", "e", "ancora", "altre", "seguito")
    private val TIMES = setOf("x", "per")
    private val WEIGHT_PREP = setOf("con", "a", "carico", "caricato", "peso")
    private val RIR = setOf("rir", "buffer", "riserva")
    private val DONE = setOf(
        "fatto", "fatta", "fatte", "fatti", "finito", "finita", "finite", "ok", "okay", "check", "completato", "completata",
        "completate", "eseguito", "eseguita", "eseguite", "presa", "chiusa", "chiuso"
    )

    /** Parole che non servono a riconoscere l'esercizio. */
    private val STOP = setOf(
        "il", "lo", "la", "i", "gli", "le", "un", "uno", "una", "di", "a", "da", "in", "con", "su", "per", "al", "alla", "alle", "ai",
        "allo", "agli", "del", "della", "dei", "degli", "delle", "dello", "e", "ed", "poi", "dopo", "quindi", "ho", "abbiamo", "hai",
        "sono", "fatto", "fatta", "fatte", "fatti", "ok", "okay", "check", "serie", "set", "x", "kg", "chili", "chilo", "kili", "kilo",
        "ripetizioni", "ripetizione", "rip", "reps", "volte", "adesso", "ora", "allora", "metti", "mettere", "segna", "segnare",
        "registra", "carico", "peso", "rir", "buffer", "riserva", "eseguito", "eseguita", "completato", "completata", "finito",
        "finita", "mezzo", "virgola", "altre", "altra", "ancora", "esercizio", "seguito", "successivamente", "cioe", "tipo", "che",
        "mi", "si", "ne", "tutte", "tutti", "prima", "ultima", "ultime", "k", "kgs", "colpi", "ripetute", "chilogrammi", "kilogrammi"
    )

    private val EQUIPMENT_WORDS = mapOf(
        "bilanciere" to Equipment.BILANCIERE, "bilancere" to Equipment.BILANCIERE, "bilanceri" to Equipment.BILANCIERE,
        "manubri" to Equipment.MANUBRI, "manubrio" to Equipment.MANUBRI, "manubrii" to Equipment.MANUBRI,
        "macchina" to Equipment.MACCHINA, "macchinario" to Equipment.MACCHINA, "macchine" to Equipment.MACCHINA,
        "cavi" to Equipment.CAVI, "cavo" to Equipment.CAVI, "libero" to Equipment.CORPO_LIBERO
    )

    /** Altri modi di chiamare gli esercizi (oltre al nome della libreria). */
    private val ALIASES = mapOf(
        "panca_piana" to listOf("panca", "distensioni panca piana"),
        "military" to listOf("lento avanti", "shoulder press", "spinte sopra la testa"),
        "lento_man" to listOf("lento manubri", "shoulder press manubri"),
        "lat_machine" to listOf("lat", "lat pulldown", "lat machine"),
        "trazioni" to listOf("pull up", "trazione", "pullup"),
        "dip" to listOf("dips", "parallele"),
        "pushdown" to listOf("pushdown", "push down", "tricipiti al cavo"),
        "pec_deck" to listOf("pec deck", "peck deck", "croci macchina", "butterfly"),
        "croci_cavi" to listOf("croci cavi", "cable crossover", "croci"),
        "crunch_cavo" to listOf("crunch", "addominali al cavo"),
        "leg_raise" to listOf("leg raise", "addominali alla sbarra", "sollevamento gambe"),
        "calf_piedi" to listOf("calf", "polpacci", "polpacci in piedi"),
        "calf_seduto" to listOf("polpacci seduto"),
        "stacco" to listOf("stacco", "deadlift", "stacchi"),
        "stacco_rumeno" to listOf("rumeno", "rdl"),
        "squat" to listOf("squat"),
        "pressa" to listOf("pressa", "leg press"),
        "curl_bil" to listOf("curl"),
        "hammer" to listOf("martello", "hammer"),
        "alzate_laterali" to listOf("laterali", "alzate"),
        "alzate_post" to listOf("posteriori", "alzate posteriori"),
        "rematore_bil" to listOf("rematore"),
        "pulley" to listOf("pulley", "seated row"),
        "hip_thrust" to listOf("hip thrust", "ponte glutei"),
        "affondi" to listOf("affondi", "lunges"),
        "french_press" to listOf("french"),
        "chest_press" to listOf("chest press")
    )

    // ---------------------------------------------------------------- testo → parole

    fun normalize(text: String): String {
        var s = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        s = s.replace('’', ' ').replace('\'', ' ').replace('×', 'x')
        s = s.replace(Regex("(\\d)[,.](\\d)"), "$1.$2")          // 102,5 → 102.5
        s = s.replace(Regex("(\\d)([a-z])"), "$1 $2")            // 100kg → 100 kg, 4x10 → 4 x10
        s = s.replace(Regex("([a-z])(\\d)"), "$1 $2")            // x10 → x 10
        s = s.replace(Regex("(?<!\\d)\\.|\\.(?!\\d)"), " , ")    // punto finale = separatore
        s = s.replace(Regex("[,;:]"), " , ")
        s = s.replace(Regex("[^a-z0-9., ]"), " ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    private data class Tok(val text: String, val num: Double?)

    private val UNITS = mapOf(
        "zero" to 0, "uno" to 1, "due" to 2, "tre" to 3, "quattro" to 4, "cinque" to 5, "sei" to 6, "sette" to 7, "otto" to 8, "nove" to 9
    )
    private val TEENS = mapOf(
        "dieci" to 10, "undici" to 11, "dodici" to 12, "tredici" to 13, "quattordici" to 14, "quindici" to 15, "sedici" to 16,
        "diciassette" to 17, "diciotto" to 18, "diciannove" to 19
    )
    private val TENS = listOf(
        "venti" to 20, "trenta" to 30, "quaranta" to 40, "cinquanta" to 50, "sessanta" to 60, "settanta" to 70, "ottanta" to 80, "novanta" to 90
    )

    private fun below100(w: String): Int? {
        if (w.isEmpty()) return 0
        UNITS[w]?.let { return it }
        TEENS[w]?.let { return it }
        for ((word, v) in TENS) {
            if (w == word) return v
            val rest = when {
                w.startsWith(word) -> w.removePrefix(word)
                w.startsWith(word.dropLast(1)) -> w.removePrefix(word.dropLast(1))   // ventotto, trentuno
                else -> continue
            }
            val u = UNITS[rest] ?: continue
            if (u > 0) return v + u
        }
        return null
    }

    /** Numeri scritti in lettere: "sei", "ventidue", "centodieci", "duecentoventi". */
    fun wordToNumber(w: String): Int? {
        val i = w.indexOf("cento")
        if (i < 0) return below100(w)
        val mult = if (i == 0) 1 else (UNITS[w.substring(0, i)]?.takeIf { it >= 2 } ?: return null)
        var rest = w.substring(i + 5)
        if (rest.startsWith("tto")) rest = "o$rest" // centotto
        val r = below100(rest) ?: return null
        return mult * 100 + r
    }

    private fun tokenize(norm: String): List<Tok> {
        val raw = norm.split(' ').filter { it.isNotBlank() }
        val out = mutableListOf<Tok>()
        var i = 0
        while (i < raw.size) {
            val w = raw[i]
            val n: Double? = w.toDoubleOrNull()
                ?: when (w) {
                    "un", "una" -> {
                        // "una" è un numero solo se segue un'unità o un separatore ("poi una con 110")
                        val next = raw.getOrNull(i + 1)
                        if (next == null || next in REPS || next in SETS || next in KG || next == "con" || next == "," || next == "poi") 1.0 else null
                    }
                    else -> wordToNumber(w)?.toDouble()
                }
            if (n == null) { out += Tok(w, null); i++; continue }
            var v = n
            var j = i + 1
            // "100 e mezzo", "102 virgola 5"
            if (raw.getOrNull(j) == "e" && raw.getOrNull(j + 1) == "mezzo") { v += 0.5; j += 2 }
            else if (raw.getOrNull(j) == "virgola") {
                val d = raw.getOrNull(j + 1)
                val dv = d?.toIntOrNull() ?: d?.let { wordToNumber(it) }
                if (dv != null) { v += ("0.$dv").toDouble(); j += 2 }
            }
            out += Tok(w, v)
            i = j
        }
        return out
    }

    // ---------------------------------------------------------------- frase → serie

    private class Group(var count: Int, val reps: Int, var weight: Double?, var explicit: Boolean, var rir: Int? = null)

    private data class Sets(val groups: List<Group>, val loneWeight: Double?, val words: List<String>)

    private fun readSets(toks: List<Tok>): Sets {
        val groups = mutableListOf<Group>()
        var carried: Double? = null
        var open: Group? = null
        var pendingCount: Int? = null
        val words = mutableListOf<String>()

        fun weight(w: Double) {
            val g = open
            if (g != null && !g.explicit) { g.weight = w; g.explicit = true }
            carried = w
        }

        fun reps(r: Int) {
            val g = Group(pendingCount ?: 1, r, carried, false)
            pendingCount = null
            groups += g
            open = g
        }

        var i = 0
        while (i < toks.size) {
            val t = toks[i]
            val n = t.num
            if (n == null) {
                when {
                    t.text in SEP -> open = null
                    t.text in RIR && toks.getOrNull(i + 1)?.num != null -> {
                        val r = toks[i + 1].num!!.toInt()
                        (open ?: groups.lastOrNull())?.rir = r
                        i++
                    }
                    else -> words += t.text
                }
                i++; continue
            }
            val next = toks.getOrNull(i + 1)?.text
            val prev = toks.getOrNull(i - 1)?.text
            val isInt = n % 1.0 == 0.0
            when {
                next in KG -> {
                    weight(n); i++
                    // "100 kg per 6", "100 kg x 6"
                    if (toks.getOrNull(i + 1)?.text in TIMES && toks.getOrNull(i + 2)?.num != null) {
                        val r = toks[i + 2].num!!.toInt(); reps(r); open!!.weight = n; open!!.explicit = true; i += 2
                        if (toks.getOrNull(i + 1)?.text in REPS) i++
                    }
                }
                next in REPS -> { reps(n.toInt()); i++ }
                next in SETS -> {
                    pendingCount = n.toInt(); i++
                    // "3 serie da 8" → le ripetizioni arrivano col "da"
                }
                next in TIMES && toks.getOrNull(i + 2)?.num != null -> {
                    val b = toks[i + 2].num!!
                    if (n > 12 || !isInt) {          // "100 per 6" = 100 kg × 6
                        weight(n); reps(b.toInt()); open!!.weight = n; open!!.explicit = true
                    } else {                          // "4 per 10" = 4 serie da 10
                        pendingCount = n.toInt(); reps(b.toInt())
                    }
                    i += 2
                    if (toks.getOrNull(i + 1)?.text in REPS) i++
                    if (toks.getOrNull(i + 1)?.text in KG) i++
                }
                prev in WEIGHT_PREP -> weight(n)
                prev == "da" -> reps(n.toInt())
                !isInt -> weight(n)
                else -> reps(n.toInt())
            }
            i++
        }
        // "6, 4 e 3 con 100": il primo carico detto vale anche per le serie dette prima
        val firstW = groups.firstOrNull { it.weight != null }?.weight
        if (firstW != null) for (g in groups) { if (g.weight == null) g.weight = firstW else break }
        val lone = if (groups.isEmpty()) carried else null
        return Sets(groups, lone, words)
    }

    // ---------------------------------------------------------------- comandi

    private fun has(norm: String, vararg phrases: String): Boolean {
        val padded = " ${norm.replace(",", " ").replace(Regex("\\s+"), " ").trim()} "
        return phrases.any { padded.contains(" $it ") }
    }

    private fun command(norm: String): VoiceCommand? = when {
        has(norm, "stop", "esci", "basta", "disattiva", "spegni", "fine modalita", "chiudi modalita", "smetti") -> VoiceCommand.Stop
        has(norm, "annulla", "cancella", "sbagliato", "torna indietro", "elimina ultima") -> VoiceCommand.Undo
        has(norm, "aiuto", "comandi", "cosa posso dire", "che posso dire") -> VoiceCommand.Help
        has(norm, "termina allenamento", "fine allenamento", "finito allenamento", "chiudi allenamento", "termina la seduta",
            "concludi allenamento", "abbiamo finito") -> VoiceCommand.Finish
        has(norm, "prossimo esercizio", "esercizio successivo", "salta esercizio", "salta l esercizio", "cambia esercizio",
            "passa al prossimo") -> VoiceCommand.NextExercise
        has(norm, "salta recupero", "salta il recupero", "salta riposo", "via", "vai", "pronto", "pronta", "ripartiamo",
            "riparto", "fine recupero") -> VoiceCommand.SkipRest
        has(norm, "quanto manca", "quanto recupero", "tempo di recupero", "quanto tempo", "quanti secondi") -> VoiceCommand.RestLeft
        has(norm, "aggiungi serie", "aggiungi una serie", "un altra serie", "altra serie", "serie in piu") -> VoiceCommand.AddSet
        has(norm, "ripeti", "ripetere", "cosa devo fare", "che serie", "quale serie", "dove siamo", "a che punto",
            "come", "non ho capito", "prossima serie") -> VoiceCommand.Repeat
        else -> null
    }

    // ---------------------------------------------------------------- esercizio

    private fun stem(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length < 4 || b.length < 4) return false
        val p = a.zip(b).takeWhile { (x, y) -> x == y }.size
        return p >= minOf(a.length, b.length) - 1 && p >= 4
    }

    private fun nameTokens(s: String): List<String> =
        normalize(s).split(' ').filter { it.isNotBlank() && it != "," && it !in STOP && it.toDoubleOrNull() == null }

    /**
     * Trova l'esercizio nominato. [preferIds] = esercizi della seduta in corso (vincono a parità di punteggio).
     * null se nessuna parola corrisponde a un esercizio.
     */
    fun matchExercise(words: List<String>, preferIds: List<String> = emptyList(), all: List<Exercise> = Exercises.all): String? {
        val q = words.filter { it !in STOP && it != "," }
        if (q.isEmpty()) return null
        val equip = q.mapNotNull { EQUIPMENT_WORDS[it] }.firstOrNull()
        val content = q.filter { it !in EQUIPMENT_WORDS && it != "corpo" }
        if (content.isEmpty()) return null
        var best: Pair<String, Double>? = null
        for (ex in all) {
            val names = listOf(ex.name) + (ALIASES[ex.id] ?: emptyList())
            var score = 0.0
            for (n in names) {
                val nt = nameTokens(n)
                val matched = content.count { w -> nt.any { stem(w, it) } }
                if (matched == 0) continue
                val unmatchedName = nt.count { t -> content.none { stem(it, t) } && EQUIPMENT_WORDS[t] == null }
                val s = matched * 2.0 - unmatchedName * 0.5 - (content.size - matched) * 0.2
                if (s > score) score = s
            }
            if (score <= 0) continue
            if (equip != null) score += if (ex.equipment == equip) 1.0 else -0.8
            if (ex.id in preferIds) score += 1.0
            if (ex.category == it.kore.training.data.Category.BASE) score += 0.05
            if (best == null || score > best.second) best = ex.id to score
        }
        return best?.first
    }

    // ---------------------------------------------------------------- tutto insieme

    fun parse(text: String, preferIds: List<String> = emptyList()): VoiceCommand {
        val norm = normalize(text)
        if (norm.isBlank()) return VoiceCommand.Unknown(text)
        val toks = tokenize(norm)
        val hasNumbers = toks.any { it.num != null }
        val done = toks.any { it.text in DONE }

        if (!hasNumbers) command(norm)?.let { return it }

        val sets = readSets(toks)
        val exId = matchExercise(sets.words, preferIds)
        val spoken = sets.groups.flatMap { g -> List(g.count.coerceIn(1, 10)) { SpokenSet(g.weight, g.reps, g.rir) } }

        if (exId == null && spoken.size <= 1 && done) {
            val s = spoken.firstOrNull()
            return VoiceCommand.Done(s?.weight ?: sets.loneWeight, s?.reps)
        }
        if (exId != null || spoken.isNotEmpty() || sets.loneWeight != null) {
            return VoiceCommand.Log(exId, spoken, done, sets.loneWeight)
        }
        if (done) return VoiceCommand.Done()
        return command(norm) ?: VoiceCommand.Unknown(text)
    }
}
