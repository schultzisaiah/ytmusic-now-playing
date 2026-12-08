package dev.ytmnp.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.offset
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

private enum class Phase { In, Out, Still }

/**
 * The title, letter by letter: on a change the old letters tumble out (.34 s,
 * staggered 7 ms), then the new ones spring in (1 s spring, staggered 24 ms, up to
 * 650 ms), each rising from .55em below, turned 10° and scaled .7.
 *
 * The whole title is laid out once (balanced line breaks, kerning, max 3 lines);
 * each glyph is its own layer at its laid-out position, with its own transform and blur.
 */
@Composable
fun AnimatedTitle(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(text) }
    var phase by remember { mutableStateOf(Phase.In) }
    val clock = remember { Animatable(0f) }

    LaunchedEffect(text) {
        if (text != shown) {
            phase = Phase.Out
            clock.snapTo(0f)
            clock.animateTo(460f, tween(460, easing = LinearEasing))
            shown = text
        }
        phase = Phase.In
        val total = min(shown.count { !it.isWhitespace() } * 24, 650) + 60 + 1000
        clock.snapTo(0f)
        clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
        phase = Phase.Still
    }

    val measurer = rememberTextMeasurer(64)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val maxW = constraints.maxWidth
        val styled = style.copy(lineBreak = LineBreak.Heading) // text-wrap: balance
        val layout = remember(shown, styled, maxW) {
            measurer.measure(AnnotatedString(shown), styled, overflow = TextOverflow.Ellipsis, maxLines = 3,
                constraints = Constraints(maxWidth = maxW))
        }
        val em = with(density) { style.fontSize.toPx() }
        val visibleEnd = layout.getLineEnd(layout.lineCount - 1, visibleEnd = true)
        // One layer per glyph, placed from the single layout, so each can blur on its own.
        Box(Modifier.fillMaxWidth().height(with(density) { layout.size.height.toDp() })) {
            var i = 0
            for (offset in 0 until visibleEnd) {
                val ch = shown[offset]
                if (ch.isWhitespace()) continue
                val box = layout.getBoundingBox(offset)
                val idx = i++
                key(shown, offset) {
                    Text(ch.toString(), style = styled, maxLines = 1, softWrap = false, modifier = Modifier
                        .offset { IntOffset(box.left.roundToInt(), box.top.roundToInt()) }
                        .graphicsLayer {
                            val t = clock.value
                            when (phase) {
                                Phase.In -> {
                                    // ytmnp-char-in: from opacity 0, translateY(.55em) rotate(10deg) scale(.7) blur(10px); opaque by 55%
                                    val raw = ((t - (min(idx * 24, 650) + 60)) / 1000f).coerceIn(0f, 1f)
                                    val e = Ease.Spring.transform(raw)
                                    alpha = Ease.Spring.transform((raw / 0.55f).coerceAtMost(1f)).coerceIn(0f, 1f)
                                    translationY = (1 - e) * 0.55f * em
                                    rotationZ = (1 - e) * 10f
                                    scaleX = 0.7f + 0.3f * e; scaleY = scaleX
                                    cssBlur(10.px, 1 - e)
                                }
                                Phase.Out -> {
                                    // ytmnp-char-out: to opacity 0, translateY(−.45em) rotate(−6deg) scale(.85) blur(8px)
                                    val raw = ((t - min(idx * 7, 140)) / 340f).coerceIn(0f, 1f)
                                    val e = Ease.Exit.transform(raw)
                                    alpha = 1 - e
                                    translationY = -0.45f * em * e
                                    rotationZ = -6f * e
                                    scaleX = 1f - 0.15f * e; scaleY = scaleX
                                    cssBlur(8.px, e)
                                }
                                Phase.Still -> { alpha = 1f; translationY = 0f; rotationZ = 0f; scaleX = 1f; scaleY = 1f; renderEffect = null }
                            }
                        })
                }
            }
        }
    }
}

/**
 * Artist / album: fade out (.3 s, rising 14px), then soft-in after [delayMs]
 * (1 s spring from 20px below, letter-spacing .14em settling to normal).
 */
@Composable
fun SoftText(text: String, style: TextStyle, delayMs: Int, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(text) }
    val inP = remember { Animatable(0f) }
    val outP = remember { Animatable(0f) }
    LaunchedEffect(text) {
        if (text != shown) {
            outP.snapTo(0f)
            outP.animateTo(1f, tween(300, easing = Ease.Exit))
            // the web swaps all text at 460 ms; the soft-in delay is counted from then
            delay(160)
            shown = text
        }
        outP.snapTo(0f)
        inP.snapTo(0f)
        delay(delayMs.toLong())
        inP.animateTo(1f, tween(1000, easing = Ease.Spring))
    }
    val e = inP.value
    val spacing = style.letterSpacing.let { if (it.isEm) it.value else 0f } + 0.14f * (1 - e).coerceAtLeast(0f)
    Text(shown, modifier.graphicsLayer {
        val o = outP.value
        alpha = e.coerceIn(0f, 1f) * (1 - o)
        translationY = (1 - e) * 20.px.toPx() - o * 14.px.toPx()
        cssBlur(if (o > 0f) 6.px else 8.px, if (o > 0f) o else 1 - e)
    }, style = style.copy(letterSpacing = spacing.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * Rolling digits: each changed character rolls (out .38 s, in .6 s spring, both
 * from/to .6em and scale .8), staggered 40 ms from the right. [down] rolls the
 * other way (seeking back, a shorter song).
 */
@Composable
fun RollingText(text: String, style: TextStyle, down: Boolean = false, modifier: Modifier = Modifier) {
    var prev by remember { mutableStateOf(text) }
    // Delays for this change, computed right-to-left over changed characters only.
    val delays = remember(text) {
        val d = IntArray(text.length)
        var k = 0
        for (i in text.indices.reversed()) {
            val j = i - (text.length - prev.length) // aligned index in the previous string
            if (j !in prev.indices || prev[j] != text[i]) d[i] = 40 * k++
        }
        d
    }
    LaunchedEffect(text) { prev = text }
    Row(modifier) {
        for (i in text.indices) {
            key(text.length - 1 - i) { RollSlot(text[i], delays[i], down, style) }
        }
    }
}

@Composable
private fun RollSlot(c: Char, delayMs: Int, down: Boolean, style: TextStyle) {
    var cur by remember { mutableStateOf(c) }
    var old by remember { mutableStateOf<Char?>(null) }
    val pin = remember { Animatable(1f) }
    val pout = remember { Animatable(1f) }
    LaunchedEffect(c) {
        if (c == cur) return@LaunchedEffect
        old = cur; cur = c
        pin.snapTo(0f); pout.snapTo(0f)
        delay(delayMs.toLong())
        coroutineScope {
            launch { pout.animateTo(1f, tween(380, easing = Ease.Exit)) }
            launch { pin.animateTo(1f, tween(600, easing = Ease.Spring)) }
        }
        old = null
    }
    val density = LocalDensity.current
    val em = with(density) { style.fontSize.toPx() }
    val dir = if (down) -1f else 1f
    Box {
        old?.let { o ->
            Text(o.toString(), style = style, modifier = Modifier.graphicsLayer {
                val p = pout.value
                alpha = 1 - p; translationY = -dir * 0.6f * em * p
                scaleX = 1 - 0.2f * p; scaleY = scaleX
                cssBlur(4.px, p)
            })
        }
        Text(cur.toString(), style = style, modifier = Modifier.graphicsLayer {
            val p = pin.value
            alpha = p.coerceIn(0f, 1f); translationY = dir * 0.6f * em * (1 - p)
            scaleX = 0.8f + 0.2f * p; scaleY = scaleX
            cssBlur(4.px, 1 - p)
        })
    }
}
