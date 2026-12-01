package it.kore.training.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.navigation.NavHostController
import it.kore.training.health.BluetoothDeviceProvider
import it.kore.training.health.DashboardState
import it.kore.training.health.HealthHub
import it.kore.training.health.HealthPermissionManager
import it.kore.training.health.LiveHeartRate
import it.kore.training.health.MetricValue
import it.kore.training.health.SourceAvailability
import it.kore.training.health.core.AgeBand
import it.kore.training.health.core.AgePolicy
import it.kore.training.health.core.Bucket
import it.kore.training.health.core.ChartRange
import it.kore.training.health.core.HealthAggregations
import it.kore.training.health.core.HealthDataNormalizer
import it.kore.training.health.core.HrSourcePreference
import it.kore.training.health.core.MetricType
import it.kore.training.health.core.SessionHealthSummary
import it.kore.training.health.core.SourceKind
import it.kore.training.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN)
private val dhm: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ITALIAN)
private fun Instant.local(f: DateTimeFormatter) = atZone(ZoneId.systemDefault()).format(f)

const val HEALTH_DISCLAIMER =
    "KORE è un'app di fitness e benessere, non un dispositivo medico. I valori dei dispositivi sono informativi, " +
        "possono essere imprecisi e non vengono interpretati. Per qualsiasi dubbio sulla salute rivolgiti a un medico."

// =====================================================================================================
// Dashboard
// =====================================================================================================

@Composable
fun HealthDashboardScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val live by hub.liveHeartRate.collectAsState()
    val bleLive by hub.bluetooth.live.collectAsState()
    val s = store.settings

    var range by remember { mutableStateOf(ChartRange.WEEK) }
    var metric by remember { mutableStateOf(MetricType.STEPS) }
    var state by remember { mutableStateOf<DashboardState?>(null) }
    var loading by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(s, range, metric, reload) {
        if (!s.moduleEnabled) return@LaunchedEffect
        loading = true
        state = hub.loadDashboard(range, metric)
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        KTopBar("Health & Activity", onBack = { nav.popBackStack() }) {
            if (s.moduleEnabled) IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, "Aggiorna", tint = K.Accent) }
            IconButton(onClick = { nav.navigate("health/settings") }) { Icon(Icons.Filled.Tune, "Impostazioni", tint = K.Muted) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("KORE Health & Activity", style = MaterialTheme.typography.headlineSmall, color = K.Accent)
            Text("I tuoi dati restano sul telefono.", color = K.Muted, fontSize = 13.sp)

            if (!s.moduleEnabled) {
                Spacer(Modifier.height(16.dp))
                KCard(highlight = true) {
                    Text("Un unico posto per movimento, cuore e riposo", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    BulletText("Legge i dati che smartwatch, anelli e app fitness salvano in Health Connect.")
                    BulletText("Si collega direttamente a fasce cardio e pulsossimetri Bluetooth standard.")
                    BulletText("Funziona anche senza smartwatch, con contapassi e GPS del telefono.")
                    BulletText("Tutto è facoltativo: scegli tu cosa autorizzare, e puoi revocarlo quando vuoi.")
                    Spacer(Modifier.height(12.dp))
                    GradientButton("Configura") { nav.navigate("health/settings") }
                }
                Disclaimer()
                return@Column
            }

            val st = state
            val vis = { t: MetricType -> AgePolicy.visible(t, s.ageBand, s.adultEnergyOptIn) }

            // ---------- daily summary
            SectionTitle("Oggi")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(MetricType.STEPS, st?.today?.get(MetricType.STEPS), accent = true)
                MetricTile(MetricType.DISTANCE, st?.today?.get(MetricType.DISTANCE))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(MetricType.EXERCISE_TIME, st?.today?.get(MetricType.EXERCISE_TIME))
                if (vis(MetricType.ACTIVE_ENERGY)) MetricTile(MetricType.ACTIVE_ENERGY, st?.today?.get(MetricType.ACTIVE_ENERGY))
                else MetricTile(MetricType.FLOORS, st?.today?.get(MetricType.FLOORS))
            }

            // ---------- real time
            SectionTitle("In tempo reale")
            LiveCard(live, bleLive.values.firstOrNull { it.spo2 != null && it.link == BluetoothDeviceProvider.Link.CONNECTED }) { nav.navigate("health/devices") }

            // ---------- heart
            SectionTitle("Cuore")
            KCard {
                MetricLine(MetricType.HEART_RATE, st?.today?.get(MetricType.HEART_RATE), "media di oggi")
                MetricLine(MetricType.RESTING_HEART_RATE, st?.today?.get(MetricType.RESTING_HEART_RATE), "oggi")
                MetricLine(MetricType.HRV_RMSSD, st?.latest?.get(MetricType.HRV_RMSSD), "ultima rilevazione")
            }

            // ---------- oxygen
            SectionTitle("Ossigenazione e respirazione")
            KCard {
                MetricLine(MetricType.SPO2, st?.latest?.get(MetricType.SPO2), "ultima rilevazione")
                MetricLine(MetricType.RESPIRATORY_RATE, st?.latest?.get(MetricType.RESPIRATORY_RATE), "ultima rilevazione")
            }

            // ---------- sleep
            SectionTitle("Sonno e riposo")
            KCard {
                val sl = st?.sleep
                if (sl == null) {
                    Text("Nessun dato sul sonno", color = K.Muted)
                    Text("Serve un dispositivo che salvi il sonno in Health Connect.", color = K.Muted, fontSize = 12.sp)
                } else {
                    val total = java.time.Duration.between(sl.start, sl.end).toMinutes()
                    Text(HealthDataNormalizer.formatValue(MetricType.SLEEP, total.toDouble()), style = MaterialTheme.typography.titleLarge)
                    Text("${sl.start.local(hm)} – ${sl.end.local(hm)} · ${sl.origin} · fasi stimate dal dispositivo", color = K.Muted, fontSize = 12.sp)
                    if (sl.stageMinutes.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        sl.stageMinutes.forEach { (k, v) -> KeyValue(k, HealthDataNormalizer.formatValue(MetricType.SLEEP, v.toDouble())) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Stime di recupero (es. \"readiness\"): restano nelle app dei produttori, Health Connect non le rende disponibili.", color = K.Muted, fontSize = 11.sp)
            }

            // ---------- activities
            SectionTitle("Attività di oggi")
            KCard {
                val acts = st?.activities.orEmpty()
                val local = st?.localToday.orEmpty()
                if (acts.isEmpty() && local.isEmpty()) Text("Nessuna attività registrata oggi", color = K.Muted)
                acts.forEach { a ->
                    KeyValue("${a.label} · ${a.origin}", "${a.start.local(hm)} · ${java.time.Duration.between(a.start, a.end).toMinutes()} min")
                }
                local.forEach { a ->
                    KeyValue("${a.type} · telefono", "${Instant.ofEpochMilli(a.startMs).local(hm)} · ${(a.endMs - a.startMs) / 60000} min")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { nav.navigate("health/activity") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Registra un'attività con il telefono", color = K.Accent)
                }
            }

            // ---------- charts
            SectionTitle("Andamento")
            Segmented(ChartRange.entries.map { it.label }, range.ordinal, { range = ChartRange.entries[it] })
            Spacer(Modifier.height(8.dp))
            val chartable = listOf(MetricType.STEPS, MetricType.DISTANCE, MetricType.EXERCISE_TIME, MetricType.HEART_RATE, MetricType.RESTING_HEART_RATE, MetricType.SLEEP, MetricType.ACTIVE_ENERGY)
                .filter(vis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chartable.take(4).forEach { t -> Chip(t.label, t == metric, Modifier.weight(1f)) { metric = t } }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chartable.drop(4).forEach { t -> Chip(t.label, t == metric, Modifier.weight(1f)) { metric = t } }
                repeat(4 - chartable.drop(4).size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
            KCard {
                val ch = st?.chart.orEmpty()
                if (ch.none { it.value != null }) {
                    Text("Nessun dato nel periodo", color = K.Muted)
                    if (range == ChartRange.MONTH || range == ChartRange.YEAR)
                        Text("Health Connect consente di leggere oltre 30 giorni indietro solo con l'autorizzazione \"cronologia\".", color = K.Muted, fontSize = 11.sp)
                } else {
                    HealthBars(ch, range)
                    val srcs = ch.mapNotNull { it.source }.distinct()
                    Text("Fonte: " + srcs.joinToString { it.label } + " · una sola fonte per periodo, senza somme doppie", color = K.Muted, fontSize = 11.sp)
                }
            }

            // ---------- devices
            SectionTitle("Dispositivi e fonti", action = { TextButton(onClick = { nav.navigate("health/devices") }) { Text("Gestisci", color = K.Accent) } })
            KCard {
                KeyValue("Health Connect", if (!s.useHealthConnect) "disattivato" else st?.hcAvailability?.let { a ->
                    if (a == SourceAvailability.AVAILABLE) "${st.hcGranted.count { it != HealthPermissionManager.READ_HISTORY }} dati autorizzati" else a.label
                } ?: "…")
                KeyValue("Sensori del telefono", if (s.usePhoneSensors) "attivi durante le registrazioni" else "disattivati")
                store.devices.forEach { d ->
                    val l = bleLive[d.address]
                    KeyValue(d.name, (l?.link?.label ?: "Non collegato") + (l?.battery?.let { " · batteria $it%" } ?: ""))
                }
                if (store.devices.isEmpty()) KeyValue("Bluetooth", if (s.useBluetooth) "nessun dispositivo associato" else "disattivato")
            }

            Spacer(Modifier.height(10.dp))
            Text(
                if (loading) "Aggiornamento…" else "Ultimo aggiornamento: " + (st?.updatedAt?.local(dhm) ?: "-"),
                color = K.Muted, fontSize = 12.sp
            )
            Disclaimer()
        }
    }
}

@Composable
private fun Disclaimer() {
    Spacer(Modifier.height(12.dp))
    Text(HEALTH_DISCLAIMER, color = K.Muted, fontSize = 11.sp)
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun RowScope.MetricTile(type: MetricType, v: MetricValue?, accent: Boolean = false) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
            .background(if (accent) K.Accent.copy(alpha = 0.12f) else K.Surface)
            .border(1.dp, if (accent) K.Accent.copy(alpha = 0.4f) else K.Line, RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Text(
            if (v == null) "—" else HealthDataNormalizer.formatValue(type, v.value),
            style = MaterialTheme.typography.titleLarge, color = if (accent) K.Accent else K.Text, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(type.label, style = MaterialTheme.typography.bodySmall, color = K.Muted, maxLines = 1)
        Text(
            v?.let { it.origins.firstOrNull()?.label?.let { o -> "$o · ${it.provenance.label}" } ?: it.provenance.label } ?: "non disponibile",
            fontSize = 10.sp, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MetricLine(type: MetricType, v: MetricValue?, whenLabel: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(type.label, fontWeight = FontWeight.SemiBold)
            Text(
                if (v == null) "non disponibile"
                else listOfNotNull(
                    v.at?.local(dhm) ?: whenLabel,
                    v.origins.joinToString { it.label }.takeIf { it.isNotBlank() },
                    v.provenance.label
                ).joinToString(" · "),
                color = K.Muted, fontSize = 11.sp, maxLines = 2
            )
        }
        Text(if (v == null) "—" else HealthDataNormalizer.formatValue(type, v.value), fontWeight = FontWeight.Bold, color = if (v == null) K.Muted else K.Text)
    }
}

@Composable
private fun LiveCard(live: LiveHeartRate?, oxi: BluetoothDeviceProvider.Live?, onManage: () -> Unit) {
    KCard(onClick = onManage) {
        if (live == null && oxi == null) {
            Text("Nessun sensore collegato", color = K.Muted)
            Text("Collega una fascia cardio o un pulsossimetro Bluetooth per i valori in tempo reale.", color = K.Muted, fontSize = 12.sp)
            return@KCard
        }
        live?.let { l ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Favorite, null, tint = K.Accent2)
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        l.sensorContact == false -> "nessun contatto"
                        l.bpm == null -> "—"
                        else -> "${l.bpm} bpm"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.weight(1f))
                Pill(l.linkLabel, if (l.bpm != null) K.Good else K.Muted)
            }
            Text("${l.origin.label} · misurato" + (l.battery?.let { " · batteria $it%" } ?: ""), color = K.Muted, fontSize = 12.sp)
        }
        oxi?.let { o ->
            Spacer(Modifier.height(8.dp))
            KeyValue("SpO2 · ${o.name}", o.spo2?.let { "${Math.round(it)} %" } ?: "—")
            o.pulseRate?.let { KeyValue("Pulsazioni · ${o.name}", "${Math.round(it)} bpm") }
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) K.Accent.copy(alpha = 0.18f) else K.Surface)
            .border(1.dp, if (selected) K.Accent else K.Line, RoundedCornerShape(10.dp))
            .clickable { onClick() }.padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = 11.sp, color = if (selected) K.Accent else K.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Bars without targets or comparisons: empty buckets stay empty (no data ≠ zero). */
@Composable
private fun HealthBars(buckets: List<Bucket>, range: ChartRange) {
    val max = buckets.mapNotNull { it.value }.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val n = buckets.size
            val gap = if (n > 12) 2.dp.toPx() else 6.dp.toPx()
            val bw = (size.width - gap * (n - 1)) / n
            buckets.forEachIndexed { i, b ->
                val v = b.value ?: return@forEachIndexed
                val h = (size.height * (v / max)).toFloat().coerceAtLeast(2f)
                drawRoundRect(
                    brush = if (b.source == SourceKind.HEALTH_CONNECT) K.accentGradient else Brush.linearGradient(listOf(K.Accent2, K.Accent2.copy(alpha = 0.7f))),
                    topLeft = Offset(i * (bw + gap), size.height - h),
                    size = Size(bw, h),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            buckets.forEach { Text(HealthAggregations.label(range, it.start), Modifier.weight(1f), fontSize = 9.sp, color = K.Muted, maxLines = 1) }
        }
        Text("Massimo del periodo: ${Math.round(max)}", fontSize = 10.sp, color = K.Muted)
    }
}

// =====================================================================================================
// Settings, permissions and privacy
// =====================================================================================================

@Composable
fun HealthSettingsScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val s = store.settings
    val scope = rememberCoroutineScope()

    var hcAvail by remember { mutableStateOf(hub.healthConnect.availability()) }
    var granted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refresh by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        hcAvail = hub.healthConnect.availability()
        granted = hub.healthConnect.grantedPermissions()
    }

    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { g ->
        granted = g
        refresh++
    }
    val activityLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        hub.repo.updateSettings { it.copy(usePhoneSensors = r.values.all { v -> v } || r.isEmpty()) }
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        hub.repo.updateSettings { it.copy(useGps = r[android.Manifest.permission.ACCESS_FINE_LOCATION] == true) }
    }

    fun open(i: Intent) = try { ctx.startActivity(i) } catch (_: ActivityNotFoundException) { }

    Column(Modifier.fillMaxSize()) {
        KTopBar("Fonti, privacy e autorizzazioni", onBack = { nav.popBackStack() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {

            KCard(highlight = true) {
                ToggleRow("Attiva KORE Health & Activity", "Puoi usare KORE anche senza questo modulo.", s.moduleEnabled) { on ->
                    hub.repo.updateSettings { it.copy(moduleEnabled = on) }
                }
            }

            SectionTitle("Fascia d'età (facoltativa)")
            KCard {
                Text("Non è una verifica dell'età. Se non la indichi, KORE applica le protezioni previste per i minori.", color = K.Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Segmented(AgeBand.entries.map { it.label.substringBefore(" (") }, s.ageBand.ordinal, { i ->
                    hub.repo.updateSettings { it.copy(ageBand = AgeBand.entries[i], adultEnergyOptIn = if (AgeBand.entries[i] == AgeBand.ADULT) it.adultEnergyOptIn else false) }
                })
                if (s.ageBand == AgeBand.ADULT) {
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(
                        "Mostra il dispendio energetico stimato",
                        "Facoltativo. È una stima del dispositivo, non una misura precisa: nessun obiettivo, nessuna compensazione alimentare.",
                        s.adultEnergyOptIn
                    ) { on -> hub.repo.updateSettings { it.copy(adultEnergyOptIn = on) } }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text("Modalità protetta: niente calorie, obiettivi di peso o sfide di intensità in questa sezione.", color = K.Muted, fontSize = 12.sp)
                }
            }

            SectionTitle("Health Connect (smartwatch, anelli, app fitness)")
            KCard {
                KeyValue("Stato", hcAvail.label, if (hcAvail == SourceAvailability.AVAILABLE) K.Good else K.Warn)
                Text(
                    "Health Connect è l'archivio salute di Android. Le app di Samsung, Fitbit, Xiaomi, Zepp, Oura, WHOOP, Withings e altre possono salvarvi i dati; KORE li legge solo con il tuo permesso, senza scriverli.",
                    color = K.Muted, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                when (hcAvail) {
                    SourceAvailability.NEEDS_INSTALL, SourceAvailability.NEEDS_UPDATE ->
                        OutlinedButton(onClick = { open(hub.healthConnect.installIntent()) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (hcAvail == SourceAvailability.NEEDS_INSTALL) "Installa Health Connect" else "Aggiorna Health Connect", color = K.Accent)
                        }
                    SourceAvailability.AVAILABLE -> {
                        ToggleRow("Usa Health Connect", null, s.useHealthConnect) { on -> hub.repo.updateSettings { it.copy(useHealthConnect = on) } }
                        if (s.useHealthConnect) {
                            Text("Dati autorizzati: ${granted.count { it != HealthPermissionManager.READ_HISTORY }}" +
                                if (HealthPermissionManager.READ_HISTORY in granted) " · cronologia oltre 30 giorni" else "", color = K.Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            GradientButton("Scegli i dati da condividere") {
                                hcLauncher.launch(HealthPermissionManager.healthConnectRequest(s, includeHistory = true))
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = { open(hub.healthConnect.manageIntent()) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Rivedi o revoca in Health Connect", color = K.Accent)
                            }
                        }
                    }
                    else -> Text("Questo telefono non supporta Health Connect (serve Android 9 o successivo).", color = K.Muted, fontSize = 12.sp)
                }
            }

            SectionTitle("Senza smartwatch: sensori del telefono")
            KCard {
                KeyValue("Contapassi", if (hub.phone.hasStepSensor) "presente" else "assente")
                KeyValue("GPS", if (hub.phone.hasGps) "presente" else "assente")
                ToggleRow(
                    "Usa contapassi e sensori di movimento",
                    "Attivi solo mentre registri un'attività: nessun consumo in background.",
                    s.usePhoneSensors && HealthPermissionManager.hasActivityRecognition(ctx)
                ) { on ->
                    if (on && !HealthPermissionManager.hasActivityRecognition(ctx)) activityLauncher.launch(HealthPermissionManager.activityRecognitionPermissions())
                    else hub.repo.updateSettings { it.copy(usePhoneSensors = on) }
                }
                ToggleRow(
                    "GPS facoltativo per distanza e velocità",
                    "Usato solo durante l'attività che registri, con KORE aperta. La posizione non viene salvata: solo distanza e velocità.",
                    s.useGps && HealthPermissionManager.hasFineLocation(ctx)
                ) { on ->
                    if (on && !HealthPermissionManager.hasFineLocation(ctx)) locationLauncher.launch(HealthPermissionManager.locationPermissions())
                    else hub.repo.updateSettings { it.copy(useGps = on) }
                }
            }

            SectionTitle("Bluetooth (fasce cardio, pulsossimetri)")
            KCard {
                ToggleRow("Usa dispositivi Bluetooth", "Solo profili standard: Heart Rate e Pulse Oximeter.", s.useBluetooth) { on ->
                    hub.repo.updateSettings { it.copy(useBluetooth = on) }
                    if (!on) hub.devices.disconnectAll()
                }
                if (s.useBluetooth) OutlinedButton(onClick = { nav.navigate("health/devices") }, modifier = Modifier.fillMaxWidth()) { Text("Dispositivi", color = K.Accent) }
            }

            SectionTitle("Frequenza cardiaca negli allenamenti")
            KCard {
                ToggleRow("Mostra e riassumi la frequenza durante le sedute", "Solo descrittiva: KORE non modifica carichi o intensità in base ai dati fisiologici.", s.recordHrDuringWorkouts) { on ->
                    hub.repo.updateSettings { it.copy(recordHrDuringWorkouts = on) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Fonte preferita", fontWeight = FontWeight.SemiBold)
                HrSourcePreference.entries.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable { hub.repo.updateSettings { it.copy(hrSource = p) } }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = s.hrSource == p, onClick = { hub.repo.updateSettings { it.copy(hrSource = p) } }, colors = RadioButtonDefaults.colors(selectedColor = K.Accent))
                        Text(p.label, fontSize = 13.sp)
                    }
                }
            }

            SectionTitle("Privacy")
            KCard {
                BulletText("I dati vengono elaborati solo su questo telefono. KORE non ha accesso a Internet e non invia dati salute a nessun server, Secret Luxury compreso.")
                BulletText("Nessuna pubblicità, profilazione o telemetria.")
                BulletText("I dati salute di KORE sono in un file separato, escluso dal backup automatico di Google e dal backup JSON di KORE.")
                BulletText("I dati letti da Health Connect restano gestiti da Health Connect e dalle app dei produttori, secondo le loro regole: KORE non può garantire cosa raccolgono loro.")
                Spacer(Modifier.height(10.dp))
                if (deleted) Text("Dati KORE Health cancellati.", color = K.Good)
                OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Cancella tutti i dati di KORE Health", color = K.Bad) }
            }
            Spacer(Modifier.height(12.dp))
            Text(HEALTH_DISCLAIMER, color = K.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = K.Surface,
            title = { Text("Cancellare i dati di KORE Health?") },
            text = { Text("Vengono cancellati dispositivi associati, riepiloghi degli allenamenti, attività registrate e impostazioni del modulo, e vengono revocate le autorizzazioni Health Connect. I dati salvati in Health Connect o nelle app dei produttori non vengono toccati. Gli allenamenti KORE restano.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { hub.deleteAllHealthData(); deleted = true; refresh++ }
                }) { Text("Cancella", color = K.Bad) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } }
        )
    }
}

@Composable
private fun ToggleRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            sub?.let { Text(it, color = K.Muted, fontSize = 12.sp) }
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = K.Accent, checkedThumbColor = Color.Black))
    }
}

// =====================================================================================================
// Bluetooth devices
// =====================================================================================================

@Composable
fun HealthDevicesScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val scanning by hub.bluetooth.scanning.collectAsState()
    val found by hub.bluetooth.found.collectAsState()
    val live by hub.bluetooth.live.collectAsState()
    var perm by remember { mutableStateOf(HealthPermissionManager.hasBluetooth(ctx)) }
    var adapter by remember { mutableStateOf(hub.bluetooth.adapterState()) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        perm = HealthPermissionManager.hasBluetooth(ctx)
        adapter = hub.bluetooth.adapterState()
    }
    val enableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        adapter = hub.bluetooth.adapterState()
    }
    DisposableEffect(Unit) { onDispose { hub.bluetooth.stopScan() } }

    Column(Modifier.fillMaxSize()) {
        KTopBar("Dispositivi Bluetooth", onBack = { nav.popBackStack() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (!store.settings.useBluetooth) {
                KCard { Text("Bluetooth disattivato nelle impostazioni del modulo.", color = K.Muted)
                    TextButton(onClick = { hub.repo.updateSettings { it.copy(moduleEnabled = true, useBluetooth = true) } }) { Text("Attiva", color = K.Accent) } }
                return@Column
            }
            when {
                adapter == BluetoothDeviceProvider.Adapter.NO_BLE -> KCard { Text("Questo telefono non supporta Bluetooth Low Energy.", color = K.Muted) }
                !perm -> KCard {
                    Text("Serve il permesso \"Dispositivi nelle vicinanze\" per cercare e collegare i sensori.", color = K.Muted)
                    Spacer(Modifier.height(8.dp))
                    GradientButton("Concedi il permesso") { permLauncher.launch(HealthPermissionManager.bluetoothPermissions()) }
                }
                adapter == BluetoothDeviceProvider.Adapter.OFF -> KCard {
                    Text("Il Bluetooth è spento.", color = K.Muted)
                    Spacer(Modifier.height(8.dp))
                    GradientButton("Accendi il Bluetooth") {
                        try { enableLauncher.launch(Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: Exception) {
                            ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
                else -> {
                    SectionTitle("Associati a KORE")
                    if (store.devices.isEmpty()) Text("Nessun dispositivo associato.", color = K.Muted)
                    store.devices.forEach { d ->
                        val l = live[d.address]
                        KCard(Modifier.padding(vertical = 5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (d.profiles.any { it.name == "PULSE_OXIMETER" }) Icons.Filled.Bloodtype else Icons.Filled.MonitorHeart, null, tint = K.Accent)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(d.name, fontWeight = FontWeight.Bold)
                                    Text(d.profiles.joinToString { it.label } + (l?.battery?.let { " · batteria $it%" } ?: ""), color = K.Muted, fontSize = 12.sp)
                                }
                                Pill(l?.link?.label ?: "Non collegato", if (l?.link == BluetoothDeviceProvider.Link.CONNECTED) K.Good else K.Muted)
                            }
                            l?.note?.let { Text(it, color = K.Muted, fontSize = 11.sp) }
                            if (l?.bpm != null) Text("${l.bpm} bpm", style = MaterialTheme.typography.titleLarge, color = K.Accent2)
                            if (l?.sensorContact == false) Text("Nessun contatto con la pelle", color = K.Warn, fontSize = 12.sp)
                            l?.spo2?.let { Text("SpO2 ${Math.round(it)} %", style = MaterialTheme.typography.titleMedium) }
                            ToggleRow("Riconnessione automatica", null, d.autoReconnect) { hub.devices.setAutoReconnect(d.address, it) }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (l?.link == BluetoothDeviceProvider.Link.CONNECTED || l?.link == BluetoothDeviceProvider.Link.RECONNECTING)
                                    OutlinedButton(onClick = { hub.devices.disconnect(d.address) }, Modifier.weight(1f)) { Text("Disconnetti", color = K.Text) }
                                else OutlinedButton(onClick = { hub.devices.connect(d.address) }, Modifier.weight(1f)) { Text("Collega", color = K.Accent) }
                                OutlinedButton(onClick = { hub.devices.forget(d.address) }, Modifier.weight(1f)) { Text("Rimuovi", color = K.Bad) }
                            }
                        }
                    }

                    SectionTitle("Cerca sensori", action = { if (scanning) CircularProgressIndicator(Modifier.size(18.dp), color = K.Accent, strokeWidth = 2.dp) })
                    GradientButton(if (scanning) "Ricerca in corso…" else "Cerca dispositivi", enabled = !scanning) { hub.bluetooth.startScan() }
                    Spacer(Modifier.height(8.dp))
                    found.filter { f -> store.devices.none { it.address == f.address } }.forEach { f ->
                        KCard(Modifier.padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(f.name, fontWeight = FontWeight.Bold)
                                    Text(f.profiles.joinToString { it.label } + " · segnale ${f.rssi} dBm", color = K.Muted, fontSize = 12.sp)
                                }
                                TextButton(onClick = { hub.devices.associate(f) }) { Text("Associa", color = K.Accent, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                    if (!scanning && found.isEmpty()) Text("Indossa il sensore e attivalo, poi avvia la ricerca. Vengono mostrati solo dispositivi con profili standard.", color = K.Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================================================
// Phone-only activity recording
// =====================================================================================================

@Composable
fun ActivityRecordScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val rec by hub.phone.recording.collectAsState()
    val live by hub.liveHeartRate.collectAsState()
    val s = store.settings
    var type by remember { mutableStateOf("Camminata") }
    var gps by remember { mutableStateOf(s.useGps) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var last by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(rec != null) { while (rec != null) { now = System.currentTimeMillis(); delay(1000) } }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    Column(Modifier.fillMaxSize()) {
        KTopBar("Attività con il telefono", onBack = { nav.popBackStack() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            val r = rec
            if (r == null) {
                SectionTitle("Tipo di attività")
                Segmented(listOf("Camminata", "Corsa", "Bici", "Altro"), listOf("Camminata", "Corsa", "Bici", "Altro").indexOf(type), { i ->
                    type = listOf("Camminata", "Corsa", "Bici", "Altro")[i]
                })
                Spacer(Modifier.height(10.dp))
                KCard {
                    ToggleRow("Usa il GPS", "Per distanza e velocità all'aperto. Tieni KORE aperta durante l'attività.", gps && hub.phone.hasGps) { on ->
                        gps = on
                        if (on && !HealthPermissionManager.hasFineLocation(ctx)) permLauncher.launch(HealthPermissionManager.locationPermissions())
                    }
                    if (!HealthPermissionManager.hasActivityRecognition(ctx)) {
                        Text("Contapassi non autorizzato: verrà registrata solo la durata.", color = K.Warn, fontSize = 12.sp)
                        TextButton(onClick = { permLauncher.launch(HealthPermissionManager.activityRecognitionPermissions()) }) { Text("Autorizza il contapassi", color = K.Accent) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                GradientButton("Inizia") {
                    hub.repo.updateSettings { it.copy(moduleEnabled = true) }
                    hub.phone.start(type, gps)
                }
                last?.let { Spacer(Modifier.height(10.dp)); Text(it, color = K.Good) }
            } else {
                Spacer(Modifier.height(16.dp))
                KCard(highlight = true) {
                    Text(r.type, color = K.Muted)
                    Text(mmss((now - r.startMs) / 1000), style = MaterialTheme.typography.displaySmall, color = K.Accent)
                    Spacer(Modifier.height(8.dp))
                    KeyValue("Passi", r.steps?.toString() ?: "non disponibile")
                    if (r.gpsActive) {
                        KeyValue("Distanza", HealthDataNormalizer.formatValue(MetricType.DISTANCE, r.distanceM))
                        KeyValue("Velocità", HealthDataNormalizer.formatValue(MetricType.SPEED, r.speedMs))
                        r.speedMs?.let { HealthDataNormalizer.paceSecPerKm(it) }?.let { p -> KeyValue("Ritmo", "${mmss(p.toLong())} /km") }
                        r.elevationGainM?.let { KeyValue("Dislivello positivo", "${Math.round(it)} m") }
                        KeyValue("Precisione GPS", r.gpsAccuracyM?.let { "± ${Math.round(it)} m" } ?: "in attesa del segnale")
                    }
                    live?.bpm?.let { KeyValue("Frequenza cardiaca", "$it bpm · ${live?.origin?.label}") }
                }
                Spacer(Modifier.height(12.dp))
                GradientButton("Termina e salva") {
                    val a = hub.phone.stop()
                    if (a != null) {
                        val hr = hub.heartRateStats(a.startMs, a.endMs)
                        hub.repo.addActivity(a.copy(hrAvg = hr?.avg, hrMax = hr?.max))
                        last = "Attività salvata: ${(a.endMs - a.startMs) / 60000} min" + (a.steps?.let { ", $it passi" } ?: "")
                    } else last = "Attività troppo breve, non salvata."
                }
                TextButton(onClick = { hub.phone.cancel() }, modifier = Modifier.fillMaxWidth()) { Text("Annulla", color = K.Muted) }
            }

            SectionTitle("Attività registrate")
            val acts = store.activities.sortedByDescending { it.startMs }.take(30)
            if (acts.isEmpty()) Text("Nessuna attività registrata con il telefono.", color = K.Muted)
            acts.forEach { a ->
                KCard(Modifier.padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${a.type} · ${Instant.ofEpochMilli(a.startMs).local(dhm)}", fontWeight = FontWeight.SemiBold)
                            Text(
                                listOfNotNull(
                                    "${(a.endMs - a.startMs) / 60000} min",
                                    a.steps?.let { "$it passi" },
                                    a.distanceM?.let { HealthDataNormalizer.formatValue(MetricType.DISTANCE, it) },
                                    a.avgSpeedMs?.let { HealthDataNormalizer.formatValue(MetricType.SPEED, it) }
                                ).joinToString(" · "),
                                color = K.Muted, fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = { hub.repo.deleteActivity(a.id) }) { Icon(Icons.Filled.Delete, "Elimina", tint = K.Muted) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================================================
// Workout integration
// =====================================================================================================

/** Compact strip shown during a KORE workout: heart rate and device status, when available. */
@Composable
fun WorkoutHealthStrip(nav: NavHostController) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val live by hub.liveHeartRate.collectAsState()
    val s = store.settings
    if (!s.moduleEnabled || !s.recordHrDuringWorkouts) return
    Row(
        Modifier.fillMaxWidth().background(K.Surface).clickable { nav.navigate("health/devices") }.padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (live?.bpm != null) K.Good else K.Muted))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Filled.Favorite, null, tint = K.Accent2, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        val l = live
        Text(
            when {
                l == null -> if (store.devices.isEmpty()) "Nessun sensore collegato" else "Sensore non collegato"
                l.sensorContact == false -> "Nessun contatto"
                l.bpm != null -> "${l.bpm} bpm"
                else -> l.linkLabel
            },
            fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
        Spacer(Modifier.weight(1f))
        Text(l?.let { it.origin.label + (it.battery?.let { b -> " · $b%" } ?: "") } ?: "", color = K.Muted, fontSize = 11.sp, maxLines = 1)
    }
}

/** Activity data of a finished workout, shown in the session detail. */
@Composable
fun SessionHealthCard(sessionId: Long, startMs: Long, endMs: Long?) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val scope = rememberCoroutineScope()
    if (!store.settings.moduleEnabled) return
    val sum: SessionHealthSummary? = store.sessionSummaries.firstOrNull { it.sessionId == sessionId }
    var msg by remember { mutableStateOf<String?>(null) }
    SectionTitle("Dati attività")
    KCard {
        if (sum?.hrAvg == null) {
            Text("Nessuna frequenza cardiaca registrata per questa seduta.", color = K.Muted)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("${sum.hrAvg}", "FC media", accent = true)
                StatTile("${sum.hrMax ?: "-"}", "FC max")
                StatTile("${sum.hrMin ?: "-"}", "FC min")
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Fonte: ${sum.hrOrigin?.display ?: "-"} · ${sum.hrSamples} rilevazioni" +
                    (if (sum.hrCoverage > 0) " · copertura ${Math.round(sum.hrCoverage * 100)}%" else ""),
                color = K.Muted, fontSize = 11.sp
            )
            Text("Valori descrittivi: non vengono usati per modificare il programma.", color = K.Muted, fontSize = 11.sp)
        }
        if (store.settings.useHealthConnect && endMs != null && sum?.hrOrigin?.kind != SourceKind.BLUETOOTH) {
            TextButton(onClick = {
                scope.launch {
                    msg = if (hub.refreshSessionFromHealthConnect(sessionId, startMs, endMs)) "Aggiornato da Health Connect"
                    else "Nessun dato in Health Connect per questa seduta"
                }
            }) { Text("Cerca in Health Connect", color = K.Accent) }
        }
        msg?.let { Text(it, color = K.Muted, fontSize = 12.sp) }
    }
}
