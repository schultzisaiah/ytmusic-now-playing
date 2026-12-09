package dev.ytmnp.tv.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.graphics.shapes.toPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The cover, pre-blurred for the background. CSS blurs the full-size image by 90 px;
 * here a 48 px copy is box-blurred three times (≈ the same Gaussian once it's
 * stretched across the screen) and drawn with bilinear filtering. Far cheaper than
 * a live blur at 4K, and visually the same.
 */
/**
 * A smooth blur of [src] at [n]×[n]: three box-blur passes per axis (≈ a Gaussian with
 * σ ≈ radius), so it stays smooth when the GPU stretches it to full size.
 */
fun softBlur(src: Bitmap, n: Int, radius: Int): Bitmap {
    val small = Bitmap.createScaledBitmap(src.copy(Bitmap.Config.ARGB_8888, false), n, n, true)
    val px = IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
    val r = FloatArray(n * n) { ((px[it] shr 16) and 255).toFloat() }
    val g = FloatArray(n * n) { ((px[it] shr 8) and 255).toFloat() }
    val b = FloatArray(n * n) { (px[it] and 255).toFloat() }
    repeat(3) { for (ch in arrayOf(r, g, b)) { boxBlur(ch, n, radius, true); boxBlur(ch, n, radius, false) } }
    for (i in px.indices) px[i] = (255 shl 24) or (r[i].roundToInt().coerceIn(0, 255) shl 16) or
        (g[i].roundToInt().coerceIn(0, 255) shl 8) or b[i].roundToInt().coerceIn(0, 255)
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
}

fun blurredBackdrop(src: Bitmap, tint: Color): ImageBitmap {
    val n = 48
    val small = Bitmap.createScaledBitmap(src.copy(Bitmap.Config.ARGB_8888, false), n, n, true)
    val px = IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
    val r = FloatArray(n * n) { ((px[it] shr 16) and 255).toFloat() }
    val g = FloatArray(n * n) { ((px[it] shr 8) and 255).toFloat() }
    val b = FloatArray(n * n) { (px[it] and 255).toFloat() }
    repeat(3) { for (ch in arrayOf(r, g, b)) { boxBlur(ch, n, 2, true); boxBlur(ch, n, 2, false) } }
    // Bake the CSS filter (saturate(1.4) brightness(.55)) and the 50% tint into the pixels,
    // so the GPU samples a plain texture instead of running a color matrix over the screen.
    val m = FloatArray(20).also { backdropMatrix(tint).values.copyInto(it) }
    for (i in px.indices) {
        val ri = r[i]; val gi = g[i]; val bi = b[i]
        r[i] = m[0] * ri + m[1] * gi + m[2] * bi + m[4]
        g[i] = m[5] * ri + m[6] * gi + m[7] * bi + m[9]
        b[i] = m[10] * ri + m[11] * gi + m[12] * bi + m[14]
    }
    for (i in px.indices) px[i] = (255 shl 24) or (r[i].roundToInt().coerceIn(0, 255) shl 16) or
        (g[i].roundToInt().coerceIn(0, 255) shl 8) or b[i].roundToInt().coerceIn(0, 255)
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun boxBlur(c: FloatArray, n: Int, r: Int, horizontal: Boolean) {
    val out = FloatArray(c.size)
    for (line in 0 until n) for (i in 0 until n) {
        var s = 0f
        for (d in -r..r) {
            val j = (i + d).coerceIn(0, n - 1) // clamp edges, like an oversized blurred image
            s += if (horizontal) c[line * n + j] else c[j * n + line]
        }
        if (horizontal) out[line * n + i] = s / (2 * r + 1) else out[i * n + line] = s / (2 * r + 1)
    }
    out.copyInto(c)
}

/**
 * saturate(1.4) brightness(.55), then the 50% surface tint on top (.np-tint), as one
 * color matrix: out = .5·filtered + .5·tint. Applied to the backdrop's pixels once.
 */
private fun backdropMatrix(tint: Color): ColorMatrix = ColorMatrix().apply {
    setToSaturation(1.4f)
    val m = this.values
    for (row in 0..2) {
        for (col in 0..3) m[row * 5 + col] *= 0.55f * 0.5f
        m[row * 5 + 4] += 0.5f * 255f * when (row) { 0 -> tint.red; 1 -> tint.green; else -> tint.blue }
    }
}

/**
 * The whole background as one image, built once per cover off the main thread: the
 * tinted blurred cover and the bottom shade, at half resolution (it's all soft),
 * covering the web's oversized -12% inset so it can drift.
 *
 * On the Streamer's GPU each full-screen blended layer cost ~7 fps, so the background
 * is a single opaque quad. The spinning Material shapes are drawn separately on top
 * ([SpinningShapes]). TV departure from the web: the shade drifts with the cover
 * (slowly, 60 s per swing).
 */
fun bakeBackground(backdrop: ImageBitmap, screenW: Int, screenH: Int): ImageBitmap {
    val k = 0.5f
    val bw = (screenW * 1.24f * k).roundToInt().coerceAtLeast(1)
    val bh = (screenH * 1.24f * k).roundToInt().coerceAtLeast(1)
    val bmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    // The blurred, tinted cover, cropped like object-fit: cover.
    val side = max(bw, bh).toFloat()
    cv.drawBitmap(backdrop.asAndroidBitmap(), null,
        android.graphics.RectF((bw - side) / 2, (bh - side) / 2, (bw + side) / 2, (bh + side) / 2), paint)
    // The screen's area inside the oversized image.
    val oy = screenH * 0.12f * k
    val sh = screenH * k
    // .np-shade: black .45 at the screen's bottom edge, fading out by 40% (and below it, solid)
    paint.shader = android.graphics.LinearGradient(0f, oy + sh * 0.6f, 0f, oy + sh,
        Color.Transparent.toArgb(), Color.Black.copy(alpha = 0.45f).toArgb(), android.graphics.Shader.TileMode.CLAMP)
    cv.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)
    paint.shader = null
    return bmp.asImageBitmap()
}

/**
 * The background (one baked image per cover, see [bakeBackground]), drifting like the
 * web's `.np-bg` (scale/rotate/translate over 60 s, alternating). A new cover sweeps
 * outward from [origin] (the album art's centre) in a widening circle with a soft edge.
 */
@Composable
fun Background(backdrop: ImageBitmap?, popKey: Int, c: Scheme, origin: Offset) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Bake off the main thread whenever the cover (or the screen size) changes.
    val baked by produceState<ImageBitmap?>(null, backdrop, size) {
        if (backdrop == null || size == IntSize.Zero) { value = null; return@produceState }
        value = withContext(Dispatchers.Default) { bakeBackground(backdrop, size.width, size.height) }
    }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    val sweep = remember { Animatable(1.35f) }
    var sweeping by remember { mutableStateOf(true) }
    val pop by rememberUpdatedState(popKey)
    val lastPop = remember { intArrayOf(popKey) }
    LaunchedEffect(baked) {
        val b = baked ?: return@LaunchedEffect
        if (b === shown) return@LaunchedEffect
        if (shown == null) { shown = b; lastPop[0] = pop; return@LaunchedEffect }
        previous = shown
        shown = b
        // A new cover sweeps out from the art; refining the same song's cover crossfades.
        sweeping = pop != lastPop[0]
        lastPop[0] = pop
        sweep.snapTo(0f)
        if (sweeping) sweep.animateTo(1.35f, tween(2200, easing = Ease.Reveal))
        else sweep.animateTo(1.35f, tween(900, easing = Ease.Css))
        previous = null
    }

    val drift = rememberInfiniteTransition(label = "bgDrift")
    val t by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = Ease.CssInOut), RepeatMode.Reverse), label = "t")

    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            if (!Perf.on(Perf.MOTION)) return@graphicsLayer
            // keyframes 0% → 50% → 100%: scale 1 → 1.15 → 1.06, rotate 0 → 4° → −3°, translate 0 → (−2%,1%) → (2%,−1%)
            val (s, r, tx, ty) = if (t < 0.5f) {
                val k = t / 0.5f
                listOf(1f + 0.15f * k, 4f * k, -0.02f * k, 0.01f * k)
            } else {
                val k = (t - 0.5f) / 0.5f
                listOf(1.15f - 0.09f * k, 4f - 7f * k, -0.02f + 0.04f * k, 0.01f - 0.02f * k)
            }
            scaleX = s; scaleY = s; rotationZ = r
            translationX = tx * size.width * 1.24f; translationY = ty * size.height * 1.24f
        }) {
            val img = shown
            if (img == null) { drawRect(c.s); return@Canvas }
            val prev = previous
            if (prev == null) drawBaked(img)
            else if (sweeping) { drawBaked(prev); drawSweep(img, origin, sweep.value) }
            else { drawBaked(prev); drawBaked(img, alpha = (sweep.value / 1.35f).coerceIn(0f, 1f)) }
        }
        if (Perf.on(Perf.MOTION)) SpinningShapes(c)
    }
}

/**
 * .np-deco: two slowly spinning Material 3 Expressive shapes, an 8-leaf Clover in the
 * primary container color (95vh, 150 s per turn) and Sunny in the tertiary
 * container color (200 s per turn the other way). Placement follows the layout, as on
 * the web: wider than 3:2 (widescreen, and 16:10) puts the Clover bottom-right and a smaller Sunny
 * top-left, around the clock; up to 3:2 they sit bottom-left and top-right. The web version draws the
 * same outlines (exported from these, see [decoOutlines]).
 *
 * Cheap on a weak TV GPU: each shape is baked once as a white half-resolution mask only
 * as big as itself, then drawn tinted with the current colors (so color transitions cost
 * nothing) and rotated as a textured quad.
 */
@Composable
private fun SpinningShapes(c: Scheme) {
    val spin = rememberInfiniteTransition(label = "deco")
    val a by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(150_000, easing = androidx.compose.animation.core.LinearEasing)), label = "a")
    val b by spin.animateFloat(360f, 0f, infiniteRepeatable(tween(200_000, easing = androidx.compose.animation.core.LinearEasing)), label = "b")
    val masks = remember { HashMap<Pair<Int, Int>, ImageBitmap>() } // (shape, side px) → mask
    val halos = remember { HashMap<Pair<Int, Int>, ImageBitmap>() } // (shape, side px) → halo with the shape cut out
    Canvas(Modifier.fillMaxSize()) {
        val vh = size.height / 100f
        fun shape(which: Int, side: Float, topLeft: Offset, deg: Float, color: Color) {
            val px = (side / 2).roundToInt().coerceAtLeast(8) // half resolution: soft shapes at 32–42% alpha
            val mask = masks.getOrPut(which to px) { shapeMask(decoOutlines()[which], px) }
            val halo = halos.getOrPut(which to px) { haloMask(decoOutlines()[which], px) }
            rotate(deg, pivot = Offset(topLeft.x + side / 2, topLeft.y + side / 2)) {
                // The web's halo (.np-deco radialGradient), under the shape's own opacity: outside the shape only.
                val hs = side * HALO_R * 2; val ho = (hs - side) / 2
                drawImage(halo, dstOffset = IntOffset((topLeft.x - ho).roundToInt(), (topLeft.y - ho).roundToInt()),
                    dstSize = IntSize(hs.roundToInt(), hs.roundToInt()), alpha = color.alpha, filterQuality = FilterQuality.Low)
                drawImage(mask, dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                    dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                    colorFilter = ColorFilter.tint(color, BlendMode.SrcIn), filterQuality = FilterQuality.Low)
            }
        }
        val w = size.width; val h = size.height
        if (w / h > 1.5f) {
            // Widescreen (cover left, text right): the Clover balances the cover from the
            // bottom-right; a smaller Sunny frames the clock top-left, clear of the cover.
            shape(0, 95 * vh, Offset(w + 30 * vh - 95 * vh, h + 42 * vh - 95 * vh), a, c.pc.copy(alpha = 0.42f))
            shape(1, 44 * vh, Offset(-12 * vh, -17 * vh), b, c.tc.copy(alpha = 0.32f))
        } else {
            // Up to 3:2 (iPad-shaped, stacked player): the web's original corners.
            // .np-deco.a: 95vh, left −30vh, bottom −42vh, pc @ .42 (8-leaf Clover)
            shape(0, 95 * vh, Offset(-30 * vh, h + 42 * vh - 95 * vh), a, c.pc.copy(alpha = 0.42f))
            // .np-deco.b: 62vh, right −16vh, top −24vh, tc @ .32 (Sunny)
            shape(1, 62 * vh, Offset(w + 16 * vh - 62 * vh, -24 * vh), b, c.tc.copy(alpha = 0.32f))
        }
    }
}


/**
 * The decoration outlines as points in a unit square, from Compose's official
 * MaterialShapes (Clover8Leaf, Sunny): sampled evenly along each outline and fitted
 * to the square, centred. The userscript embeds the same points.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
fun decoOutlines(): List<FloatArray> = outlines ?: listOf(
    androidx.compose.material3.MaterialShapes.Clover8Leaf,
    androidx.compose.material3.MaterialShapes.Sunny,
).map { outlinePoints(it, 240) }.also { outlines = it }
private var outlines: List<FloatArray>? = null

private fun outlinePoints(poly: androidx.graphics.shapes.RoundedPolygon, n: Int): FloatArray {
    val path = poly.toPath(android.graphics.Path())
    val bounds = android.graphics.RectF().also { path.computeBounds(it, true) }
    val scale = 1f / max(bounds.width(), bounds.height())
    val ox = (1f - bounds.width() * scale) / 2 - bounds.left * scale
    val oy = (1f - bounds.height() * scale) / 2 - bounds.top * scale
    val pm = android.graphics.PathMeasure(path, true)
    val out = FloatArray(n * 2); val pos = FloatArray(2)
    for (i in 0 until n) {
        pm.getPosTan(pm.length * i / n, pos, null)
        out[i * 2] = pos[0] * scale + ox; out[i * 2 + 1] = pos[1] * scale + oy
    }
    return out
}

/** A white mask of [px]×[px] filled with a unit-square outline. */
/** The halo's radius as a fraction of the shape's side (the web's circle r=66 in a 0–100 box). */
private const val HALO_R = 0.66f

/**
 * The web's halo behind each shape (a soft dark radialGradient: .5 out to 62% of its radius, .225 at 80%, 0 at the
 * edge), so a shape still reads when its color is close to the background's (a grey cover). On the web the shape's
 * opacity applies to shape and halo together, so the halo never darkens the shape itself; here it's baked with the
 * shape cut out, drawn rotated with the shape at the shape's alpha. Round, so the spin doesn't show.
 */
private fun haloMask(points: FloatArray, px: Int): ImageBitmap {
    val hs = (px * HALO_R * 2).roundToInt(); val o = (hs - px) / 2f
    val bmp = android.graphics.Bitmap.createBitmap(hs, hs, android.graphics.Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    val black = { a: Float -> android.graphics.Color.argb((a * 255).roundToInt(), 0, 0, 0) }
    cv.drawCircle(hs / 2f, hs / 2f, hs / 2f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(hs / 2f, hs / 2f, hs / 2f,
            intArrayOf(black(.5f), black(.5f), black(.225f), black(0f)), floatArrayOf(0f, .62f, .8f, 1f),
            android.graphics.Shader.TileMode.CLAMP)
    })
    val path = android.graphics.Path()
    for (i in 0 until points.size / 2) {
        val x = o + points[i * 2] * px; val y = o + points[i * 2 + 1] * px
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    cv.drawPath(path, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
    })
    return bmp.asImageBitmap()
}

private fun shapeMask(points: FloatArray, px: Int): ImageBitmap {
    val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    val path = android.graphics.Path()
    for (i in 0 until points.size / 2) {
        val x = points[i * 2] * px; val y = points[i * 2 + 1] * px
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    android.graphics.Canvas(bmp).drawPath(path, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    return bmp.asImageBitmap()
}

/** The baked background over the screen plus the 12% inset on every side. */
private fun DrawScope.drawBaked(img: ImageBitmap, alpha: Float = 1f) {
    val w = size.width * 1.24f
    val h = size.height * 1.24f
    drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
        dstOffset = IntOffset((-(w - size.width) / 2).roundToInt(), (-(h - size.height) / 2).roundToInt()),
        dstSize = IntSize(w.roundToInt(), h.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Low)
}

/**
 * mask: radial-gradient(circle farthest-corner at origin, #000 (sweep − 30%), transparent sweep).
 * Uses a layer, but only for the 2.2 s of the sweep.
 */
private fun DrawScope.drawSweep(img: ImageBitmap, origin: Offset, sweep: Float) {
    val far = listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))
        .maxOf { hypot(it.x - origin.x, it.y - origin.y) } * 1.24f
    val outer = (sweep * far).coerceAtLeast(1f)
    val inner = ((sweep - 0.3f) * far).coerceAtLeast(0f)
    val pad = Offset(size.width * 0.12f, size.height * 0.12f)
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(-pad.x, -pad.y, size.width + pad.x, size.height + pad.y), androidx.compose.ui.graphics.Paint())
    drawBaked(img)
    drawRect(Brush.radialGradient(0f to Color.Black, inner / outer to Color.Black, 1f to Color.Transparent,
        center = origin, radius = outer), blendMode = BlendMode.DstIn)
    drawContext.canvas.restore()
}

