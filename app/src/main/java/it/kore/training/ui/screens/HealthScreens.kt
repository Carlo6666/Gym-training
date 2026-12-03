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
import it.kore.training.health.core.LocalActivity
import it.kore.training.health.core.RoutePt
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlin.math.cos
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
        KTopBar("Salute e attività", onBack = { nav.popBackStack() }) {
            if (s.moduleEnabled) IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, "Aggiorna", tint = K.Accent) }
            IconButton(onClick = { nav.navigate("health/settings") }) { Icon(Icons.Filled.Tune, "Impostazioni", tint = K.Muted) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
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
                ToggleRow("Attiva Salute e attività", "Puoi usare KORE anche senza questo modulo.", s.moduleEnabled) { on ->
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
                if (deleted) Text("Dati di Salute e attività cancellati.", color = K.Good)
                OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Cancella tutti i dati salute", color = K.Bad) }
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
            title = { Text("Cancellare tutti i dati salute?") },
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
// Camminata, corsa o bici con il telefono: contapassi + GPS facoltativo, percorso salvato solo qui
// =====================================================================================================

private val ACT_TYPES = listOf(
    Triple("Camminata", Icons.AutoMirrored.Filled.DirectionsWalk, "Inizia camminata"),
    Triple("Corsa", Icons.AutoMirrored.Filled.DirectionsRun, "Inizia corsa"),
    Triple("Bici", Icons.Filled.DirectionsBike, "Inizia giro in bici")
)
private val HeartRed = Color(0xFFFF6B6B)
private val Ink = Color(0xFF1B1209)

private fun km(m: Double?) = if (m == null) "–" else "%.2f".format(Locale.ITALIAN, m / 1000.0)
private fun kmh(ms: Double?) = if (ms == null || ms <= 0) "–" else "%.1f".format(Locale.ITALIAN, ms * 3.6)
private fun pace(distM: Double?, sec: Long): String {
    if (distM == null || distM < 50 || sec <= 0) return "–"
    val p = (sec / (distM / 1000.0)).toLong(); return mmss(p)
}
private fun steps(n: Long?) = n?.let { "%,d".format(Locale.ITALIAN, it) } ?: "–"

/** Tracciato senza mappa (l'app non usa internet): linea arancio su griglia, partenza verde. */
@Composable
fun RouteCanvas(route: List<RoutePt>, modifier: Modifier = Modifier, live: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF17121B)).border(1.dp, K.Line, RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize().padding(18.dp)) {
            val grid = 26.dp.toPx()
            var gx = 0f; while (gx < size.width) { drawLine(Color(0xFF231B28), Offset(gx, -18.dp.toPx()), Offset(gx, size.height + 18.dp.toPx())); gx += grid }
            var gy = 0f; while (gy < size.height) { drawLine(Color(0xFF231B28), Offset(-18.dp.toPx(), gy), Offset(size.width + 18.dp.toPx(), gy)); gy += grid }
            if (route.size < 2) return@Canvas
            val lat0 = route.map { it.lat }.average()
            val kx = cos(Math.toRadians(lat0))
            val xs = route.map { it.lon * kx }; val ys = route.map { it.lat }
            val w = (xs.max() - xs.min()).coerceAtLeast(1e-6); val h = (ys.max() - ys.min()).coerceAtLeast(1e-6)
            val sc = minOf(size.width / w, size.height / h)
            val ox = (size.width - w * sc) / 2; val oy = (size.height - h * sc) / 2
            fun pt(i: Int) = Offset((ox + (xs[i] - xs.min()) * sc).toFloat(), (oy + (ys.max() - ys[i]) * sc).toFloat())
            val path = androidx.compose.ui.graphics.Path()
            route.indices.forEach { i -> val o = pt(i); if (i == 0 || route[i].gap) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
            drawPath(path, K.Accent2, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawCircle(K.Good, 6.dp.toPx(), pt(0))
            val end = pt(route.lastIndex)
            if (live) { drawCircle(Color.White, 9.dp.toPx(), end); drawCircle(K.Accent2, 6.5.dp.toPx(), end) }
            else drawCircle(K.Accent2, 6.dp.toPx(), end)
        }
        if (route.size < 2) Text(if (live) "In attesa del segnale GPS…" else "Nessun percorso", color = K.Muted, fontSize = 13.sp)
    }
}

@Composable
private fun RowScope.BigStat(label: String, value: String, unit: String = "", big: Boolean = true) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(K.Surface).border(1.dp, K.Line, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(label, color = K.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = if (big) 26.sp else 18.sp, maxLines = 1)
            if (unit.isNotEmpty()) Text(" $unit", color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun SensorRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, sub: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(K.Surface2), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold); Text(sub, color = K.Muted, fontSize = 12.sp) }
        trailing()
    }
}

@Composable
fun ActivityRecordScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val rec by hub.phone.recording.collectAsState()
    val live by hub.liveHeartRate.collectAsState()
    val s = store.settings
    var type by rememberSaveable { mutableIntStateOf(0) }
    var gps by rememberSaveable { mutableStateOf(true) }
    var stepsOn by rememberSaveable { mutableStateOf(true) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(rec != null) { while (rec != null) { now = System.currentTimeMillis(); delay(1000) } }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val r = rec
    if (r == null) {
        Column(Modifier.fillMaxSize()) {
            KTopBar("Nuova attività", onBack = { nav.popBackStack() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                SectionTitle("Che attività fai?")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ACT_TYPES.forEachIndexed { i, (label, icon, _) ->
                        val on = i == type
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                .background(if (on) K.Accent.copy(alpha = 0.10f) else K.Surface)
                                .border(if (on) 1.5.dp else 1.dp, if (on) K.Accent else K.Line, RoundedCornerShape(18.dp))
                                .clickable { type = i }.padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(icon, null, tint = if (on) K.Accent else K.Muted, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(6.dp)); Text(label, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                SectionTitle("Cosa misuro")
                KCard {
                    SensorRow(Icons.AutoMirrored.Filled.DirectionsWalk, K.Accent2, "Passi", if (hub.phone.hasStepSensor) "Contapassi del telefono" else "Questo telefono non ha il contapassi") {
                        Switch(stepsOn && hub.phone.hasStepSensor, { on ->
                            stepsOn = on
                            if (on && !HealthPermissionManager.hasActivityRecognition(ctx)) permLauncher.launch(HealthPermissionManager.activityRecognitionPermissions())
                        }, enabled = hub.phone.hasStepSensor, colors = SwitchDefaults.colors(checkedTrackColor = K.Accent, checkedThumbColor = Ink))
                    }
                    HorizontalDivider(color = K.Line)
                    SensorRow(Icons.Filled.Place, K.Accent2, "GPS: distanza e percorso", "Velocità, ritmo, dislivello") {
                        Switch(gps && hub.phone.hasGps, { on ->
                            gps = on
                            if (on && !HealthPermissionManager.hasFineLocation(ctx)) permLauncher.launch(HealthPermissionManager.locationPermissions())
                        }, enabled = hub.phone.hasGps, colors = SwitchDefaults.colors(checkedTrackColor = K.Accent, checkedThumbColor = Ink))
                    }
                    HorizontalDivider(color = K.Line)
                    SensorRow(Icons.Filled.Favorite, HeartRed, "Battito", if (live?.bpm != null) "${live?.origin?.label} · collegata" else "Collega una fascia cardio Bluetooth") {
                        if (live?.bpm != null) Pill("Pronta", K.Good)
                        else TextButton(onClick = { nav.navigate("health/devices") }) { Text("Collega", color = K.Accent) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Il percorso resta solo su questo telefono. Con lo schermo spento la registrazione continua: vedrai una notifica fissa di KORE.",
                    color = K.Muted, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(K.Accent.copy(alpha = 0.07f))
                        .border(1.dp, K.Accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(10.dp)
                )
                msg?.let { Spacer(Modifier.height(10.dp)); Text(it, color = K.Warn, fontSize = 13.sp) }
                RecentActivities(store.activities, nav)
                Spacer(Modifier.height(16.dp))
            }
            Box(Modifier.padding(16.dp)) {
                OrangeButton(ACT_TYPES[type].third, Icons.Filled.PlayArrow) {
                    hub.repo.updateSettings { it.copy(moduleEnabled = true, usePhoneSensors = true, useGps = it.useGps || gps) }
                    if (android.os.Build.VERSION.SDK_INT >= 33) notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    val ok = hub.phone.start(ACT_TYPES[type].first, gps && hub.phone.hasGps)
                    msg = if (!ok) "Senza contapassi e GPS autorizzati registro solo il tempo." else null
                }
            }
        }
    } else {
        val elapsed = r.elapsedMs(now) / 1000
        val paused = r.pausedAtMs != null
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (paused) "IN PAUSA" else "● REGISTRAZIONE", color = if (paused) K.Muted else K.Accent2, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background((if (paused) K.Surface2 else K.Accent2.copy(alpha = 0.18f))).padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    r.type + " · " + when { !r.gpsActive -> "senza GPS"; r.gpsAccuracyM == null -> "cerco il GPS"; r.gpsAccuracyM <= 15 -> "GPS buono"; else -> "GPS debole" },
                    color = K.Muted, fontSize = 13.sp
                )
            }
            if (r.gpsActive) RouteCanvas(r.route, Modifier.fillMaxWidth().height(200.dp), live = true)
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Tempo", color = K.Muted, fontSize = 13.sp)
                Text(mmss(elapsed), fontWeight = FontWeight.ExtraBold, fontSize = 58.sp, lineHeight = 60.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigStat("Distanza", km(r.distanceM), "km"); BigStat("Passi", steps(r.steps))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigStat("Ritmo", pace(r.distanceM, elapsed), "/km"); BigStat("Velocità", kmh(r.speedMs), "km/h")
            }
            Spacer(Modifier.height(10.dp))
            KCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FavoriteBorder, null, tint = HeartRed, modifier = Modifier.size(26.dp)); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(live?.bpm?.toString() ?: "–", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                            Text(" bpm", color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
                        }
                        Text(live?.let { "${it.origin.label} · ${it.linkLabel.lowercase()}" } ?: "Nessuna fascia collegata", color = K.Muted, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Dislivello", color = K.Muted, fontSize = 12.sp)
                        Text(r.elevationGainM?.let { "+${Math.round(it)} m" } ?: "–", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { if (paused) hub.phone.resume() else hub.phone.pause() },
                    modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, K.Line)
                ) {
                    Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, null, tint = K.Text); Spacer(Modifier.width(6.dp))
                    Text(if (paused) "Riprendi" else "Pausa", color = K.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Box(
                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(16.dp)).background(K.Bad).clickable {
                        val a = hub.phone.stop()
                        if (a != null) {
                            val hr = hub.heartRateStats(a.startMs, a.endMs)
                            hub.repo.addActivity(a.copy(hrAvg = hr?.avg, hrMax = hr?.max, hrMin = hr?.min))
                            nav.navigate("health/activity/${a.id}") { popUpTo("health/activity") { inclusive = true } }
                        } else msg = "Attività troppo breve (meno di 30 secondi): non salvata."
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Stop, null, tint = Ink); Spacer(Modifier.width(6.dp))
                        Text("Fine", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OrangeButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(K.Accent2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, tint = Ink); Spacer(Modifier.width(6.dp)) }
            Text(text, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        }
    }
}

@Composable
private fun RecentActivities(all: List<LocalActivity>, nav: NavHostController) {
    val acts = all.sortedByDescending { it.startMs }.take(20)
    if (acts.isEmpty()) return
    SectionTitle("Attività registrate")
    acts.forEach { a ->
        KCard(Modifier.padding(vertical = 4.dp), onClick = { nav.navigate("health/activity/${a.id}") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${a.type} · ${Instant.ofEpochMilli(a.startMs).local(dhm)}", fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull("${(a.endMs - a.startMs) / 60000} min", a.distanceM?.let { "${km(it)} km" }, a.steps?.let { "${steps(it)} passi" }).joinToString(" · "),
                        color = K.Muted, fontSize = 12.sp
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = K.Muted)
            }
        }
    }
}

/** Riepilogo di un'attività: percorso, totali, tempi per km, battito. */
@Composable
fun ActivitySummaryScreen(nav: NavHostController, id: Long) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val a = store.activities.firstOrNull { it.id == id }
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        KTopBar(a?.type ?: "Attività", onBack = { nav.popBackStack() }) {
            if (a != null) IconButton(onClick = { ask = true }) { Icon(Icons.Filled.Delete, "Elimina", tint = K.Muted) }
        }
        if (a == null) { Text("Attività non trovata.", color = K.Muted, modifier = Modifier.padding(16.dp)); return@Column }
        val sec = (a.endMs - a.startMs) / 1000
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(Instant.ofEpochMilli(a.startMs).local(dhm), color = K.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            if (a.route.size >= 2) { RouteCanvas(a.route, Modifier.fillMaxWidth().height(190.dp)); Spacer(Modifier.height(10.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigStat("Distanza", km(a.distanceM), "km", big = false); BigStat("Tempo", mmss(sec), big = false); BigStat("Passi", steps(a.steps), big = false)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigStat("Ritmo medio", pace(a.distanceM, sec), "/km", big = false)
                BigStat("Velocità max", kmh(a.maxSpeedMs), "km/h", big = false)
                BigStat("Dislivello", a.elevationGainM?.let { "+${Math.round(it)}" } ?: "–", "m", big = false)
            }
            if (a.splitsSec.isNotEmpty()) {
                SectionTitle("Tempi per chilometro")
                KCard {
                    val best = a.splitsSec.min().toFloat(); val worst = a.splitsSec.max().toFloat()
                    a.splitsSec.forEachIndexed { i, sp ->
                        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("km ${i + 1}", color = K.Muted, fontSize = 13.sp, modifier = Modifier.width(44.dp))
                            val f = if (worst == best) 0.85f else 0.55f + 0.45f * (worst - sp) / (worst - best)
                            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(K.Surface2)) {
                                Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(K.Accent))
                            }
                            Text(mmss(sp.toLong()), fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                }
            }
            if (a.hrAvg != null) {
                Spacer(Modifier.height(10.dp))
                KCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.FavoriteBorder, null, tint = HeartRed); Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Battito medio ${a.hrAvg}" + listOfNotNull(a.hrMin?.let { " · min $it" }, a.hrMax?.let { " · max $it" }).joinToString(""), fontWeight = FontWeight.Bold)
                            Text("Fascia cardio Bluetooth", color = K.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(a.origins.joinToString(" · ") { it.label } + " · salvato solo su questo telefono", color = K.Muted, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (ask && a != null) AlertDialog(
        onDismissRequest = { ask = false }, containerColor = K.Surface,
        title = { Text("Eliminare questa attività?") }, text = { Text("Percorso e dati vengono cancellati da questo telefono.") },
        confirmButton = { TextButton(onClick = { hub.repo.deleteActivity(a.id); ask = false; nav.popBackStack() }) { Text("Elimina", color = K.Bad) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Annulla", color = K.Muted) } }
    )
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
    if (live == null && store.devices.isEmpty()) return
    val l = live
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp))
            .background(HeartRed.copy(alpha = 0.07f)).border(1.dp, HeartRed.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .clickable { nav.navigate("health/devices") }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.FavoriteBorder, null, tint = HeartRed, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            when {
                l == null -> "–"
                l.sensorContact == false -> "No contatto"
                l.bpm != null -> "${l.bpm}"
                else -> "–"
            },
            fontWeight = FontWeight.ExtraBold, fontSize = 22.sp
        )
        Text(" bpm", color = K.Muted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(l?.origin?.label ?: (store.devices.firstOrNull()?.name ?: "Sensore"), color = K.Muted, fontSize = 12.sp, maxLines = 1)
            Text(
                if (l?.bpm != null) "● collegata" + (l.battery?.let { " · $it%" } ?: "") else "● non collegata",
                color = if (l?.bpm != null) K.Good else K.Muted, fontSize = 12.sp
            )
        }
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

// =====================================================================================================
// Home: scheda «Attività di oggi»
// =====================================================================================================

@Composable
fun TodayActivityCard(nav: NavHostController) {
    val ctx = LocalContext.current
    val hub = remember { HealthHub.get(ctx) }
    val store by hub.repo.store.collectAsState()
    val s = store.settings
    var today by remember { mutableStateOf<Map<MetricType, MetricValue>>(emptyMap()) }
    var at by remember { mutableStateOf<Instant?>(null) }
    LaunchedEffect(s.moduleEnabled, s.useHealthConnect, store.activities.size) {
        if (s.moduleEnabled) { today = try { hub.loadToday() } catch (_: Exception) { emptyMap() }; at = Instant.now() }
    }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(K.Surface).border(1.dp, K.Accent2.copy(alpha = 0.5f), shape)
            .clickable { nav.navigate(if (s.moduleEnabled) "health" else "health/settings") }.padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Attività di oggi", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = K.Muted)
        }
        if (!s.moduleEnabled) {
            Text("Collega smartwatch e app salute, oppure registra camminate e corse con contapassi e GPS del telefono.", color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            return@Column
        }
        Spacer(Modifier.height(8.dp))
        val st = today[MetricType.STEPS]?.value; val di = today[MetricType.DISTANCE]?.value
        val ex = today[MetricType.EXERCISE_TIME]?.value; val rh = today[MetricType.RESTING_HEART_RATE]?.value
        Row { TodayCell(Modifier.weight(1f), Icons.AutoMirrored.Filled.DirectionsWalk, K.Accent2, "Passi", st?.let { steps(it.toLong()) } ?: "–", "")
              TodayCell(Modifier.weight(1f), Icons.Filled.Place, K.Accent2, "Distanza", di?.let { "%.1f".format(Locale.ITALIAN, it / 1000) } ?: "–", "km") }
        Spacer(Modifier.height(6.dp))
        Row { TodayCell(Modifier.weight(1f), Icons.Filled.Schedule, K.Accent2, "Attività", ex?.let { Math.round(it).toString() } ?: "–", "min")
              TodayCell(Modifier.weight(1f), Icons.Filled.FavoriteBorder, HeartRed, "A riposo", rh?.let { Math.round(it).toString() } ?: "–", "bpm") }
        val src = today.values.flatMap { it.origins }.map { it.label }.distinct()
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (src.isEmpty()) K.Muted else K.Good)); Spacer(Modifier.width(6.dp))
            Text(
                (if (src.isEmpty()) "Nessun dato ancora oggi" else src.take(2).joinToString(" e ")) + (at?.let { " · alle " + it.local(hm) } ?: ""),
                color = K.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TodayCell(m: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, label: String, v: String, unit: String) {
            Column(m) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp))
                    Text(label, color = K.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp)
                    if (unit.isNotEmpty() && v != "–") Text(" $unit", color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 3.dp))
                }
            }
        }
