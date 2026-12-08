package dev.ytmnp.tv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import dev.ytmnp.tv.media.NowPlaying
import dev.ytmnp.tv.media.QueueEntry

/**
 * Queue width. TV-specific: narrower than the web's --qw (clamp(300px, 27vw, 420px))
 * so the player dominates, sized so the sofa-size rows (see [Sofa]) still fit the
 * longest titles and bylines.
 */
@Composable
fun queueWidth(): Dp = (LocalConfiguration.current.screenWidthDp.dp * Sofa.QueueWidthVw).coerceIn(280.px, 400.px)

/** Queue row geometry: the web's px, scaled for the sofa. */
private val Number.rpx: Dp get() = (toFloat() * 0.5f * Sofa.QueueRowScale).dp

/** Gap between the player column and the queue (the web uses 4vw). */
const val QUEUE_GAP_VW = 2f

/** Split the session queue around the current song, like YT Music's own panel. */
class QueueParts(val past: List<QueueEntry>, val current: QueueEntry?, val next: List<QueueEntry>) {
    companion object {
        fun of(np: NowPlaying?): QueueParts? {
            val q = np?.queue ?: return null
            if (q.isEmpty()) return null
            val a = q.indexOfFirst { it.id == np.activeQueueId }
            if (a < 0) return QueueParts(emptyList(), null, q)
            return QueueParts(q.subList(maxOf(0, a - 30), a), q[a], q.subList(a + 1, q.size))
        }
    }
}

private enum class Kind { Past, Current, Next }

/**
 * The Up next panel (.np-queue): one scroller with Previously played, the current
 * song and Up next, resting on Up next with a sliver of history peeking. On the TV
 * the resting point lines up with the cover's top edge, so the two columns read as one. Rows glide
 * to their new places when the song changes (the web's FLIP, as item animations).
 *
 * Sizes are the web's, scaled for the sofa ([Sofa]); the TV drops row durations.
 *
 * Ambient idle: cards dissolve, thumbs shrink to circles, rows fade by distance,
 * history and durations disappear, the heading shrinks.
 */
@Composable
fun QueuePanel(parts: QueueParts, playing: Boolean, c: Scheme, idle: Boolean, top: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val vh = LocalConfiguration.current.screenHeightDp.dp / 100
    // .np-idle transitions: opacity 1.2s ease; sizes/padding .9s spring-soft
    val fade by animateFloatAsState(if (idle) 1f else 0f, tween(1200, easing = Ease.Css), label = "fade")
    val shape by animateFloatAsState(if (idle) 1f else 0f, tween(900, easing = Ease.SpringSoft), label = "shape")
    val noUp = parts.next.isEmpty()

    val state = rememberLazyListState()
    val hasPrev = parts.past.isNotEmpty() || parts.current != null
    // Index of the Up next heading: phead (if past) + past rows + current row.
    val headIndex = (if (parts.past.isNotEmpty()) 1 + parts.past.size else 0) + (if (parts.current != null) 1 else 0)
    val anchorKey = parts.current?.id to parts.next.size
    LaunchedEffect(anchorKey) {
        // queueAnchor(): the heading sits 30px from the top, so the end of history peeks above it.
        val offset = if (hasPrev) -with(density) { 30.px.roundToPx() } else 0
        state.animateScrollToItem(headIndex, offset)
    }

    // [top]: where the list's resting point lines up with the cover's top edge (see NowPlayingScreen).
    Box(modifier.padding(top = top, end = 32.px, bottom = vh * 17, start = 16.px)) {
        LazyColumn(
            state = state,
            userScrollEnabled = false,
            contentPadding = PaddingValues(bottom = vh * 40),
            modifier = Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // mask: linear-gradient(transparent, #000 18px, #000 70%, transparent)
                    val edge = 18.px.toPx() / size.height
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, edge to Color.Black, 0.7f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        ) {
            if (parts.past.isNotEmpty()) item(key = "phead") {
                // .np-phead: history icon + "Previously played", fades away when idle
                Row(Modifier.animateItem().padding(horizontal = 8.rpx).padding(bottom = 10.rpx).graphicsLayer { alpha = 1 - fade },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.rpx)) {
                    Icon(Icons.History, null, Modifier.size(18.rpx), tint = c.onSv)
                    Text("Previously played", style = TextStyle(fontFamily = Fonts.flex(ctx, 650, Sofa.QueueHistory.value * 2), fontWeight = FontWeight(650), fontSize = Sofa.QueueHistory, color = c.onSv))
                }
            }
            parts.past.forEachIndexed { k, e ->
                item(key = e.id) {
                    QueueRow(e, Kind.Past, first = k == 0, last = k == parts.past.lastIndex, index = 0, playing, c, fade, shape,
                        Modifier.animateItem(placementSpec = tween(520, easing = Ease.SpringSoft)).padding(top = if (k == 0) 0.dp else 3.rpx))
                }
            }
            parts.current?.let { e ->
                item(key = e.id) {
                    QueueRow(e, Kind.Current, first = true, last = true, index = 0, playing, c, fade, shape,
                        Modifier.animateItem(placementSpec = tween(520, easing = Ease.SpringSoft)).padding(top = if (parts.past.isEmpty()) 0.dp else 8.rpx + 3.rpx))
                }
            }
            item(key = "uphead") {
                // .np-qheadrow / .np-qhead: "Up next", shrinking and dimming when idle (gone at the end of the queue)
                Text("Up next", Modifier.animateItem(placementSpec = tween(520, easing = Ease.SpringSoft))
                    .padding(top = if (hasPrev) 14.rpx else 0.dp, bottom = 14.rpx, start = 8.rpx, end = 4.rpx)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        val s = 1f - 0.18f * shape
                        scaleX = s; scaleY = s
                        alpha = 1f - (if (noUp) 1f else 0.45f) * fade
                    },
                    style = TextStyle(fontFamily = Fonts.flex(ctx, 650, Sofa.QueueHeading.value * 2), fontWeight = FontWeight(650), fontSize = Sofa.QueueHeading, color = c.onS))
            }
            parts.next.forEachIndexed { i, e ->
                item(key = e.id) {
                    QueueRow(e, Kind.Next, first = i == 0, last = i == parts.next.lastIndex, index = i, playing, c, fade, shape,
                        Modifier.animateItem(placementSpec = tween(520, easing = Ease.SpringSoft)).padding(top = if (i == 0) 0.dp else 3.rpx))
                }
            }
            if (noUp) item(key = "empty") {
                // .np-qempty
                Text("Nothing queued", Modifier.animateItem().fillMaxWidth().graphicsLayer { alpha = 1 - fade }
                    .background(c.s1.copy(alpha = 0.78f), RoundedCornerShape(26.rpx)).padding(horizontal = 18.rpx, vertical = 14.rpx),
                    style = TextStyle(fontFamily = Fonts.flex(ctx, 400, Sofa.QueueEmpty.value * 2), fontSize = Sofa.QueueEmpty, lineHeight = 1.4.em, color = c.onSv))
            }
        }
    }
}

/**
 * .np-qitem: 52px thumb · title/byline · duration, on a translucent card whose
 * corners round off at the ends of each group. The current song is tinted with
 * primary, has a round thumb and a mini equalizer; past songs are dimmed.
 */
@Composable
private fun QueueRow(e: QueueEntry, kind: Kind, first: Boolean, last: Boolean, index: Int, playing: Boolean,
                     c: Scheme, fade: Float, shape: Float, modifier: Modifier) {
    val ctx = LocalContext.current
    val next = kind == Kind.Next
    val current = kind == Kind.Current
    val r = 6.rpx; val big = 26.rpx
    val cardShape = if (current) RoundedCornerShape(big) else RoundedCornerShape(
        topStart = if (first) big else r, topEnd = if (first) big else r,
        bottomStart = if (last) big else r, bottomEnd = if (last) big else r)
    val bg = when (kind) {
        Kind.Current -> lerp(c.s1, c.p, 0.18f)
        Kind.Past -> c.s1.copy(alpha = 0.78f)
        Kind.Next -> c.s1.copy(alpha = 0.78f * (1 - fade))
    }
    // Idle: rows (not history) fade with distance: clamp(0, .86 − i·.15, 1)
    val rowAlpha = when (kind) {
        Kind.Past -> 1 - fade
        Kind.Current -> 1 - fade
        Kind.Next -> 1f + ((0.86f - index * 0.15f).coerceIn(0f, 1f) - 1f) * fade
    }
    val vpad = if (next) lerp(10.rpx, 6.rpx, shape) else 10.rpx
    val thumb = if (next) lerp(52.rpx, 40.rpx, shape) else 52.rpx
    val thumbR = when {
        current -> thumb / 2
        next -> lerp(14.rpx, 20.rpx, shape)
        else -> 14.rpx
    }
    val dim = if (kind == Kind.Past) 0.62f else 1f

    Row(modifier.fillMaxWidth().graphicsLayer { alpha = rowAlpha }
        .background(bg, cardShape)
        // Without durations the row end only needs the same inset as its start (web: 16px for the duration).
        .padding(start = 10.rpx, end = if (Sofa.QueueDurations) 16.rpx else 10.rpx, top = vpad, bottom = vpad),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.rpx)) {
        Box(Modifier.width(52.rpx).height(thumb), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.size(thumb).graphicsLayer { alpha = dim }.clip(RoundedCornerShape(thumbR)).background(c.s3)) {
                e.icon?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
        Column(Modifier.weight(1f).graphicsLayer { alpha = dim }) {
            Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Fonts.flex(ctx, 600, Sofa.QueueTitle.value * 2),
                fontWeight = FontWeight(600), fontSize = Sofa.QueueTitle, color = if (current) c.p else c.onS))
            Text(e.artist, Modifier.padding(top = 2.rpx), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Fonts.flex(ctx, 400, Sofa.QueueByline.value * 2), fontSize = Sofa.QueueByline, color = c.onSv))
        }
        if (current) EqMini(playing, c.p, Modifier.graphicsLayer { alpha = 1 - fade })
        else if (Sofa.QueueDurations && e.durMs > 0) Text(time(e.durMs), Modifier.graphicsLayer { alpha = 1 - fade },
            style = TextStyle(fontFamily = Fonts.flex(ctx, 500, 13f), fontSize = 13.pxSp, color = c.onSv, fontFeatureSettings = "tnum"))
    }
}

/** .np-eqmini: three 3px bars bouncing (1 s, offset −.4 s / −.7 s); resting low when paused. */
@Composable
private fun EqMini(playing: Boolean, color: Color, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "eq")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Row(modifier.height(14.rpx), horizontalArrangement = Arrangement.spacedBy(2.rpx), verticalAlignment = Alignment.Bottom) {
        for (delay in floatArrayOf(0f, 0.4f, 0.7f)) {
            Box(Modifier.width(3.rpx).fillMaxHeight().graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 1f)
                // ytmnp-eq: scaleY .3 → 1 → .3, ease-in-out
                val x = (p + delay) % 1f
                val k = if (x < 0.5f) x / 0.5f else (1 - x) / 0.5f
                scaleY = if (playing) 0.3f + 0.7f * Ease.CssInOut.transform(k) else 0.3f
            }.background(color, RoundedCornerShape(2.rpx)))
        }
    }
}
