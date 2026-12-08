package dev.ytmnp.tv.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The cover, pre-blurred for the background. CSS blurs the full-size image by 90 px;
 * here a 48 px copy is box-blurred three times (≈ the same Gaussian once it's
 * stretched across the screen) and drawn with bilinear filtering. Far cheaper than
 * a live blur at 4K, and visually the same.
 */
fun blurredBackdrop(src: Bitmap): ImageBitmap {
    val n = 48
    val small = Bitmap.createScaledBitmap(src.copy(Bitmap.Config.ARGB_8888, false), n, n, true)
    val px = IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
    val r = FloatArray(n * n) { ((px[it] shr 16) and 255).toFloat() }
    val g = FloatArray(n * n) { ((px[it] shr 8) and 255).toFloat() }
    val b = FloatArray(n * n) { (px[it] and 255).toFloat() }
    repeat(3) { for (ch in arrayOf(r, g, b)) { boxBlur(ch, n, 2, true); boxBlur(ch, n, 2, false) } }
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

/** saturate(1.4) brightness(.55), as in the CSS filter. */
private val BackdropFilter = ColorFilter.colorMatrix(ColorMatrix().apply {
    setToSaturation(1.4f)
    val m = this.values
    for (row in 0..2) for (col in 0..3) m[row * 5 + col] *= 0.55f
})

/**
 * Blurred cover + tint + two slowly spinning Material shapes + bottom shade.
 * A new cover sweeps outward from [origin] (the album art's centre) in a widening
 * circle with a soft edge, like the web version's masked reveal.
 */
@Composable
fun Background(backdrop: ImageBitmap?, c: Scheme, origin: Offset) {
    var shown by remember { mutableStateOf(backdrop) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    val sweep = remember { Animatable(1.35f) }
    LaunchedEffect(backdrop) {
        if (backdrop === shown) return@LaunchedEffect
        if (shown == null) { shown = backdrop; return@LaunchedEffect }
        previous = shown
        shown = backdrop
        sweep.snapTo(0f)
        sweep.animateTo(1.35f, tween(2200, easing = Ease.Reveal))
        previous = null
    }

    // .np-bg: inset -12%, drifting (scale/rotate/translate) over 60 s, alternating.
    val drift = rememberInfiniteTransition(label = "bgDrift")
    val t by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = Ease.CssInOut), RepeatMode.Reverse), label = "t")
    // Spinning decorations: 150 s and 200 s per turn.
    val spin = rememberInfiniteTransition(label = "deco")
    val a by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(150_000, easing = LinearEasing)), label = "a")
    val b by spin.animateFloat(360f, 0f, infiniteRepeatable(tween(200_000, easing = LinearEasing)), label = "b")

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().graphicsLayer {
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
            shown?.let { img ->
                previous?.let { drawBackdrop(it) }
                if (previous == null) drawBackdrop(img)
                else drawSweep(img, origin, sweep.value)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(c.s.copy(alpha = 0.5f)) // .np-tint
            val vh = size.height / 100f
            // .np-deco.a: 95vh, left −30vh, bottom −42vh, pc @ .42, 9 lobes
            drawBlob(9, 0.07f, Offset(-30 * vh, size.height + 42 * vh - 95 * vh), 95 * vh, a, c.pc.copy(alpha = 0.42f))
            // .np-deco.b: 62vh, right −16vh, top −24vh, tc @ .32, 4 lobes
            drawBlob(4, 0.16f, Offset(size.width + 16 * vh - 62 * vh, -24 * vh), 62 * vh, b, c.tc.copy(alpha = 0.32f))
            // .np-shade: black .45 at the bottom fading out by 40%
            drawRect(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f)))
        }
    }
}

/** The blurred cover filling an area 24% larger than the screen (inset −12%), cropped like object-fit: cover. */
private fun DrawScope.drawBackdrop(img: ImageBitmap) {
    val w = size.width * 1.24f
    val h = size.height * 1.24f
    val side = max(w, h)
    drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
        dstOffset = IntOffset((-(side - size.width) / 2).roundToInt(), (-(side - size.height) / 2).roundToInt()),
        dstSize = IntSize(side.roundToInt(), side.roundToInt()),
        colorFilter = BackdropFilter, filterQuality = FilterQuality.High)
}

/** mask: radial-gradient(circle farthest-corner at origin, #000 (sweep − 30%), transparent sweep). */
private fun DrawScope.drawSweep(img: ImageBitmap, origin: Offset, sweep: Float) {
    val far = listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))
        .maxOf { hypot(it.x - origin.x, it.y - origin.y) } * 1.24f
    val outer = (sweep * far).coerceAtLeast(1f)
    val inner = ((sweep - 0.3f) * far).coerceAtLeast(0f)
    val pad = Offset(size.width * 0.12f, size.height * 0.12f)
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(-pad.x, -pad.y, size.width + pad.x, size.height + pad.y), androidx.compose.ui.graphics.Paint())
    drawBackdrop(img)
    drawRect(Brush.radialGradient(0f to Color.Black, inner / outer to Color.Black, 1f to Color.Transparent,
        center = origin, radius = outer), blendMode = BlendMode.DstIn)
    drawContext.canvas.restore()
}

/** The userscript's polar blob: r = 1 − amp + amp·cos(lobes·θ). */
fun blobPath(lobes: Int, amp: Float, topLeft: Offset, side: Float, steps: Int = 200): Path {
    val p = Path()
    for (i in 0 until steps) {
        val t = i.toFloat() / steps * 2 * PI.toFloat()
        val r = 1 - amp + amp * cos(lobes * t)
        val x = topLeft.x + side * (0.5f + 0.5f * r * cos(t))
        val y = topLeft.y + side * (0.5f + 0.5f * r * sin(t))
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

private fun DrawScope.drawBlob(lobes: Int, amp: Float, topLeft: Offset, side: Float, deg: Float, color: Color) {
    rotate(deg, pivot = Offset(topLeft.x + side / 2, topLeft.y + side / 2)) {
        drawPath(blobPath(lobes, amp, topLeft, side), color)
    }
}
