package dev.ytmnp.tv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.ytmnp.tv.media.Spectrum
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private const val TAU = (2 * PI).toFloat()

/**
 * Per-frame cover shape state, as in the userscript's updateShape(): the cookie turns
 * slowly while playing; on a song change it blooms into an 8-petal flower (sin²
 * envelope over 1.4 s) and makes a half turn over 1.7 s (quadratic in, quartic out);
 * on the beat its scallops get up to 40% shallower.
 */
class CoverMotion {
    var rot = 0f
    private var last = 0L
    var burstT0 = -1_000_000L
    var burstRot = 0f

    fun advance(nowMs: Long, playing: Boolean) {
        val dt = if (last == 0L) 0f else (nowMs - last).coerceIn(0, 100) / 1000f
        last = nowMs
        if (playing) rot += 0.0012f * 60f * dt
    }

    fun burst(nowMs: Long) {
        if (nowMs - burstT0 < 1700) return // already running
        burstT0 = nowMs
        burstRot = rot
    }

    fun path(size: Size, nowMs: Long, bass: Float): Path {
        val amp = 0.04f * (1 - 0.4f * ((bass - 0.5f) / 0.4f).coerceIn(0f, 1f))
        val bt = (nowMs - burstT0) / 1400f
        val burst = if (bt in 0f..1f) sin(PI.toFloat() * bt).pow(2) else 0f
        val sp = (nowMs - burstT0) / 1700f
        val spin = if (sp in 0f..1f) PI.toFloat() * spinEase(sp) else 0f
        val p = Path()
        for (i in 0 until 144) {
            val t = i / 144f * TAU
            val ts = t - spin
            var r = 1 - amp + amp * cos(12 * (ts + rot))
            if (burst > 0f) {
                val f = 0.8f + 0.12f * cos(8 * (ts - burstRot))
                r += (f - r) * burst * 0.85f
            }
            val x = size.width * (0.5f + 0.5f * r * cos(t))
            val y = size.height * (0.5f + 0.5f * r * sin(t))
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    private fun spinEase(x: Float) = if (x < 1f / 3) 4.5f * x * x else 1 - 0.5f * (1 - (x - 1f / 3) * 1.5f).pow(4)
}

/** A CSS blur's standard deviation as a RenderEffect radius (Skia: σ = 0.577·r + 0.5). */
private fun sigma(d: Dp): Dp = ((d.value - 0.5f) / 0.57735f).coerceAtLeast(0f).dp

@Composable
fun Cover(
    art: ImageBitmap?,
    trackId: String,
    artKey: Any?,
    playing: Boolean,
    c: Scheme,
    tick: State<Long>,
    spectrum: Spectrum,
    modifier: Modifier = Modifier,
) {
    val motion = remember { CoverMotion() }
    val pop = remember { Animatable(1f) }
    val firstTrack = remember { booleanArrayOf(true) }
    val firstArt = remember { booleanArrayOf(true) }

    LaunchedEffect(trackId) {
        if (firstTrack[0]) { firstTrack[0] = false; return@LaunchedEffect }
        motion.burst(tick.value)
    }
    // .np-art.np-swap .np-shadow: ytmnp-pop .9s spring (scale .86 → 1)
    LaunchedEffect(artKey) {
        if (firstArt[0]) { firstArt[0] = false; return@LaunchedEffect }
        pop.snapTo(0.86f)
        pop.animateTo(1f, tween(900, easing = Ease.Spring))
    }
    // .np-paused .np-frame: saturate(.55) brightness(.78), .8s ease
    val dim by animateFloatAsState(if (playing) 0f else 1f, tween(800, easing = Ease.Css), label = "dim")
    val filter = remember(dim) {
        ColorFilter.colorMatrix(ColorMatrix().apply {
            setToSaturation(1f - 0.45f * dim)
            val b = 1f - 0.22f * dim
            val m = values
            for (row in 0..2) for (col in 0..3) m[row * 5 + col] *= b
        })
    }

    Box(modifier.graphicsLayer {
        // The cover's size pulses on the kick, separately from the scallops.
        motion.advance(tick.value, playing)
        val kick = max(0f, (spectrum.bass - 0.55f) / 0.45f)
        val k = 1f + kick * kick * 0.04f
        scaleX = k; scaleY = k
    }) {
        // .np-glow: inset 6%, circle, primary, blur(80px), opacity .38
        Box(Modifier.matchParentSize().insetFraction(0.06f)
            .blur(sigma(40.dp), BlurredEdgeTreatment.Unbounded)
            .background(c.p.copy(alpha = 0.38f), CircleShape))

        Box(Modifier.matchParentSize().graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
            // .np-shadow: drop-shadow(0 34px 50px rgba(0,0,0,.55)) following the cut-out
            Canvas(Modifier.matchParentSize().blur(sigma(25.px), BlurredEdgeTreatment.Unbounded)) {
                val path = motion.path(size, tick.value, spectrum.bass)
                translate(0f, 34.px.toPx()) { drawPath(path, Color.Black.copy(alpha = 0.55f)) }
            }
            // .np-frame: the art, clipped to the live shape
            Box(Modifier.matchParentSize()
                .graphicsLayer {
                    val now = tick.value
                    val bass = spectrum.bass
                    shape = object : Shape {
                        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
                            Outline.Generic(motion.path(size, now, bass))
                    }
                    clip = true
                }
                .background(c.s2)) {
                Crossfade(art, animationSpec = tween(1000), label = "art") { bmp ->
                    if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = filter)
                }
            }
        }
    }
}

/** CSS `inset: f%`: shrink to (1 − 2f) of the parent and centre. */
private fun Modifier.insetFraction(f: Float): Modifier = layout { measurable, constraints ->
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val iw = (w * f).toInt()
    val ih = (h * f).toInt()
    val p = measurable.measure(Constraints.fixed(w - 2 * iw, h - 2 * ih))
    layout(w, h) { p.place(iw, ih) }
}
