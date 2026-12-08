package dev.ytmnp.tv.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The userscript's easings, so motion matches the web version exactly. */
object Ease {
    /** CSS `--spring`: a quick spring with a ~10% overshoot. */
    val Spring = cssLinear("0,0.009,0.035 2.1%,0.141 4.4%,0.723 12.9%,0.938 16.7%,1.017 19.4%,1.067,1.099 24.3%,1.108 26%,1.104,1.086 30.3%,1.004 38.7%,0.987 42.1%,0.983 45%,0.989 50.8%,1.001 61.8%,1.004 69.2%,1")
    /** CSS `--spring-soft`: a gentle spring with a ~3% overshoot. */
    val SpringSoft = cssLinear("0,0.034 1.9%,0.136 4%,0.494 9.9%,0.792 16.3%,0.906 20.3%,0.981 25.1%,1.02 30.6%,1.03 35.4%,1.025 42%,1.005 58%,1")
    /** cubic-bezier(.4,0,1,1): exits. */
    val Exit = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    /** CSS `ease`. */
    val Css = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
    val CssInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    /** The background reveal: cubic-bezier(.35,.55,.3,1). */
    val Reveal = CubicBezierEasing(0.35f, 0.55f, 0.3f, 1f)
}

/** CSS `linear()` easing: points with optional percentages, the gaps spread evenly (per the spec). */
fun cssLinear(spec: String): Easing {
    val ys = ArrayList<Float>()
    val xs = ArrayList<Float?>()
    for (part in spec.split(',')) {
        val bits = part.trim().split(' ')
        ys += bits[0].toFloat()
        xs += bits.getOrNull(1)?.removeSuffix("%")?.toFloat()?.div(100f)
    }
    if (xs[0] == null) xs[0] = 0f
    if (xs.last() == null) xs[xs.lastIndex] = 1f
    var i = 1
    while (i < xs.size) {
        if (xs[i] == null) {
            val a = i - 1
            var b = i
            while (xs[b] == null) b++
            for (k in i until b) xs[k] = xs[a]!! + (xs[b]!! - xs[a]!!) * (k - a) / (b - a)
            i = b
        }
        i++
    }
    val x = FloatArray(xs.size) { xs[it]!! }
    val y = ys.toFloatArray()
    return Easing { t ->
        when {
            t <= 0f -> y[0]
            t >= 1f -> y.last()
            else -> {
                var k = 1
                while (k < x.size - 1 && x[k] < t) k++
                val span = x[k] - x[k - 1]
                if (span <= 0f) y[k] else y[k - 1] + (y[k] - y[k - 1]) * (t - x[k - 1]) / span
            }
        }
    }
}

/**
 * The web version is designed in CSS px on a 1920-wide screen; a 1080p TV is 960 dp
 * wide, so 1 CSS px = 0.5 dp keeps every proportion identical.
 */
val Number.px: Dp get() = (toFloat() * 0.5f).dp
val Number.pxSp: TextUnit get() = (toFloat() * 0.5f).sp

/**
 * A CSS `filter: blur(σ)` on a graphics layer, scaled by [amount] (0 = off). Skia's
 * blur radius maps to σ = 0.577·r + 0.5, so this converts back. Off when tiny, so
 * settled layers cost nothing.
 */
fun androidx.compose.ui.graphics.GraphicsLayerScope.cssBlur(sigma: Dp, amount: Float) {
    val s = if (Perf.on(Perf.BLUR)) sigma.toPx() * amount.coerceIn(0f, 1f) else 0f
    renderEffect = if (s < 0.6f) null else {
        val r = (s - 0.5f) / 0.57735f
        androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
    }
}
