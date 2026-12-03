package it.kore.training.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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

// Home e primo avvio a passi (design v5): titolo grande a sinistra, lince a destra, una domanda per schermata.

private val Ink = Color(0xFF1B1209)
private val WEEKDAYS = listOf("L", "M", "M", "G", "V", "S", "D")
private val GOALS = linkedMapOf(
    "MASSA" to ("Più massa muscolare" to "Più volume, più crescita"),
    "FORZA" to ("Più forza" to "Carichi alti, poche ripetizioni"),
    "DIMAGRIRE" to ("Meno grasso" to "Mantieni i muscoli mentre dimagrisci"),
    "FORMA" to ("Stare in forma" to "Costanza senza stress")
)
private val LEVEL_TEXT = linkedMapOf(
    Level.PRINCIPIANTE to ("Sto iniziando" to "Meno di un anno di palestra"),
    Level.INTERMEDIO to ("Mi alleno da un po'" to "Da 1 a 3 anni, conosco i fondamentali"),
    Level.AVANZATO to ("Sono esperto" to "Più di 3 anni, carichi importanti")
)
private val FOCUS = linkedMapOf("PETTO" to "Petto", "DORSO" to "Dorso", "SPALLE" to "Spalle", "BRACCIA" to "Braccia",
    "GAMBE" to "Gambe", "GLUTEI" to "Glutei", "ADDOME" to "Addome", "POLPACCI" to "Polpacci")
private val GEAR = linkedMapOf("BILANCIERE" to "Bilanciere", "MANUBRI" to "Manubri", "CAVI" to "Cavi",
    "PANCA" to "Panca", "SBARRA" to "Sbarra", "MACCHINE" to "Macchine")

private fun splitFor(days: Int) = if (days >= 5) SplitType.PPL else SplitType.SPLIT_A

private fun minutes(plan: PlannedDay) =
    (Math.round(plan.items.sumOf { it.rx.sets * (45 + it.rx.restSec) } / 60.0 / 5) * 5).toInt()

/** Titolo con la seconda parte in oro. */
@Composable
private fun Title(a: String, b: String = "", size: Int = 30, center: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        buildAnnotatedString { append(a); if (b.isNotEmpty()) withStyle(SpanStyle(color = K.Accent)) { append(b) } },
        fontSize = size.sp, lineHeight = (size * 1.14).sp, fontWeight = FontWeight.ExtraBold,
        textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun Sub(text: String, center: Boolean = false, size: Int = 15) =
    Text(text, color = K.Muted, fontSize = size.sp, lineHeight = (size * 1.5).sp,
        textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = Modifier.fillMaxWidth())

@Composable
private fun Lynx(modifier: Modifier) =
    Image(painterResource(R.drawable.lince_full), null, modifier, contentScale = ContentScale.Fit)

@Composable
private fun Cta(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (enabled) K.Accent2 else K.Surface2).clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) Ink else K.Muted, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp) }
}

// --------------------------------------------------------------------------- primo avvio

private class ObState(p: Profile) {
    var goal by mutableStateOf(p.goal)
    var days by mutableStateOf(p.trainingDays.ifEmpty { listOf(0, 1, 3, 4) })
    var level by mutableStateOf(p.level)
    var focus by mutableStateOf(p.focus)
    var gear by mutableStateOf(p.equipment)
    var name by mutableStateOf(p.name)
    var sex by mutableStateOf(p.sex)
    var age by mutableStateOf("")
    var height by mutableStateOf("")
    var weight by mutableStateOf("")
}

private const val OB_STEPS = 8

@Composable
fun OnboardingFlow(vm: AppViewModel, onDone: () -> Unit) {
    val data by vm.data.collectAsState()
    val ctx = LocalContext.current
    val s = remember { ObState(data.profile) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step = if (step == 10) 9 else step - 1 }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            val ok = text != null && vm.repo.importJson(text)
            Toast.makeText(ctx, if (ok) "Backup ripristinato" else "File non valido", Toast.LENGTH_SHORT).show()
            if (ok && vm.data.value.profile.onboarded) onDone()
        }
    }
    fun finish() {
        val p = data.profile
        val n = s.days.size.coerceIn(3, 6)
        vm.saveProfile(p.copy(
            name = s.name.trim(), sex = s.sex, goal = s.goal, level = s.level, trainingDays = s.days, focus = s.focus, equipment = s.gear,
            daysPerWeek = n, split = splitFor(n),
            age = s.age.toIntOrNull() ?: p.age, heightCm = s.height.toIntOrNull() ?: p.heightCm,
            weightKg = s.weight.replace(',', '.').toDoubleOrNull() ?: p.weightKg, onboarded = true
        ))
        vm.setProgram(ProgramState(startedAt = System.currentTimeMillis()))
        onDone()
    }

    Box(Modifier.fillMaxSize().background(K.Bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
            if (step in 1..OB_STEPS) StepsBar(step) { step-- }
            else if (step >= 9) Row(Modifier.padding(start = 6.dp, top = 4.dp)) {
                IconButton(onClick = { step = if (step == 10) 9 else 8 }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") }
            }
            when (step) {
                0 -> Welcome()
                1 -> { Head("Per cosa ti ", "alleni?", "Scegli quello che conta di più per te adesso.")
                    Opts { GOALS.forEach { (k, v) -> Opt(s.goal == k, v.first, v.second) { s.goal = k } } } }
                2 -> Method()
                3 -> Days(s)
                4 -> { Head("Da quanto ti ", "alleni?", "Decide serie, margine di ripetizioni e tecniche di intensità.")
                    Opts { LEVEL_TEXT.forEach { (k, v) -> Opt(s.level == k, v.first, v.second) { s.level = k } } } }
                5 -> Zones(s)
                6 -> Gear(s)
                7 -> AboutYou(s)
                8 -> Weekly()
                9 -> HowToStart(onPlan = { finish() }, onImport = { step = 10 })
                10 -> ImportPlan(onBackup = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, onAuto = { finish() })
            }
        }
        if (step != 9 && step != 10) Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, K.Bg, K.Bg))).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (step) {
                0 -> { Cta("Iniziamo") { step = 1 }
                    TextButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Ho già un backup di KORE", color = K.Text, fontWeight = FontWeight.Bold) } }
                3 -> Cta("Avanti", enabled = s.days.size >= 3) { step = 4 }
                5 -> Cta(if (s.focus.isEmpty()) "Allena tutto in modo uniforme" else "Avanti") { step = 6 }
                7 -> { Cta("Avanti") { step = 8 }
                    TextButton(onClick = { s.age = ""; s.height = ""; s.weight = ""; step = 8 }) { Text("Salta", color = K.Text, fontWeight = FontWeight.Bold) } }
                else -> Cta("Avanti") { step++ }
            }
        }
    }
}

@Composable
private fun StepsBar(step: Int, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 22.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(OB_STEPS) { i -> Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i < step) K.Accent else K.Surface2)) }
        }
    }
}

@Composable
private fun Head(a: String, b: String, sub: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = 196.dp).padding(start = 20.dp, top = 14.dp)) {
        Column(Modifier.padding(end = 130.dp)) {
            Title(a, b)
            Spacer(Modifier.height(10.dp))
            Sub(sub)
        }
        Lynx(Modifier.align(Alignment.TopEnd).padding(end = 10.dp).height(196.dp))
    }
}

@Composable
private fun Opts(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable
private fun Opt(on: Boolean, title: String, sub: String, lead: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(16.dp))
            .background(if (on) Brush.horizontalGradient(listOf(K.Accent.copy(alpha = 0.13f), K.Accent.copy(alpha = 0.03f))) else Brush.linearGradient(listOf(K.Surface, K.Surface)))
            .border(1.5.dp, if (on) K.Accent else K.Line, RoundedCornerShape(16.dp))
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (lead != null) lead() else Lynx(Modifier.size(width = 42.dp, height = 54.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(sub, color = K.Muted, fontSize = 13.5.sp)
        }
    }
}

@Composable
private fun Welcome() {
    Box(Modifier.fillMaxWidth().background(Brush.radialGradient(listOf(K.Accent2.copy(alpha = 0.28f), Color.Transparent), radius = 700f))) {
        Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(240.dp).clip(CircleShape).border(2.dp, K.Accent.copy(alpha = 0.55f), CircleShape)) { LynxWave(size = 240.dp) }
            Spacer(Modifier.height(26.dp))
            Text("KORE", fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = K.Accent, letterSpacing = 8.sp)
            Spacer(Modifier.height(10.dp))
            Title("Sono la tua lince\nin palestra.", size = 27, center = true)
            Spacer(Modifier.height(10.dp))
            Sub("Qualche domanda veloce e preparo la tua prima scheda. Ci vuole un minuto.", center = true)
        }
    }
}

@Composable
private fun Method() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Title("Il muscolo cresce con il volume che ", "riesci a ripetere", size = 25, center = true)
        Spacer(Modifier.height(10.dp))
        Sub("Per questo la prima settimana parti con carichi che controlli bene. Dalla seconda KORE li alza, quando le tue serie dicono che sei pronto.", center = true)
        Spacer(Modifier.height(24.dp))
        Lynx(Modifier.height(380.dp))
    }
}

@Composable
private fun Days(s: ObState) {
    Head("Quali giorni\nsono ", "tuoi?", "Li distribuiamo per farti recuperare. Tocca un giorno per aggiungerlo o toglierlo.")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        WEEKDAYS.forEachIndexed { i, d ->
            val on = i in s.days
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(if (on) K.Accent.copy(alpha = 0.15f) else Color.Transparent)
                        .border(2.dp, if (on) K.Accent else K.Line, CircleShape)
                        .clickable { s.days = if (on) s.days - i else (s.days + i).sorted() },
                    contentAlignment = Alignment.Center
                ) { Text(d, fontWeight = FontWeight.Bold, color = if (on) K.Text else K.Muted) }
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) K.Accent else Color.Transparent))
            }
        }
    }
    val n = s.days.size
    Text("$n ${if (n == 1) "giorno" else "giorni"} su 7", color = K.Accent, fontWeight = FontWeight.Bold, fontSize = 17.sp,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 6.dp))
    Box(Modifier.padding(horizontal = 16.dp)) {
        Sub(if (n < 3) "Scegline almeno 3: il metodo KORE lavora su più sedute a settimana."
            else "Programma consigliato: " + Program.templates(splitFor(n)).joinToString(" · ") { it.name }, center = true, size = 13)
    }
}

// sagome del corpo: le zone scelte si colorano (stessi tracciati della web app iPhone)
private const val BODY = "M22 28h30l6 6 8 34-6 2-9-28-1 30 3 40-4 34h-8l-2-34-1-22-1 22-2 34h-8l-4-34 3-40-1-30-9 28-6-2 8-34z"
private val FRONT = listOf("PETTO" to "M26 32h22l1 12H25z", "ADDOME" to "M28 46h18l-1 20H29z", "GAMBE" to "M25 84h10l-1 26h-8zM39 84h10l-1 26h-8z",
    "BRACCIA" to "M12 44l5 2-5 20-5-2zM62 44l-5 2 5 20 5-2z", "SPALLE" to "M18 30h8v8h-9zM48 30h8l1 8h-9z")
private val BACK = listOf("DORSO" to "M27 32h20l2 22H25z", "GLUTEI" to "M26 70h22l1 12H25z", "POLPACCI" to "M25 112h9l-1 18h-7zM40 112h9l-1 18h-7z",
    "SPALLE" to "M18 30h8v8h-9zM48 30h8l1 8h-9z")

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

@Composable
private fun BodyShape(back: Boolean, sel: List<String>) {
    val body = remember { path(BODY) }
    val zones = remember(back) { (if (back) BACK else FRONT).map { it.first to path(it.second) } }
    Canvas(Modifier.size(74.dp, 150.dp)) {
        scale(size.width / 74f, size.height / 150f, Offset.Zero) {
            drawCircle(Color(0xFF2E2836), 10f, Offset(37f, 14f))
            drawPath(body, Color(0xFF2E2836))
            drawPath(body, Color(0xFF5A4E62), style = Stroke(1f))
            zones.forEach { (k, p) -> drawPath(p, if (k in sel) K.Accent2 else Color(0xFF4A4052)) }
        }
    }
}

@Composable
private fun Zones(s: ObState) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp)) {
        Title("Vuoi dare più spazio a qualche muscolo?", size = 24, center = true)
        Spacer(Modifier.height(8.dp))
        Sub("Scegline quanti vuoi, oppure nessuno: la scheda resta completa.", center = true, size = 14)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(40.dp, Alignment.CenterHorizontally)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { BodyShape(false, s.focus); Text("Davanti", color = K.Muted, fontSize = 12.sp) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { BodyShape(true, s.focus); Text("Dietro", color = K.Muted, fontSize = 12.sp) }
    }
    Text(if (s.focus.isEmpty()) "Nessuna scelta: alleni tutto in modo equilibrato" else s.focus.joinToString(", ") { FOCUS[it] ?: it } + " in evidenza",
        color = K.Accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 16.dp))
    Grid2(FOCUS.entries.toList()) { (k, l) ->
        val on = k in s.focus
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) K.Accent.copy(alpha = 0.1f) else K.Surface)
                .border(1.5.dp, if (on) K.Accent else K.Line, RoundedCornerShape(14.dp))
                .clickable { s.focus = if (on) s.focus - k else s.focus + k }.padding(14.dp)
        ) { Text(l, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
    }
}

@Composable
private fun <T> Grid2(items: List<T>, cell: @Composable (T) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { Box(Modifier.weight(1f)) { cell(it) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Piccolo attrezzo disegnato (stesse forme della web app). */
@Composable
private fun GearIcon(k: String) {
    val gold = K.Accent; val metal = Color(0xFF8F8797)
    Canvas(Modifier.size(34.dp, 24.dp)) {
        scale(size.width / 34f, size.height / 24f, Offset.Zero) { gearShape(k, gold, metal) }
    }
}

private fun DrawScope.gearShape(k: String, gold: Color, metal: Color) {
    fun r(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRoundRect(c, Offset(x, y), Size(w, h), androidx.compose.ui.geometry.CornerRadius(1.5f))
    when (k) {
        "BILANCIERE" -> { r(2f, 10f, 30f, 2.4f, metal); r(5f, 3f, 4f, 16f, gold); r(25f, 3f, 4f, 16f, gold) }
        "MANUBRI" -> { r(9f, 9.6f, 16f, 3f, metal); r(5f, 5f, 6f, 12f, gold); r(23f, 5f, 6f, 12f, gold) }
        "CAVI" -> { drawLine(metal, Offset(6f, 2f), Offset(6f, 22f), 2.4f); drawLine(metal, Offset(6f, 4f), Offset(24f, 4f), 2.4f)
            drawLine(Color(0xFFB9AEBD), Offset(24f, 4f), Offset(24f, 16f), 1f); r(19f, 16f, 10f, 4f, gold) }
        "PANCA" -> { r(3f, 8f, 28f, 5f, gold); drawLine(metal, Offset(8f, 13f), Offset(8f, 20f), 2.6f); drawLine(metal, Offset(26f, 13f), Offset(26f, 20f), 2.6f) }
        "SBARRA" -> { drawLine(metal, Offset(5f, 22f), Offset(5f, 3f), 2.4f); drawLine(metal, Offset(29f, 3f), Offset(29f, 22f), 2.4f); drawLine(gold, Offset(5f, 5f), Offset(29f, 5f), 3f) }
        "MACCHINE" -> { r(4f, 2f, 8f, 20f, metal); r(6f, 5f, 4f, 3f, gold); r(6f, 10f, 4f, 3f, gold)
            drawLine(gold, Offset(12f, 14f), Offset(28f, 14f), 3f); drawLine(gold, Offset(28f, 14f), Offset(28f, 22f), 3f) }
    }
}

@Composable
private fun Gear(s: ObState) {
    Head("Con cosa ti ", "alleni?", "Segna quello che hai a disposizione.")
    val all = GEAR.keys.all { it in s.gear }
    Opts {
        Opt(all, "Vado in palestra", "Ho tutto: seleziono già tutto io", lead = { Icon(Icons.Filled.FitnessCenter, null, tint = K.Accent, modifier = Modifier.size(34.dp)) }) {
            s.gear = if (all) emptyList() else GEAR.keys.toList()
        }
    }
    Spacer(Modifier.height(6.dp))
    Grid2(GEAR.entries.toList()) { (k, l) ->
        val on = k in s.gear
        Row(
            Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(29.dp)).background(if (on) K.Accent.copy(alpha = 0.12f) else K.Surface)
                .border(1.5.dp, if (on) K.Accent else K.Line, RoundedCornerShape(29.dp))
                .clickable { s.gear = if (on) s.gear - k else s.gear + k }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { GearIcon(k); Spacer(Modifier.width(10.dp)); Text(l, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp) }
    }
}

@Composable
private fun AboutYou(s: ObState) {
    Head("Due dati ", "su di te", "Servono per calorie e progressi. Puoi saltarli e aggiungerli dopo nel Profilo.")
    Column(Modifier.padding(horizontal = 16.dp)) {
        OutlinedTextField(s.name, { s.name = it }, label = { Text("Come ti chiami?") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Segmented(Sex.entries.map { it.label }, Sex.entries.indexOf(s.sex), { s.sex = Sex.entries[it] })
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(s.age, { s.age = it }, "Età", Modifier.weight(1f), decimal = false)
            NumberField(s.height, { s.height = it }, "Altezza", Modifier.weight(1f), decimal = false, suffix = "cm")
            NumberField(s.weight, { s.weight = it }, "Peso", Modifier.weight(1f), suffix = "kg")
        }
    }
}

@Composable
private fun Weekly() {
    Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
        Title("Ogni settimana\n", "un passo avanti", size = 38)
        Spacer(Modifier.height(10.dp))
        Sub("KORE ti dice quanto caricare, serie dopo serie, e ti avvisa quando batti un record.")
    }
    Box(Modifier.fillMaxWidth().height(380.dp)) {
        Column(
            Modifier.padding(horizontal = 36.dp).fillMaxWidth().height(290.dp).clip(RoundedCornerShape(26.dp))
                .background(K.Surface).border(1.dp, K.Line, RoundedCornerShape(26.dp)).padding(18.dp)
        ) {
            Text("Panca piana · carico migliore · esempio", color = K.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            LineChart(listOf(60.0, 62.5, 65.0, 67.5, 72.5, 75.0, 77.5, 80.0), height = 200.dp, color = K.Accent2)
        }
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 30.dp).clip(RoundedCornerShape(16.dp))
                .background(K.Surface).border(2.dp, K.Accent, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text("NUOVO RECORD", color = K.Accent, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.sp)
            Text("80 kg × 6", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            Text("Panca piana · esempio", color = K.Muted, fontSize = 12.sp)
        }
        Lynx(Modifier.align(Alignment.BottomEnd).padding(end = 4.dp).height(230.dp))
    }
}

@Composable
private fun HowToStart(onPlan: () -> Unit, onImport: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(236.dp)) {
        Lynx(Modifier.align(Alignment.TopEnd).padding(end = 16.dp).height(200.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp)) {
            Title("Come vuoi ", "iniziare?")
            Spacer(Modifier.height(6.dp))
            Sub("Puoi sempre cambiare idea dopo.")
        }
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BigChoice(true, "Preparami la scheda", "Uso le tue risposte e il metodo KORE: 3 fasi, progressioni automatiche.", onPlan)
        BigChoice(false, "Ho già una scheda", "Ripristina un backup di KORE. L'importazione da foto o file arriva presto.", onImport)
    }
}

@Composable
private fun BigChoice(reco: Boolean, title: String, sub: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 134.dp).clip(RoundedCornerShape(20.dp))
            .background(if (reco) Brush.linearGradient(listOf(K.Accent.copy(alpha = 0.14f), K.Surface)) else Brush.linearGradient(listOf(K.Surface, K.Surface)))
            .border(1.5.dp, if (reco) K.Accent else K.Line, RoundedCornerShape(20.dp)).clickable { onClick() }
    ) {
        Column(Modifier.padding(16.dp).fillMaxWidth(0.62f)) {
            if (reco) Row(
                Modifier.clip(RoundedCornerShape(8.dp)).background(K.Accent.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Icon(Icons.Filled.Star, null, tint = K.Accent, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(4.dp)); Text("Consigliato", color = K.Accent, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            Text(sub, color = K.Muted, fontSize = 14.sp, lineHeight = 21.sp)
        }
        Lynx(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp).offset(y = 10.dp).height(116.dp))
    }
}

@Composable
private fun ImportPlan(onBackup: () -> Unit, onAuto: () -> Unit) {
    Column(Modifier.padding(horizontal = 22.dp, vertical = 10.dp)) {
        Title("Importa la tua scheda", size = 25, center = true)
        Spacer(Modifier.height(8.dp))
        Sub("Ripristina subito un backup di KORE. Presto potrai anche mandarmi una foto o un file della tua scheda.", center = true, size = 14)
    }
    Column(Modifier.padding(horizontal = 18.dp)) {
        ImportRow(Icons.Filled.Description, "Backup di KORE", "Il file .json salvato dall'app iPhone o Android", onBackup)
        ImportRow(Icons.Filled.Image, "Dalla galleria", "Uno o più screenshot della scheda", null)
        ImportRow(Icons.Filled.Notes, "Incolla il testo", "Da un messaggio o da una nota", null)
        ImportRow(Icons.Filled.PhotoCamera, "Scatta una foto", "Al foglio della tua scheda", null)
    }
    TextButton(onClick = onAuto, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Oppure lascia fare a KORE", color = K.Accent, fontWeight = FontWeight.Bold) }
}

@Composable
private fun ImportRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable { onClick() } else it }.padding(vertical = 15.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (onClick != null) K.Accent else K.Muted)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (onClick != null) K.Text else K.Muted)
                if (onClick == null) Text("  In arrivo", color = K.Accent2, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
            }
            Text(sub, color = K.Muted, fontSize = 13.sp)
        }
        if (onClick != null) Icon(Icons.Filled.ChevronRight, null, tint = K.Muted)
    }
    HorizontalDivider(color = K.Line)
}

// --------------------------------------------------------------------------- Home

private val longDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)

@Composable
fun HomeV5(vm: AppViewModel, nav: NavHostController, data: AppData, sel: Int, plan: PlannedDay, onPick: (Int) -> Unit) {
    val st = data.program
    val p = data.profile
    val today = LocalDate.now()
    val ws = Stats.weekStart(today)
    val doneDays = remember(data.history) { data.history.map { Stats.day(it.startedAt) }.filter { !it.isBefore(ws) }.toSet() }
    val thisWeek = remember(data.history) { data.history.count { !Stats.day(it.startedAt).isBefore(ws) } }
    val last = data.history.maxByOrNull { it.startedAt }
    val rec = remember(data.history) { Stats.records(data.history).firstOrNull() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().heightIn(min = 168.dp)
            .background(Brush.radialGradient(listOf(K.Accent2.copy(alpha = 0.14f), Color.Transparent), center = Offset(900f, 120f), radius = 600f))) {
            Column(Modifier.padding(start = 20.dp, top = 14.dp, end = 150.dp)) {
                Text(today.format(longDate).replaceFirstChar { it.uppercase() }, color = K.Muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                if (p.name.isBlank()) Title("Pronto ad\n", "allenarti?", size = 32) else Title("Ciao,\n", p.name.trim(), size = 32)
                Spacer(Modifier.height(6.dp))
                Text("${Program.phases[st.phase].name} · Settimana ${st.week} di ${Program.WEEKS_PER_MESO}" + if (plan.deload) " · scarico" else "",
                    color = K.Muted, fontSize = 13.sp)
            }
            Image(painterResource(R.drawable.lince_meta), "La lince di KORE", Modifier.align(Alignment.TopEnd).width(160.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            // settimana
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                WEEKDAYS.forEachIndexed { i, d ->
                    val day = ws.plusDays(i.toLong())
                    val done = day in doneDays
                    val isToday = day == today
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(d, color = K.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(if (done) K.Accent else if (isToday) Color.Transparent else K.Surface2)
                                .border(2.dp, if (isToday && !done) K.Accent2 else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (done) Icon(Icons.Filled.Check, null, tint = Ink, modifier = Modifier.size(18.dp))
                            else Text("${day.dayOfMonth}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.size(4.dp).clip(CircleShape).background(if (i in p.trainingDays) K.Accent else Color.Transparent))
                    }
                }
            }
            val awayDays = if (last != null && data.active == null)
                ((System.currentTimeMillis() - (last.endedAt ?: last.startedAt)) / 86_400_000L).toInt() else 0
            if (awayDays >= 7) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(K.Surface)
                        .border(1.dp, K.Accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LynxFace(size = 64.dp, description = "La lince di KORE")
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Bentornato! Sono passati $awayDays giorni.", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Ripartiamo da qui: oggi ascolta il corpo e, se serve, scala un po' i carichi suggeriti.", color = K.Muted, fontSize = 13.sp)
                    }
                }
            }
            SectionTitle(if (data.active != null) "Allenamento in corso" else "Scegli l'allenamento")
            DayPicker(data, sel, st.dayIndex, onPick)
            Spacer(Modifier.height(12.dp))
            // sessione
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A2716), K.Surface, K.Surface)))
                    .border(1.5.dp, K.Accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp)).padding(16.dp)
            ) {
                Text(if (data.active != null) "In corso" else if (sel == st.dayIndex) "Prossima sessione" else "Scelta da te",
                    color = K.Accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Giorno ${sel + 1} · ${plan.template.name}", fontWeight = FontWeight.ExtraBold, fontSize = 25.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallChip("${plan.items.size} esercizi"); SmallChip("circa ${minutes(plan)} min")
                }
                Row(Modifier.padding(vertical = 12.dp).clickable { nav.navigate("day/$sel") }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    plan.items.take(7).forEach { FigTile(it.exercise.id, 42) }
                }
                Box(
                    Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(K.Accent2)
                        .clickable { if (data.active == null) vm.startSession(sel); nav.navigate("workout") },
                    contentAlignment = Alignment.Center
                ) { Text(if (data.active != null) "Riprendi allenamento" else "Inizia allenamento", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp) }
                TextButton(onClick = { nav.navigate("day/$sel") }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Edit, null, tint = K.Accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text("Vedi e modifica la scheda", color = K.Accent, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
            TodayActivityCard(nav)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile("Questa settimana", "$thisWeek di ${p.daysPerWeek}", "allenamenti", Modifier.weight(1f), null)
                when {
                    rec != null -> Tile("Miglior record", "${rec.exercise.name.substringBefore(' ')} ${Calc.fmt(rec.heaviest)} kg", "× ${rec.heaviestReps}", Modifier.weight(1f)) { nav.navigate("progress") }
                    last != null -> Tile("Ultima seduta", last.title, Stats.day(last.startedAt).format(itDate), Modifier.weight(1f)) { nav.navigate("session/${last.id}") }
                    else -> Tile("Il metodo", "3 fasi", "Scopri come funziona", Modifier.weight(1f)) { nav.navigate("guide") }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SmallChip(t: String) =
    Text(t, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(K.Surface2).padding(horizontal = 8.dp, vertical = 4.dp))

@Composable
private fun Tile(label: String, value: String, sub: String, modifier: Modifier, onClick: (() -> Unit)?) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(K.Surface).border(1.dp, K.Line, RoundedCornerShape(16.dp))
            .let { if (onClick != null) it.clickable { onClick() } else it }.padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(label, color = K.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp))
        Text(sub, color = K.Muted, fontSize = 12.sp, maxLines = 1)
    }
}
