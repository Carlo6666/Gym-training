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
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt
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
        val cue: Set<String>,
        val bal: String?,
        val anchor: Triple<String, Float, Float>,
        val a: Map<String, Float>,
        val m: Map<String, Float>,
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
        fun strs(e: kotlinx.serialization.json.JsonElement?) = e?.jsonArray?.map { it.jsonPrimitive.content }?.toSet() ?: emptySet()
        val m = root.mapValues { (_, v) ->
            val o = v.jsonObject
            val an = o["anchor"]!!.jsonArray
            Fig(
                work = strs(o["work"]),
                cue = strs(o["cue"]),
                bal = (o["bal"] as? JsonPrimitive)?.content,
                anchor = Triple(an[0].jsonPrimitive.content, an[1].jsonPrimitive.double.toFloat(), an[2].jsonPrimitive.double.toFloat()),
                a = nums(o["a"]?.jsonObject),
                m = nums(o["m"]?.jsonObject),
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

    // ---------------------------------------------------------------- geometria (stessa logica di ios/figures.js)

    private object L { const val torso = 52f; const val neck = 10f; const val thigh = 44f; const val shin = 42f; const val upper = 31f; const val fore = 31f }

    // manichino anatomico grigio, pantaloncini e scarpe neri, muscoli che lavorano in arancione luminoso, attenzione in rosso
    private val styles = mapOf(
        "S" to (Color(0xFFA9AAB1) to Color(0xFFE3E4E9)), "SF" to (Color(0xFF74757D) to Color(0xFFA0A1A9)),
        "W" to (Color(0xFFF0682A) to Color(0xFFFFC08A)), "WF" to (Color(0xFFB4501F) to Color(0xFFE8874F)),
        "SH" to (Color(0xFF141417) to Color(0xFF2E2E35)), "SHF" to (Color(0xFF0C0C0E) to Color(0xFF1C1C21)),
        "SHOE" to (Color(0xFF1B1B1F) to Color(0xFF3A3A42)), "SHOEF" to (Color(0xFF111114) to Color(0xFF26262C)),
        "SOLE" to (Color(0xFFE9E9EC) to Color(0xFFFFFFFF))
    )
    private val lineC = Color(0xFF6E6F77); private val detailC = Color(0xFF6C6D75); private val glowC = Color(0xFFFF7A30); private val cueC = Color(0xFFFF3B30)
    private val metal = Color(0xFFB4B6BE); private val dark = Color(0xFF2A2B31); private val gold = Color(0xFFF2B544)
    private val cableC = Color(0xFF9EA0A8); private val floorC = Color(0xFF2E2E35)

    private fun rad(a: Float) = a * PI.toFloat() / 180f
    private fun P(p: Offset, a: Float, l: Float): Offset = Offset(p.x + l * sin(rad(a)), p.y - l * cos(rad(a)))
    private fun norm(a: Float): Float { val x = ((a % 360f) + 360f) % 360f; return if (x > 180f) x - 360f else x }

    private class J(val q: MutableMap<String, Float>, val pts: MutableMap<String, Offset>) {
        operator fun get(n: String): Offset = pts[n] ?: Offset.Zero
        var hx = 0f; var toeA = 90f; var ftoeA = 90f
    }

    /** a → b, passando per m (se c'è) con una curva morbida. */
    private fun pose(f: Fig, k: Float): MutableMap<String, Float> {
        val q = HashMap<String, Float>()
        for (key in f.a.keys + f.b.keys + f.m.keys) {
            val va = f.a[key] ?: (if (key == "ka") 1f else 0f)
            val vb = f.b[key] ?: va
            val vm = f.m[key]
            q[key] = if (vm != null) { val c = 2 * vm - (va + vb) / 2; (1 - k) * (1 - k) * va + 2 * k * (1 - k) * c + k * k * vb } else va + (vb - va) * k
        }
        return q
    }

    private fun chain(f: Fig, q: Map<String, Float>, torso: Float): J {
        val ka = q["ka"] ?: 1f
        val thigh = q["thigh"] ?: 180f; val shin = q["shin"] ?: 180f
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
        return J(HashMap(q), pts)
    }

    private val noGround = setOf("step", "footplate", "footplate45", "pullbar", "sled")

    private fun foot(ankle: Offset, shin: Float, q: Map<String, Float>, ground: Boolean): Float {
        q["toe"]?.let { return it }
        var a = shin - 90
        if (ground && ankle.y - 13f * cos(rad(a)) > 192f) a = (acos(((ankle.y - 192f) / 13f).coerceIn(-1f, 1f)) * 180.0 / PI).toFloat()
        return a
    }

    private fun joints(f: Fig, k: Float): J {
        val q = pose(f, k)
        var t = q["torso"] ?: 0f
        if (f.bal != null) {
            // busto calcolato perché il peso resti sopra il centro del piede
            val target = f.anchor.second + (if (f.bal == "bar") -2f else 5f)
            var lo = -20f; var hi = 100f
            repeat(24) {
                val mid = (lo + hi) / 2
                val jj = chain(f, q, mid)
                val x = if (f.bal == "bar") P(jj["sh"], mid - 90, 7f).x else jj["hand"].x
                if (x < target) lo = mid else hi = mid
            }
            t = (lo + hi) / 2; q["torso"] = t
        }
        val j = chain(f, q, t)
        val nt = norm(t)
        j.hx = if (f.face == 90f && abs(nt) <= 100f) t - (nt * 0.35f).coerceIn(-22f, 22f) else t
        j.pts["neck"] = P(j["sh"], j.hx, L.neck)
        j.pts["head"] = P(j["sh"], j.hx, L.neck + 9)
        val ground = f.gear.none { it[0].jsonPrimitive.content in noGround }
        val shin = q["shin"] ?: 180f
        j.toeA = foot(j["ankle"], shin, q, ground)
        j.ftoeA = foot(j["fankle"], q["fshin"] ?: shin, q, ground)
        j.pts["toe"] = P(j["ankle"], j.toeA, 13f)
        j.pts["ftoe"] = P(j["fankle"], j.ftoeA, 13f)
        return j
    }

    // ---------------------------------------------------------------- corpo

    /** Capsula affusolata da p (raggio r1) a q (raggio r2). */
    private fun cap(p: Offset, q: Offset, r1: Float, r2: Float): Path {
        val path = Path()
        val dx = q.x - p.x; val dy = q.y - p.y; val l0 = sqrt(dx * dx + dy * dy)
        if (l0 < 0.01f) { path.addOval(androidx.compose.ui.geometry.Rect(p, r1)); return path }
        val au = atan2(dy, dx); val th = acos(((r1 - r2) / l0).coerceIn(-0.99f, 0.99f))
        val n = 7
        for (i in 0..n) { val a = au + th - 2 * th * i / n; val x = q.x + r2 * cos(a); val y = q.y + r2 * sin(a); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        for (i in 0..n) { val a = au - th - (2 * PI.toFloat() - 2 * th) * i / n; path.lineTo(p.x + r1 * cos(a), p.y + r1 * sin(a)) }
        path.close()
        return path
    }

    private sealed class Op {
        class Cap(val p: Offset, val q: Offset, val r1: Float, val r2: Float, val st: String) : Op()
        class Line(val p: Offset, val q: Offset, val w: Float) : Op()
        class Glow(val p: Offset, val r: Float) : Op()
        class Eye(val p: Offset, val r: Float) : Op()
    }

    private fun body(f: Fig, j: J): List<Op> {
        fun W(n: String) = n in f.work
        val o = ArrayList<Op>()
        fun st(w: Boolean, far: Boolean) = if (w) (if (far) "WF" else "W") else (if (far) "SF" else "S")
        fun c(p: Offset, q: Offset, r1: Float, r2: Float, s: String) { o += Op.Cap(p, q, r1, r2, s) }
        fun ln(p: Offset, q: Offset, w: Float = 0.7f) { o += Op.Line(p, q, w) }
        fun dir(a: Float, l: Float) = P(Offset.Zero, a, l)

        fun arm(sh0: Offset, el0: Offset, hand0: Offset, up: Float, fo: Float, far: Boolean) {
            val d = if (far) Offset(-4f, -1f) else Offset.Zero
            val sh = sh0 + d; val el = el0 + d; val hand = hand0 + d
            val lu = (el - sh).getDistance(); val lf = (hand - el).getDistance()
            c(sh, el, 5.6f, 4.2f, st(false, far))
            c(P(sh, up, lu * 0.3f) + dir(up + 90, 1.8f), P(sh, up, lu * 0.85f) + dir(up + 90, 1.2f), 4.2f, 3.2f, st(W("triceps"), far))
            c(P(sh, up, lu * 0.3f) + dir(up - 90, 1.8f), P(sh, up, lu * 0.8f) + dir(up - 90, 1.4f), 4.4f, 3.4f, st(W("biceps"), far))
            c(sh, P(sh, up, min(12f, lu * 0.45f)), 7.2f, 4.8f, st(W("shoulder"), far))
            c(el, hand, 4.3f, 2.8f, st(false, far))
            c(el + dir(fo - 90, 0.8f), P(el, fo, lf * 0.5f), 4.8f, 3.3f, st(W("forearm"), far))
            c(hand, P(hand, fo, 4f), 3.6f, 3.1f, st(false, far))
            if (!far) ln(P(sh, up, 4f), P(sh, up, max(4.5f, lu * 0.8f)), 0.6f)
        }

        fun leg(hip0: Offset, knee0: Offset, ankle0: Offset, th: Float, sn: Float, ta: Float, far: Boolean) {
            val d = if (far) Offset(-4f, -1f) else Offset.Zero
            val hip = hip0 + d; val knee = knee0 + d; val ankle = ankle0 + d
            val fr = dir(th - 90, 1f); val bk = dir(sn + 90, 1f)
            c(hip, knee, 9f, 5.8f, st(false, far))
            c(P(hip, th, 8f) + fr * 2.4f, P(hip, th, 37f) + fr * 1.2f, 7f, 4.6f, st(W("quads"), far))
            c(P(hip, th, 10f) - fr * 2.6f, P(hip, th, 36f) - fr * 1.6f, 6.2f, 4.2f, st(W("hams"), far))
            c(knee, ankle, 5f, 3.1f, st(false, far))
            c(P(knee, sn, 6f) + bk * 2.6f, P(knee, sn, 25f) + bk * 1f, 5.6f, 3.2f, st(W("calves"), far))
            c(hip, P(hip, th, 15f), 10f, 8.8f, if (far) "SHF" else "SH")
            val heel = P(ankle, ta + 180, 3.5f) + dir(ta + 90, 1.5f)
            c(heel, P(ankle, ta, 13f), 4.4f, 3.4f, if (far) "SHOEF" else "SHOE")
            val dn = dir(ta + 90, 3.4f)
            c(heel + dn, P(ankle, ta, 13f) + dn * 0.8f, 1.3f, 1.1f, "SOLE")
            if (!far) { ln(P(hip, th, 20f), P(knee, th + 180, 4f)); if ("knee" in f.cue) o += Op.Glow(knee, 7f) }
        }

        val q = j.q
        val t = q["torso"] ?: 0f; val h = j["hip"]; val s = j["sh"]; val face = f.face
        val n = dir(t + face, 1f)
        fun T(d: Float) = P(h, t, d)
        val thigh = q["thigh"] ?: 180f; val shin = q["shin"] ?: 180f; val upper = q["upper"] ?: 180f; val fore = q["fore"] ?: 180f
        arm(s, j["fel"], j["fhand"], q["fupper"] ?: upper, q["ffore"] ?: fore, true)
        leg(h, j["fknee"], j["fankle"], q["fthigh"] ?: thigh, q["fshin"] ?: shin, j.ftoeA, true)
        c(T(4f), T(30f), 11f, 12f, "S")
        c(T(26f) + n * 1.5f, T(45f) + n * 0.5f, 13.5f, 12.5f, "S")
        c(T(38f) + n * -3f, s + n * -2.5f, 9.5f, 7.5f, st(W("back"), false))
        c(T(18f) + n * -7.5f, T(43f) + n * -7f, 4.4f, 7.6f, st(W("back"), false))
        c(T(7f) + n * -8.2f, T(26f) + n * -8f, 4.6f, 4f, st(W("lowback"), false))
        c(T(34f) + n * 9.5f, T(45f) + n * 8f, 6f, 6.6f, st(W("chest"), false))
        c(T(10f) + n * 8.2f, T(29f) + n * 9.6f, 4.2f, 5f, st(W("abs"), false))
        for (dd in listOf(15f, 20f, 25f)) ln(T(dd) + n * 5.5f, T(dd) + n * 12.5f, 0.6f)
        ln(T(12f) + n * 9.4f, T(31f) + n * 11f, 0.5f)
        ln(T(31f) + n * 4f, T(33f) + n * 13f, 0.7f)
        c(T(-3f), T(11f), 12.5f, 12f, "SH")
        c(h + n * -5f, T(5f) + n * -6f, 10.5f, 9.5f, if (W("glutes")) "W" else "SH")
        if ("spine" in f.cue) for (i in 0 until 8) o += Op.Glow(T(6f + i * 6) + n * (-10.5f + i * 0.3f), 1.8f)
        leg(h, j["knee"], j["ankle"], thigh, shin, j.toeA, false)
        val hx = j.hx; val fa = hx + face
        c(P(s, hx, -2f), j["neck"], 5f, 4.4f, "S")
        c(P(s, hx, -1f) + n * -2f, P(s, hx, 8f) + dir(fa, 3f), 3f, 2.2f, "S")
        val hc = j["head"]
        c(P(hc, fa, -1.5f), P(hc, fa, 1.5f), 10.2f, 10.2f, "S")
        c(P(P(hc, hx + 180, 4.5f), fa, 4f), P(P(hc, hx + 180, 7f), fa, 7.5f), 5.6f, 3.6f, "S")
        c(P(P(hc, hx, 0.5f), fa, 9.2f), P(P(hc, hx + 180, 2.5f), fa, 11.4f), 1.6f, 1.4f, "S")
        o += Op.Eye(P(P(hc, hx, 1.6f), fa, 7.5f), 1.1f)
        c(P(hc, fa, -1.5f), P(P(hc, fa, -2.5f), hx + 180, 3f), 2.2f, 1.8f, "SF")
        arm(s, j["el"], j["hand"], upper, fore, false)
        return o
    }

    private fun DrawScope.drawBody(ops: List<Op>) {
        for (op in ops) when (op) {
            is Op.Cap -> {
                val (base, hi) = styles[op.st] ?: styles.getValue("S")
                if (op.st == "W" || op.st == "WF") {
                    drawPath(cap(op.p, op.q, op.r1 + 4, op.r2 + 4), glowC, alpha = 0.13f)
                    drawPath(cap(op.p, op.q, op.r1 + 2, op.r2 + 2), glowC, alpha = 0.22f)
                }
                val shape = cap(op.p, op.q, op.r1, op.r2)
                drawPath(shape, base)
                if (op.st != "SOLE") drawPath(shape, lineC, style = Stroke(0.5f))
                val m = min(op.r1, op.r2); val hl = Offset(-0.28f * m, -0.38f * m)
                drawPath(cap(op.p + hl, op.q + hl, op.r1 * 0.55f, op.r2 * 0.55f), hi, alpha = 0.55f)
            }
            is Op.Line -> drawLine(detailC, op.p, op.q, strokeWidth = op.w, cap = StrokeCap.Round, alpha = 0.7f)
            is Op.Glow -> { drawCircle(cueC, op.r + 3, op.p, alpha = 0.25f); drawCircle(cueC, op.r, op.p, alpha = 0.85f) }
            is Op.Eye -> drawCircle(Color(0xFF3A3B42), op.r, op.p)
        }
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
            drawOval(Color.Black, Offset(cx - 44, 192f), Size(88f, 8f), alpha = 0.45f)
            f.gear.forEach { gear(it, j, false) }
            drawBody(body(f, j))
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
