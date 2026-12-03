package it.kore.training.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import it.kore.training.AppViewModel
import it.kore.training.data.AppData
import it.kore.training.data.Body
import it.kore.training.data.BodyCheck
import it.kore.training.data.Calc
import it.kore.training.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val Ink = Color(0xFF1B1209)
private val dmy: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)
private fun day(e: Long) = LocalDate.ofEpochDay(e).format(dmy)
private fun f1(v: Double) = Calc.fmt((v * 10).roundToInt() / 10.0)
private fun diff(v: Double): String { val r = (v * 10).roundToInt() / 10.0; return (if (r > 0) "+" else if (r < 0) "−" else "") + Calc.fmt(abs(r)) }

/** Primo e ultimo valore registrato per una chiave (partenza e ultimo controllo). */
private fun firstLast(checks: List<BodyCheck>, get: (BodyCheck) -> Double?): Pair<Double?, Double?> {
    val v = checks.mapNotNull(get)
    return v.firstOrNull() to (if (v.size >= 2) v.last() else null)
}

private fun DrawScope.badge(x: Float, y: Float, n: Int, r: Float = 8f) {
    drawCircle(Color(0xFFFF7A30), r, Offset(x, y))
    val p = android.graphics.Paint().apply {
        color = android.graphics.Color.rgb(27, 18, 9); textSize = r * 1.25f; isFakeBoldText = true
        textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true
    }
    drawContext.canvas.nativeCanvas.drawText("$n", x, y + r * 0.45f, p)
}

/** Metri a nastro sulla figura: tutti (tratteggiati) o solo [only] (pieno). */
private fun DrawScope.tapes(only: String? = null) {
    Body.circ.forEachIndexed { i, p ->
        if (only != null && only != p.key) return@forEachIndexed
        val ry = maxOf(3f, p.rx / 6f)
        drawOval(Color(0xFFF2B544), Offset(p.x - p.rx, p.y - ry), Size(2 * p.rx, 2 * ry),
            style = Stroke(if (only != null) 3f else 2f, pathEffect = if (only != null) null else PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
        val bx = if (p.key == "bicipite") p.x - p.rx - 12f else p.x + p.rx + 11f
        badge(bx, p.y, i + 1)
    }
}

private fun DrawScope.skinDots(back: Boolean, only: String? = null) {
    Body.skin.forEachIndexed { i, p ->
        if (p.back != back || (only != null && only != p.key)) return@forEachIndexed
        if (only != null) drawCircle(Color(0x55FF7A30), 16f, Offset(p.x, p.y))
        drawCircle(Color(0xFFFFD27A), 10f, Offset(p.x, p.y)); badge(p.x, p.y, i + 1, 9f)
    }
}

@Composable
private fun NumBadge(n: Int) =
    Box(Modifier.size(20.dp).clip(CircleShape).background(K.Accent2), contentAlignment = Alignment.Center) {
        Text("$n", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }

@Composable
private fun OrangeCta(text: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(K.Accent2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, tint = Ink); Spacer(Modifier.width(6.dp)) }
            Text(text, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        }
    }
}

// =====================================================================================================
// Misure corporee: figura con i punti, peso, tabella partenza / controllo
// =====================================================================================================

@Composable
fun MeasuresScreen(vm: AppViewModel, nav: NavHostController) {
    val data by vm.data.collectAsState()
    val checks = data.bodyChecks
    Column(Modifier.fillMaxSize()) {
        KTopBar("Misure corporee", onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                BodyView(false, 150.dp, Modifier.offset(x = (-8).dp), overlay = { tapes() })
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val (w0, w1) = firstLast(checks) { it.weightKg }
                    KCard {
                        Text("Peso", color = K.Muted, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text((w1 ?: w0)?.let { f1(it) } ?: "–", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                            Text(" kg", color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                        }
                        if (w0 != null && w1 != null) Text("${diff(w1 - w0)} kg dalla partenza", color = K.Muted, fontSize = 12.sp)
                    }
                    KCard {
                        Text("Partenza", color = K.Muted, fontSize = 12.sp)
                        Text(checks.firstOrNull()?.let { day(it.epochDay) } ?: "Da fare", fontWeight = FontWeight.ExtraBold)
                        if (checks.size >= 2) {
                            Spacer(Modifier.height(6.dp)); Text("Ultimo controllo", color = K.Muted, fontSize = 12.sp)
                            Text(day(checks.last().epochDay), fontWeight = FontWeight.ExtraBold)
                        }
                        checks.lastOrNull()?.let {
                            Spacer(Modifier.height(6.dp)); Text("Prossimo", color = K.Muted, fontSize = 12.sp)
                            Text(LocalDate.ofEpochDay(it.epochDay).plusWeeks(4).format(dmy), fontWeight = FontWeight.ExtraBold, color = K.Accent)
                        }
                    }
                }
            }
            if (checks.isEmpty()) {
                KCard(highlight = true) {
                    Text("Prendi le misure di partenza", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Ti guido punto per punto con il metro da sarta. Poi ripeti il controllo ogni 4 settimane, alla stessa ora e prima di allenarti.", color = K.Muted, fontSize = 13.sp)
                }
            } else KCard {
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("CIRCONFERENZA (CM)", color = K.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text("INIZIO", color = K.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                    Text("CONTR.", color = K.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
                    Text("DIFF.", color = K.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
                }
                Body.circ.forEachIndexed { i, p ->
                    val (a, b) = firstLast(checks) { it.circ[p.key] }
                    HorizontalDivider(color = K.Line)
                    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        NumBadge(i + 1); Spacer(Modifier.width(8.dp))
                        Text(p.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(a?.let { f1(it) } ?: "–", color = K.Muted, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                        Text(b?.let { f1(it) } ?: "–", fontWeight = FontWeight.Bold, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
                        val d = if (a != null && b != null) b - a else null
                        val good = d != null && (if (p.key in Body.lowerIsBetter) d < 0 else d > 0)
                        Text(d?.let { diff(it) } ?: "", fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(48.dp), textAlign = TextAlign.End,
                            color = when { d == null || abs(d) < 0.05 -> K.Muted; good -> K.Good; else -> K.Accent })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { nav.navigate("skinfolds") }, Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Plicometria", color = K.Text, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { nav.navigate("bodyeval") }, Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Valutazione", color = K.Text, fontWeight = FontWeight.Bold)
                }
            }
            if (checks.isNotEmpty()) {
                SectionTitle("Controlli")
                checks.reversed().forEach { c ->
                    var ask by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(day(c.epochDay), fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(c.weightKg?.let { "${f1(it)} kg" }, "${c.circ.size} misure".takeIf { c.circ.isNotEmpty() }, "${c.skin.size} pliche".takeIf { c.skin.isNotEmpty() }).joinToString(" · "),
                                color = K.Muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { ask = true }) { Icon(Icons.Filled.Delete, "Elimina", tint = K.Muted) }
                    }
                    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = K.Surface,
                        title = { Text("Eliminare il controllo del ${day(c.epochDay)}?") },
                        confirmButton = { TextButton(onClick = { vm.deleteBodyCheck(c.epochDay); ask = false }) { Text("Elimina", color = K.Bad) } },
                        dismissButton = { TextButton(onClick = { ask = false }) { Text("Annulla", color = K.Muted) } })
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.padding(16.dp)) {
            OrangeCta(if (checks.isEmpty()) "Misure di partenza" else "Nuovo controllo", icon = Icons.Filled.Add) { nav.navigate("measures/new") }
        }
    }
}

// =====================================================================================================
// Inserimento guidato, un punto alla volta
// =====================================================================================================

private data class MStep(val kind: Char, val key: String, val label: String, val how: String, val unit: String, val inc: Double, val back: Boolean = false)

@Composable
fun MeasureEntryScreen(vm: AppViewModel, nav: NavHostController, skinOnly: Boolean) {
    val data by vm.data.collectAsState()
    val today = LocalDate.now().toEpochDay()
    val existing = data.bodyChecks.firstOrNull { it.epochDay == today }
    val last = data.bodyChecks.lastOrNull()
    // 'w' peso, 'c' circonferenza, 's' plica
    val circSteps = remember {
        listOf(MStep('w', "peso", "Peso", "Al mattino, a digiuno e dopo il bagno, senza scarpe.", "kg", 0.1)) +
            Body.circ.map { MStep('c', it.key, it.label, it.how, "cm", 0.5) }
    }
    var mode by rememberSaveable { mutableStateOf(if (skinOnly) "skin?" else "circ") } // circ, skin?, skin7, skin3, done
    var idx by rememberSaveable { mutableIntStateOf(0) }
    val values = remember { mutableStateMapOf<String, Double>() }
    val steps = when (mode) {
        "circ" -> circSteps
        "skin7" -> Body.skin.map { MStep('s', it.key, it.label, it.how, "mm", 0.5, it.back) }
        "skin3" -> Body.skin3(data.profile.sex).mapNotNull { k -> Body.skin.firstOrNull { it.key == k } }.map { MStep('s', it.key, it.label, it.how, "mm", 0.5, it.back) }
        else -> emptyList()
    }

    fun save() {
        val base = existing ?: BodyCheck(today)
        val circ = base.circ + values.filterKeys { k -> Body.circ.any { it.key == k } }
        val skin = base.skin + values.filterKeys { k -> Body.skin.any { it.key == k } }
        vm.saveBodyCheck(base.copy(weightKg = values["peso"] ?: base.weightKg, circ = circ, skin = skin))
    }

    BackHandler(enabled = idx > 0 && steps.isNotEmpty()) { idx-- }
    Column(Modifier.fillMaxSize()) {
        KTopBar(if (data.bodyChecks.isEmpty()) "Misure di partenza" else "Nuovo controllo", onBack = { nav.popBackStack() }) {
            if (steps.isNotEmpty()) TextButton(onClick = { if (idx < steps.lastIndex) idx++ else { mode = if (mode == "circ") "skin?" else "done"; idx = 0 } }) {
                Text("Salta", color = K.Muted, fontWeight = FontWeight.Bold)
            }
        }
        when {
            steps.isNotEmpty() -> {
                val st = steps[idx.coerceIn(0, steps.lastIndex)]
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    steps.indices.forEach { i ->
                        Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (i == idx) K.Accent2 else if (i < idx) K.Accent else K.Surface2))
                    }
                }
                Text("${if (st.kind == 's') "Plica" else "Misura"} ${idx + 1} di ${steps.size}", color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, top = 6.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (st.kind) {
                        'c' -> BodyView(false, 170.dp, overlay = { tapes(st.key) })
                        's' -> BodyView(st.back, 170.dp, overlay = { skinDots(st.back, st.key) })
                        else -> Box(Modifier.height(140.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.MonitorWeight, null, tint = K.Accent, modifier = Modifier.size(72.dp)) }
                    }
                    Text(st.label, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                    Text(st.how, color = K.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
                    val prev = when (st.kind) { 'w' -> last?.weightKg; 'c' -> last?.circ?.get(st.key); else -> last?.skin?.get(st.key) }
                    val def = when (st.kind) { 'w' -> data.profile.weightKg; 'c' -> 50.0; else -> 15.0 }
                    var text by remember(st.key) { mutableStateOf(f1(values[st.key] ?: prev ?: def).replace(',', '.')) }
                    fun setV(v: Double) { val r = (v / st.inc).roundToInt() * st.inc; text = f1(r.coerceAtLeast(0.0)).replace(',', '.') }
                    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        StepBtn(Icons.Filled.Remove) { setV((text.replace(',', '.').toDoubleOrNull() ?: def) - st.inc) }
                        BasicTextField(
                            text, { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                            textStyle = TextStyle(color = K.Text, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, cursorBrush = SolidColor(K.Accent),
                            modifier = Modifier.width(160.dp)
                        )
                        Text(st.unit, color = K.Muted, fontSize = 18.sp)
                        StepBtn(Icons.Filled.Add) { setV((text.replace(',', '.').toDoubleOrNull() ?: def) + st.inc) }
                    }
                    Text((prev?.let { "Ultima volta: ${f1(it)} ${st.unit} · " } ?: "") + "passo ${Calc.fmt(st.inc)} ${st.unit}", color = K.Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.padding(16.dp)) {
                        val next = steps.getOrNull(idx + 1)
                        OrangeCta(if (next != null) "Avanti: ${next.label}" else "Fatto") {
                            text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { values[st.key] = it }
                            if (next != null) idx++ else { mode = if (mode == "circ") "skin?" else "done"; idx = 0 }
                        }
                    }
                }
            }
            mode == "skin?" -> Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Vuoi aggiungere le pliche?", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Text("Con il plicometro stimi la percentuale di grasso. Servono 5 minuti e qualcuno che ti aiuti per tricipite e scapola.", color = K.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    BodyView(false, 120.dp, overlay = { skinDots(false) }); BodyView(true, 120.dp, overlay = { skinDots(true) })
                }
                OrangeCta("Sì, 7 pliche (più precisa)") { mode = "skin7"; idx = 0 }
                OutlinedButton(onClick = { mode = "skin3"; idx = 0 }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                    Text("3 pliche (rapida)", color = K.Text, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { mode = "done" }, Modifier.fillMaxWidth()) { Text("Salva senza pliche", color = K.Muted, fontWeight = FontWeight.Bold) }
            }
            else -> {
                LaunchedEffect(Unit) { save(); nav.popBackStack(); nav.navigate("bodyeval") }
            }
        }
    }
}

@Composable
private fun StepBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) =
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(K.Surface2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = K.Text)
    }

// =====================================================================================================
// Plicometria
// =====================================================================================================

@Composable
fun SkinfoldScreen(vm: AppViewModel, nav: NavHostController) {
    val data by vm.data.collectAsState()
    val checks = data.bodyChecks
    var quick by rememberSaveable { mutableStateOf(false) }
    val keys = if (quick) Body.skin3(data.profile.sex) else Body.skin.map { it.key }
    Column(Modifier.fillMaxSize()) {
        KTopBar("Plicometria", onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segmented(listOf("7 pliche", "3 pliche (rapida)"), if (quick) 1 else 0, { quick = it == 1 })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                BodyView(false, 128.dp, overlay = { Body.skin.forEachIndexed { i, p -> if (!p.back && p.key in keys) { drawCircle(Color(0xFFFFD27A), 10f, Offset(p.x, p.y)); badge(p.x, p.y, i + 1, 9f) } } })
                BodyView(true, 128.dp, overlay = { Body.skin.forEachIndexed { i, p -> if (p.back && p.key in keys) { drawCircle(Color(0xFFFFD27A), 10f, Offset(p.x, p.y)); badge(p.x, p.y, i + 1, 9f) } } })
            }
            KCard {
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text("PLICA (MM)", color = K.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text("INIZIO", color = K.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
                    Text("CONTR.", color = K.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                }
                var s0 = 0.0; var s1 = 0.0; var n0 = 0; var n1 = 0
                Body.skin.forEachIndexed { i, p ->
                    if (p.key !in keys) return@forEachIndexed
                    val (a, b) = firstLast(checks) { it.skin[p.key] }
                    a?.let { s0 += it; n0++ }; b?.let { s1 += it; n1++ }
                    HorizontalDivider(color = K.Line)
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        NumBadge(i + 1); Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(p.how, color = K.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(a?.let { f1(it) } ?: "–", color = K.Muted, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
                        Text(b?.let { f1(it) } ?: "–", fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                    }
                }
                HorizontalDivider(color = K.Line)
                Row(Modifier.padding(vertical = 7.dp)) {
                    Text("Somma", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (n0 == keys.size) f1(s0) else "–", color = K.Muted, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
                    Text(if (n1 == keys.size) f1(s1) else "–", fontWeight = FontWeight.Bold, color = K.Accent, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                }
            }
            Text("Lato destro del corpo, 2 prese per punto e si tiene la media. Plicometro a 1 cm dalle dita, lettura dopo 2 secondi.",
                color = K.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        Box(Modifier.padding(16.dp)) { OrangeCta("Misura le pliche", icon = Icons.Filled.Add) { nav.navigate("measures/skin") } }
    }
}

// =====================================================================================================
// Valutazione corporea
// =====================================================================================================

@Composable
fun BodyEvalScreen(vm: AppViewModel, nav: NavHostController) {
    val data by vm.data.collectAsState()
    val p = data.profile
    val checks = data.bodyChecks
    val withFat = checks.mapNotNull { c -> Body.bodyFat(c.skin, p.sex, p.age)?.let { c to it } }
    val (c0, f0) = withFat.firstOrNull() ?: (null to null)
    val (c1, f1v) = (if (withFat.size >= 2) withFat.last() else null) ?: (null to null)
    Column(Modifier.fillMaxSize()) {
        KTopBar("Valutazione corporea", onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (f0 == null) {
                KCard(highlight = true) {
                    Text("Serve almeno un controllo con le pliche", fontWeight = FontWeight.Bold)
                    Text("Con le pliche stimo la percentuale di grasso e i kg di massa grassa e magra.", color = K.Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp)); OrangeCta("Misura le pliche") { nav.navigate("measures/skin") }
                }
            } else {
                KCard(highlight = true) {
                    Text("Grasso corporeo stimato", color = K.Muted, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                        if (f1v != null) {
                            Column { Text("Inizio", color = K.Muted, fontSize = 13.sp); Text("${f1(f0.pct)}%", fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = K.Muted) }
                            Text("  →  ", color = K.Muted, fontSize = 22.sp, modifier = Modifier.padding(bottom = 4.dp))
                            Column { Text("Controllo", color = K.Muted, fontSize = 13.sp); Text("${f1(f1v.pct)}%", fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, color = K.Accent) }
                        } else Column { Text("Partenza", color = K.Muted, fontSize = 13.sp); Text("${f1(f0.pct)}%", fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, color = K.Accent) }
                    }
                    if (f1v != null && c0 != null && c1 != null) {
                        val d = f1v.pct - f0.pct
                        val weeks = ((c1.epochDay - c0.epochDay) / 7).toInt()
                        Pill("${diff(d)} punti" + (if (weeks > 0) " in $weeks settimane" else ""), if (d <= 0) K.Good else K.Accent, modifier = Modifier.padding(top = 8.dp))
                    }
                    Text("${(f1v ?: f0).method} + formula di Siri · ${if (p.sex.name == "F") "donna" else "uomo"}, ${p.age} anni",
                        color = K.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                }
                // masse
                val w0 = c0?.weightKg ?: p.weightKg
                val w1 = c1?.weightKg
                KCard {
                    MassLine("Peso", w0, w1, true)
                    MassLine("Massa grassa", w0 * f0.pct / 100, if (w1 != null && f1v != null) w1 * f1v.pct / 100 else null, true)
                    MassLine("Massa magra", w0 * (1 - f0.pct / 100), if (w1 != null && f1v != null) w1 * (1 - f1v.pct / 100) else null, false)
                }
            }
            // cosa è cambiato nelle circonferenze
            val changes = Body.circ.mapNotNull { pt ->
                val (a, b) = firstLast(checks) { it.circ[pt.key] }
                if (a != null && b != null && abs(b - a) >= 0.5) Triple(pt, b - a, if (pt.key in Body.lowerIsBetter) b < a else b > a) else null
            }.sortedByDescending { abs(it.second) }.take(4)
            if (changes.isNotEmpty()) {
                SectionTitle("Cosa è cambiato")
                changes.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        row.forEach { (pt, d, good) ->
                            KCard(Modifier.weight(1f)) {
                                Text(pt.label, color = K.Muted, fontSize = 12.sp)
                                Text("${diff(d)} cm", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = if (good) K.Good else K.Accent)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                val waist = changes.firstOrNull { it.first.key in setOf("vita", "pancia") }
                val arm = changes.firstOrNull { it.first.key in setOf("bicipite", "petto", "cosciaMedia") && it.third }
                val msg = when {
                    waist != null && waist.third && arm != null -> "Meno centimetri sul giro vita e più muscolo: stai perdendo grasso senza perdere massa."
                    waist != null && waist.third -> "Il giro vita scende: la direzione è quella giusta."
                    arm != null -> "Le misure crescono dove alleni: bene per la massa muscolare."
                    else -> null
                }
                msg?.let {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        LynxFace(size = 52.dp, description = "La lince di KORE"); Spacer(Modifier.width(10.dp))
                        Text(it, color = K.Muted, fontSize = 13.sp)
                    }
                }
            }
            Text("Stima basata sulle pliche: errore tipico di ±3-4 punti. Conta l'andamento tra controlli fatti dalla stessa persona, nello stesso modo. Non è una valutazione medica.",
                color = K.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
        }
        Box(Modifier.padding(16.dp)) {
            OutlinedButton(onClick = { nav.navigate("measures") { launchSingleTop = true } }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Vedi tutte le misure", color = K.Text, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MassLine(label: String, a: Double, b: Double?, lowerBetter: Boolean) {
                        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (b != null) Text("${f1(a)} → ", color = K.Muted, fontSize = 13.sp)
                            Text("${f1(b ?: a)} kg", fontWeight = FontWeight.Bold)
                            if (b != null) { val d = b - a; Text(diff(d), fontWeight = FontWeight.ExtraBold, color = if ((d < 0) == lowerBetter) K.Good else K.Accent,
                                modifier = Modifier.width(52.dp), textAlign = TextAlign.End) }
                        }
                    }
