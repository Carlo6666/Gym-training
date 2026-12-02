package it.kore.training.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import it.kore.training.AppViewModel
import it.kore.training.R
import it.kore.training.data.*
import it.kore.training.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val itDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavHostController) {
    val data by vm.data.collectAsState()
    val summary by vm.summary.collectAsState()
    val st = data.program
    val nDays = Program.templates(data.profile.split).size
    var homeDay by rememberSaveable { mutableStateOf<Int?>(null) }
    val sel = data.active?.dayIndex ?: minOf(nDays - 1, homeDay ?: st.dayIndex)
    val plan = remember(data, sel) { Program.plan(data, sel) }
    var switchTo by remember { mutableStateOf<Int?>(null) }
    val phase = Program.phases[st.phase]
    val thisWeek = remember(data.history) {
        val ws = Stats.weekStart(LocalDate.now())
        data.history.count { !Stats.day(it.startedAt).isBefore(ws) }
    }
    val streak = remember(data.history) { Stats.streakWeeks(data.history) }

    switchTo?.let { di -> SwitchDayDialog(vm, data, di, onDismiss = { switchTo = null }) { switchTo = null; homeDay = di; nav.navigate("workout") } }
    HomeV5(vm, nav, data, sel, plan) { di ->
        if (data.active != null && data.active?.dayIndex != di) switchTo = di else homeDay = di
    }

    summary?.let { s ->
        AlertDialog(
            onDismissRequest = { vm.clearSummary() },
            confirmButton = { TextButton(onClick = { vm.clearSummary() }) { Text("Grande!", color = K.Accent) } },
            icon = { if (s.records.isNotEmpty()) LynxRecord() else Icon(Icons.Filled.EmojiEvents, null, tint = K.Accent) },
            title = { Text(if (s.records.isNotEmpty()) "Nuovo record!" else "Allenamento completato") },
            text = {
                Column {
                    KeyValue("Seduta", s.title)
                    KeyValue("Durata", "${s.minutes} min")
                    KeyValue("Serie allenanti", "${s.sets}")
                    KeyValue("Tonnellaggio", "${Calc.fmt(Math.round(s.tonnage).toDouble())} kg")
                    if (s.records.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Record", color = K.Accent, fontWeight = FontWeight.Bold)
                        s.records.forEach { BulletText(it) }
                    }
                }
            },
            containerColor = K.Surface
        )
    }
}

@Composable
private fun RowScope.KeyInline(v: String, l: String) {
    Column(Modifier.weight(1f)) {
        Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Text(l, color = K.Muted, fontSize = 12.sp)
    }
}

@Composable
fun Shortcut(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(K.Surface).border(1.dp, K.Line, RoundedCornerShape(16.dp))
            .clickable { onClick() }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = K.Accent)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// =====================================================================================
// Onboarding / profile editor
// =====================================================================================

@Composable
fun OnboardingScreen(vm: AppViewModel, onDone: () -> Unit) = OnboardingFlow(vm, onDone)

@Composable
fun ProfileForm(initial: Profile, buttonText: String, onSave: (Profile) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var sex by remember { mutableStateOf(initial.sex) }
    var age by remember { mutableStateOf(initial.age.toString()) }
    var height by remember { mutableStateOf(initial.heightCm.toString()) }
    var weight by remember { mutableStateOf(Calc.fmt(initial.weightKg)) }
    var bf by remember { mutableStateOf(Calc.fmt(initial.bodyFatPct)) }
    var level by remember { mutableStateOf(initial.level) }
    var split by remember { mutableStateOf(initial.split) }
    var days by remember { mutableStateOf(initial.daysPerWeek) }
    var responder by remember { mutableStateOf(initial.responder) }
    var activity by remember { mutableStateOf(initial.activityFactor) }
    val oneRm = remember { mutableStateMapOf<String, String>().apply { initial.oneRm.forEach { (k, v) -> put(k, Calc.fmt(v)) } } }

    Column(Modifier.padding(16.dp)) {
        SectionTitle("Chi sei")
        OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Segmented(Sex.entries.map { it.label }, Sex.entries.indexOf(sex), { sex = Sex.entries[it] })
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(age, { age = it }, "Età", Modifier.weight(1f), decimal = false)
            NumberField(height, { height = it }, "Altezza", Modifier.weight(1f), decimal = false, suffix = "cm")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(weight, { weight = it }, "Peso", Modifier.weight(1f), suffix = "kg")
            NumberField(bf, { bf = it }, "Massa grassa", Modifier.weight(1f), suffix = "%")
        }

        SectionTitle("Esperienza")
        Segmented(Level.entries.map { it.label }, Level.entries.indexOf(level), { level = Level.entries[it] })
        Spacer(Modifier.height(6.dp))
        Text(
            when (level) {
                Level.PRINCIPIANTE -> "Meno serie sui complementari, sempre con 1 ripetizione di margine, niente tecniche di intensità."
                Level.INTERMEDIO -> "Programma completo come previsto dal metodo."
                Level.AVANZATO -> "Una serie in più sull'isolamento nelle fasi 2 e 3, tecniche di intensità complete."
            }, color = K.Muted, fontSize = 13.sp
        )

        SectionTitle("Organizzazione settimanale")
        SplitType.entries.forEach { s ->
            KCard(Modifier.padding(bottom = 8.dp), onClick = { split = s }, highlight = split == s) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = split == s, onClick = { split = s }, colors = RadioButtonDefaults.colors(selectedColor = K.Accent))
                    Column {
                        Text(s.label, fontWeight = FontWeight.Bold)
                        Text(s.description, color = K.Muted, fontSize = 12.sp)
                    }
                }
            }
        }
        Text("Allenamenti a settimana: $days", fontWeight = FontWeight.SemiBold)
        Slider(
            value = days.toFloat(), onValueChange = { days = it.toInt() }, valueRange = 3f..6f, steps = 2,
            colors = SliderDefaults.colors(thumbColor = K.Accent, activeTrackColor = K.Accent)
        )

        SectionTitle("Metabolismo")
        Responder.entries.forEach { r ->
            Row(Modifier.fillMaxWidth().clickable { responder = r }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = responder == r, onClick = { responder = r }, colors = RadioButtonDefaults.colors(selectedColor = K.Accent))
                Text(r.label)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Livello di attività (fuori dalla palestra)", fontWeight = FontWeight.SemiBold)
        val acts = listOf(1.375 to "Sedentario", 1.55 to "Moderato", 1.725 to "Attivo")
        Segmented(acts.map { it.second }, acts.indexOfFirst { it.first == activity }.coerceAtLeast(0), { activity = acts[it].first })

        SectionTitle("Massimali (1RM)")
        Text(
            "Servono per calcolare i carichi dei fondamentali in percentuale. Se non li conosci lasciali vuoti: " +
                "l'app li stimerà dalle tue prime sedute, oppure usa il calcolatore 1RM.",
            color = K.Muted, fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        Exercises.oneRmLifts.forEach { ex ->
            NumberField(oneRm[ex.id] ?: "", { oneRm[ex.id] = it }, ex.name, Modifier.fillMaxWidth().padding(bottom = 6.dp), suffix = "kg")
        }
        Spacer(Modifier.height(16.dp))
        GradientButton(buttonText) {
            onSave(
                initial.copy(
                    name = name.trim(), sex = sex,
                    age = age.toIntOrNull() ?: initial.age,
                    heightCm = height.toIntOrNull() ?: initial.heightCm,
                    weightKg = weight.toDoubleOrNull() ?: initial.weightKg,
                    bodyFatPct = bf.toDoubleOrNull() ?: initial.bodyFatPct,
                    level = level, split = split, daysPerWeek = days, responder = responder, activityFactor = activity,
                    oneRm = oneRm.mapNotNull { (k, v) -> v.toDoubleOrNull()?.takeIf { it > 0 }?.let { k to it } }.toMap()
                )
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}


/** Giorni del programma in fila: si può partire da quello che si vuole. */
@Composable
fun DayPicker(data: AppData, sel: Int, next: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Program.templates(data.profile.split).forEachIndexed { i, t ->
            val on = i == sel
            Column(
                Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (on) K.Accent else K.Surface)
                    .border(1.dp, if (on) K.Accent else K.Line, RoundedCornerShape(14.dp))
                    .clickable { onPick(i) }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text("Giorno ${i + 1}" + if (i == next) " · prossimo" else "", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) Color(0xFF1B1209).copy(alpha = 0.75f) else K.Muted)
                Text(t.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF1B1209) else K.Text)
            }
        }
    }
}

/** Conferma per lasciare la seduta in corso e iniziare un altro giorno. */
@Composable
fun SwitchDayDialog(vm: AppViewModel, data: AppData, di: Int, onDismiss: () -> Unit, onDone: () -> Unit) {
    val active = data.active ?: return
    val t = Program.templates(data.profile.split)[di]
    val done = active.exercises.any { e -> e.sets.any { it.done } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = K.Surface,
        title = { Text("Passare a ${t.name}?") },
        text = {
            Text("Hai già iniziato ${active.title}. " + if (done) "Se passi al Giorno ${di + 1}, le serie fatte finora non vengono salvate."
                else "Non hai ancora fatto serie: la chiudo e apro il Giorno ${di + 1}.")
        },
        confirmButton = { TextButton(onClick = { vm.switchSession(di); onDone() }) { Text("Passa a ${t.name}", color = K.Accent2) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Indietro", color = K.Text) } }
    )
}
