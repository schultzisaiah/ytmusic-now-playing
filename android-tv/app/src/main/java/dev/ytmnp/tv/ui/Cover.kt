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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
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
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
        // 96 points: smooth at TV size, and the outline is rebuilt every frame (cheaper to tessellate than 144).
        for (i in 0 until 96) {
            val t = i / 96f * TAU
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

    /** True during a song change's bloom and half turn, when the outline isn't a plain cookie. */
    fun morphing(nowMs: Long) = (nowMs - burstT0) in 0..1700

    /** The cookie's scallop depth for this bass level (at most 40% shallower on the beat). */
    fun amp(bass: Float) = 0.04f * (1 - 0.4f * ((bass - 0.5f) / 0.4f).coerceIn(0f, 1f))

    /**
     * Steady state, the outline is a fixed cookie turned by −rot: a pre-rendered alpha mask
     * (one per quantized scallop depth) rotated in texture space, instead of tessellating a
     * new anti-aliased path every frame.
     */
    private val masks = HashMap<Int, android.graphics.Bitmap>()
    fun mask(bass: Float): android.graphics.Bitmap {
        val level = (((0.04f - amp(bass)) / 0.016f) * 7).roundToInt().coerceIn(0, 7)
        return masks.getOrPut(level) {
            val a = 0.04f - level / 7f * 0.016f
            val n = 512
            val bmp = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ALPHA_8)
            val p = android.graphics.Path()
            for (i in 0 until 360) {
                val t = i / 360f * TAU
                val r = 1 - a + a * cos(12 * t)
                val x = n * (0.5f + 0.5f * r * cos(t)); val y = n * (0.5f + 0.5f * r * sin(t))
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            android.graphics.Canvas(bmp).drawPath(p, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG))
            bmp
        }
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

    // .np-frame img: the art crossfades over 1 s when it changes.
    var current by remember { mutableStateOf(art) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(art) {
        if (art === current) return@LaunchedEffect
        previous = current
        current = art
        fade.snapTo(0f)
        fade.animateTo(1f, tween(1000, easing = Ease.Css))
        previous = null
    }
    val brushes = remember { HashMap<Pair<ImageBitmap, Size>, ShaderBrush>() }
    val artShaders = remember { HashMap<Pair<ImageBitmap, Size>, android.graphics.Shader>() }
    val maskPaint = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val nativeFilter = remember(dim) { if (dim <= 0.001f) null else (filter.asAndroidColorFilter()) }
    // The glow and shadow gradients only change with the colors (and size), not per frame.
    val glows = remember { HashMap<Long, Brush>() }

    // One canvas for glow, shadow and art. On a weak TV GPU the live blurs and the
    // per-frame path clip were the most expensive things on screen, so:
    //  - the glow and drop shadow are radial gradients shaped like a Gaussian-blurred disc
    //    (the cookie is nearly round, so its blurred shadow is too);
    //  - the art is a texture filling the animated cookie path, instead of a clip.
    Canvas(modifier.graphicsLayer {
        // The cover's size pulses on the kick, separately from the scallops. Up to 8% here,
        // twice the web's 4%: the TV is watched from across the room (owner's call).
        motion.advance(tick.value, playing)
        val kick = max(0f, (spectrum.bass - 0.55f) / 0.45f)
        val k = 1f + kick * kick * 0.08f
        scaleX = k; scaleY = k
    }) {
        val now = tick.value
        val bass = spectrum.bass
        val half = size.minDimension / 2
        // .np-glow: inset 6%, circle, primary, blur(80px), opacity .38
        // Each gradient is drawn only over its own extent (radius + 3σ); larger rects just blend transparent pixels.
        val glowR = half * 0.88f + 3 * 40.dp.toPx()
        if (glows.size > 64) glows.clear()
        val glowKey = c.p.value.toLong() xor (half.toBits().toLong() shl 1)
        drawCircle(glows.getOrPut(glowKey) { blurredDisc(center, half * 0.88f, 40.dp.toPx(), c.p.copy(alpha = 0.38f)) }, glowR, center)
        scale(pop.value, pivot = center) {
            // .np-shadow: drop-shadow(0 34px 50px rgba(0,0,0,.55)), i.e. σ 25px, offset 34px down
            val shadowCenter = center + Offset(0f, 34.px.toPx())
            val shadowR = half * 0.96f + 3 * 25.px.toPx()
            drawCircle(glows.getOrPut(half.toBits().toLong() shl 2 or 1) {
                blurredDisc(shadowCenter, half * 0.96f, 25.px.toPx(), Color.Black.copy(alpha = 0.55f))
            }, shadowR, shadowCenter)
            if (Perf.on(Perf.COVER_CLIP) && !motion.morphing(now)) {
                // Steady state: art masked by the rotated cookie mask, one quad per layer.
                val mask = motion.mask(bass)
                // DECAL: transparent outside the mask (CLAMP smeared the scallop tips that touch its edges).
                val maskShader = android.graphics.BitmapShader(mask, android.graphics.Shader.TileMode.DECAL, android.graphics.Shader.TileMode.DECAL).apply {
                    setLocalMatrix(android.graphics.Matrix().apply {
                        setScale(size.width / mask.width, size.height / mask.height)
                        postRotate(-Math.toDegrees(motion.rot.toDouble()).toFloat(), size.width / 2, size.height / 2)
                    })
                }
                drawIntoCanvas { cv ->
                    val nc = cv.nativeCanvas
                    maskPaint.shader = maskShader; maskPaint.color = c.s2.toArgb(); maskPaint.colorFilter = null
                    nc.drawRect(0f, 0f, size.width, size.height, maskPaint)
                    fun art(img: ImageBitmap, alpha: Float) {
                        val content = artShaders.getOrPut(img to size) { artShader(img, size) }
                        maskPaint.shader = android.graphics.ComposeShader(maskShader, content, android.graphics.PorterDuff.Mode.SRC_IN)
                        maskPaint.color = android.graphics.Color.BLACK
                        maskPaint.alpha = (alpha * 255).roundToInt()
                        maskPaint.colorFilter = nativeFilter
                        nc.drawRect(0f, 0f, size.width, size.height, maskPaint)
                    }
                    previous?.let { art(it, 1f) }
                    current?.let { art(it, if (previous != null) fade.value else 1f) }
                }
            } else {
                // Song-change bloom/turn (and the perf switch): the live path, as before.
                val path = if (Perf.on(Perf.COVER_CLIP)) motion.path(size, now, bass) else null
                fun fill(brush: Brush, alpha: Float = 1f, filter: ColorFilter? = null) =
                    if (path != null) drawPath(path, brush, alpha = alpha, colorFilter = filter)
                    else drawRect(brush, alpha = alpha, colorFilter = filter)
                fill(SolidColor(c.s2))
                previous?.let { fill(brushes.getOrPut(it to size) { artBrush(it, size) }, 1f, filter) }
                current?.let { fill(brushes.getOrPut(it to size) { artBrush(it, size) }, if (previous != null) fade.value else 1f, filter) }
            }
            if (brushes.size > 6) brushes.keys.filter { it.first !== current && it.first !== previous }.forEach { brushes.remove(it) }
            if (artShaders.size > 6) artShaders.keys.filter { it.first !== current && it.first !== previous }.forEach { artShaders.remove(it) }
        }
    }
}

/** The art as a native shader, scaled and centred like object-fit: cover. */
private fun artShader(img: ImageBitmap, size: Size): android.graphics.Shader {
    val b = img.asAndroidBitmap()
    val s = max(size.width / b.width, size.height / b.height)
    return android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply {
        setLocalMatrix(android.graphics.Matrix().apply { setScale(s, s); postTranslate((size.width - b.width * s) / 2, (size.height - b.height * s) / 2) })
    }
}

/** The art as a texture, scaled and centred like object-fit: cover. */
private fun artBrush(img: ImageBitmap, size: Size): ShaderBrush {
    val shader = ImageShader(img, TileMode.Clamp, TileMode.Clamp)
    val s = max(size.width / img.width, size.height / img.height)
    shader.setLocalMatrix(android.graphics.Matrix().apply {
        setScale(s, s)
        postTranslate((size.width - img.width * s) / 2, (size.height - img.height * s) / 2)
    })
    return ShaderBrush(shader)
}

/**
 * A disc of [radius] blurred with a Gaussian of [sigma], as a radial gradient: the
 * coverage at distance r is ½·erfc((r − radius) / (σ√2)).
 */
private fun blurredDisc(center: Offset, radius: Float, sigma: Float, color: Color): Brush {
    val outer = radius + 3 * sigma
    val stops = Array(16) { i ->
        val f = i / 15f
        val r = f * outer
        val a = 0.5f * erfc((r - radius) / (sigma * 1.41421f))
        f to color.copy(alpha = color.alpha * a.coerceIn(0f, 1f))
    }
    return Brush.radialGradient(*stops, center = center, radius = outer)
}

/** Complementary error function (Abramowitz–Stegun 7.1.26), plenty for a gradient. */
private fun erfc(x: Float): Float {
    val z = kotlin.math.abs(x)
    val t = 1f / (1f + 0.3275911f * z)
    val y = t * (0.254829592f + t * (-0.284496736f + t * (1.421413741f + t * (-1.453152027f + t * 1.061405429f)))) * kotlin.math.exp(-z * z)
    return if (x >= 0) y else 2f - y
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
