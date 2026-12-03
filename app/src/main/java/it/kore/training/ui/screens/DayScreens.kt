package it.kore.training.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import it.kore.training.AppViewModel
import it.kore.training.data.*
import it.kore.training.ui.*
import kotlin.math.roundToInt

private const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"

private fun kgLabel(pe: PlannedExercise) =
    pe.suggestedKg?.takeIf { it > 0 }?.let { "${Calc.fmt(it)} kg" } ?: "kg da scegliere"

private fun dayMinutes(plan: PlannedDay) =
    ((plan.items.sumOf { it.rx.sets * (45 + it.rx.restSec) } / 60.0 / 5).roundToInt() * 5)

/** Miniatura della figura in un riquadro arrotondato (o un'icona se l'esercizio non ha la figura). */
@Composable
fun FigTile(id: String, size: Int = 56, k: Float = 1f) {
    val ctx = LocalContext.current
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(14.dp))
            .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFF3A3A42), Color(0xFF0C0C0E)))),
        contentAlignment = Alignment.Center
    ) {
        if (Figures.has(ctx, id)) FigureThumb(id, Modifier.fillMaxSize().padding(3.dp), k)
        else Icon(Icons.Filled.FitnessCenter, null, tint = K.Muted)
    }
}

@Composable
private fun Chip(text: String, dashed: Boolean = false, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (dashed) K.Accent.copy(alpha = 0.10f) else K.Surface2)
            .border(1.dp, if (dashed) K.Accent.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(8.dp))
            .let { if (onClick != null) it.clickable { onClick() } else it }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dashed) K.Accent else K.Text, maxLines = 1) }
}

@Composable
private fun FootCta(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(K.Bg.copy(alpha = 0.96f)).padding(horizontal = 16.dp, vertical = 12.dp),
        content = content
    )
}

@Composable
private fun OrangeButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(K.Accent2).clickable { onClick() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = Color(0xFF1B1209)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = Color(0xFF1B1209), fontWeight = FontWeight.Black, fontSize = 16.sp)
    }
}

// --------------------------------------------------------------------------- scheda del giorno

@Composable
fun DayScreen(vm: AppViewModel, nav: NavHostController, di0: Int) {
    val data by vm.data.collectAsState()
    val n = Program.templates(data.profile.split).size
    val di = di0.coerceIn(0, n - 1)
    val plan = remember(data, di) { Program.plan(data, di) }
    val active = data.active
    var switchTo by remember { mutableStateOf(false) }
    if (switchTo) SwitchDayDialog(vm, data, di, onDismiss = { switchTo = false }) { switchTo = false; nav.navigate("workout") }
    Column(Modifier.fillMaxSize()) {
        KTopBar("Giorno ${di + 1} · ${plan.template.name}", onBack = { nav.popBackStack() }) {
            TextButton(onClick = { nav.navigate("dayEdit/$di") }) {
                Icon(Icons.Filled.Edit, null, tint = K.Accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                Text("Modifica", color = K.Accent, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                "${plan.items.size} esercizi · circa ${dayMinutes(plan)} min" + if (plan.deload) " · settimana di scarico" else "",
                color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp)
            )
            plan.items.forEachIndexed { i, pe ->
                KCard(Modifier.padding(bottom = 8.dp), onClick = { nav.navigate("exercise/${pe.exercise.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FigTile(pe.exercise.id, 64)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pe.exercise.name, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Chip("${pe.rx.sets} × ${pe.rx.repsLabel}")
                                Chip(kgLabel(pe))
                            }
                            if (pe.custom) Text("Modificato da te", color = K.Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                        }
                        Text(LETTERS.getOrElse(i) { ' ' }.toString(), color = K.Accent, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        FootCta {
            when {
                active == null -> OrangeButton("Inizia allenamento", Icons.Filled.PlayArrow) { vm.startSession(di); nav.navigate("workout") }
                active.dayIndex == di -> OrangeButton("Riprendi allenamento", Icons.Filled.PlayArrow) { nav.navigate("workout") }
                else -> {
                    OrangeButton("Passa a questo allenamento") { switchTo = true }
                    Text("Hai già iniziato ${active.title}.", color = K.Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        }
    }
}

// --------------------------------------------------------------------------- modifica della scheda

/** Bozza della scheda: si salva solo con «Salva scheda». */
private class Draft(val key: String, val di: Int, order: List<String>, added: Map<String, AddedSlot>,
                    rx: Map<String, RxOverride>, once: Map<String, RxOverride>, swaps: Map<String, String>) {
    val order = mutableStateListOf<String>().apply { addAll(order) }
    var added by mutableStateOf(added)
    var rx by mutableStateOf(rx)
    var once by mutableStateOf(once)
    var swaps by mutableStateOf(swaps)
    fun data(d: AppData) = d.copy(
        swaps = swaps,
        custom = d.custom + (key to DayCustom(order.toList(), added, rx)),
        oneOff = OneOff(key, once)
    )
}

private class RxEdit(val key: String, val exerciseId: String, val step: Double, once: Boolean,
                     sets: Int, repMin: Int, repMax: Int, kg: Double, rest: Int) {
    var once by mutableStateOf(once)
    var sets by mutableIntStateOf(sets)
    var repMin by mutableIntStateOf(repMin)
    var repMax by mutableIntStateOf(repMax)
    var kg by mutableDoubleStateOf(kg)
    var rest by mutableIntStateOf(rest)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayEditScreen(vm: AppViewModel, nav: NavHostController, di: Int) {
    val data by vm.data.collectAsState()
    val ctx = LocalContext.current
    val split = data.profile.split
    val dayKey = Program.dayKey(split, di)
    val baseOrder = remember(split, di) { Program.templates(split)[di.coerceIn(0, Program.templates(split).size - 1)].slots.map { it.key } }
    val draft = remember(dayKey) {
        val c = data.custom[dayKey]
        Draft(dayKey, di, c?.order ?: baseOrder, c?.added ?: emptyMap(), c?.rx ?: emptyMap(),
            data.oneOff?.takeIf { it.dayKey == dayKey }?.rx ?: emptyMap(), data.swaps)
    }
    val dd = draft.data(data)
    val plan = Program.plan(dd, di)
    var sheet by remember { mutableStateOf<RxEdit?>(null) }
    var picker by remember { mutableStateOf<Pair<String, String?>?>(null) } // modo ("add"/"swap") e slot da sostituire
    fun toast(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()

    fun remove(k: String) {
        if (draft.order.size <= 1) { toast("La scheda deve avere almeno un esercizio"); return }
        draft.order.remove(k); draft.rx = draft.rx - k; draft.once = draft.once - k
        sheet = null
    }

    val density = LocalDensity.current
    val rowStep = with(density) { 84.dp.toPx() }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Filled.Close, "Annulla") }
            Text("Modifica Giorno ${di + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                draft.order.clear(); draft.order.addAll(baseOrder); draft.added = emptyMap(); draft.rx = emptyMap(); draft.once = emptyMap()
                toast("Scheda originale ripristinata: salva per confermare")
            }) { Text("Ripristina", color = K.Accent, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("Tocca serie o carico per cambiarli. Trascina ⠿ per cambiare l'ordine.", color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
            plan.items.forEach { pe ->
                key(pe.slot.key) {
                    val k = pe.slot.key
                    val dragging = dragKey == k
                    fun open() {
                        sheet = RxEdit(k, pe.exercise.id, pe.exercise.equipment.step, draft.once.containsKey(k),
                            pe.rx.sets, pe.rx.repMin, pe.rx.repMax, pe.suggestedKg ?: 0.0, pe.rx.restSec)
                    }
                    Row(
                        Modifier.fillMaxWidth().height(76.dp)
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = if (dragging) dragDy else 0f; shadowElevation = if (dragging) 12f else 0f }
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (dragging) K.Surface2 else K.Surface)
                            .border(1.dp, if (dragging) K.Accent else K.Line, RoundedCornerShape(16.dp))
                            .padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.width(40.dp).fillMaxHeight()
                                .pointerInput(k) {
                                    detectDragGestures(
                                        onDragStart = { dragKey = k; dragDy = 0f },
                                        onDragEnd = { dragKey = null; dragDy = 0f },
                                        onDragCancel = { dragKey = null; dragDy = 0f }
                                    ) { ch, d ->
                                        ch.consume()
                                        dragDy += d.y
                                        val i = draft.order.indexOf(k)
                                        if (dragDy > rowStep / 2 && i in 0 until draft.order.size - 1) {
                                            draft.order.add(i + 1, draft.order.removeAt(i)); dragDy -= rowStep
                                        } else if (dragDy < -rowStep / 2 && i > 0) {
                                            draft.order.add(i - 1, draft.order.removeAt(i)); dragDy += rowStep
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Filled.DragIndicator, "Trascina per riordinare", tint = K.Muted) }
                        FigTile(pe.exercise.id, 52)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pe.exercise.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Chip("${pe.rx.sets} × ${pe.rx.repsLabel}", dashed = true) { open() }
                                Chip(kgLabel(pe), dashed = true) { open() }
                            }
                        }
                        IconButton(onClick = { remove(k) }) { Icon(Icons.Filled.DeleteOutline, "Rimuovi ${pe.exercise.name}", tint = K.Bad) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, K.Accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .clickable { picker = "add" to null },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Add, null, tint = K.Accent); Spacer(Modifier.width(6.dp))
                Text("Aggiungi esercizio", color = K.Accent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
        FootCta {
            OrangeButton("Salva scheda") {
                val untouched = draft.order.toList() == baseOrder && draft.rx.isEmpty()
                vm.saveDay(di, if (untouched) null else DayCustom(draft.order.toList(), draft.added, draft.rx), draft.once, draft.swaps)
                toast("Scheda salvata")
                nav.popBackStack()
            }
        }
    }

    // ---------- pannello serie / ripetizioni / kg / recupero
    sheet?.let { m ->
        val ex = Exercises.get(m.exerciseId)
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = K.Surface) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FigTile(ex.id, 56)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(ex.name, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text("${ex.muscle.label} · ${ex.equipment.label}", color = K.Muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                StepRow("Serie", "${m.sets}", "serie", { m.sets = (m.sets - 1).coerceAtLeast(1) }, { m.sets = (m.sets + 1).coerceAtMost(10) })
                StepRow("Ripetizioni", if (m.repMin < m.repMax) "${m.repMin}-${m.repMax}" else "${m.repMax}", "ripetizioni",
                    { m.repMax = (m.repMax - 1).coerceAtLeast(1); m.repMin = minOf(m.repMin, m.repMax) },
                    { m.repMax = (m.repMax + 1).coerceAtMost(30) })
                StepRow("Carico", if (m.kg > 0) Calc.fmt(m.kg) else "–", "kg",
                    { m.kg = maxOf(0.0, Calc.round(m.kg - m.step, m.step)) }, { m.kg = Calc.round(m.kg + m.step, m.step) })
                StepRow("Recupero", mmss(m.rest.toLong()), "min", { m.rest = (m.rest - 15).coerceAtLeast(15) }, { m.rest = (m.rest + 15).coerceAtMost(600) })
                Spacer(Modifier.height(8.dp))
                Segmented(listOf("Solo oggi", "Tutte le settimane"), if (m.once) 0 else 1, { m.once = it == 0 })
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picker = "swap" to m.key }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.SwapHoriz, null, tint = K.Text); Spacer(Modifier.width(4.dp)); Text("Sostituisci", color = K.Text)
                    }
                    OutlinedButton(onClick = { remove(m.key) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.DeleteOutline, null, tint = K.Bad); Spacer(Modifier.width(4.dp)); Text("Rimuovi", color = K.Bad)
                    }
                }
                Spacer(Modifier.height(12.dp))
                OrangeButton("Salva") {
                    val v = RxOverride(m.sets, m.repMin, m.repMax, m.rest, m.kg.takeIf { it > 0 }, m.exerciseId, System.currentTimeMillis())
                    if (m.once) draft.once = draft.once + (m.key to v)
                    else { draft.rx = draft.rx + (m.key to v); draft.once = draft.once - m.key }
                    sheet = null
                }
            }
        }
    }

    // ---------- scelta esercizio (aggiungi o sostituisci)
    picker?.let { (mode, slotKey) ->
        var q by remember(mode, slotKey) { mutableStateOf("") }
        val current = slotKey?.let { k -> plan.items.firstOrNull { it.slot.key == k }?.exercise }
        val list = (if (mode == "swap" && current != null) Exercises.alternatives(current) else Exercises.all)
            .filter { q.isBlank() || it.name.contains(q, ignoreCase = true) }
        ModalBottomSheet(onDismissRequest = { picker = null }, containerColor = K.Surface) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxHeight(0.85f)) {
                Text(if (mode == "swap") "Sostituisci con…" else "Aggiungi esercizio", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(q, { q = it }, placeholder = { Text("Cerca esercizio") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    if (list.isEmpty()) Text("Nessun esercizio trovato", color = K.Muted, modifier = Modifier.padding(top = 10.dp))
                    list.forEach { ex ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                if (mode == "swap" && slotKey != null) {
                                    val a = draft.added[slotKey]
                                    if (a != null) draft.added = draft.added + (slotKey to a.copy(exerciseId = ex.id))
                                    else draft.swaps = draft.swaps + (slotKey to ex.id)
                                    draft.rx = draft.rx - slotKey; draft.once = draft.once - slotKey
                                    sheet = null
                                } else {
                                    val k = "u" + System.currentTimeMillis().toString(36)
                                    draft.added = draft.added + (k to AddedSlot(ex.id, ex.category))
                                    draft.order.add(k)
                                    toast("${ex.name} aggiunto")
                                }
                                picker = null
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FigTile(ex.id, 48)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(ex.name, fontWeight = FontWeight.SemiBold)
                                Text("${ex.muscle.label} · ${ex.equipment.label}", color = K.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun StepRow(label: String, value: String, unit: String, minus: () -> Unit, plus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Stepper(value, unit, minus, plus, Modifier.width(200.dp))
    }
}

/** Valore con − e + grandi ai lati. */
@Composable
fun Stepper(value: String, unit: String, minus: () -> Unit, plus: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(14.dp)).background(K.Surface2),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = minus, modifier = Modifier.size(52.dp)) { Icon(Icons.Filled.Remove, "Meno", tint = K.Accent) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Black, fontSize = 18.sp, maxLines = 1)
            Text(unit, color = K.Muted, fontSize = 10.sp, maxLines = 1)
        }
        IconButton(onClick = plus, modifier = Modifier.size(52.dp)) { Icon(Icons.Filled.Add, "Più", tint = K.Accent) }
    }
}

// --------------------------------------------------------------------------- esecuzione vista di lato

@Composable
fun SideViewPanel(id: String) {
    val ctx = LocalContext.current
    var playing by rememberSaveable { mutableStateOf(true) }
    var slow by rememberSaveable { mutableStateOf(false) }
    var label by remember { mutableStateOf("Pronto") }
    Spacer(Modifier.height(12.dp))
    Box(
        Modifier.fillMaxWidth().aspectRatio(200f / 230f).clip(RoundedCornerShape(22.dp))
            .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFF3A3A42), Color(0xFF0C0C0E))))
    ) {
        FigureAnim(id, Modifier.fillMaxSize().padding(top = 28.dp), playing = playing, speed = if (slow) 0.5f else 1f) { label = it }
        Row(Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Visibility, null, tint = K.Text, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp))
            Text("Vista laterale", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(if (playing) label else "In pausa", color = Color(0xFF1B1209), fontSize = 12.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).clip(RoundedCornerShape(8.dp)).background(K.Accent).padding(horizontal = 8.dp, vertical = 3.dp))
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(!playing, { playing = !playing },
            label = { Text(if (playing) "Pausa" else "Riproduci") },
            leadingIcon = { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(18.dp)) })
        FilterChip(slow, { slow = !slow }, label = { Text(if (slow) "Lento 0,5×" else "Velocità 1×") })
        Text("Su 1 s · giù 2 s", color = K.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    val note = Figures.note(ctx, id)
    if (note.isNotBlank()) Text(note, color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
}

// --------------------------------------------------------------------------- allenamento: serie corrente

@Composable
fun CurrentSetPanel(vm: AppViewModel, ei: Int, e: SessionExercise) {
    val si = e.sets.indexOfFirst { !it.done }
    if (si < 0) return
    val x = e.sets[si]
    val n = when (x.type) {
        SetType.WARMUP -> "Riscaldamento"
        SetType.EXTRA -> "Serie extra"
        SetType.WORK -> "Serie ${e.sets.take(si + 1).count { it.type == SetType.WORK }} di ${e.sets.count { it.type == SetType.WORK }}"
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp))
            .background(K.Accent.copy(alpha = 0.08f)).border(1.dp, K.Accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp)).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(n, color = K.Accent, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text("Dalla scheda, modificabili", color = K.Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stepper(if (x.weight > 0) Calc.fmt(x.weight) else "–", "kg", { vm.stepSet(ei, si, true, -1) }, { vm.stepSet(ei, si, true, 1) }, Modifier.weight(1f))
            Stepper(if (x.reps > 0) "${x.reps}" else "–", "ripetizioni", { vm.stepSet(ei, si, false, -1) }, { vm.stepSet(ei, si, false, 1) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        OrangeButton("Conferma ${n.lowercase()}", Icons.Filled.Check) { vm.toggleDone(ei, si) }
    }
}
