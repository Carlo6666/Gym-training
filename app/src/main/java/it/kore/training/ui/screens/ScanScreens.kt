package it.kore.training.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import it.kore.training.AppViewModel
import it.kore.training.data.*
import it.kore.training.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/*
 * "Fotografa il macchinario": scatti una foto all'attrezzo, scegli quale è da una griglia illustrata
 * e l'app mostra gli esercizi che si fanno lì, con il manichino animato e il tasto per aggiungerli
 * all'allenamento in corso. Nessuna IA e nessun invio in rete: la foto resta nella cache del telefono
 * e serve solo come promemoria mentre scegli.
 */

private const val SCAN_DIR = "scan"

private fun photoFile(ctx: Context) = File(File(ctx.cacheDir, SCAN_DIR).apply { mkdirs() }, "macchinario.jpg")

/** Legge la foto ridotta (lato lungo ~1280 px) e raddrizzata secondo l'EXIF. */
private fun loadPhoto(ctx: Context, uri: Uri): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val rotation = ctx.contentResolver.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    if (rotation == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
}.getOrNull()

/** Muscoli allenati con un macchinario (per i filtri della griglia). */
private fun musclesOf(m: Machine): Set<Muscle> = (Machines.exercisesFor(m).map { it.muscle } + listOfNotNull(m.muscle)).toSet()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MachineScanScreen(vm: AppViewModel, nav: NavHostController) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()

    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var skipPhoto by rememberSaveable { mutableStateOf(false) }
    var machineId by rememberSaveable { mutableStateOf<String?>(null) }
    var shot by rememberSaveable { mutableIntStateOf(0) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(photoUri, shot) {
        photo = photoUri?.let { u -> withContext(Dispatchers.IO) { loadPhoto(ctx, Uri.parse(u)) } }
    }

    val camUri = remember {
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", photoFile(ctx))
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) { photoUri = camUri.toString(); shot++; machineId = null }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { photoUri = uri.toString(); machineId = null }
    }
    fun takePhoto() {
        try { camera.launch(camUri) } catch (e: Exception) {
            Toast.makeText(ctx, "Nessuna app fotocamera disponibile: scegli una foto dalla galleria", Toast.LENGTH_LONG).show()
        }
    }

    val machine = machineId?.let { Machines.find(it) }

    Column(Modifier.fillMaxSize()) {
        KTopBar(if (machine != null) machine.name else "Fotografa il macchinario", onBack = {
            if (machine != null) machineId = null else nav.popBackStack()
        })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (photoUri == null && !skipPhoto) {
                StartCard(onCamera = { takePhoto() }, onGallery = {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, onSkip = { skipPhoto = true })
            } else {
                photo?.let { PhotoHeader(it, compact = machine != null, onRetake = { takePhoto() }) }
                if (machine == null) {
                    MachinePicker(onPick = { machineId = it.id })
                } else {
                    MachineResult(machine, hasActive = data.active != null, onAdd = { ex ->
                        val added = vm.addExerciseFromPhoto(ex.id)
                        Toast.makeText(ctx, if (added) "${ex.name} aggiunto all'allenamento" else "${ex.name} è già nell'allenamento", Toast.LENGTH_SHORT).show()
                        nav.navigate("workout") { popUpTo("scan") { inclusive = true } }
                    }, onDetails = { nav.navigate("exercise/${it.id}") }, onWrong = { machineId = null })
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun StartCard(onCamera: () -> Unit, onGallery: () -> Unit, onSkip: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(K.heroGradient)
            .border(1.dp, K.Accent.copy(alpha = 0.4f), RoundedCornerShape(24.dp)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(50)).background(K.Accent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PhotoCamera, null, tint = K.Accent, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text("Trova l'esercizio dal macchinario", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            "Fotografa l'attrezzo che hai davanti, poi toccalo nella griglia: ti mostro come si usa e lo aggiungi all'allenamento con un tocco.",
            color = K.Muted, fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        GradientButton("Scatta la foto", onClick = onCamera)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onGallery, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.PhotoLibrary, null, tint = K.Accent); Spacer(Modifier.width(6.dp)); Text("Scegli dalla galleria", color = K.Accent)
        }
        TextButton(onClick = onSkip) { Text("Salta la foto e scegli direttamente", color = K.Muted) }
    }
    SectionTitle("Privacy")
    Text("La foto resta sul telefono e serve solo come promemoria mentre scegli. Non viene inviata a nessuno.", color = K.Muted, fontSize = 12.sp)
}

@Composable
private fun PhotoHeader(photo: Bitmap, compact: Boolean, onRetake: () -> Unit) {
    Spacer(Modifier.height(4.dp))
    Box(Modifier.fillMaxWidth().height(if (compact) 120.dp else 220.dp).clip(RoundedCornerShape(20.dp)).background(K.Surface2)) {
        Image(photo.asImageBitmap(), "La tua foto", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Row(
            Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onRetake).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.PhotoCamera, null, tint = K.Text, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
            Text("Rifai", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MachinePicker(onPick: (Machine) -> Unit) {
    var muscle by rememberSaveable { mutableStateOf<Muscle?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val list = Machines.all.filter { m ->
        (muscle == null || muscle in musclesOf(m)) &&
            (query.isBlank() || m.name.contains(query, true) || m.looks.contains(query, true) ||
                Machines.exercisesFor(m).any { it.name.contains(query, true) })
    }
    SectionTitle("Che macchinario è?")
    OutlinedTextField(
        query, { query = it }, placeholder = { Text("Cerca: pressa, cavi, panca…") }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth()
    )
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(muscle == null, { muscle = null }, label = { Text("Tutti") })
        Muscle.entries.forEach { m -> FilterChip(muscle == m, { muscle = if (muscle == m) null else m }, label = { Text(m.label) }) }
    }
    if (list.isEmpty()) {
        Text("Nessun macchinario trovato. Prova un'altra parola o togli il filtro.", color = K.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
    }
    list.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { m -> MachineTile(m, Modifier.weight(1f)) { onPick(m) } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MachineTile(m: Machine, modifier: Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val figId = Machines.exercisesFor(m).firstOrNull { Figures.has(ctx, it.id) }?.id
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(K.Surface).border(1.dp, K.Line, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.15f)
                .background(Brush.radialGradient(listOf(Color(0xFF3A3A42), Color(0xFF0C0C0E)))),
            contentAlignment = Alignment.Center
        ) {
            if (figId != null) FigureThumb(figId, Modifier.fillMaxSize().padding(6.dp), k = 0.5f)
            else Icon(if (m.id == "cardio") Icons.Filled.DirectionsRun else Icons.Filled.FitnessCenter, null, tint = K.Muted, modifier = Modifier.size(40.dp))
        }
        Column(Modifier.padding(10.dp)) {
            Text(m.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(m.looks, color = K.Muted, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun MachineResult(m: Machine, hasActive: Boolean, onAdd: (Exercise) -> Unit, onDetails: (Exercise) -> Unit, onWrong: () -> Unit) {
    val ctx = LocalContext.current
    val exercises = Machines.exercisesFor(m)
    var exId by rememberSaveable(m.id) { mutableStateOf(exercises.firstOrNull()?.id) }
    val ex = exercises.firstOrNull { it.id == exId }

    if (m.note.isNotBlank() || !Machines.hasOwnExercises(m)) {
        Spacer(Modifier.height(10.dp))
        KCard {
            if (!Machines.hasOwnExercises(m) && exercises.isNotEmpty())
                Text("Questa macchina non ha ancora un esercizio KORE dedicato: ecco quelli del catalogo per lo stesso muscolo.", fontSize = 13.sp)
            if (m.note.isNotBlank()) Text(m.note, color = K.Muted, fontSize = 13.sp)
        }
    }
    if (exercises.isEmpty()) {
        TextButton(onClick = onWrong) { Text("Non è questo? Torna alla griglia", color = K.Accent) }
        return
    }
    if (exercises.size > 1) {
        SectionTitle(if (Machines.hasOwnExercises(m)) "Esercizi con questo macchinario" else "Esercizi simili nel catalogo")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            exercises.forEach { e -> FilterChip(e.id == exId, { exId = e.id }, label = { Text(e.name) }) }
        }
    }
    if (ex == null) return
    key(ex.id) {
        Spacer(Modifier.height(12.dp))
        Text(ex.name, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(ex.category.label)
            Pill(ex.muscle.label, K.Blue)
            Pill(ex.equipment.label, K.Muted)
        }
        if (ex.secondary.isNotEmpty()) Text("Sinergici: " + ex.secondary.joinToString { it.label }, color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        if (Figures.has(ctx, ex.id)) SideViewPanel(ex.id)
        SectionTitle("Come si esegue")
        KCard { ex.cues.forEach { BulletText(it) } }
        Spacer(Modifier.height(14.dp))
        GradientButton(if (hasActive) "Aggiungi all'allenamento" else "Inizia e aggiungi") { onAdd(ex) }
        if (!hasActive) Text(
            "Non hai un allenamento aperto: avvio quello di oggi e aggiungo l'esercizio in fondo.",
            color = K.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { onDetails(ex) }) { Text("Scheda completa", color = K.Accent) }
            TextButton(onClick = onWrong) { Text("Non è questo macchinario", color = K.Muted) }
        }
    }
}
