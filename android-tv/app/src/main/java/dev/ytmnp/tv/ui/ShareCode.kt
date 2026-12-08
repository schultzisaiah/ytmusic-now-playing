package dev.ytmnp.tv.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import dev.ytmnp.tv.media.NowPlaying
import dev.ytmnp.tv.media.SongLink
import kotlinx.coroutines.withTimeoutOrNull

/** How long the share code stays up after opening, a song change, or the last remote press. */
private const val SHOW_MS = 20_000L

/**
 * A QR code for the playing song, so a guest can open it on their phone: song.link when
 * the album matched on iTunes, else a YouTube Music search (see [SongLink]).
 *
 * Styled like the overlay's other surfaces: light dots on a translucent dark tonal card
 * (an inverted code, which phone cameras read), with the three finder patterns in the
 * cover's primary color, the hue of the artist name and progress bar. Burn-in: it's only up for [SHOW_MS] after opening, each song change and
 * remote input, then fades; its pattern and colors change with every song, and it
 * drifts with the rest of the screen.
 */
@Composable
fun ShareCode(np: NowPlaying?, c: Scheme, idle: Boolean, tick: State<Long>, modifier: Modifier = Modifier) {
    val track = np?.track ?: return
    if (track.title.isBlank()) return
    val ctx = LocalContext.current
    val url by produceState<String?>(null, track.id) {
        value = null
        value = withTimeoutOrNull(8000) { SongLink.url(ctx, track.artist, track.album, track.title, track.art) }
            ?: SongLink.search(track.title, track.artist)
    }
    // Restart the timer on open, on a song change, and when the controls fade after a press.
    var since by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(track.id, idle) { since = SystemClock.uptimeMillis() }
    val shown by remember { derivedStateOf { tick.value; !idle || SystemClock.uptimeMillis() - since < SHOW_MS } }
    val alpha by animateFloatAsState(if (shown && url != null) 1f else 0f, tween(if (shown) 700 else 1200, easing = Ease.Css), label = "share")
    val code = remember(url) { url?.let { runCatching { Encoder.encode(it, ErrorCorrectionLevel.M).matrix }.getOrNull() } }
    if (code == null || alpha == 0f) return

    val card = lerp(c.s, Color.Black, 0.2f).copy(alpha = 0.5f)   // a deep, see-through surface tone
    val ink = c.onS.copy(alpha = 0.88f)                          // the screen's text color
    val accent = c.p                                             // the cover's primary
    Column(modifier.graphicsLayer { this.alpha = alpha }, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(CARD).background(card, RoundedCornerShape(16.dp))) {
            Canvas(Modifier.size(CARD)) {
                val n = code.width
                val cell = size.width / (n + 6)        // a 3-module quiet zone on each side
                val o = cell * 3
                fun finder(x: Int, y: Int) = x < 7 && y < 7 || x >= n - 7 && y < 7 || x < 7 && y >= n - 7
                for (y in 0 until n) for (x in 0 until n) {
                    if (code.get(x, y).toInt() != 1 || finder(x, y)) continue
                    drawCircle(ink, cell * 0.40f, Offset(o + (x + 0.5f) * cell, o + (y + 0.5f) * cell))
                }
                for ((fx, fy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
                    val tl = Offset(o + fx * cell, o + fy * cell)
                    // A ring and a centre, as outlines over the card (not painted card color, which is see-through).
                    drawRoundRect(accent, tl + Offset(cell / 2, cell / 2), Size(cell * 6, cell * 6), CornerRadius(cell * 1.9f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(cell))
                    drawRoundRect(accent, tl + Offset(cell * 2, cell * 2), Size(cell * 3, cell * 3), CornerRadius(cell * 1f))
                }
            }
        }
        Text("Scan for this song", style = TextStyle(fontFamily = Fonts.flex(ctx, 500, 22f), fontSize = 11.sp, color = c.onSv))
    }
}

private val CARD = 100.dp
