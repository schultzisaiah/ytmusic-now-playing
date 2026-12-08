package dev.ytmnp.tv.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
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
        // Solid bands of each cover color with short blends between them: a full-width
        // gradient passed through colors that aren't in the cover (red → blue via purple).
        val bandColors = ArrayList<Int>(); val bandPos = ArrayList<Float>()
        for (k in 0 until 5) {
            val c = Color(pal[k][0], pal[k][1], pal[k][2], 0.92f).toArgb()
            val start = k / 5f; val end = (k + 1) / 5f
            bandColors += c; bandPos += if (k == 0) 0f else start + 0.025f
            bandColors += c; bandPos += if (k == 4) 1f else end - 0.025f
        }
        val hues = android.graphics.LinearGradient(0f, 0f, size.width, 0f, bandColors.toIntArray(), bandPos.toFloatArray(),
            android.graphics.Shader.TileMode.CLAMP)
        val fade = android.graphics.LinearGradient(0f, 0f, 0f, size.height * 0.65f,
            Color.Transparent.toArgb(), Color.Black.toArgb(), android.graphics.Shader.TileMode.CLAMP)
        val brush = ShaderBrush(android.graphics.ComposeShader(hues, fade, android.graphics.PorterDuff.Mode.DST_IN))
        for (i in 0 until n) {
            val hh = max(spectrum.levels[i] * maxH, bw)
            val x = i * slot + (slot - bw) / 2
            drawRoundRect(brush, Offset(x, base - hh), Size(bw, hh), CornerRadius(bw / 2))
            if (spectrum.peaks[i] >= 0.03f) {
                val cy = base - max(spectrum.peaks[i] * maxH, bw) - bw * 0.95f
                drawCircle(brush, bw / 2, Offset(i * slot + slot / 2, cy))
            }
        }
    }
}
