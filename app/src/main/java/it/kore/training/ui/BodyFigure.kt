package it.kore.training.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Figura anatomica originale di KORE (davanti e dietro), stessa geometria della web app (ios/corpo.js).
 * Coordinate in un riquadro 200 x 350; la metà sinistra è disegnata e quella destra è specchiata.
 * Gli id delle forme sono le zone del primo avvio (PETTO, DORSO, SPALLE, BRACCIA, GAMBE, GLUTEI, ADDOME, POLPACCI).
 */
object BodyFigure {
    const val W = 200f
    const val H = 350f

    sealed class Shape(val id: String)
    class Ell(id: String, val cx: Float, val cy: Float, val rx: Float, val ry: Float, val rot: Float = 0f) : Shape(id)
    class Pth(id: String, d: String) : Shape(id) { val path: Path = PathParser().parsePathString(d).toPath() }

    private const val SIL = "M100 44 L92 46 Q82 58 64 63 Q50 68 49 86 L45 124 L38 158 Q33 176 35 196 L47 197 L53 172 L61 142 L67 122 L71 134 Q72 150 69 166 Q65 186 66 208 Q66 236 74 254 Q70 274 72 302 L75 328 Q70 338 77 341 L93 341 L92 320 Q95 296 94 270 L96 252 Q99 228 99.5 200 L100 200 Z"
    val silhouette: Path by lazy { PathParser().parsePathString(SIL).toPath() }

    val front: List<Shape> by lazy {
        listOf(
            Pth("SPALLE", "M92 50 Q82 58 68 66 Q80 68 93 64Z"),
            Ell("SPALLE", 65f, 80f, 13f, 17f, -18f),
            Pth("PETTO", "M99 68 Q82 64 72 74 Q68 92 80 101 Q94 104 99 95Z"),
            Ell("BRACCIA", 57f, 112f, 9.5f, 21f, 12f),
            Ell("BRACCIA", 49f, 152f, 8f, 24f, 14f),
            Ell("", 42f, 186f, 5.5f, 9f, 14f),
            Pth("ADDOME", "M86 104h11.5v13H86z"), Pth("ADDOME", "M86 119h11.5v13H86z"), Pth("ADDOME", "M86 134h11.5v14H86z"),
            Pth("ADDOME", "M86 150h11.5 Q98 168 97 172 Q88 166 86 158Z"),
            Pth("ADDOME", "M83 102 Q73 110 74 132 Q76 146 84 154 L84 104Z"),
            Pth("", "M82 156 Q72 160 70 174 L84 172Z"),
            Ell("GAMBE", 80f, 210f, 13.5f, 38f, 5f), Ell("GAMBE", 93f, 222f, 7.5f, 28f, -4f),
            Ell("", 86f, 255f, 8f, 7f),
            Ell("POLPACCI", 81f, 293f, 9f, 30f, 3f), Ell("", 88f, 296f, 4f, 26f),
            Ell("", 84f, 332f, 8.5f, 5.5f)
        )
    }

    val back: List<Shape> by lazy {
        listOf(
            Pth("DORSO", "M100 50 Q86 56 70 68 Q86 74 100 98Z"),
            Ell("SPALLE", 65f, 80f, 13f, 17f, -18f),
            Pth("DORSO", "M98 98 Q84 82 72 84 Q70 108 82 140 Q92 146 99 140Z"),
            Ell("BRACCIA", 57f, 112f, 9.5f, 21f, 12f),
            Ell("BRACCIA", 49f, 152f, 8f, 24f, 14f),
            Ell("", 42f, 186f, 5.5f, 9f, 14f),
            Pth("DORSO", "M99 142 Q86 144 80 150 L84 160 Q94 156 99 156Z"),
            Pth("GLUTEI", "M99 158 Q80 156 74 172 Q74 192 90 194 Q98 192 99 182Z"),
            Ell("GAMBE", 80f, 224f, 12f, 31f, 4f), Ell("GAMBE", 93f, 226f, 7.5f, 27f, -4f),
            Ell("POLPACCI", 80f, 283f, 10f, 24f, 4f), Ell("POLPACCI", 90f, 285f, 7f, 22f, -3f),
            Ell("", 84f, 318f, 5f, 12f),
            Ell("", 84f, 334f, 8f, 5f)
        )
    }

    private val muscle = listOf(Color(0xFF6A6476), Color(0xFF3D3746), Color(0xFF2A2531))
    private val hi = Color(0xFFFF7A30)
    private val hiStroke = Color(0xFFFFB07A)
    private val edge = Color(0xFF16131A)

    /** Disegna la figura nel riquadro 200x350 già scalato. */
    fun DrawScope.drawBody(backSide: Boolean, on: Set<String>) {
        val shapes = if (backSide) back else front
        // sagoma
        for (m in listOf(false, true)) mirrored(m) {
            drawPath(silhouette, Color(0xFF24202A)); drawPath(silhouette, Color(0xFF3A3442), style = Stroke(1f))
        }
        // testa e collo
        drawOval(Brush.radialGradient(listOf(Color(0xFF7A7386), Color(0xFF34303C)), Offset(94f, 22f), 22f), Offset(85f, 9f), Size(30f, 38f))
        drawRect(Brush.linearGradient(muscle, Offset(93f, 44f), Offset(107f, 56f)), Offset(93f, 44f), Size(14f, if (backSide) 12f else 10f))
        for (m in listOf(false, true)) mirrored(m) {
            shapes.forEach { s ->
                val sel = s.id.isNotEmpty() && s.id in on
                when (s) {
                    is Ell -> rotate(s.rot, Offset(s.cx, s.cy)) {
                        val tl = Offset(s.cx - s.rx, s.cy - s.ry); val sz = Size(2 * s.rx, 2 * s.ry)
                        if (sel) drawOval(hi, tl, sz) else drawOval(Brush.linearGradient(muscle, tl, Offset(tl.x + sz.width, tl.y + sz.height)), tl, sz)
                        drawOval(if (sel) hiStroke else edge, tl, sz, style = Stroke(1.1f))
                    }
                    is Pth -> {
                        val b = s.path.getBounds()
                        if (sel) drawPath(s.path, hi) else drawPath(s.path, Brush.linearGradient(muscle, b.topLeft, b.bottomRight))
                        drawPath(s.path, if (sel) hiStroke else edge, style = Stroke(1.1f))
                    }
                }
            }
        }
    }

    private inline fun DrawScope.mirrored(m: Boolean, block: DrawScope.() -> Unit) {
        if (!m) block() else withTransform({ scale(-1f, 1f, Offset(W / 2, H / 2)) }, block)
    }

    /** Zona toccata (coordinate nel riquadro 200x350), o null. */
    fun hit(backSide: Boolean, x0: Float, y: Float): String? {
        val x = if (x0 > W / 2) W - x0 else x0
        val shapes = (if (backSide) back else front).filter { it.id.isNotEmpty() }
        return shapes.lastOrNull { s ->
            when (s) {
                is Ell -> {
                    val a = Math.toRadians(-s.rot.toDouble()); val dx = x - s.cx; val dy = y - s.cy
                    val rx = dx * cos(a) - dy * sin(a); val ry = dx * sin(a) + dy * cos(a)
                    (rx * rx) / (s.rx * s.rx + 16) + (ry * ry) / (s.ry * s.ry + 16) <= 1.0
                }
                is Pth -> s.path.getBounds().inflate(3f).contains(Offset(x, y))
            }
        }?.id
    }
}

/**
 * Figura del corpo. [on]: zone evidenziate. [overlay]: disegno sopra la figura nelle coordinate 200x350
 * (punti di misura, pliche). [onTap]: zona toccata.
 */
@Composable
fun BodyView(
    backSide: Boolean,
    width: Dp,
    modifier: Modifier = Modifier,
    on: Set<String> = emptySet(),
    onTap: ((String) -> Unit)? = null,
    overlay: (DrawScope.() -> Unit)? = null
) {
    val tapMod = if (onTap != null) Modifier.pointerInput(backSide) {
        detectTapGestures { p ->
            val k = BodyFigure.W / size.width
            BodyFigure.hit(backSide, p.x * k, p.y * k)?.let(onTap)
        }
    } else Modifier
    val key = remember(on) { on }
    Canvas(modifier.width(width).aspectRatio(BodyFigure.W / BodyFigure.H).then(tapMod)) {
        val k = size.width / BodyFigure.W
        scale(k, k, Offset.Zero) {
            with(BodyFigure) { drawBody(backSide, key) }
            overlay?.invoke(this)
        }
    }
}
