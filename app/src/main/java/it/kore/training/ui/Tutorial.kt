package it.kore.training.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Video tutorial dei coach (Lora e Carlo) per ogni esercizio.
 *
 * I video stanno in `media/tutorial/<coach>/<idEsercizio>.mp4` alla radice del repo: Gradle li impacchetta negli
 * asset dell'APK (cartella `tutorial/`), quindi si vedono offline e senza permesso Internet. Se per un esercizio
 * non c'è il file, l'app non mostra il pulsante e scrive che il video è in preparazione.
 */
object Tutorials {
    data class Coach(val key: String, val name: String)

    val coaches = listOf(Coach("lora", "Lora"), Coach("carlo", "Carlo"))

    private var cache: Map<String, Set<String>>? = null

    private fun index(ctx: Context): Map<String, Set<String>> = cache ?: coaches.associate { c ->
        c.key to (runCatching { ctx.assets.list("tutorial/${c.key}") }.getOrNull().orEmpty()
            .filter { it.endsWith(".mp4") }.map { it.removeSuffix(".mp4") }.toSet())
    }.also { cache = it }

    /** Coach che hanno il video per questo esercizio; il coach scelto nella modalità vocale viene per primo. */
    fun available(ctx: Context, exerciseId: String): List<Coach> {
        val idx = index(ctx)
        val pref = preferred(ctx)
        return coaches.filter { exerciseId in idx[it.key].orEmpty() }.sortedBy { if (it.key == pref) 0 else 1 }
    }

    /** Stessa preferenza della modalità vocale ("kore_voice" → "trainer" = LORA / CARLO). */
    private fun preferred(ctx: Context): String =
        ctx.getSharedPreferences("kore_voice", Context.MODE_PRIVATE).getString("trainer", "LORA").orEmpty().lowercase()

    fun path(coach: Coach, exerciseId: String) = "tutorial/${coach.key}/$exerciseId.mp4"
}

/** Sezione della scheda esercizio: un pulsante per ogni coach che ha il video. */
@Composable
fun TutorialSection(exerciseId: String, exerciseName: String) {
    val ctx = LocalContext.current
    val list = remember(exerciseId) { Tutorials.available(ctx, exerciseId) }
    var playing by remember { mutableStateOf<Tutorials.Coach?>(null) }
    SectionTitle("Video tutorial")
    if (list.isEmpty()) {
        KCard { Text("Il video di Lora e Carlo per questo esercizio è in preparazione.", color = K.Muted, fontSize = 13.sp) }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEachIndexed { i, c ->
                val label = "Video con ${c.name}"
                if (i == 0) Button(onClick = { playing = c }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.PlayCircle, null); Spacer(Modifier.width(6.dp)); Text(label)
                } else OutlinedButton(onClick = { playing = c }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.PlayCircle, null, tint = K.Accent); Spacer(Modifier.width(6.dp)); Text(label, color = K.Accent)
                }
            }
        }
    }
    playing?.let { TutorialPlayer(it, exerciseId, exerciseName) { playing = null } }
}

/** Icona play per la card dell'allenamento: apre subito il video del coach preferito, se esiste. */
@Composable
fun TutorialPlayButton(exerciseId: String, exerciseName: String) {
    val ctx = LocalContext.current
    val coach = remember(exerciseId) { Tutorials.available(ctx, exerciseId).firstOrNull() } ?: return
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, Modifier.size(32.dp)) { Icon(Icons.Filled.PlayCircle, "Video tutorial", tint = K.Accent) }
    if (open) TutorialPlayer(coach, exerciseId, exerciseName) { open = false }
}

/** Player a schermo intero: tocca il video per mettere in pausa, a fine video "Rivedi". */
@Composable
fun TutorialPlayer(coach: Tutorials.Coach, exerciseId: String, exerciseName: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val player = remember { MediaPlayer() }
    var ratio by remember { mutableFloatStateOf(9f / 16f) }
    var paused by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { runCatching { player.release() } } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { c ->
                    TextureView(c).apply {
                        keepScreenOn = true
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                runCatching {
                                    c.assets.openFd(Tutorials.path(coach, exerciseId)).use { afd ->
                                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                                    }
                                    player.setSurface(Surface(st))
                                    player.setOnPreparedListener { mp ->
                                        if (mp.videoWidth > 0 && mp.videoHeight > 0) ratio = mp.videoWidth.toFloat() / mp.videoHeight
                                        mp.start()
                                    }
                                    player.setOnCompletionListener { ended = true }
                                    player.setOnErrorListener { _, _, _ -> failed = true; true }
                                    player.prepareAsync()
                                }.onFailure { failed = true }
                            }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        }
                    }
                },
                modifier = Modifier.align(Alignment.Center).aspectRatio(ratio)
            )
            // strato trasparente sopra il video: tocco = pausa / riprendi
            Box(Modifier.fillMaxSize().clickable {
                if (ended || failed) return@clickable
                runCatching { if (player.isPlaying) { player.pause(); paused = true } else { player.start(); paused = false } }
            })

            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(exerciseName, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("con ${coach.name}", color = K.Accent, fontSize = 12.sp)
                }
                IconButton(onClick = onClose, Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))) {
                    Icon(Icons.Filled.Close, "Chiudi", tint = Color.White)
                }
            }

            when {
                failed -> Text("Non riesco a riprodurre questo video.", color = Color.White, modifier = Modifier.align(Alignment.Center))
                ended -> Button(onClick = { ended = false; paused = false; runCatching { player.seekTo(0); player.start() } }, Modifier.align(Alignment.Center)) {
                    Icon(Icons.Filled.Replay, null); Spacer(Modifier.width(6.dp)); Text("Rivedi")
                }
                paused -> Icon(Icons.Filled.PlayCircle, "Riprendi", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.align(Alignment.Center).size(72.dp))
            }
        }
    }
}
