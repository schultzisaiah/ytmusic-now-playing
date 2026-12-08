package dev.ytmnp.tv.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Colors from the cover. A straight port of the userscript's dynamic-color
 * section (paletteFrom / scheme / vizStops), so the TV and the web version
 * pick the same colors from the same cover.
 */
data class Scheme(
    val p: Color, val onP: Color, val pc: Color, val onPc: Color,
    val sc: Color, val onSc: Color,
    val t: Color, val tc: Color, val onTc: Color,
    val s: Color, val s1: Color, val s2: Color, val s3: Color,
    val onS: Color, val onSv: Color, val out: Color, val inv: Color, val onInv: Color,
    /** Visualizer stops, bass to treble. */
    val viz: List<Color>,
) {
    companion object {
        /** Neutral dark grey: shown only when there's no art at all (never a stray accent color). */
        val Default = fromPalette(Pal(emptyList(), listOf(floatArrayOf(120f, 120f, 120f))))
        fun fromBitmap(b: Bitmap?) = if (b == null) Default else fromPalette(paletteFrom(b))
    }
}

class Accent(val rgb: FloatArray, val share: Float)
class Pal(val accents: List<Accent>, val dominant: List<FloatArray>)

private fun rgb2hsl(r0: Float, g0: Float, b0: Float): FloatArray {
    val r = r0 / 255f; val g = g0 / 255f; val b = b0 / 255f
    val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val l = (mx + mn) / 2
    if (mx == mn) return floatArrayOf(0f, 0f, l)
    val d = mx - mn
    val s = if (l > 0.5f) d / (2 - mx - mn) else d / (mx + mn)
    val h = when (mx) {
        r -> (g - b) / d + (if (g < b) 6 else 0)
        g -> (b - r) / d + 2
        else -> (r - g) / d + 4
    }
    return floatArrayOf(h / 6, s, l)
}
private fun rgb2hsl(c: FloatArray) = rgb2hsl(c[0], c[1], c[2])

private fun hsl2rgb(h: Float, s: Float, l: Float): FloatArray {
    if (s == 0f) return floatArrayOf(l * 255, l * 255, l * 255)
    val q = if (l < 0.5f) l * (1 + s) else l + s - l * s
    val p = 2 * l - q
    fun f(t0: Float): Float {
        val t = ((t0 % 1) + 1) % 1
        return when {
            t < 1f / 6 -> p + (q - p) * 6 * t
            t < 1f / 2 -> q
            t < 2f / 3 -> p + (q - p) * (2f / 3 - t) * 6
            else -> p
        }
    }
    return floatArrayOf(f(h + 1f / 3) * 255, f(h) * 255, f(h - 1f / 3) * 255)
}

private fun col(c: FloatArray) = Color(c[0] / 255f, c[1] / 255f, c[2] / 255f)
private fun dist(a: FloatArray, b: FloatArray) = hypot(hypot(a[0] - b[0], a[1] - b[1]), a[2] - b[2])

/** Vivid hues per 15° slice ("accents") plus the most common colors ("dominant"), from a 64×64 copy. */
fun paletteFrom(src: Bitmap): Pal {
    val n = 64
    val bmp = Bitmap.createScaledBitmap(src.copy(Bitmap.Config.ARGB_8888, false), n, n, true)
    val px = IntArray(n * n).also { bmp.getPixels(it, 0, n, 0, 0, n, n) }
    val total = (n * n).toFloat()

    class Bucket { var n = 0; var r = 0f; var g = 0f; var b = 0f; var c = 0f }
    val buckets = HashMap<Int, Bucket>()
    val bins = Array(24) { Bucket() }
    for (p in px) {
        val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
        val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
        buckets.getOrPut(key) { Bucket() }.apply { this.n++; this.r += r; this.g += g; this.b += b }
        val (h, s, l) = rgb2hsl(r.toFloat(), g.toFloat(), b.toFloat()).let { Triple(it[0], it[1], it[2]) }
        val chroma = s * (1 - abs(2 * l - 1))
        if (chroma >= 0.16f && l >= 0.15f && l <= 0.9f) {
            bins[floor(h * 24).toInt() % 24].apply { this.n++; this.r += r; this.g += g; this.b += b; this.c += chroma }
        }
    }

    class Cand(val i: Int, val share: Float, val rgb: FloatArray, val score: Float)
    val cand = bins.mapIndexedNotNull { i, bn ->
        val share = bn.n / total
        if (bn.n == 0 || share < 0.004f) null
        else Cand(i, share, floatArrayOf(bn.r / bn.n, bn.g / bn.n, bn.b / bn.n), sqrt(share) * (0.35f + bn.c / bn.n))
    }.sortedByDescending { it.score }
    val accents = ArrayList<Cand>()
    for (o in cand) {
        if (accents.all { val d = abs(it.i - o.i); min(d, 24 - d) >= 2 }) accents += o
        if (accents.size == 5) break
    }

    val dom = buckets.values.map { o ->
        val rgb = floatArrayOf(o.r / o.n, o.g / o.n, o.b / o.n)
        val hsl = rgb2hsl(rgb)
        rgb to o.n * (0.2f + hsl[1] * 1.8f) * (if (hsl[2] < 0.1f || hsl[2] > 0.93f) 0.12f else 1f)
    }.sortedByDescending { it.second }
    val dominant = ArrayList<FloatArray>()
    for ((rgb, _) in dom) {
        if (dominant.all { dist(it, rgb) > 85 }) dominant += rgb
        if (dominant.size == 3) break
    }
    return Pal(accents.map { Accent(it.rgb, it.share) }, dominant.ifEmpty { listOf(floatArrayOf(139f, 123f, 255f)) })
}

/**
 * Visualizer colors, bass to treble: only colors actually in the cover. TV departure from
 * the web's vizStops, which invented a hue 60° away when a cover had one strong color,
 * pushed every color to ≥50% saturation and counted hues covering just 0.4% of the cover.
 *
 * Here: hues covering ≥2% of the cover, most prominent first, then the dominant colors
 * that have some color to them; lightness is only brought into a readable band
 * (45–72%); saturation is untouched. A single color becomes five shades of itself.
 */
private fun vizColors(pal: Pal): List<Color> {
    val real = pal.accents.filter { it.share >= 0.02f }.sortedByDescending { it.share }.map { it.rgb } +
        pal.dominant.filter { val hsl = rgb2hsl(it); hsl[1] >= 0.15f && hsl[2] in 0.12f..0.92f }
    val picked = ArrayList<FloatArray>()
    for (c in real) { if (picked.all { dist(it, c) > 60 }) picked += c; if (picked.size == 5) break }
    if (picked.isEmpty()) picked += pal.dominant.first()
    fun readable(c: FloatArray, l: Float? = null): Color {
        val hsl = rgb2hsl(c)
        return col(hsl2rgb(hsl[0], hsl[1], l ?: hsl[2].coerceIn(0.45f, 0.72f)))
    }
    return if (picked.size == 1) {
        val base = rgb2hsl(picked[0])[2].coerceIn(0.45f, 0.72f)
        listOf(-0.08f, -0.03f, 0.04f, -0.03f, -0.08f).map { readable(picked[0], (base + it).coerceIn(0.4f, 0.8f)) }
    } else {
        val cs = picked.map { readable(it) }
        List(5) { k -> cs[min(cs.size - 1, k * cs.size / 5)] }
    }
}

/** Dark-theme roles, following Material's tone mapping (primary T80, container T30, surfaces T6–T22…). */
fun fromPalette(pal: Pal): Scheme {
    // Like Material's source-color scoring: a vivid hue covering ≥1% beats a larger grey area.
    val strong = pal.accents.filter { it.share >= 0.01f }.map { it.rgb }
    val cols = if (strong.isNotEmpty()) strong + pal.dominant else pal.dominant

    val (h1, s1) = rgb2hsl(cols[0]).let { it[0] to it[1] }
    val chroma = if (s1 < 0.1f) s1 else s1.coerceIn(0.45f, 0.9f)
    var h3 = (h1 + 1f / 6) % 1
    var c3 = chroma
    for (c in cols.drop(1)) {
        val hsl = rgb2hsl(c)
        val dh = min(abs(hsl[0] - h1), 1 - abs(hsl[0] - h1))
        if (hsl[1] > 0.15f && dh > 0.07f) { h3 = hsl[0]; c3 = hsl[1].coerceIn(0.4f, 0.85f); break }
    }
    fun t(h: Float, c: Float, tone: Int) = col(hsl2rgb(h, c, tone / 100f))
    val n = chroma * 0.16f
    val nv = chroma * 0.22f

    val viz = vizColors(pal)
    return Scheme(
        p = t(h1, chroma, 80), onP = t(h1, chroma, 20), pc = t(h1, chroma * 0.8f, 30), onPc = t(h1, chroma, 90),
        sc = t(h1, chroma * 0.32f, 27), onSc = t(h1, chroma * 0.4f, 90),
        t = t(h3, c3, 80), tc = t(h3, c3 * 0.8f, 30), onTc = t(h3, c3, 90),
        s = t(h1, n, 6), s1 = t(h1, n, 12), s2 = t(h1, n, 17), s3 = t(h1, n, 22),
        onS = t(h1, n, 92), onSv = t(h1, nv, 78), out = t(h1, nv, 55), inv = t(h1, n, 90), onInv = t(h1, n, 20),
        viz = viz,
    )
}
