package it.kore.training.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import it.kore.training.AppViewModel
import it.kore.training.data.*
import it.kore.training.data.coach.*
import it.kore.training.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private fun verdictColor(v: Verdict) = when (v) { Verdict.PROGRESSO -> K.Good; Verdict.REGRESSIONE -> K.Bad; Verdict.STABILE -> K.Accent; Verdict.ND -> K.Muted }

/** Tutte le serie allenanti di una seduta: kg, ripetizioni, RIR, recuperi e stripping. */
@Composable
private fun PerformedSets(p: Performed) {
    val gaps = Compare.intervals(p.sets)
    p.sets.forEachIndexed { i, x ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(if (x.type == SetType.EXTRA) "Back-off" else "Serie ${i + 1}", Modifier.width(72.dp), color = K.Muted, fontSize = 13.sp)
            Text(Compare.setText(x), Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            gaps[i]?.let { Text("dopo ${mmss(it)}", color = K.Muted, fontSize = 13.sp) }
        }
        x.drops.forEach { d -> Text("Stripping: ${Calc.fmt(d.weight)} kg × ${d.reps}", Modifier.padding(start = 72.dp), fontSize = 13.sp, color = K.Muted) }
    }
    Text(
        "Recupero previsto ${mmss(p.plannedRestSec.toLong())}" + (if (gaps.any { it != null }) ". \"Dopo\" è il tempo dalla serie precedente, esecuzione compresa" else "") +
            if (p.technique == Technique.STRIPPING && p.sets.all { it.drops.isEmpty() }) ". Stripping previsto, scalate non registrate" else "",
        color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
    )
}

// --------------------------------------------------------------------------- durante l'allenamento

@Composable
fun LiveComparePanel(vm: AppViewModel, ei: Int, e: SessionExercise, startedAt: Long, data: AppData) {
    val store by vm.coach.store.collectAsState()
    val prev = remember(data.history, e.exerciseId, startedAt) { Compare.previous(data.history, e.exerciseId, startedAt) }
    val live = Compare.live(e, prev)
    val goal = Compare.activeGoal(store, data.history, e.exerciseId)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(K.Surface2).padding(10.dp)) {
        if (prev == null) Text("Ultima volta: N/D, nessuna seduta precedente", color = K.Muted, fontSize = 13.sp)
        else {
            Text("Ultima volta, ${HistoryImport.dayLabel(Stats.day(prev.startedAt).toEpochDay())}" + if (prev.deload) " (scarico)" else "", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            PerformedSets(prev)
            if (live.done > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    if (live.volumeBefore == null) "Finora ${live.done} serie, ${Calc.fmt(live.volumeNow)} kg di volume. La volta precedente erano ${prev.sets.size}."
                    else "Prime ${live.done} serie: volume ${Calc.fmt(live.volumeNow)} kg contro ${Calc.fmt(live.volumeBefore)} kg (${Compare.pct(Delta(live.volumeNow, live.volumeBefore).pct)})",
                    fontSize = 13.sp, color = K.Text
                )
            }
        }
        goal?.let { g ->
            Spacer(Modifier.height(6.dp))
            Text("Obiettivo confermato: ${g.text}", color = K.Accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            val low = Compare.lowRecovery(store.entry(java.time.LocalDate.now().toEpochDay()))
            val deload = data.active?.week?.let { it >= Program.WEEKS_PER_MESO } == true
            when {
                deload -> Text("Settimana di scarico: tieni i carichi ridotti.", color = K.Muted, fontSize = 13.sp)
                low -> Text("Oggi il diario segnala un recupero basso: meglio non puntare a questo obiettivo.", color = K.Muted, fontSize = 13.sp)
            }
            if (!deload && e.sets.any { it.type == SetType.WORK && !it.done && (it.weight != g.kg || it.reps != g.reps) })
                TextButton(onClick = { vm.useGoal(ei, g.kg, g.reps) }) { Text("Usa nelle serie da fare", color = K.Accent) }
        }
    }
}

@Composable
fun DropRows(set: SetLog, onRemove: (Int) -> Unit) {
    set.drops.forEachIndexed { i, d ->
        Row(Modifier.fillMaxWidth().padding(start = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Stripping: ${Calc.fmt(d.weight)} kg × ${d.reps}", Modifier.weight(1f), fontSize = 13.sp)
            IconButton(onClick = { onRemove(i) }) { Icon(Icons.Filled.Close, "Togli questa scalata", tint = K.Muted) }
        }
    }
}

/** Aggiunge una scalata all'ultima serie allenante completata. */
@Composable
fun AddDropButton(e: SessionExercise, onAdd: (Int, DropLog) -> Unit) {
    val si = e.sets.indexOfLast { it.type == SetType.WORK && it.done }
    var open by remember { mutableStateOf(false) }
    if (si < 0) return
    TextButton(onClick = { open = true }) { Text("Aggiungi stripping", color = K.Accent) }
    if (!open) return
    val base = e.sets[si].drops.lastOrNull()?.weight ?: e.sets[si].weight
    var kg by remember { mutableStateOf(Calc.fmt(Calc.round(base * 0.8, Exercises.get(e.exerciseId).equipment.step)).replace(',', '.')) }
    var reps by remember { mutableStateOf("") }
    val w = kg.toDoubleOrNull()?.takeIf { it in 0.0..2000.0 }
    val r = reps.toIntOrNull()?.takeIf { it in 1..200 }
    AlertDialog(
        onDismissRequest = { open = false }, containerColor = K.Surface,
        title = { Text("Stripping dopo l'ultima serie") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(kg, { kg = it }, "Carico", Modifier.weight(1f), suffix = "kg")
                NumberField(reps, { reps = it }, "Ripetizioni fatte", Modifier.weight(1f), decimal = false)
            }
        },
        confirmButton = { TextButton(enabled = w != null && r != null, onClick = { onAdd(si, DropLog(w!!, r!!)); open = false }) { Text("Aggiungi") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Annulla", color = K.Text) } }
    )
}

// --------------------------------------------------------------------------- a fine allenamento

@Composable
private fun DeltaRow(label: String, value: String, pct: Double?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(value, color = K.Muted, fontSize = 13.sp)
        }
        Text(Compare.pct(pct), fontWeight = FontWeight.Black, fontSize = 18.sp)
    }
}

@Composable
fun CompareScreen(vm: AppViewModel, nav: NavHostController, id: Long) {
    val data by vm.data.collectAsState()
    val store by vm.coach.store.collectAsState()
    val s = data.history.firstOrNull { it.id == id }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        KTopBar("Confronto", onBack = { nav.popBackStack() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (s == null) { Text("Seduta non trovata", color = K.Muted); return@Column }
            Text("${s.title}, ${HistoryImport.dayLabel(Stats.day(s.startedAt).toEpochDay())}", color = K.Muted)
            Text("Ogni esercizio contro la volta precedente, senza riscaldamento.", color = K.Muted, fontSize = 13.sp)
            s.exercises.map { it.exerciseId }.distinct().forEach { exId ->
                val c = remember(data.history, s, exId) { Compare.forSession(data.history, s, exId) }
                val next = remember(data.history, s, exId, store.diary) { Compare.next(data, s, c, store.entry(Stats.day(s.startedAt).toEpochDay())) }
                val latest = data.history.none { it.startedAt > s.startedAt && Compare.performed(it, exId) != null }
                Spacer(Modifier.height(12.dp))
                KCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Exercises.find(exId)?.name ?: exId, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Pill(c.verdict.label, verdictColor(c.verdict))
                    }
                    Text(c.reason, color = K.Muted, fontSize = 13.sp)
                    if (c.current != null) {
                        fun kg(v: Double?) = v?.let { "${Calc.fmt(Math.round(it * 100) / 100.0)} kg" } ?: "N/D"
                        DeltaRow("Volume", "${kg(c.volume.now)}, prima ${kg(c.volume.before)}. Lavoro totale, non forza", c.volume.pct)
                        DeltaRow("Carico massimo", "${kg(c.topLoad.now)}, prima ${kg(c.topLoad.before)}", c.topLoad.pct)
                        DeltaRow(
                            "Ripetizioni a parità di carico",
                            c.repsAtKg?.let { "${c.reps.now!!.toInt()}, prima ${c.reps.before!!.toInt()}, a ${Calc.fmt(it)} kg in ${c.repsSets} serie" } ?: "Nessun confronto valido", c.reps.pct
                        )
                        c.notes.forEach { BulletText(it) }
                        Spacer(Modifier.height(6.dp))
                        Text("Questa seduta", fontWeight = FontWeight.SemiBold)
                        PerformedSets(c.current)
                    }
                    c.previous?.let {
                        Spacer(Modifier.height(6.dp))
                        Text("Precedente, ${HistoryImport.dayLabel(Stats.day(it.startedAt).toEpochDay())}", fontWeight = FontWeight.SemiBold)
                        PerformedSets(it)
                    }
                    if (latest && next != null) {
                        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = K.Line)
                        Text("Prossima volta: ${next.text}", fontWeight = FontWeight.Bold)
                        Text(next.why, color = K.Muted, fontSize = 13.sp)
                        next.goal?.let { g ->
                            val on = Compare.activeGoal(store, data.history, exId)
                            if (on != null) {
                                Text("Obiettivo confermato: ${on.text}", color = K.Accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                                TextButton(onClick = { scope.launch(Dispatchers.Main) { vm.coach.removeGoal(exId) } }) { Text("Togli obiettivo", color = K.Text) }
                            } else OutlinedButton(onClick = {
                                scope.launch(Dispatchers.Main) {
                                    val ok = vm.coach.confirmGoal(g.copy(createdAt = System.currentTimeMillis()))
                                    Toast.makeText(ctx, if (ok) "Obiettivo salvato" else "Non salvato, riprova", Toast.LENGTH_SHORT).show()
                                }
                            }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Conferma obiettivo", color = K.Accent) }
                        }
                    }
                }
            }
            Text("Gli obiettivi sono proposte: i carichi cambiano solo se li usi tu. In caso di dolore fermati.", color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}
