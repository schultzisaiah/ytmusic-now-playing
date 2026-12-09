package dev.ytmnp.tv.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.ByteMatrix
import com.google.zxing.qrcode.encoder.Encoder
import dev.ytmnp.tv.media.NowPlaying
import dev.ytmnp.tv.media.SongLink
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How long the share code stays up after opening, a song change, or the last remote press. */
private const val SHOW_MS = 20_000L
private val BADGE = 115.dp
/** The outer band that carries the circling label. */
private val RING = 11.5.dp
private const val LABEL = "SCAN FOR THIS SONG"
/** One turn of the label every 90 s. */
private const val TURN_MS = 90_000.0
/** Empty modules between the real code and the decorative dots, so scanners find its edges. */
private const val GAP = 1

/**
 * A QR code for the playing song, so a guest can open it on their phone: song.link when
 * the album matched on iTunes, else a YouTube Music search (see [SongLink]).
 *
 * A round badge made of modules: the real code (light dots on a solid dark rounded
 * square, finder patterns in the cover's primary color) stays square, upright and still
 * in the middle; around it, out to a circle, every position is a dot (dark, with a light
 * one on top where "filled"), getting fainter ring by ring with a little steady noise,
 * like a halftone. "SCAN FOR THIS SONG" orbits it on the backdrop in a soft tone of the
 * cover's tertiary color, turning slowly. On each song the dots ripple out from the centre with
 * a spring. Burn-in: it's only up for [SHOW_MS] after opening, a song change or remote
 * input, then fades; it changes with every song and drifts with the screen.
 */
@Composable
fun ShareCode(np: NowPlaying?, c: Scheme, idle: Boolean, enabled: Boolean, tick: State<Long>, modifier: Modifier = Modifier) {
    val track = np?.track ?: return
    if (track.title.isBlank()) return
    val ctx = LocalContext.current
    val url by produceState<String?>(null, track.id) {
        value = null
        // The settings preview's made-up songs never go out to iTunes.
        value = (if (np.pkg == Demo.PKG) null else withTimeoutOrNull(8000) { SongLink.url(ctx, track.artist, track.album, track.title, track.art) })
            ?: SongLink.search(track.title, track.artist)
    }
    // Restart the timer on open, on a song change, and when the controls fade after a press.
    var since by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(track.id, idle) { since = SystemClock.uptimeMillis() }
    val shown by remember { derivedStateOf { tick.value; !idle || SystemClock.uptimeMillis() - since < SHOW_MS } }

    // The code on screen: the last one built, so a song change can ripple the old dots away
    // before the new ones arrive (instead of the whole badge blinking). The settings preview's
    // made-up songs get random modules instead: the same look, but nothing to scan.
    val demo = np.pkg == Demo.PKG
    val code = remember(url, demo) {
        url?.let { if (demo) unscannable(it.hashCode()) else runCatching { Encoder.encode(it, ErrorCorrectionLevel.M).matrix }.getOrNull() }
    }
    var showing by remember { mutableStateOf<Badge?>(null) }
    val ripple = remember { Animatable(0f) }
    LaunchedEffect(track.id) { ripple.animateTo(0f, tween(260, easing = Ease.Exit)) }
    LaunchedEffect(code, enabled) {
        // Switched off: the entrance in reverse (dots spring away inward, the edge first).
        if (!enabled) { ripple.animateTo(0f, tween(EXIT_MS, easing = LinearEasing)); return@LaunchedEffect }
        if (code == null) return@LaunchedEffect
        if (showing?.code !== code) {
            if (ripple.value > 0f) ripple.animateTo(0f, tween(260, easing = Ease.Exit))
            showing = Badge(code, url.hashCode())
        }
        ripple.animateTo(1f, tween(RIPPLE_MS, easing = LinearEasing))
    }
    val alpha by animateFloatAsState(if (shown && showing != null) 1f else 0f, tween(if (shown) 700 else 1200, easing = Ease.Css), label = "share")
    // The pane and the label leave with the dots when it's switched off, and come back as they ripple in.
    val presence by animateFloatAsState(if (enabled) 1f else 0f, tween(if (enabled) 500 else EXIT_MS, easing = Ease.Css), label = "sharePresence")
    val badge = showing
    if (badge == null || alpha == 0f || presence == 0f) return

    val pane = lerp(c.s, Color.Black, 0.2f).copy(alpha = 0.5f) // a deep, see-through surface tone
    val ink = c.onS.copy(alpha = 0.88f)                        // the screen's text color
    val accent = c.p                                           // the cover's primary
    val measurer = rememberTextMeasurer()
    // The label orbits on the backdrop in a soft tone of the cover's tertiary color.
    val labelStyle = TextStyle(fontFamily = Fonts.flex(ctx, 600, 20f, wdth = 110f), fontSize = 10.sp, color = c.t.copy(alpha = 0.6f))

    Box(modifier.size(BADGE).graphicsLayer { this.alpha = alpha }) {
        val paneAlpha = pane.alpha * presence
        // Pane and dots.
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val center = Offset(r, r)
            val field = r - RING.toPx()                         // the dots stay inside the label ring
            val n = badge.code.width
            // The code's corners sit just inside the label ring (the gap only separates the
            // decorative dots from the code; the ring can hug its corners).
            val cell = field / (n / sqrt(2f) + 0.35f)
            val origin = center - Offset(n * cell / 2, n * cell / 2)
            // The pane: solid only behind the real code (its contrast is what scanners need).
            // Around it there is no pane: every decorative position is a dot, dark or light,
            // so the circle is made of modules all the way out. The label orbits on the backdrop.
            val codeRect = androidx.compose.ui.geometry.RoundRect(origin.x - GAP * cell, origin.y - GAP * cell,
                origin.x + (n + GAP) * cell, origin.y + (n + GAP) * cell, CornerRadius(2.5f * cell))
            val codePath = androidx.compose.ui.graphics.Path().apply { addRoundRect(codeRect) }
            drawPath(codePath, pane.copy(alpha = paneAlpha))
            val reach = field / cell                            // in modules from the centre
            val p = ripple.value
            fun dot(x: Int, y: Int, color: Color, radius: Float) {
                val cx = origin.x + (x + 0.5f) * cell; val cy = origin.y + (y + 0.5f) * cell
                val s = rippleScale(p, hypot(cx - center.x, cy - center.y) / field)
                if (s > 0.01f) drawCircle(color, radius * s, Offset(cx, cy))
            }
            fun finder(x: Int, y: Int) = x < 7 && y < 7 || x >= n - 7 && y < 7 || x < 7 && y >= n - 7
            // The code itself.
            for (y in 0 until n) for (x in 0 until n)
                if (badge.code.get(x, y).toInt() == 1 && !finder(x, y)) dot(x, y, ink, cell * 0.40f)
            // Decorative dots on the same grid, around the code out to the circle.
            val ext = reach.toInt() + 1
            for (y in -ext until n + ext) for (x in -ext until n + ext) {
                if (x in -GAP until n + GAP && y in -GAP until n + GAP) continue
                val d = hypot(x + 0.5f - n / 2f, y + 0.5f - n / 2f)
                if (d > reach - 0.6f) continue
                // Fainter by whole rings of modules (a step per module outward, not a smooth
                // gradient), with a little per-dot noise; never below ~25%.
                val rings = (reach - (n / 2f + GAP)).coerceAtLeast(1f)
                val ring = (d - (n / 2f + GAP)).toInt().coerceAtLeast(0)
                val step = 1f - 0.65f * (ring / rings).coerceIn(0f, 1f)
                val fade = (step * (0.8f + 0.4f * badge.noise(x, y))).coerceIn(0.25f, 1f)
                // A dark module everywhere (the pane, as dots), a light one on top where "filled".
                dot(x, y, pane.copy(alpha = (pane.alpha * 1.6f * fade).coerceAtMost(1f)), cell * 0.48f)
                if (badge.filled(x, y)) dot(x, y, ink.copy(alpha = ink.alpha * 0.8f * fade), cell * 0.38f)
            }
            // Finder patterns: a ring and a centre in the accent color, springing in first.
            val fs = rippleScale(p, 0.25f)
            if (fs > 0.01f) for ((fx, fy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
                val mid = origin + Offset((fx + 3.5f) * cell, (fy + 3.5f) * cell)
                val half = 3.5f * cell * fs
                drawRoundRect(accent, mid - Offset(half - cell / 2 * fs, half - cell / 2 * fs), Size(6 * cell * fs, 6 * cell * fs),
                    CornerRadius(1.9f * cell * fs), style = Stroke(cell * fs))
                drawRoundRect(accent, mid - Offset(1.5f * cell * fs, 1.5f * cell * fs), Size(3 * cell * fs, 3 * cell * fs), CornerRadius(cell * fs))
            }
        }
        // The label around the edge: laid out once, then only the layer turns. Offscreen, so the
        // text is rasterised once into the layer and the finished image is what turns. Drawn
        // straight at each new angle, every glyph snapped to the pixel grid on its own and the
        // letters jostled (~0.4 px rms off the ring's rotation, up to 1.3 px, on the emulator).
        // One repeat: the label, then a bullet with a space on each side. Every character gets the
        // same spacing, so what's measured is exactly what's drawn and the ring closes evenly.
        val glyphs = remember(labelStyle) { (LABEL + " • ").map { measurer.measure(it.toString(), labelStyle) } }
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            tick.value
            this.alpha = presence
            rotationZ = ((SystemClock.uptimeMillis() % TURN_MS.toLong()) / TURN_MS * 360).toFloat()
            compositingStrategy = CompositingStrategy.Offscreen
        }) {
            val r = size.minDimension / 2
            val center = Offset(r, r)
            val radius = r - RING.toPx() / 2                    // glyph centres on the middle of the band
            val track = 1.6.dp.toPx()                            // letter spacing
            val phrase = glyphs.sumOf { (it.size.width + track).toDouble() }.toFloat()
            val circ = (2 * PI * radius).toFloat()
            val reps = max(1, (circ / phrase).roundToInt())
            val stretch = circ / (phrase * reps)                // close the ring exactly
            var at = 0f
            repeat(reps) {
                for (g in glyphs) {
                    val w = g.size.width.toFloat()
                    val angle = (at + track * stretch / 2 + w * stretch / 2) / radius * (180 / PI).toFloat()
                    rotate(angle, center) {
                        drawText(g, topLeft = Offset(center.x - w / 2, center.y - radius - g.size.height / 2f))
                    }
                    at += (w + track) * stretch
                }
            }
        }
    }
}

private const val RIPPLE_MS = 1100
/** Switching the code off: the ripple run backwards, a little quicker. */
private const val EXIT_MS = 750

/**
 * A code-sized grid of random modules for the settings preview's made-up songs: it looks
 * like the real thing (the badge draws the finder patterns), but it has no format or
 * timing information, so there's nothing for a phone to scan. 33 modules, like a song link.
 */
private fun unscannable(seed: Int): ByteMatrix {
    val n = 33
    val m = ByteMatrix(n, n)
    val r = java.util.Random(seed.toLong())
    for (y in 0 until n) for (x in 0 until n) m.set(x, y, if (r.nextInt(100) < 48) 1 else 0)
    return m
}

/** A dot's scale at ripple progress [p] for its distance [d] (0 centre .. 1 edge): spring in, outward. */
private fun rippleScale(p: Float, d: Float): Float {
    val t = ((p - d * 0.5f) / 0.5f).coerceIn(0f, 1f)
    return Ease.Spring.transform(t)
}

/** A built code and the seed for its decorative dots (same song → same pattern). */
private class Badge(val code: ByteMatrix, seed: Int) {
    private val salt = seed.toLong() * 0x9E3779B97F4A7C15uL.toLong()
    /** About half the decorative positions get a dot, like a code's own density. */
    fun filled(x: Int, y: Int): Boolean {
        var h = salt xor (x * 73856093L) xor (y * 19349663L)
        h = (h xor (h ushr 33)) * -0xae502812aa7333L
        h = h xor (h ushr 29)
        return (h and 1023) < 480
    }
    /** A steady 0..1 per position (another hash), for the dots' transparency noise. */
    fun noise(x: Int, y: Int): Float {
        var h = salt xor (x * 83492791L) xor (y * 2654435761L)
        h = (h xor (h ushr 31)) * -0x61c8864680b583ebL
        h = h xor (h ushr 27)
        return (h and 1023) / 1023f
    }
}
