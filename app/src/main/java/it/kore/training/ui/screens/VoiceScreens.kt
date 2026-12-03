package it.kore.training.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.kore.training.AppViewModel
import it.kore.training.ui.K
import it.kore.training.voice.Trainer
import it.kore.training.voice.VoicePhase
import it.kore.training.voice.VoiceUi

/**
 * Ritratto del coach. Se in assets/trainers/ c'è lora.jpg / carlo.jpg (o .png / .webp) lo usa,
 * altrimenti mostra l'iniziale su un cerchio colorato.
 */
@Composable
fun TrainerAvatar(t: Trainer, size: Dp, ring: Boolean = false) {
    val ctx = LocalContext.current
    val bmp = remember(t) {
        listOf("jpg", "png", "webp").firstNotNullOfOrNull { ext ->
            runCatching { ctx.assets.open("trainers/${t.name.lowercase()}.$ext").use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }?.asImageBitmap()
    }
    val pulse = rememberInfiniteTransition(label = "pulse")
    val s by pulse.animateFloat(1f, if (ring) 1.08f else 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "s")
    Box(
        Modifier.size(size).scale(s).clip(CircleShape)
            .border(2.dp, if (ring) K.Accent else K.Line, CircleShape)
            .background(
                if (t.female) Brush.linearGradient(listOf(Color(0xFF7A4B6E), Color(0xFFE9A23B)))
                else Brush.linearGradient(listOf(Color(0xFF2E4A6B), Color(0xFFE9A23B)))
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bmp, t.displayName, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(t.displayName.take(1), color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.42f).sp)
    }
}

/** Scelta del coach e avvio della modalità vocale. */
@Composable
fun VoiceStartDialog(ui: VoiceUi, onPick: (Trainer) -> Unit, onStart: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = K.Surface,
        title = { Text("Modalità vocale") },
        text = {
            Column {
                Text(
                    "Allenati a mani libere: il coach ti dice esercizio, carico e ripetizioni, aspetta il tuo \"fatto\" e ti annuncia la serie dopo. " +
                        "Puoi anche dettare: \"panca piana, 100 chili, 6 ripetizioni, poi 4, poi 2 con 110\".",
                    color = K.Muted, fontSize = 13.sp
                )
                Spacer(Modifier.height(14.dp))
                Text("Scegli il tuo coach", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Trainer.entries.forEach { t ->
                        val on = ui.trainer == t
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                .background(if (on) K.Accent.copy(alpha = 0.16f) else K.Surface2)
                                .border(1.5.dp, if (on) K.Accent else Color.Transparent, RoundedCornerShape(16.dp))
                                .clickable { onPick(t) }.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TrainerAvatar(t, 64.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(t.displayName, fontWeight = FontWeight.Black, fontSize = 17.sp)
                            Text(t.tagline, color = K.Muted, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Usa la voce e il riconoscimento vocale del telefono, in italiano. Niente viene inviato da KORE.",
                    color = K.Muted, fontSize = 11.sp
                )
            }
        },
        confirmButton = { TextButton(onClick = onStart) { Text("Avvia", color = K.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

/** Barra in basso durante la modalità vocale: chi parla, cosa ha detto, cosa ha capito. */
@Composable
fun VoicePanel(ui: VoiceUi, vm: AppViewModel, bottom: Boolean) {
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF1A1420)).border(1.dp, K.Line)
            .then(if (bottom) Modifier.navigationBarsPadding() else Modifier).padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrainerAvatar(ui.trainer, 48.dp, ring = ui.phase == VoicePhase.SPEAKING || ui.phase == VoicePhase.LISTENING)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(ui.trainer.displayName, fontWeight = FontWeight.Black)
                val (label, color) = when (ui.phase) {
                    VoicePhase.STARTING -> "Mi preparo…" to K.Muted
                    VoicePhase.SPEAKING -> "Sta parlando" to K.Accent
                    VoicePhase.LISTENING -> "Ti ascolto…" to K.Good
                    VoicePhase.PAUSED -> "In pausa" to K.Warn
                    VoicePhase.OFF -> "" to K.Muted
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ui.phase == VoicePhase.LISTENING) {
                        Icon(Icons.Filled.Mic, null, tint = K.Good, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(3.dp))
                    }
                    Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            IconButton(onClick = { vm.nextTrainerVoice() }) { Icon(Icons.Filled.RecordVoiceOver, "Cambia voce", tint = K.Muted) }
            if (ui.phase == VoicePhase.PAUSED) {
                IconButton(onClick = { vm.resumeVoice() }) { Icon(Icons.Filled.PlayArrow, "Riprendi", tint = K.Accent) }
            } else {
                IconButton(onClick = { vm.pauseVoice() }) { Icon(Icons.Filled.Pause, "Pausa", tint = K.Accent) }
            }
            IconButton(onClick = { vm.stopVoice() }) { Icon(Icons.Filled.Close, "Esci dalla modalità vocale", tint = K.Muted) }
        }
        if (ui.said.isNotBlank()) {
            Text(ui.said, fontSize = 13.sp, color = K.Text, maxLines = 3, modifier = Modifier.padding(top = 6.dp))
        }
        if (ui.heard.isNotBlank()) {
            Text("Hai detto: “${ui.heard}”", fontSize = 12.sp, color = K.Accent2, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
        }
        ui.problem?.let { Text(it, fontSize = 12.sp, color = K.Bad, modifier = Modifier.padding(top = 4.dp)) }
    }
}
