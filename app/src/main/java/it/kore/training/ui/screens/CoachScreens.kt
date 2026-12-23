package it.kore.training.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import it.kore.training.AppViewModel
import it.kore.training.ImportUi
import it.kore.training.data.Calc
import it.kore.training.data.Program
import it.kore.training.data.coach.*
import it.kore.training.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val NO_DIAGNOSIS = "Non è una diagnosi né un consiglio medico. Se hai dolore o un malessere, fermati e chiedi a un medico."

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        KTopBar(title, onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            content()
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Row2(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    KCard(Modifier.padding(vertical = 5.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = K.Accent)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(sub, color = K.Muted, fontSize = 13.sp)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = K.Muted)
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))

// --------------------------------------------------------------------------- hub

@Composable
fun CoachScreen(vm: AppViewModel, nav: NavHostController) {
    val store by vm.coach.store.collectAsState()
    val data by vm.data.collectAsState()
    val today = LocalDate.now().toEpochDay()
    val e = store.entry(today)
    Page("Personal Coach", { nav.popBackStack() }) {
        Row2(Icons.Filled.EditNote, "Diario di oggi", if (e == null) "Non ancora compilato" else "Compilato: tocca per modificarlo") { nav.navigate("coach/diary/$today") }
        Row2(Icons.Filled.Lightbulb, "Suggerimento per la seduta", "Lo applichi solo se lo confermi") { nav.navigate("coach/today") }
        Row2(Icons.Filled.Insights, "Le tue settimane", "Attività, recupero e prestazione: dati e ipotesi") { nav.navigate("coach/weeks") }
        Row2(Icons.Filled.History, "Storico e copie", "${data.history.size} sedute sul telefono. Importa, esporta, ripristina") { nav.navigate("coach/import") }

        SectionTitle("Ultimi 14 giorni")
        (0L..13L).forEach { back ->
            val day = today - back
            val d = store.entry(day)
            Row(
                Modifier.fillMaxWidth().clickable { nav.navigate("coach/diary/$day") }.padding(vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(LocalDate.ofEpochDay(day).format(itDate), Modifier.width(104.dp), fontWeight = FontWeight.SemiBold)
                Text(d?.let { summary(it) } ?: "Nessun dato", Modifier.weight(1f), color = if (d == null) K.Muted else K.Text, fontSize = 13.sp)
                Icon(Icons.Filled.ChevronRight, null, tint = K.Muted)
            }
            HorizontalDivider(color = K.Line)
        }
        Note("Tutto resta su questo telefono: l'app non può collegarsi a Internet.")
    }
}

private fun summary(d: DiaryEntry): String = listOfNotNull(
    d.sleepHours?.let { "sonno ${Calc.fmt(it)} h" }, d.energy?.let { "energia $it" }, d.stress?.let { "stress $it" },
    d.mood?.let { "umore $it" }, d.recovery?.let { "recupero $it" }, d.walkMinutes?.let { "camminata $it min" },
    d.trained?.let { if (it) "allenato" else "riposo" }, d.rir?.let { "RIR ${Calc.fmt(it)}" }, d.notes?.let { "nota" }
).joinToString(", ")

// --------------------------------------------------------------------------- diario

@Composable
private fun Choice(label: String, options: List<Pair<String, String>>, selected: Int?, onSelect: (Int?) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(selected?.let { options[it].second } ?: "Non indicato", color = K.Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (on) K.Accent else K.Surface)
                        .border(1.dp, if (on) K.Accent else K.Line, RoundedCornerShape(12.dp))
                        .clickable(role = Role.RadioButton) { onSelect(if (on) null else i) }
                        .semantics { this.selected = on; contentDescription = "$label: ${o.second}" },
                    contentAlignment = Alignment.Center
                ) { Text(o.first, color = if (on) Color.Black else K.Text, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

private val level = listOf("1" to "Molto basso", "2" to "Basso", "3" to "Medio", "4" to "Alto", "5" to "Molto alto")
private val yesNo = listOf("Sì" to "Mi sono allenato", "No" to "Riposo")

@Composable
fun DiaryScreen(vm: AppViewModel, nav: NavHostController, day: Long?) {
    val d = day ?: LocalDate.now().toEpochDay()
    val old = remember(d) { vm.coach.store.value.entry(d) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sleep by rememberSaveable(d) { mutableStateOf(old?.sleepHours?.let { num(it) } ?: "") }
    var energy by rememberSaveable(d) { mutableStateOf(old?.energy) }
    var stress by rememberSaveable(d) { mutableStateOf(old?.stress) }
    var mood by rememberSaveable(d) { mutableStateOf(old?.mood) }
    var recovery by rememberSaveable(d) { mutableStateOf(old?.recovery) }
    var walk by rememberSaveable(d) { mutableStateOf(old?.walkMinutes?.toString() ?: "") }
    var trained by rememberSaveable(d) { mutableStateOf(old?.trained) }
    var rir by rememberSaveable(d) { mutableStateOf(old?.rir?.let { num(it) } ?: "") }
    var notes by rememberSaveable(d) { mutableStateOf(old?.notes ?: "") }

    val sleepBad = sleep.isNotBlank() && sleep.toDoubleOrNull()?.takeIf { it in 0.0..24.0 } == null
    val walkBad = walk.isNotBlank() && walk.toIntOrNull()?.takeIf { it in 0..1440 } == null
    val rirBad = rir.isNotBlank() && rir.toDoubleOrNull()?.takeIf { it in 0.0..10.0 } == null

    Page("Diario, " + LocalDate.ofEpochDay(d).format(itDate), { nav.popBackStack() }) {
        Note("Compila solo quello che sai. I campi vuoti restano vuoti e non vengono stimati.")
        NumberField(sleep, { sleep = it }, "Ore di sonno", Modifier.fillMaxWidth(), suffix = "h")
        if (sleepBad) Text("Inserisci un numero da 0 a 24", color = K.Bad, fontSize = 13.sp)
        Choice("Energia", level, energy?.minus(1)) { energy = it?.plus(1) }
        Choice("Stress", level, stress?.minus(1)) { stress = it?.plus(1) }
        Choice("Umore", level, mood?.minus(1)) { mood = it?.plus(1) }
        Choice("Recupero", level, recovery?.minus(1)) { recovery = it?.plus(1) }
        Choice("Allenamento", yesNo, trained?.let { if (it) 0 else 1 }) { trained = it?.let { i -> i == 0 } }
        Spacer(Modifier.height(6.dp))
        NumberField(rir, { rir = it }, "RIR medio percepito", Modifier.fillMaxWidth())
        if (rirBad) Text("Inserisci un numero da 0 a 10", color = K.Bad, fontSize = 13.sp)
        Note("RIR: ripetizioni che avresti ancora potuto fare.")
        NumberField(walk, { walk = it }, "Camminata", Modifier.fillMaxWidth(), decimal = false, suffix = "min")
        if (walkBad) Text("Inserisci i minuti, da 0 a 1440", color = K.Bad, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(notes, { notes = it }, label = { Text("Note") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        GradientButton("Salva diario", enabled = !sleepBad && !walkBad && !rirBad) {
            scope.launch(Dispatchers.Main) {
                val ok = vm.coach.saveEntry(
                    DiaryEntry(
                        d, sleepHours = sleep.toDoubleOrNull(), energy = energy, stress = stress, mood = mood, walkMinutes = walk.toIntOrNull(),
                        trained = trained, rir = rir.toDoubleOrNull(), recovery = recovery, notes = notes.trim().ifEmpty { null }
                    )
                )
                Toast.makeText(ctx, if (ok) "Diario salvato" else "Salvataggio non riuscito, riprova", Toast.LENGTH_SHORT).show()
                if (ok) nav.popBackStack()
            }
        }
    }
}

private fun num(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

// --------------------------------------------------------------------------- suggerimento

@Composable
fun SuggestionScreen(vm: AppViewModel, nav: NavHostController) {
    val data by vm.data.collectAsState()
    val store by vm.coach.store.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = LocalDate.now().toEpochDay()
    var ask by remember { mutableStateOf(false) }
    val applied = store.decisions.lastOrNull { it.accepted && !it.undone && it.appliedOneOff != null && it.appliedOneOff == data.oneOff }
    val declined = store.decisions.lastOrNull()?.let { !it.accepted && it.epochDay == today } == true
    val s = remember(data, store) { CoachAdvisor.suggest(data, store.entry(today)) }
    val dayName = Program.templates(data.profile.split).let { it[data.program.dayIndex.coerceIn(0, it.lastIndex)].name }

    Page("Suggerimento", { nav.popBackStack() }) {
        if (applied != null) {
            KCard(highlight = true) {
                Text("Adattamento attivo: ${applied.title}", fontWeight = FontWeight.Bold)
                Note("Vale solo per la prossima seduta di quel giorno. Il programma non cambia.")
                OutlinedButton(onClick = {
                    scope.launch(Dispatchers.Main) {
                        val ok = vm.coach.undo(applied)
                        Toast.makeText(ctx, if (ok) "Adattamento annullato" else "Non si può più annullare", Toast.LENGTH_SHORT).show()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Annulla adattamento", color = K.Accent) }
            }
            Note(NO_DIAGNOSIS)
            return@Page
        }
        KCard {
            Text("Prossima seduta: $dayName", color = K.Muted, fontSize = 13.sp)
            Text(s.title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(s.message)
        }
        if (s.facts.isNotEmpty()) {
            SectionTitle("Dati di oggi")
            KCard { s.facts.forEach { BulletText(it) } }
        } else {
            Spacer(Modifier.height(12.dp))
            GradientButton("Compila il diario") { nav.navigate("coach/diary/$today") }
        }
        if (s.oneOff != null) {
            SectionTitle("Cosa cambierebbe")
            KCard {
                s.changes.forEach { c ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold)
                        Text("Da ${c.before} a ${c.after}", color = K.Muted, fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (data.active != null) Note("Hai una seduta in corso: chiudila prima di applicare un adattamento.")
            else {
                GradientButton("Applica solo a questa seduta") { ask = true }
                if (declined) Note("Hai scelto di non applicarlo. Puoi ancora cambiare idea.")
                else TextButton(onClick = { scope.launch(Dispatchers.Main) { vm.coach.decline(s, today) } }, modifier = Modifier.fillMaxWidth()) { Text("Non applicare", color = K.Text) }
            }
        }
        Note(NO_DIAGNOSIS)
    }
    if (ask && s.oneOff != null) AlertDialog(
        onDismissRequest = { ask = false }, containerColor = K.Surface,
        title = { Text("Applicare a questa seduta?") },
        text = {
            val other = data.oneOff?.takeIf { it.dayKey != s.oneOff.dayKey } != null
            Text("${s.title}: ${s.changes.size} esercizi modificati, solo per la prossima seduta $dayName. Puoi annullare prima di iniziarla." +
                if (other) " Le modifiche \"Solo oggi\" preparate per un altro giorno verranno sostituite; annullando tornano." else "")
        },
        confirmButton = {
            TextButton(onClick = {
                ask = false
                scope.launch(Dispatchers.Main) { if (!vm.coach.accept(s, today)) Toast.makeText(ctx, "Non applicato, riprova", Toast.LENGTH_SHORT).show() }
            }) { Text("Conferma", color = K.Accent) }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Indietro", color = K.Text) } }
    )
}

// --------------------------------------------------------------------------- settimane

@Composable
fun WeeksScreen(vm: AppViewModel, nav: NavHostController) {
    val data by vm.data.collectAsState()
    val store by vm.coach.store.collectAsState()
    val res by produceState<Pair<List<WeekFacts>, List<WeekLink>>?>(null, data.history, store.diary) {
        value = withContext(Dispatchers.Default) { CoachInsights.weeks(data.history, store.diary).let { it to CoachInsights.links(it) } }
    }
    Page("Le tue settimane", { nav.popBackStack() }) {
        val (weeks, links) = res ?: return@Page Note("Calcolo in corso")
        SectionTitle("Dati")
        if (weeks.isEmpty()) Note("Ancora nessun dato. Compila il diario o importa il tuo storico.")
        weeks.takeLast(8).reversed().forEach { w ->
            KCard(Modifier.padding(bottom = 8.dp)) {
                Text("Settimana del ${w.start.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", fontWeight = FontWeight.Bold)
                KeyValue("Sedute e serie allenanti", "${w.sessions} e ${w.sets}")
                KeyValue("Tonnellaggio", "${Math.round(w.tonnage)} kg")
                KeyValue("Prestazione", w.performance?.let { signed(it) } ?: "Dati insufficienti")
                KeyValue("Giorni di diario", "${w.diaryDays} su 7")
                w.sleep?.let { KeyValue("Sonno medio", "${one(it)} h") }
                w.recovery?.let { KeyValue("Recupero medio", "${one(it)} su 5") }
                w.energy?.let { KeyValue("Energia media", "${one(it)} su 5") }
                w.stress?.let { KeyValue("Stress medio", "${one(it)} su 5") }
                w.mood?.let { KeyValue("Umore medio", "${one(it)} su 5") }
                w.rir?.let { KeyValue("RIR percepito", one(it)) }
                w.walkMinutes?.let { KeyValue("Camminata al giorno", "${Math.round(it)} min") }
            }
        }
        Note("Prestazione: variazione del massimale stimato rispetto alle ultime 3 settimane dello stesso esercizio, esclusi gli scarichi. Le medie del diario compaiono con almeno ${CoachInsights.MIN_DAYS} giorni compilati.")
        SectionTitle("Ipotesi")
        KCard {
            links.forEach { l ->
                Column(Modifier.padding(vertical = 7.dp)) {
                    Text("${l.a} e ${l.b.lowercase()}", fontWeight = FontWeight.SemiBold, color = if (l.state == LinkState.IPOTESI) K.Accent else K.Text)
                    Text(l.sentence, color = K.Muted, fontSize = 13.sp)
                }
            }
        }
        Note("Due cose che si muovono insieme non sono causa ed effetto. Controllando ${links.size} coppie, una può sembrare legata per caso.")
        Note(NO_DIAGNOSIS)
    }
}

private fun one(v: Double) = String.format(java.util.Locale.ITALIAN, "%.1f", v)
private fun signed(v: Double) = (if (v >= 0) "+" else "") + one(v) + "%"

// --------------------------------------------------------------------------- storico: importa, esporta, ripristina

@Composable
fun ImportHistoryScreen(vm: AppViewModel, onBack: () -> Unit, onImported: () -> Unit) {
    val ui = vm.coachUi
    val state by ui.import.collectAsState()
    val backups by ui.backups.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var restore by remember { mutableStateOf<BackupInfo?>(null) }
    LaunchedEffect(Unit) { ui.refreshBackups() }
    DisposableEffect(Unit) { onDispose { ui.reset() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) ui.open(uri) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch(Dispatchers.Main) {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(vm.coach.exportAll().toByteArray()) } }.isSuccess
            }
            Toast.makeText(ctx, if (ok) "Copia salvata" else "Copia non salvata, riprova", Toast.LENGTH_SHORT).show()
        }
    }
    val pick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) }

    Page("Storico e copie", onBack) {
        when (val s = state) {
            ImportUi.Working -> Note("Un momento, sto controllando i dati")
            is ImportUi.Preview -> PreviewCard(s, onSuspects = { ui.includeSuspects(it) }, onConfirm = { ui.confirm() }, onCancel = { ui.reset() })
            is ImportUi.Done -> KCard(highlight = true) {
                Text("Importazione completata", style = MaterialTheme.typography.titleLarge)
                Note("${s.plan.sessions.added} sedute aggiunte. Sul telefono ora ce ne sono ${s.plan.app.history.size}. La copia di prima è qui sotto, tra le copie di sicurezza.")
                GradientButton("Fatto") { ui.reset(); onImported() }
            }
            else -> {
                if (s is ImportUi.Problem) {
                    KCard {
                        Text("File non importato", color = K.Bad, fontWeight = FontWeight.Bold)
                        Text(s.message)
                        Note("I dati sul telefono non sono cambiati.")
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Note("Scegli un backup JSON di KORE. Prima vedi l'anteprima; i dati già sul telefono non vengono mai sostituiti.")
                GradientButton("Scegli il file") { pick() }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { exporter.launch("kore-coach-backup.json") }, Modifier.fillMaxWidth()) { Text("Esporta una copia completa", color = K.Accent) }
                Note("La copia contiene allenamenti e diario ed è leggibile da chi apre il file. Conservala in un posto privato.")
            }
        }
        if (state !is ImportUi.Preview && state != ImportUi.Working) {
            SectionTitle("Copie di sicurezza")
            if (backups.isEmpty()) Note("L'app ne crea una prima di ogni importazione o ripristino. Se disinstalli l'app si perdono: esporta anche una copia.")
            backups.forEach { b ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stamp(b.at), fontWeight = FontWeight.SemiBold)
                        Text("${b.sessions} sedute, ${b.diaryDays} giorni di diario", color = K.Muted, fontSize = 13.sp)
                    }
                    TextButton(onClick = { restore = b }) { Text("Ripristina", color = K.Accent) }
                }
                HorizontalDivider(color = K.Line)
            }
        }
    }
    restore?.let { b ->
        AlertDialog(
            onDismissRequest = { restore = null }, containerColor = K.Surface,
            title = { Text("Ripristinare questa copia?") },
            text = { Text("L'app torna com'era il ${stamp(b.at)}: ${b.sessions} sedute e ${b.diaryDays} giorni di diario. Prima salvo una copia dello stato attuale, così puoi tornare indietro.") },
            confirmButton = { TextButton(onClick = { restore = null; ui.restore(b) { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } }) { Text("Ripristina", color = K.Accent) } },
            dismissButton = { TextButton(onClick = { restore = null }) { Text("Annulla", color = K.Text) } }
        )
    }
}

private fun stamp(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"))

@Composable
private fun CountRow(label: String, c: SectionCount) {
    if (c == SectionCount()) return
    val parts = listOfNotNull(
        "${c.added} da aggiungere", c.completed.takeIf { it > 0 }?.let { "$it da completare" },
        c.duplicates.takeIf { it > 0 }?.let { "$it già presenti" }, c.conflicts.takeIf { it > 0 }?.let { "$it diverse, non toccate" }
    )
    Column(Modifier.padding(vertical = 5.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold)
        Text(parts.joinToString(", "), color = K.Muted, fontSize = 13.sp)
    }
}

@Composable
private fun PreviewCard(s: ImportUi.Preview, onSuspects: (Boolean) -> Unit, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val p = s.plan
    KCard(highlight = true) {
        Text("Anteprima", style = MaterialTheme.typography.titleLarge)
        Note("Non ho ancora salvato nulla.")
        if (p.firstDay != null && p.lastDay != null) KeyValue("Sedute nel file", "${s.file.sessions.size}, dal ${HistoryImport.dayLabel(p.firstDay)} al ${HistoryImport.dayLabel(p.lastDay)}")
        CountRow("Sedute", p.sessions)
        CountRow("Pesate", p.weights)
        CountRow("Misure", p.checks)
        CountRow("Diario", p.diary)
        if (p.oneRmAdded > 0) Note("${p.oneRmAdded} massimali mancanti da aggiungere.")
        Note(if (p.adoptsProfile) "Profilo e programma verranno presi dal file, perché qui non sono ancora impostati." else "Profilo, programma e schede sul telefono restano come sono.")
    }
    if (p.suspects.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        KCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Includi anche ${p.suspects.size} probabili doppioni", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Switch(s.includeSuspects, onSuspects)
            }
            Note("Stesse serie, a meno di 10 minuti da una seduta già presente.")
        }
    }
    ListCard("Differenze: resta la versione sul telefono", p.conflicts)
    ListCard("Righe del file non utilizzabili", s.file.rejected)
    ListCard("Da sapere", s.file.warnings)
    Spacer(Modifier.height(14.dp))
    if (p.hasChanges) {
        Note("Confermando, creo prima una copia di sicurezza.")
        GradientButton("Conferma importazione") { onConfirm() }
    } else Note("È già tutto sul telefono: non c'è nulla da importare.")
    TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(if (p.hasChanges) "Annulla" else "Chiudi", color = K.Text) }
}

@Composable
private fun ListCard(title: String, items: List<String>) {
    if (items.isEmpty()) return
    var all by remember(items) { mutableStateOf(false) }
    Spacer(Modifier.height(10.dp))
    KCard {
        Text("$title (${items.size})", fontWeight = FontWeight.SemiBold)
        (if (all) items else items.take(4)).forEach { BulletText(it) }
        if (items.size > 4 && !all) TextButton(onClick = { all = true }) { Text("Mostra tutto", color = K.Accent) }
    }
}
