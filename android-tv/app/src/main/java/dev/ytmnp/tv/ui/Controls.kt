package dev.ytmnp.tv.ui

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import dev.ytmnp.tv.media.NowPlaying
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Last remote command, so the matching control can react. */
data class Press(val what: String, val at: Long = SystemClock.uptimeMillis())

/** `:active` for a remote: true for a moment after [id] was pressed. */
@Composable
private fun pressed(press: Press?, id: String): Boolean {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(press) {
        if (press?.what == id) { on = true; delay(150); on = false }
    }
    return on
}

/**
 * dislike · prev · PLAY · next · like, the shape-morphing button group.
 * --b is the base size; Play is a wide pill (1.55b × 1.22b) that gets wider and
 * rounder when paused, and squishes wider/squarer when pressed. Every width and
 * radius change runs on the .55 s spring.
 */
@Composable
fun Controls(np: NowPlaying, c: Scheme, press: Press?, b: Dp, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.px, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (np.dislike != null) {
            // .np-dis { margin-right: .32b } on top of the 8px gap
            Box(Modifier.padding(end = b * 0.32f)) { Thumb(if (np.disliked) Icons.DislikeOn else Icons.DislikeOff, np.disliked, down = true, c, press, "dislike", b) }
        }
        IconButton(Icons.Prev, c, press, "prev", b)
        PlayButton(np.playback.playing, c, press, b)
        IconButton(Icons.Next, c, press, "next", b)
        if (np.like != null) {
            Box(Modifier.padding(start = b * 0.32f)) { Thumb(if (np.liked) Icons.LikeOn else Icons.LikeOff, np.liked, down = false, c, press, "like", b) }
        }
    }
}

private val springTween = tween<Dp>(550, easing = Ease.Spring)

@Composable
private fun IconButton(icon: ImageVector, c: Scheme, press: Press?, id: String, b: Dp) {
    val active = pressed(press, id)
    val w by animateDpAsState(if (active) b * 1.2f else b, springTween, label = "w")
    val r by animateDpAsState(if (active) b * 0.25f else b / 2, springTween, label = "r")
    val bg by animateColorAsState(if (active) c.onS.copy(alpha = 0.1f) else Color.Transparent, tween(250), label = "bg")
    Box(Modifier.width(w).height(b).background(bg, RoundedCornerShape(r)), contentAlignment = Alignment.Center) {
        Icon(icon, id, Modifier.size(b * 0.42f), tint = c.onS)
    }
}

@Composable
private fun PlayButton(playing: Boolean, c: Scheme, press: Press?, b: Dp) {
    val active = pressed(press, "play")
    val w by animateDpAsState(when {
        active && playing -> b * 1.9f
        active -> b * 1.98f
        playing -> b * 1.55f
        else -> b * 1.78f
    }, springTween, label = "w")
    val r by animateDpAsState(when {
        active && playing -> b * 0.22f
        active -> b * 0.28f
        playing -> b * 0.39f
        else -> b * 0.61f
    }, springTween, label = "r")
    Box(Modifier.width(w).height(b * 1.22f).background(c.p, RoundedCornerShape(r)), contentAlignment = Alignment.Center) {
        Icon(if (playing) Icons.Pause else Icons.Play, "play", Modifier.size(b * 0.53f), tint = c.onP)
    }
}

/** Thumbs: small and dim (.6b, on-surface-variant at .7) until active (tertiary); they pop when used. */
@Composable
private fun Thumb(icon: ImageVector, on: Boolean, down: Boolean, c: Scheme, press: Press?, id: String, b: Dp) {
    val active = pressed(press, id)
    val w by animateDpAsState(if (active) b * 0.74f else b * 0.6f, springTween, label = "w")
    val r by animateDpAsState(if (active) b * 0.16f else b * 0.3f, springTween, label = "r")
    val tint by animateColorAsState(if (on) c.t else c.onSv, tween(250), label = "tint")
    val alpha by animateFloatAsState(if (on || active) 1f else 0.7f, tween(250), label = "a")
    // ytmnp-thumb: scale .6 rot −18° → 1.25 rot −10° (60%) → none; thumb-down: scale .6 ↑3px → 1.15 ↓3px → none
    val pop = remember { Animatable(1f) }
    LaunchedEffect(press) {
        if (press?.what == id) { pop.snapTo(0f); pop.animateTo(1f, tween(700, easing = Ease.Spring)) }
    }
    Box(Modifier.width(w).height(b * 0.6f).background(if (active) c.onS.copy(alpha = 0.1f) else Color.Transparent, RoundedCornerShape(r)),
        contentAlignment = Alignment.Center) {
        Icon(icon, id, Modifier.size(b * 0.3f).graphicsLayer {
            val p = pop.value
            this.alpha = alpha
            if (p < 1f) {
                val (s, x) = if (p < 0.6f) (0.6f + (if (down) 0.55f else 0.65f) * (p / 0.6f)) to (p / 0.6f)
                else ((if (down) 1.15f else 1.25f) - (if (down) 0.15f else 0.25f) * ((p - 0.6f) / 0.4f)) to (1 - (p - 0.6f) / 0.4f)
                scaleX = s; scaleY = s
                if (down) translationY = (-3 + 6 * (p / 0.6f).coerceAtMost(1f)).px.toPx() * x
                else rotationZ = if (p < 0.6f) -18f + 8f * (p / 0.6f) else -10f * x
            }
        }, tint = tint)
    }
}

/**
 * M3 Expressive wavy progress (userscript drawProgress): 4px line, the played part
 * waves (34px wavelength, 3.2px amplitude, fading in over the first wavelength)
 * and flattens when paused; 7px gaps; a 2px stop dot; a tall 4×22px handle.
 */
@Composable
fun Progress(np: NowPlaying, c: Scheme, tick: State<Long>, maxWidth: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val waveAmp = remember { floatArrayOf(0f, 0f, 0L.toFloat()) } // amp, phase, last ms
    val dur = np.track.durationMs.coerceAtLeast(1)
    // Recompose the times only when the shown second changes, not every frame.
    val posText by remember(np) { derivedStateOf { time(np.playback.positionAt(tick.value).coerceIn(0, dur)) } }
    Column(modifier.widthIn(max = maxWidth)) {
        val k = Sofa.ProgressScale
        Canvas(Modifier.fillMaxWidth().height(32.px * k)) {
            val now = tick.value
            val dt = if (waveAmp[2] == 0f) 0f else ((now - waveAmp[2]) / 16.67f).coerceIn(0f, 6f)
            waveAmp[2] = now.toFloat()
            val target = if (np.playback.playing) 1f else 0f
            repeat(dt.toInt().coerceAtLeast(1)) { waveAmp[0] += (target - waveAmp[0]) * 0.06f }
            if (np.playback.playing) waveAmp[1] += 0.07f * dt

            val frac = np.playback.positionAt(now).coerceIn(0, dur).toFloat() / dur
            val w = size.width; val mid = size.height / 2
            val lw = 4.px.toPx() * k; val gap = 7.px.toPx() * k; val wl = 34.px.toPx() * k
            val amp = 3.2f.px.toPx() * k * waveAmp[0]
            val x = frac * w
            val end = x - gap
            if (end > lw / 2) {
                val p = Path()
                val start = lw / 2
                var px = start
                while (px <= end) {
                    val ramp = min(1f, (px - start) / wl)
                    val y = mid + amp * ramp * sin(px / wl * 2 * PI.toFloat() - waveAmp[1])
                    if (px == start) p.moveTo(px, y) else p.lineTo(px, y)
                    px += 3f // every 3px: smooth at this amplitude, half the points to tessellate
                }
                drawPath(p, c.p, style = Stroke(lw, cap = StrokeCap.Round))
            }
            val rs = x + gap; val re = w - lw / 2
            if (re > rs) {
                drawLine(c.s3, Offset(rs, mid), Offset(re, mid), lw, StrokeCap.Round)
                drawCircle(c.p, 2.px.toPx() * k, Offset(re, mid))
            }
            val hw = 4.px.toPx() * k; val hh = 22.px.toPx() * k
            val hx = x.coerceIn(hw / 2, w - hw / 2)
            drawRoundRect(c.p, Offset(hx - hw / 2, mid - hh / 2), Size(hw, hh), CornerRadius(hw / 2))
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.px * k)) {
            val style = TextStyle(fontFamily = Fonts.flex(ctx, 500, Sofa.Times.value * 2), fontSize = Sofa.Times, color = c.onSv, fontFeatureSettings = "tnum")
            RollingText(posText, style)
            Spacer(Modifier.weight(1f))
            RollingText(time(dur), style)
        }
    }
}

fun time(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }
