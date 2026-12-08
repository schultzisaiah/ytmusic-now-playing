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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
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
 * hues at 4% a frame), fading out toward the top.
 */
@Composable
fun BarsVisualizer(spectrum: Spectrum, stops: List<Color>, tick: State<Long>, modifier: Modifier) {
    val pal = remember { Array(5) { floatArrayOf(0f, 0f, 0f) }.also { a -> stops.forEachIndexed { i, c -> a[i] = floatArrayOf(c.red, c.green, c.blue) } } }
    Canvas(modifier.graphicsLayer {
        alpha = 0.92f
        compositingStrategy = CompositingStrategy.Offscreen // for the fade-out mask
    }) {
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
        val grad = Brush.horizontalGradient(*Array(5) { k -> k / 4f to Color(pal[k][0], pal[k][1], pal[k][2]) })
        val slot = size.width / n
        val bw = max(1f * density, slot * 0.6f)
        val maxH = size.height * 0.86f
        val base = size.height - bw * 0.2f
        for (i in 0 until n) {
            val hh = max(spectrum.levels[i] * maxH, bw)
            val x = i * slot + (slot - bw) / 2
            drawRoundRect(grad, Offset(x, base - hh), Size(bw, hh), CornerRadius(bw / 2))
        }
        for (i in 0 until n) {
            if (spectrum.peaks[i] < 0.03f) continue
            val cx = i * slot + slot / 2
            val cy = base - max(spectrum.peaks[i] * maxH, bw) - bw * 0.95f
            drawCircle(grad, bw / 2, Offset(cx, cy))
        }
        // mask-image: linear-gradient(to top, #000 35%, transparent)
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.65f to Color.Black, 1f to Color.Black), blendMode = BlendMode.DstIn)
    }
}
