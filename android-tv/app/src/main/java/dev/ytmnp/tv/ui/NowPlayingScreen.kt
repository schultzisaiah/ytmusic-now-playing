package dev.ytmnp.tv.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ytmnp.tv.media.NowPlaying
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/** Last remote command, so the matching control can react. */
data class Press(val what: String, val at: Long = SystemClock.uptimeMillis())

private val QuadIn = CubicBezierEasing(0.55f, 0.085f, 0.68f, 0.53f)
private val QuartOut = CubicBezierEasing(0.165f, 0.84f, 0.44f, 1f)

@Composable
fun NowPlayingScreen(np: NowPlaying?, scheme: Scheme, idle: Boolean, press: Press?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val c = animatedScheme(scheme)
    val chrome by animateFloatAsState(if (idle) 0f else 1f, tween(if (idle) 1200 else 250), label = "chrome")

    Box(modifier.fillMaxSize().background(c.s)) {
        SweepBackground(scheme.s)
        Box(Modifier.fillMaxSize().burnInDrift()) {
            Clock(c, Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = 48.dp))
            if (np == null) {
                Text("Nothing playing", Modifier.align(Alignment.Center),
                    style = TextStyle(fontFamily = Fonts.flex(ctx, 500), fontSize = 28.sp, color = c.onSv))
            } else {
                Row(Modifier.fillMaxSize().padding(horizontal = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(np.track.id, np.track.art, c, Modifier.size(340.dp))
                    Spacer(Modifier.width(56.dp))
                    Column(Modifier.weight(1f)) {
                        TumbleText(np.track.title, TextStyle(fontFamily = Fonts.flex(ctx, 600), fontSize = 44.sp, color = c.onS, lineHeight = 52.sp))
                        Spacer(Modifier.height(6.dp))
                        Text(np.track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = Fonts.flex(ctx, 500), fontSize = 24.sp, color = c.onSv))
                        if (np.track.album.isNotEmpty()) Text(np.track.album, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = Fonts.flex(ctx, 400), fontSize = 18.sp, color = c.out))
                        Spacer(Modifier.height(36.dp))
                        Progress(np, c, chrome)
                        Spacer(Modifier.height(20.dp))
                        Controls(np, c, press, Modifier.graphicsLayer { alpha = chrome })
                    }
                }
            }
        }
    }
}

/** Every role eases to the new cover's colors together. */
@Composable
private fun animatedScheme(s: Scheme): Scheme {
    @Composable fun a(c: Color) = animateColorAsState(c, tween(900, easing = FastOutSlowInEasing), label = "color").value
    return Scheme(a(s.p), a(s.onP), a(s.pc), a(s.onPc), a(s.sc), a(s.onSc), a(s.t), a(s.tc), a(s.onTc),
        a(s.s), a(s.s1), a(s.s2), a(s.s3), a(s.onS), a(s.onSv), a(s.out), a(s.inv), a(s.onInv), s.viz)
}

/** On a song change the new surface color sweeps out from the cover with a soft edge. */
@Composable
private fun SweepBackground(target: Color) {
    val sweep = remember { Animatable(1f) }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        if (to == target) return@LaunchedEffect
        from = lerp(from, to, sweep.value) // start from whatever is showing now
        to = target
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(1100, easing = QuartOut))
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(from)
        // The cover's centre: 64dp padding + half of 340dp.
        val center = Offset(64.dp.toPx() + 170.dp.toPx(), size.height / 2)
        val far = hypot(size.width - center.x, size.height / 2) * 1.25f
        val r = (far * sweep.value).coerceAtLeast(1f)
        drawCircle(Brush.radialGradient(0f to to, 0.82f to to, 1f to to.copy(alpha = 0f), center = center, radius = r), r, center)
    }
}

/**
 * The cover in a 12-scallop cookie. On a song change the art crossfades and the
 * outline blooms and makes a half turn (quadratic-in, then quartic-out), which
 * lands seamlessly because the cookie maps onto itself every 30°.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Cover(trackId: String, art: Bitmap?, c: Scheme, modifier: Modifier) {
    val turn = remember { Animatable(0f) }
    val bloom = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(trackId) {
        if (first[0]) { first[0] = false; return@LaunchedEffect } // no animation when the screen opens
        launch {
            turn.animateTo(turn.value + 90f, tween(260, easing = QuadIn))
            turn.animateTo(turn.value + 90f, tween(900, easing = QuartOut))
        }
        bloom.snapTo(0f)
        bloom.animateTo(1f, tween(1300, easing = QuartOut))
    }
    val cookie = MaterialShapes.Cookie12Sided
    Box(modifier
        .drawBehind {
            // The outline blooms outward and fades.
            val b = bloom.value
            if (b in 0.001f..0.999f) {
                val shape = PolygonShape(cookie, turn.value, 1f + 0.12f * b)
                drawOutline(shape.createOutline(size, layoutDirection, this), c.p.copy(alpha = (1f - b) * 0.9f), style = Stroke(3.dp.toPx() * (1f - b) + 1f))
            }
        }
        .graphicsLayer {
            shape = PolygonShape(cookie, turn.value)
            clip = true
        }
        .background(c.s2)) {
        Crossfade(art, animationSpec = tween(600), label = "art") { bmp ->
            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** The title's letters spring in one after another when the song changes. */
@Composable
private fun TumbleText(text: String, style: TextStyle) {
    if (text.length > 34) {
        // Too long for a single row of letters; wrap normally.
        Text(text, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
        return
    }
    key(text) {
        val density = LocalDensity.current
        Row {
            text.forEachIndexed { i, ch ->
                val a = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(i * 22L)
                    a.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
                }
                Text(ch.toString(), style = style, maxLines = 1, modifier = Modifier.graphicsLayer {
                    val p = a.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * with(density) { 28.dp.toPx() }
                    rotationZ = (1f - p) * -14f
                })
            }
        }
    }
}

/** M3 Expressive wavy progress: the played part waves while playing and flattens when paused. */
@Composable
private fun Progress(np: NowPlaying, c: Scheme, chrome: Float) {
    val ctx = LocalContext.current
    val now by produceState(SystemClock.elapsedRealtime()) {
        while (true) androidx.compose.runtime.withFrameMillis { value = SystemClock.elapsedRealtime() }
    }
    val amp by animateFloatAsState(if (np.playback.playing) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 120f), label = "amp")
    val dur = np.track.durationMs.coerceAtLeast(1)

    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val pos = np.playback.positionAt(now).coerceIn(0, dur)
        val frac = pos.toFloat() / dur
        val y = size.height / 2
        val stroke = 5.dp.toPx()
        val gap = 8.dp.toPx()
        val x = size.width * frac
        val wavelength = 34.dp.toPx()
        val a = 3.5.dp.toPx() * amp
        val phase = (now % 1600L) / 1600f * 2 * PI.toFloat()

        if (x > stroke) {
            val path = Path().apply {
                moveTo(0f, y)
                var px = 0f
                while (px <= x - stroke / 2) {
                    lineTo(px, y + a * sin(px / wavelength * 2 * PI.toFloat() - phase))
                    px += 2f
                }
            }
            drawPath(path, c.p, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        if (x + gap < size.width) {
            drawLine(c.s3, Offset(x + gap, y), Offset(size.width, y), stroke, StrokeCap.Round)
            drawCircle(c.p, stroke / 2, Offset(size.width - stroke / 2, y)) // stop indicator
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).graphicsLayer { alpha = chrome }) {
        val pos = np.playback.positionAt(now).coerceIn(0, dur)
        val style = TextStyle(fontFamily = Fonts.flex(ctx, 500), fontSize = 16.sp, color = c.onSv, fontFeatureSettings = "tnum")
        Text(time(pos), style = style)
        Spacer(Modifier.weight(1f))
        Text(time(dur), style = style)
    }
}

private fun time(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

/** dislike · prev · PLAY · next · like. Only Play is a filled shape; thumbs are small and dim until active. */
@Composable
private fun Controls(np: NowPlaying, c: Scheme, press: Press?, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (np.dislike != null) Thumb(if (np.disliked) Icons.DislikeOn else Icons.DislikeOff, np.disliked, c, press, "dislike")
        Spacer(Modifier.width(28.dp))
        IconControl(Icons.Prev, 44.dp, c.onS, press, "prev")
        Spacer(Modifier.width(28.dp))
        PlayButton(np.playback.playing, c, press)
        Spacer(Modifier.width(28.dp))
        IconControl(Icons.Next, 44.dp, c.onS, press, "next")
        Spacer(Modifier.width(28.dp))
        if (np.like != null) Thumb(if (np.liked) Icons.LikeOn else Icons.LikeOff, np.liked, c, press, "like")
    }
}

@Composable
private fun pressScale(press: Press?, id: String): Float {
    val s = remember { Animatable(1f) }
    LaunchedEffect(press) {
        if (press?.what == id) { s.snapTo(0.84f); s.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f)) }
    }
    return s.value
}

@Composable
private fun IconControl(icon: ImageVector, size: Dp, tint: Color, press: Press?, id: String) {
    val k = pressScale(press, id)
    Icon(icon, id, Modifier.size(size).graphicsLayer { scaleX = k; scaleY = k }, tint = tint)
}

@Composable
private fun Thumb(icon: ImageVector, active: Boolean, c: Scheme, press: Press?, id: String) {
    val tint by animateColorAsState(if (active) c.p else c.out.copy(alpha = 0.8f), label = "thumb")
    IconControl(icon, 28.dp, tint, press, id)
}

/** The filled Play shape morphs: a circle when paused, a squircle while playing. */
@Composable
private fun PlayButton(playing: Boolean, c: Scheme, press: Press?) {
    val corner by animateDpAsState(if (playing) 28.dp else 48.dp, spring(dampingRatio = 0.5f, stiffness = 380f), label = "corner")
    val k = pressScale(press, "play")
    Box(Modifier.size(96.dp).graphicsLayer { scaleX = k; scaleY = k }
        .background(c.pc, RoundedCornerShape(corner)), contentAlignment = Alignment.Center) {
        Crossfade(playing, animationSpec = tween(160), label = "playIcon") {
            Icon(if (it) Icons.Pause else Icons.Play, "play", Modifier.size(44.dp), tint = c.onPc)
        }
    }
}

@Composable
private fun Clock(c: Scheme, modifier: Modifier) {
    val ctx = LocalContext.current
    val fmt = remember { SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm", Locale.getDefault()) }
    val text by produceState(fmt.format(Date())) {
        while (true) { value = fmt.format(Date()); delay(1000 - System.currentTimeMillis() % 1000) }
    }
    Text(text, modifier, style = TextStyle(fontFamily = Fonts.flex(ctx, 500), fontSize = 30.sp, color = c.onS, fontFeatureSettings = "tnum"))
}

/** Slow drift of the whole layout so nothing sits on the same pixels for hours. */
@Composable
private fun Modifier.burnInDrift(): Modifier {
    val t = rememberInfiniteTransition(label = "drift")
    val x by t.animateFloat(-10f, 10f, infiniteRepeatable(tween(7 * 60_000, easing = LinearEasing), RepeatMode.Reverse), label = "dx")
    val y by t.animateFloat(-7f, 7f, infiniteRepeatable(tween(5 * 60_000, easing = LinearEasing), RepeatMode.Reverse), label = "dy")
    return this.offset(x.dp, y.dp)
}
