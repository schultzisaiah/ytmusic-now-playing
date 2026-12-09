package dev.ytmnp.tv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import dev.ytmnp.tv.Prefs
import dev.ytmnp.tv.CoverShape
import dev.ytmnp.tv.ShapeCycle
import dev.ytmnp.tv.media.NowPlaying
import dev.ytmnp.tv.media.Spectrum
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/** What the screen needs from a cover, prepared off the main thread. */
class Visuals(
    val scheme: Scheme,
    val art: ImageBitmap?,
    val backdrop: ImageBitmap?,
    /** Identifies the backdrop image (same cover → same key). */
    val artKey: Int,
    /**
     * Changes when a *new* cover arrives (cover pop, background sweep). Refining the
     * same song's cover (placeholder → full art) keeps it, so those animate quietly.
     */
    val popKey: Int = artKey,
    /** The track these were made for, the art fingerprint they used, and whether they're final (not the placeholder). */
    val trackId: String? = null,
    val sig: Int = 0,
    val final: Boolean = true,
) {
    fun withPop(key: Int) = if (key == popKey) this else Visuals(scheme, art, backdrop, artKey, key, trackId, sig, final)
    fun withArt(img: ImageBitmap) = Visuals(scheme, img, backdrop, artKey, popKey, trackId, sig, final)
    fun forTrack(id: String, sig: Int, final: Boolean) = Visuals(scheme, art, backdrop, artKey, popKey, id, sig, final)
}

/**
 * The player, laid out like the userscript's widescreen stage (no queue yet):
 * padding 7vh 5vw 9vh; cover min(66cqh, 44cqw); 5cqw gap; meta up to 52cqw.
 */
@Composable
fun NowPlayingScreen(np: NowPlaying?, v: Visuals, idle: Boolean, press: Press?, spectrum: Spectrum) {
    val ctx = LocalContext.current
    val c = animatedScheme(v.scheme)
    val tick = rememberTicker(spectrum)
    val conf = LocalConfiguration.current
    val vh = conf.screenHeightDp.dp / 100
    val vw = conf.screenWidthDp.dp / 100
    var artCenter by remember { mutableStateOf(Offset.Zero) }
    val controlsAlpha by animateFloatAsState(if (idle) 0f else 1f, tween(600, easing = Ease.Css), label = "idle")
    val shape by Prefs.shape.collectAsState()
    val vizOn by Prefs.visualizer.collectAsState()
    val shareOn by Prefs.shareCode.collectAsState()
    // The visualizer fades rather than pops when switched (the settings preview shows it live).
    val vizAlpha by animateFloatAsState(if (vizOn) 1f else 0f, tween(600, easing = Ease.Css), label = "viz")

    Box(Modifier.fillMaxSize()) {
        if (Perf.on(Perf.BACKGROUND)) Background(v.backdrop, v.popKey, c, artCenter)

        // .np-viz: left −16px, bottom −12px, width 100% + 32px, height 34vh + 12px
        if (Perf.on(Perf.VISUALIZER) && vizAlpha > 0f) BarsVisualizer(spectrum, v.scheme.viz, tick, Modifier
            .align(Alignment.BottomStart)
            .offset(x = (-16).px, y = 12.px)
            .requiredWidth(conf.screenWidthDp.dp + 32.px)
            .height(vh * 34 + 12.px)
            .graphicsLayer { burnIn(tick); alpha = vizAlpha })

        // .np-top: the clock, padding 26px 32px
        RollingText(clock(tick), TextStyle(fontFamily = Fonts.flex(ctx, 600, Sofa.Clock.value * 2, wdth = 110f), fontSize = Sofa.Clock,
            letterSpacing = (-0.01).em, color = c.onS.copy(alpha = 0.85f), fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(horizontal = 32.px, vertical = 26.px).graphicsLayer { burnIn(tick) })

        // .np-queue, and .np-with-queue .np-stage { padding-right: calc(var(--qw) + 4vw) } (.8s spring-soft)
        val parts = QueueParts.of(np)

        // TV only: a QR code for the song, top-right (that corner belongs to the queue when there is one).
        if (parts == null) ShareCode(np, c, idle, shareOn, tick, Modifier.align(Alignment.TopEnd)
            .padding(top = 18.px, end = 18.px).graphicsLayer { burnIn(tick) })
        val qw = queueWidth()
        val stageEndTarget = if (parts != null) qw + vw * QUEUE_GAP_VW else vw * 5
        val stageEnd by animateDpAsState(stageEndTarget, tween(800, easing = Ease.SpringSoft), label = "stageEnd")
        // The cover is centred vertically in the stage (7vh top, 9vh bottom) at min(66cqh, 44cqw).
        val stageH = vh * 84
        val coverTop = vh * 7 + (stageH - min(stageH * 0.66f, (conf.screenWidthDp.dp - vw * 5 - stageEndTarget) * 0.44f)) / 2
        // End of the queue, at rest: the panel slides away and the player glides to the true centre.
        val atRest = parts != null && parts.next.isEmpty() && idle
        // Glide by half the extra right padding, so the player lands in the true centre.
        val center by animateDpAsState(if (atRest) (qw + vw * QUEUE_GAP_VW - vw * 5) / 2 else 0.dp, tween(1200, easing = CubicBezierEasing(0.3f, 0.7f, 0.2f, 1f)), label = "center")
        val queueIn by animateFloatAsState(if (parts != null && !atRest) 1f else 0f, tween(600, easing = Ease.Css), label = "qIn")
        val queueSlide by animateDpAsState(when { parts == null -> 48.px; atRest -> 60.px; else -> 0.dp }, tween(800, easing = Ease.SpringSoft), label = "qSlide")
        if (parts != null || queueIn > 0f) {
            // "Up next" rests 30px below the panel's top edge (queueAnchor), so put that edge 30px above the cover's.
            QueuePanel(parts ?: QueueParts(emptyList(), null, emptyList()), np?.playback?.playing == true, c, idle, coverTop - 30.px,
                Modifier.align(Alignment.TopEnd).width(qw).fillMaxHeight()
                    .graphicsLayer { burnIn(tick); alpha = queueIn; translationX += queueSlide.toPx() })
        }

        // .np-stage
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { burnIn(tick); translationX += center.toPx() }
            .padding(top = vh * 7, bottom = vh * 9, start = vw * 5, end = stageEnd)) {
            val cqw = maxWidth / 100
            val cqh = maxHeight / 100
            val artSize = min(cqh * 66, cqw * 44)
            val gap = cqw * 5
            val metaW = min(cqw * 52, maxWidth - artSize - gap)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                // Cycle: the shape changes with the song, so it morphs in time with the song-change bloom.
                val trackId = np?.track?.id ?: ""
                val coverShape = if (shape == CoverShape.Cycle) remember(trackId) { ShapeCycle.shapeFor(trackId) } else shape
                Cover(v.art, trackId, v.popKey, np?.playback?.playing == true, c, tick, spectrum, coverShape,
                    Modifier.size(artSize).onGloballyPositioned { artCenter = it.boundsInRoot().center })
                Meta(np, c, tick, press, controlsAlpha, metaW, cqw, cqh)
            }
        }
    }
}

@Composable
private fun Meta(np: NowPlaying?, c: Scheme, tick: State<Long>, press: Press?, controlsAlpha: Float, width: Dp, cqw: Dp, cqh: Dp) {
    val ctx = LocalContext.current
    val vh = LocalConfiguration.current.screenHeightDp.dp / 100
    val title = np?.track?.title?.ifEmpty { null } ?: "Nothing playing"
    // .np-title[data-len]: s ≤ 14, m ≤ 26, l ≤ 44, xl
    val titleSize = when {
        title.length <= 14 -> min(cqw * 8.5f, cqh * 14)
        title.length <= 26 -> min(cqw * 6.8f, cqh * 11)
        title.length <= 44 -> min(cqw * 5.4f, cqh * 8.6f)
        else -> min(cqw * 4.3f, cqh * 6.8f)
    }
    val b = (cqh * 9).coerceIn(46.px, 72.px) * Sofa.ControlsScale // --b, scaled for the sofa
    // .np-meta: a column with a 1.4vh gap; progress adds 2.4cqh above it, controls 1cqh.
    // TV departure: only title → progress is centred on the cover. The controls are faded out
    // nearly all the time, so they hang below (same spacing) instead of pushing the text up;
    // when they show, they sit a little low.
    val controlsGap = vh * 1.4f + cqh * 1f
    Layout(modifier = Modifier.width(width), content = {
        Column(verticalArrangement = Arrangement.spacedBy(vh * 1.4f)) {
            AnimatedTitle(title, TextStyle(fontFamily = Fonts.flex(ctx, 750, titleSize.value * 2), fontWeight = FontWeight(750),
                fontSize = titleSize.value.sp, lineHeight = 1.04.em, letterSpacing = (-0.02).em, color = c.onS),
                Modifier.padding(top = vh * 0.4f, bottom = titleSize * 0.06f))
            if (np == null) return@Column
            val artistSize = min(cqw * 3, cqh * 4.6f).coerceIn(16.px, Sofa.ArtistMax)
            SoftText(np.track.artist, TextStyle(fontFamily = Fonts.flex(ctx, 600, artistSize.value * 2), fontWeight = FontWeight(600),
                fontSize = artistSize.value.sp, color = c.p), delayMs = 300)
            // Singles often have an album named after the song: don't repeat the title.
            val albumName = np.track.album.takeUnless { it.isBlank() || it.trim().equals(np.track.title.trim(), ignoreCase = true) }
            val album = listOfNotNull(albumName, np.track.year.takeIf { it > 0 }?.toString()).joinToString("  ·  ")
            if (album.isNotEmpty()) SoftText(album, TextStyle(fontFamily = Fonts.flex(ctx, 400, Sofa.Album.value * 2),
                fontSize = Sofa.Album, color = c.onSv), delayMs = 420)
            Progress(np, c, tick, maxWidth = Sofa.ControlsRowMax, Modifier.padding(top = cqh * 2.4f))
        }
        if (np != null) Box(Modifier.graphicsLayer { alpha = controlsAlpha }) {
            Controls(np, c, press, b, Modifier.width(min(width, Sofa.ControlsRowMax)))
        }
    }) { parts, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val text = parts[0].measure(loose)
        val controls = parts.getOrNull(1)?.measure(loose.copy(maxHeight = Constraints.Infinity))
        // Laid out at the text's height only; the controls hang below it.
        layout(text.width, text.height) {
            text.place(0, 0)
            controls?.place(0, text.height + controlsGap.roundToPx())
        }
    }
}

/** --bx/--by: 10px·sin(t/7.3 min), 8px·sin(t/11.7 min + 1), so nothing sits still for hours. */
private fun GraphicsLayerScope.burnIn(tick: State<Long>) {
    if (!Perf.on(Perf.MOTION)) return
    tick.value // re-evaluate with the frame clock
    val t = System.currentTimeMillis() / 60000.0
    translationX = 10.px.toPx() * sin(t / 7.3 * 2 * PI).toFloat()
    translationY = 8.px.toPx() * sin(t / 11.7 * 2 * PI + 1).toFloat()
}

/** The clock's text; recomposes only when the minute changes. */
@Composable
private fun clock(tick: State<Long>): String {
    val ctx = LocalContext.current
    val fmt = remember { SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm", Locale.getDefault()) }
    val text by remember { derivedStateOf { tick.value; fmt.format(Date()) } }
    return text
}

/** Every color role eases to the new cover's together (1.4 s ease, as the CSS @property transitions). */
@Composable
fun animatedScheme(s: Scheme): Scheme {
    @Composable fun a(c: Color) = animateColorAsState(c, tween(1400, easing = Ease.Css), label = "color").value
    return Scheme(a(s.p), a(s.onP), a(s.pc), a(s.onPc), a(s.sc), a(s.onSc), a(s.t), a(s.tc), a(s.onTc),
        a(s.s), a(s.s1), a(s.s2), a(s.s3), a(s.onS), a(s.onSv), a(s.out), a(s.inv), a(s.onInv), s.viz)
}
