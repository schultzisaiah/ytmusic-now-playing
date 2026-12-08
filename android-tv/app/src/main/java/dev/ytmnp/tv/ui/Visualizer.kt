package dev.ytmnp.tv.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import dev.ytmnp.tv.media.Spectrum
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * One frame clock for the whole screen (like the userscript's requestAnimationFrame
 * loop): reads the spectrum, then publishes the time. Everything per-frame reads
 * it inside draw/graphicsLayer blocks, so only drawing re-runs, never composition.
 */
@Composable
fun rememberTicker(spectrum: Spectrum): State<Long> = produceState(SystemClock.elapsedRealtime(), spectrum) {
    while (true) {
        withFrameMillis {
            spectrum.frame(spectrum.wanted)
            value = SystemClock.elapsedRealtime()
        }
    }
}

/** How many bars the userscript draws at this width: one per 16 CSS px, 40–128. */
fun barCount(widthPx: Float, density: Density): Int =
    ((widthPx / density.density * 2f) / 16f).roundToInt().coerceIn(40, 128)

/**
 * The bars visualizer: pill bars with round "dot" peaks that hold and then fall,
 * colored across five cover hues from bass to treble (eased toward a new cover's
 * hues at 4% a frame), fading out toward the top. No offscreen layer and a single
 * shared shader: both matter on a weak TV GPU.
 */
@Composable
fun BarsVisualizer(spectrum: Spectrum, stops: List<Color>, tick: State<Long>, modifier: Modifier) {
    val tex = remember { VizTexture() }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND } }
    var lines by remember { mutableStateOf(FloatArray(0)) }
    var points by remember { mutableStateOf(FloatArray(0)) }
    val pal = remember { Array(5) { floatArrayOf(0f, 0f, 0f) }.also { a -> stops.forEachIndexed { i, c -> a[i] = floatArrayOf(c.red, c.green, c.blue) } } }
    // No offscreen layer: on a weak TV GPU a full-width layer plus a mask cost more than
    // the bars. Each bar gets its own color (sampled across the five hues) and a vertical
    // gradient that does the CSS mask's job (opaque up to 35%, transparent at the top).
    Canvas(modifier) {
        tick.value
        val n = barCount(size.width, this)
        spectrum.wanted = n
        for (i in 0 until 5) {
            val t = stops[i]
            pal[i][0] += (t.red - pal[i][0]) * 0.04f
            pal[i][1] += (t.green - pal[i][1]) * 0.04f
            pal[i][2] += (t.blue - pal[i][2]) * 0.04f
        }
        if (spectrum.n != n) return@Canvas
        val slot = size.width / n
        val bw = max(1f * density, slot * 0.6f)
        val maxH = size.height * 0.86f
        val base = size.height - bw * 0.2f
        // One shader for every bar and dot: the five-hue sweep (left to right) masked by the
        // vertical fade (CSS mask: opaque up to 35% from the bottom, transparent at the top).
        // A shader per bar made the render thread rebuild 244 gradients every frame.
        // The five hues across the width (as the web version's canvas gradient) with the fade
        // built in, baked into a small texture and only rebuilt when the colors move (song
        // transitions): one texture lookup per pixel instead of two blended gradients.
        tex.brush(pal, size.width, size.height) // (re)bakes the texture and sizes its shader
        // All bars in one call and all peak dots in another: round-capped thick lines and
        // round points share the texture, instead of 244 separate shapes per frame.
        val bars = if (lines.size == n * 4) lines else FloatArray(n * 4).also { lines = it }
        val dots = if (points.size == n * 2) points else FloatArray(n * 2).also { points = it }
        var d = 0
        for (i in 0 until n) {
            val hh = max(spectrum.levels[i] * maxH, bw)
            val cx = i * slot + slot / 2
            bars[i * 4] = cx; bars[i * 4 + 1] = base - bw / 2
            bars[i * 4 + 2] = cx; bars[i * 4 + 3] = base - hh + bw / 2
            if (spectrum.peaks[i] >= 0.03f) {
                dots[d++] = cx; dots[d++] = base - max(spectrum.peaks[i] * maxH, bw) - bw * 0.95f
            }
        }
        drawIntoCanvas { cv ->
            paint.shader = tex.shader
            paint.strokeWidth = bw
            cv.nativeCanvas.drawLines(bars, 0, n * 4, paint)
            if (d > 0) cv.nativeCanvas.drawPoints(dots, 0, d, paint)
        }
    }
}

/** The visualizer's colors as a small texture: hues left to right, fading out toward the top. */
private class VizTexture {
    private var key = IntArray(15) { -1 }
    private var bmp: android.graphics.Bitmap? = null
    var shader: android.graphics.BitmapShader? = null
        private set
    private var brushSize = 0f to 0f
    private var brush: ShaderBrush? = null

    fun brush(pal: Array<FloatArray>, w: Float, h: Float): ShaderBrush {
        val k = IntArray(15) { (pal[it / 3][it % 3] * 255).roundToInt() }
        if (!k.contentEquals(key) || bmp == null) {
            key = k
            val tw = 256; val th = 64
            val b = bmp ?: android.graphics.Bitmap.createBitmap(tw, th, android.graphics.Bitmap.Config.ARGB_8888).also { bmp = it }
            b.eraseColor(0)
            val cv = android.graphics.Canvas(b)
            val p = android.graphics.Paint()
            p.shader = android.graphics.LinearGradient(0f, 0f, tw.toFloat(), 0f,
                IntArray(5) { i -> Color(pal[i][0], pal[i][1], pal[i][2], 0.92f).toArgb() }, floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
                android.graphics.Shader.TileMode.CLAMP)
            cv.drawRect(0f, 0f, tw.toFloat(), th.toFloat(), p)
            // mask-image: linear-gradient(to top, #000 35%, transparent)
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, th * 0.65f, 0, Color.Black.toArgb(), android.graphics.Shader.TileMode.CLAMP)
            p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            cv.drawRect(0f, 0f, tw.toFloat(), th.toFloat(), p)
            shader = android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
            brush = null
        }
        if (brush == null || brushSize != (w to h)) {
            val b = bmp!!
            shader!!.setLocalMatrix(android.graphics.Matrix().apply { setScale(w / b.width, h / b.height) })
            brush = ShaderBrush(shader!!)
            brushSize = w to h
        }
        return brush!!
    }
}
