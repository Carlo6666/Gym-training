package it.kore.training.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Animazione iniziale a tutto schermo: luce arancio, anello oro, lince che saluta, scritta KORE. Circa 3,6 s, tocca per saltare.

private const val TOTAL = 3.6f

/** Avanzamento 0..1 di una fase che parte a [start] e dura [dur] secondi. */
private fun prog(t: Float, start: Float, dur: Float) = ((t - start) / dur).coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
private fun easeInOut(x: Float) = ((1 - cos(x * PI)) / 2).toFloat()
/** Leggero rimbalzo oltre 1 e ritorno (come il cubic-bezier con overshoot del web). */
private fun backOut(x: Float): Float { val c = 1.7f; val y = x - 1; return 1 + (c + 1) * y * y * y + c * y * y }

@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val reduce = remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val time = remember { Animatable(if (reduce) 2.6f else 0f) }
    LaunchedEffect(Unit) {
        time.animateTo(TOTAL, tween(((TOTAL - time.value) * 1000).toInt(), easing = LinearEasing))
        onDone()
    }
    val t = time.value
    val out = easeInOut(prog(t, 3.1f, 0.5f))

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - out; scaleX = 1f + 0.08f * out; scaleY = 1f + 0.08f * out }
            .background(K.Bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() }
            .semantics { contentDescription = "KORE" },
        contentAlignment = Alignment.Center
    ) {
        // luce e raggi
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.42f)
            val g = easeOut(prog(t, 0f, 1.1f))
            val r = size.maxDimension * 0.75f * (0.2f + 0.8f * g)
            drawCircle(Brush.radialGradient(listOf(K.Accent2.copy(alpha = 0.42f * g), K.Accent.copy(alpha = 0.16f * g), Color.Transparent), c, r), r, c)
            val rays = prog(t, 0.2f, 0.85f)
            if (rays > 0f) {
                val rot = 40f * prog(t, 0.2f, 3.4f)
                val len = size.maxDimension * 0.55f
                for (i in 0 until 20) {
                    val a = (i * 18f + rot) * PI.toFloat() / 180f
                    val end = Offset(c.x + len * cos(a), c.y + len * sin(a))
                    drawLine(Brush.linearGradient(listOf(K.Accent.copy(alpha = 0.10f * rays), Color.Transparent), c, end), c, end, strokeWidth = 18f)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.offset(y = (-30).dp)) {
            Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                // anello che si disegna
                val ring = easeInOut(prog(t, 0.2f, 1f))
                Canvas(Modifier.fillMaxSize().rotate(-90f)) {
                    val sw = 3.dp.toPx()
                    drawArc(Brush.linearGradient(listOf(Color(0xFFD98F1F), Color(0xFFFFD27A), K.Accent2)), 0f, 360f * ring, false,
                        style = Stroke(sw, cap = StrokeCap.Round), topLeft = Offset(sw, sw), size = androidx.compose.ui.geometry.Size(size.width - 2 * sw, size.height - 2 * sw))
                }
                // medaglione con la lince
                val pop = prog(t, 0.45f, 0.8f)
                val rise = easeOut(prog(t, 0.5f, 0.8f))
                Box(
                    Modifier.size(280.dp).graphicsLayer {
                        val s = 0.55f + 0.45f * backOut(pop)
                        scaleX = s; scaleY = s; alpha = min(1f, pop * 2f)
                    }.clip(CircleShape).background(Color(0xFF181818)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.graphicsLayer { translationY = (1f - rise) * 0.22f * size.height }) { LynxWave(size = 280.dp) }
                }
                // scintille
                Canvas(Modifier.fillMaxSize()) {
                    for (i in 0 until 14) {
                        val p = prog(t, 0.7f + i * 0.09f, 1.6f)
                        if (p <= 0f || p >= 1f) continue
                        val x0 = size.width * (0.12f + 0.76f * ((i * 37) % 14) / 13f)
                        val dx = (((i * 53) % 9) - 4) * 14f * density / 2f
                        val y = size.height * 0.92f - p * 260f * density / 2f
                        val a = if (p < 0.15f) p / 0.15f else 1f - p
                        drawCircle(Color(0xFFFFB45A).copy(alpha = a), 2.5f * density * (1f - 0.7f * p), Offset(x0 + dx * p, y))
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                "KORE".forEachIndexed { i, ch ->
                    val p = easeOut(prog(t, 1.15f + i * 0.12f, 0.55f))
                    val shine = prog(t, 2f, 1f)
                    val hi = if (shine in 0.01f..0.99f) 1f - kotlin.math.abs(shine * 4f - i - 0.5f).coerceAtMost(1f) else 0f
                    Text(
                        "$ch",
                        style = TextStyle(
                            brush = Brush.verticalGradient(listOf(Color(0xFFFFD27A).copy(alpha = 1f), lerp(Color(0xFFD98F1F), Color(0xFFFFF3D6), hi))),
                            fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 56.sp
                        ),
                        modifier = Modifier.graphicsLayer { alpha = p; translationY = (1f - p) * 26.dp.toPx(); val s = 0.9f + 0.1f * p; scaleX = s; scaleY = s }
                    )
                }
            }
            val tag = easeOut(prog(t, 1.85f, 0.6f))
            Text(
                "ALLENATI CON METODO", color = K.Muted, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 2.sp,
                modifier = Modifier.padding(top = 14.dp).graphicsLayer { alpha = tag; translationY = (1f - tag) * 8.dp.toPx() }
            )
        }
    }
}
