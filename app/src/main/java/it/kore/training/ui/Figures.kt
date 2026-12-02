package it.kore.training.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Figure viste di lato che eseguono gli esercizi.
 * I dati sono in assets/figures.json, generato da ios/figures.js (tools/figures-json.js): stesse pose su iPhone e Android.
 * Angoli assoluti: 0 = su, 90 = avanti, 180 = giù, 270 = indietro.
 */
object Figures {
    private class Fig(
        val work: Set<String>,
        val anchor: Triple<String, Float, Float>,
        val a: Map<String, Float>,
        val b: Map<String, Float>,
        val gear: List<JsonArray>,
        val face: Float,
        val note: String
    )

    private var figs: Map<String, Fig>? = null

    private fun load(ctx: Context): Map<String, Fig> {
        figs?.let { return it }
        val text = runCatching { ctx.assets.open("figures.json").bufferedReader().use { it.readText() } }.getOrNull()
        val root = text?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: JsonObject(emptyMap())
        fun nums(o: JsonObject?) = o?.mapValues { it.value.jsonPrimitive.double.toFloat() } ?: emptyMap()
        val m = root.mapValues { (_, v) ->
            val o = v.jsonObject
            val an = o["anchor"]!!.jsonArray
            Fig(
                work = o["work"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() ?: emptySet(),
                anchor = Triple(an[0].jsonPrimitive.content, an[1].jsonPrimitive.double.toFloat(), an[2].jsonPrimitive.double.toFloat()),
                a = nums(o["a"]?.jsonObject),
                b = nums(o["b"]?.jsonObject),
                gear = o["gear"]?.jsonArray?.map { it.jsonArray } ?: emptyList(),
                face = o["face"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 90f,
                note = (o["note"] as? JsonPrimitive)?.content ?: ""
            )
        }
        figs = m
        return m
    }

    fun has(ctx: Context, id: String) = load(ctx).containsKey(id)
    fun note(ctx: Context, id: String) = load(ctx)[id]?.note ?: ""

    // ---------------------------------------------------------------- tempo

    const val CYCLE = 3.7f

    /** k (0 = partenza, 1 = arrivo) e fase da mostrare al tempo t in secondi. */
    fun phase(t0: Float): Pair<Float, String> {
        val t = ((t0 % CYCLE) + CYCLE) % CYCLE
        fun ease(x: Float) = ((1 - cos(x * PI)) / 2).toFloat()
        return when {
            t < 1f -> ease(t) to "Esegui · 1 s"
            t < 1.3f -> 1f to "Tieni"
            t < 3.3f -> ease(1 - (t - 1.3f) / 2) to "Torna · 2 s"
            else -> 0f to "Pronto"
        }
    }

    // ---------------------------------------------------------------- geometria

    private object L { const val torso = 52f; const val neck = 10f; const val thigh = 44f; const val shin = 42f; const val upper = 29f; const val fore = 27f }

    private val skin = Color(0xFFEBC9A6); private val skinB = Color(0xFFC9A483)
    private val shirt = Color(0xFF2E2836); private val shirtB = Color(0xFF241F2B)
    private val shorts = Color(0xFF4A3F55); private val hair = Color(0xFF2A1E16)
    private val shoe = Color(0xFFF6F1EA); private val work = Color(0xFFFF7A30); private val workB = Color(0xFFD9621F)
    private val metal = Color(0xFF8F8797); private val dark = Color(0xFF3A3342); private val gold = Color(0xFFF2B544)
    private val cableC = Color(0xFFB9AEBD); private val floorC = Color(0xFF4A4052)

    private fun P(p: Offset, a: Float, l: Float): Offset {
        val r = a * PI.toFloat() / 180f
        return Offset(p.x + l * sin(r), p.y - l * cos(r))
    }

    private class J(val q: Map<String, Float>, val pts: MutableMap<String, Offset>) {
        operator fun get(n: String): Offset = pts[n] ?: Offset.Zero
    }

    private fun pose(f: Fig, k: Float): Map<String, Float> {
        val q = HashMap<String, Float>()
        for ((key, va) in f.a) q[key] = va + ((f.b[key] ?: va) - va) * k
        for ((key, vb) in f.b) if (key !in f.a) {
            val base = if (key == "ka") 1f else 0f
            q[key] = base + (vb - base) * k
        }
        return q
    }

    private fun joints(f: Fig, k: Float): J {
        val q = pose(f, k)
        val ka = q["ka"] ?: 1f
        val torso = q["torso"] ?: 0f; val thigh = q["thigh"] ?: 180f; val shin = q["shin"] ?: 180f
        val upper = q["upper"] ?: 180f; val fore = q["fore"] ?: 180f
        val hip = Offset.Zero
        val sh = P(hip, torso, L.torso)
        val knee = P(hip, thigh, L.thigh); val ankle = P(knee, shin, L.shin)
        val fknee = P(hip, q["fthigh"] ?: thigh, L.thigh); val fankle = P(fknee, q["fshin"] ?: shin, L.shin)
        val foreL = L.fore * (if (ka < 1) 0.25f + 0.75f * ka else 1f)
        val el = P(sh, upper, L.upper * ka); val hand = P(el, fore, foreL)
        val fel = P(sh, q["fupper"] ?: upper, L.upper * ka); val fhand = P(fel, q["ffore"] ?: fore, foreL)
        val pts = mutableMapOf("hip" to hip, "sh" to sh, "knee" to knee, "ankle" to ankle, "fknee" to fknee, "fankle" to fankle,
            "el" to el, "hand" to hand, "fel" to fel, "fhand" to fhand)
        val ref = pts[f.anchor.first] ?: hip
        val d = Offset(f.anchor.second - ref.x, f.anchor.third - ref.y - (q["lift"] ?: 0f))
        for (key in pts.keys.toList()) pts[key] = pts[key]!! + d
        pts["neck"] = P(pts["sh"]!!, torso, L.neck)
        pts["head"] = P(pts["sh"]!!, torso, L.neck + 10)
        pts["toe"] = P(pts["ankle"]!!, q["toe"] ?: (shin - 90), 13f)
        pts["ftoe"] = P(pts["fankle"]!!, q["toe"] ?: ((q["fshin"] ?: shin) - 90), 13f)
        return J(q, pts)
    }

    // ---------------------------------------------------------------- disegno

    private fun DrawScope.seg(p: Offset, q: Offset, w: Float, c: Color, alpha: Float = 1f) =
        drawLine(c, p, q, strokeWidth = w, cap = StrokeCap.Round, alpha = alpha)

    private fun DrawScope.vline(x: Float, y: Float, w: Float, c: Color = dark) =
        drawLine(c, Offset(x, y), Offset(x, 196f), strokeWidth = w)

    private fun DrawScope.rrect(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
        drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r, r))

    private fun DrawScope.ring(p: Offset, r: Float, inner: Float, sw: Float) {
        drawCircle(dark, r, p); drawCircle(gold, r, p, style = Stroke(sw)); drawCircle(gold, inner, p)
    }

    private fun num(e: kotlinx.serialization.json.JsonElement) = e.jsonPrimitive.double.toFloat()
    private fun isStr(e: kotlinx.serialization.json.JsonElement) = (e as? JsonPrimitive)?.isString == true

    private fun DrawScope.gear(g: JsonArray, j: J, front: Boolean) {
        val type = g[0].jsonPrimitive.content
        val a = g.drop(1)
        fun at(i: Int) = j[a[i].jsonPrimitive.content]
        when (type) {
            "bench" -> if (!front) { val x0 = num(a[0]); val x1 = num(a[1]); val y = num(a[2])
                rrect(x0, y, x1 - x0, 9f, 4f, dark); vline(x0 + 10, y + 9, 5f); vline(x1 - 10, y + 9, 5f) }
            "seat" -> if (!front) { val x = num(a[0]); val y = num(a[1]); rrect(x - 26, y, 52f, 9f, 4f, dark); vline(x, y + 9, 6f) }
            "lowseat" -> if (!front) { val x0 = num(a[0]); val x1 = num(a[1]); val y = num(a[2])
                rrect(x0, y, x1 - x0, 9f, 4f, dark); vline(x0 + 12, y + 9, 5f); vline(x1 - 12, y + 9, 5f) }
            "rest" -> if (!front) { val h = at(0); val ang = num(a[1]); val len = num(a[2])
                val b0 = P(h + Offset(0f, 4f), ang + 180, 6f); val b1 = P(h + Offset(0f, 4f), ang, len); val o = P(Offset.Zero, ang - 90, 14f)
                seg(b0 + o, b1 + o, 10f, dark) }
            "kneepad" -> if (front) drawCircle(dark, 6f, j["knee"] + Offset(-4f, -11f))
            "pad" -> if (front) drawCircle(dark, num(a[3]), at(0) + Offset(num(a[1]), num(a[2])))
            "cable" -> if (front) { val p = at(0)
                val x = if (isStr(a[1])) at(1).x else num(a[1]); val y = if (isStr(a[2])) at(2).y else num(a[2])
                drawLine(cableC, p, Offset(x, y), strokeWidth = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2f)))
                drawCircle(dark, 5f, Offset(x, y)); drawCircle(metal, 5f, Offset(x, y), style = Stroke(2f)) }
            "bar" -> if (front) ring(at(0), 15f, 3f, 2f)
            "backbar" -> if (front) ring(P(at(0), j.q["torso"]!! - 90, 7f), 15f, 3f, 2f)
            "ez" -> if (front) ring(at(0), 10f, 2.5f, 2f)
            "db" -> if (front) { val p = at(0)
                rrect(p.x - 9, p.y - 2.5f, 18f, 5f, 2f, metal); rrect(p.x - 12, p.y - 7, 6f, 14f, 2f, dark); rrect(p.x + 6, p.y - 7, 6f, 14f, 2f, dark) }
            "handle" -> if (front) { val p = at(0); rrect(p.x - 7, p.y - 3, 14f, 6f, 3f, metal) }
            "longhandle" -> if (front) { val p = at(0); rrect(p.x - 20, p.y - 3, 40f, 6f, 3f, metal) }
            "rope" -> if (front) { val p = at(0)
                val path = Path().apply { moveTo(p.x - 6, p.y + 7); quadraticTo(p.x, p.y - 6, p.x + 6, p.y + 7) }
                drawPath(path, gold, style = Stroke(3f)) }
            "pullbar" -> { val y = num(a[0])
                if (front) drawLine(metal, Offset(40f, y), Offset(160f, y), strokeWidth = 5f, cap = StrokeCap.Round)
                else { vline(44f, y, 5f); vline(156f, y, 5f) } }
            "post" -> if (!front) { val p = at(0); vline(p.x, p.y, 6f) }
            "knob" -> if (front) drawCircle(metal, 5f, at(0))
            "upright" -> if (front) { val p = at(0); rrect(p.x - 3, p.y - 16, 7f, 30f, 3f, metal) }
            "footplate" -> if (!front) { val p = at(0); rrect(p.x + 8, p.y - 20, 7f, 30f, 3f, dark) }
            "footplate45" -> if (front) { val o = P(at(0), 45f, 6f); seg(P(o, 315f, 20f), P(o, 135f, 20f), 7f, metal) }
            "sled" -> if (!front) { val h = at(0); val b0 = P(h, 120f, 14f); val b1 = P(h, 300f, 66f); seg(b0, b1, 12f, dark); vline(b0.x, b0.y, 6f) }
            "hackpad" -> if (!front) { val s = at(0); val t = j.q["torso"]!!; val o = P(Offset.Zero, t - 90, 15f)
                seg(P(j["hip"], t + 180, 6f) + o, P(s, t, 8f) + o, 10f, dark) }
            "shoulderpad" -> if (front) { val s = at(0); rrect(s.x - 10, s.y - 9, 20f, 8f, 4f, dark) }
            "scott" -> if (!front) { val s = at(0); val e0 = Offset(s.x + 6, s.y + 4); val e1 = P(e0, 140f, 34f); seg(e0, e1, 9f, dark); vline(e1.x, e1.y, 5f) }
            "step" -> if (!front) { val p = at(0); val top = max(p.y + 4, 184f); rrect(p.x - 6, top, 26f, 196f - top, 3f, dark) }
        }
    }

    /** Disegna la figura dell'esercizio [id] alla posizione [k]. thumb = inquadratura stretta e senza pavimento. */
    fun DrawScope.drawFigure(ctx: Context, id: String, k: Float, thumb: Boolean = false) {
        val f = load(ctx)[id] ?: return
        val j = joints(f, k)
        fun W(n: String) = n in f.work
        // inquadratura (viewBox)
        var vx = 0f; var vy = -26f; var vw = 200f; var vh = 230f
        if (thumb) {
            val ps = listOf("hip", "sh", "head", "knee", "ankle", "toe", "el", "hand", "fankle").map { j[it] }
            val x0 = ps.minOf { it.x } - 16; val x1 = ps.maxOf { it.x } + 16
            val y0 = ps.minOf { it.y } - 16; val y1 = ps.maxOf { it.y } + 12
            val side = max(x1 - x0, y1 - y0)
            vx = (x0 + x1) / 2 - side / 2; vy = (y0 + y1) / 2 - side / 2; vw = side; vh = side
        }
        val s = min(size.width / vw, size.height / vh)
        val ox = (size.width - vw * s) / 2 - vx * s
        val oy = (size.height - vh * s) / 2 - vy * s
        withTransform({ translate(ox, oy); scale(s, s, Offset.Zero) }) {
            if (!thumb) drawLine(floorC, Offset(8f, 196f), Offset(192f, 196f), strokeWidth = 2f)
            val cx = (j["ankle"].x + j["hip"].x) / 2
            drawOval(Color.Black, Offset(cx - 44, 192f), Size(88f, 8f), alpha = 0.3f)
            f.gear.forEach { gear(it, j, false) }
            val o = Offset(-4f, -1f)
            val arm = W("upper") || W("shoulder")
            seg(j["sh"] + o, j["fel"] + o, 10f, if (arm) workB else skinB)
            seg(j["fel"] + o, j["fhand"] + o, 9f, if (W("fore")) workB else skinB)
            seg(j["hip"] + o, j["fknee"] + o, 14f, if (W("thigh")) workB else shorts, if (W("thigh")) 1f else 0.8f)
            seg(j["fknee"] + o, j["fankle"] + o, 11f, if (W("shin")) workB else skinB)
            seg(j["fankle"] + o, j["ftoe"] + o, 8f, Color(0xFFCFC7BF))
            seg(j["hip"], j["knee"], 15f, if (W("thigh")) work else shorts)
            seg(j["knee"], j["ankle"], 12f, if (W("shin")) work else skin)
            seg(j["ankle"], j["toe"], 8f, shoe)
            val t = j.q["torso"] ?: 0f
            seg(j["hip"], j["sh"], 26f, if (W("back")) workB else shirt)
            seg(P(j["hip"], t, 8f), P(j["hip"], t, 30f), 21f, if (W("back") || W("abs")) work else shirtB)
            if (W("chest")) seg(P(j["hip"], t, 32f), P(j["hip"], t, 46f), 15f, work)
            seg(j["hip"], P(j["hip"], t, 7f), 27f, shorts)
            seg(j["sh"], j["neck"], 9f, skin)
            val c = j["head"]; val fa = t + f.face
            drawCircle(hair, 12.5f, c)
            drawCircle(skin, 10.5f, P(c, fa, 2.5f))
            drawCircle(skin, 2.4f, P(c, fa, 12.5f))
            drawCircle(Color(0xFF1B1209), 1.5f, P(P(c, fa, 6.5f), t, 2.5f))
            drawCircle(skinB, 2.6f, P(c, fa, -2f))
            if (W("shoulder")) drawCircle(work, 8f, j["sh"])
            seg(j["sh"], j["el"], 11f, if (arm) work else skin)
            seg(j["el"], j["hand"], 10f, if (W("fore")) work else skin)
            drawCircle(skin, 5f, j["hand"])
            f.gear.forEach { gear(it, j, true) }
        }
    }
}

/** Miniatura ferma (posizione di partenza). */
@Composable
fun FigureThumb(id: String, modifier: Modifier = Modifier, k: Float = 0f) {
    val ctx = LocalContext.current
    Canvas(modifier) { with(Figures) { drawFigure(ctx, id, k, thumb = true) } }
}

/**
 * Figura animata vista di lato. [speed] 1 = tempo reale, 0.5 = rallentatore; [playing] false = ferma.
 * Con le animazioni disattivate nel telefono resta ferma a metà movimento.
 */
@Composable
fun FigureAnim(id: String, modifier: Modifier = Modifier, playing: Boolean = true, speed: Float = 1f, onPhase: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val reduce = remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    var t by remember(id) { mutableFloatStateOf(0f) }
    LaunchedEffect(id, playing, speed, reduce) {
        if (reduce || !playing) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) t += (now - last) / 1e9f * speed
                last = now
            }
        }
    }
    val (k, label) = if (reduce) 0.5f to "Animazione disattivata" else Figures.phase(t)
    LaunchedEffect(label) { onPhase(label) }
    Canvas(modifier) { with(Figures) { drawFigure(ctx, id, k) } }
}
