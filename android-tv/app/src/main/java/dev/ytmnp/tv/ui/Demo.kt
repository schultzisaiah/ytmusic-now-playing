package dev.ytmnp.tv.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dev.ytmnp.tv.media.NowPlaying
import dev.ytmnp.tv.media.Playback
import dev.ytmnp.tv.media.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.sin

/**
 * Made-up songs for the settings screen's preview when nothing is playing: Mock Music's
 * songs, with its covers (tools/make_assets.py) drawn in code, so nothing real ships.
 * They take turns every [TURN_MS], which shows off the song change too.
 */
object Demo {
    const val PKG = "dev.ytmnp.tv.demo"
    private const val TURN_MS = 16_000L

    private class Song(val title: String, val artist: String, val album: String, val year: Long, val secs: Int, val cover: () -> Bitmap)

    private val songs = listOf(
        Song("Glass Harbor", "The Midnight Orchard", "Neon Tide", 2026, 203, ::neon),
        Song("Morning Signal", "Analog Saints", "Field Notes", 2025, 185, ::field),
        Song("Open Water", "Hollow Pines", "Copper Sky", 2026, 231, ::orbit),
    )
    private val covers = arrayOfNulls<Bitmap>(songs.size)

    /** The demo "session": a new song every [TURN_MS], playing from a little way in. */
    @Composable
    fun rememberNowPlaying(): NowPlaying? {
        val np by produceState<NowPlaying?>(null) {
            var i = 0
            while (true) {
                value = withContext(Dispatchers.Default) { nowPlaying(i) }
                delay(TURN_MS)
                i = (i + 1) % songs.size
            }
        }
        return np
    }

    private fun nowPlaying(i: Int): NowPlaying {
        val s = songs[i]
        val art = covers[i] ?: s.cover().also { covers[i] = it }
        return NowPlaying(
            pkg = PKG,
            track = Track("demo:$i", s.title, s.artist, s.album, s.year, s.secs * 1000L, art, artSig = i + 1),
            playback = Playback(playing = true, positionMs = 38_000L + i * 21_000L, updatedAt = SystemClock.elapsedRealtime(), speed = 1f),
            canSeek = false, queue = null, activeQueueId = -1,
            like = null, dislike = null, liked = false, disliked = false,
        )
    }

    private const val S = 384

    /** Magenta/cyan flowing bands with a sun. */
    private fun neon(): Bitmap {
        val px = IntArray(S * S)
        for (y in 0 until S) for (x in 0 until S) {
            val xx = x / S.toFloat(); val yy = y / S.toFloat()
            val w = sin(xx * 9 + sin(yy * 5) * 2) * 0.5f + 0.5f
            val r = 40 + 200 * w * (1 - yy) + 30
            val g = 30 + 60 * yy + 150 * (1 - w) * yy
            val b = 120 + 120 * (1 - w)
            px[y * S + x] = android.graphics.Color.rgb(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
        }
        val bmp = Bitmap.createBitmap(px, S, S, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
        val k = S / 900f
        Canvas(bmp).drawOval(RectF(560 * k, 140 * k, 800 * k, 380 * k), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(255, 214, 120) })
        return bmp
    }

    /** Ochre/green geometric shapes on cream. */
    private fun field(): Bitmap {
        val bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(android.graphics.Color.rgb(236, 226, 200))
        val cols = intArrayOf(0x2E6E50, 0xD69630, 0xBA4630, 0x1E3C5A, 0x78A06E)
        val k = S / 900f
        // Fixed placements (x, y, size) in the 900-px design.
        val spots = listOf(intArrayOf(80, 120, 300), intArrayOf(420, 90, 340), intArrayOf(560, 420, 260), intArrayOf(120, 520, 280),
            intArrayOf(360, 330, 200), intArrayOf(640, 640, 220), intArrayOf(40, 300, 180), intArrayOf(300, 640, 240), intArrayOf(600, 200, 160))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        spots.forEachIndexed { i, (x0, y0, s0) ->
            val x = x0 * k; val y = y0 * k; val s = s0 * k
            p.color = cols[i % 5] or (0xFF shl 24)
            when (i % 3) {
                0 -> c.drawOval(RectF(x, y, x + s, y + s), p)
                1 -> c.drawRect(x, y, x + s, y + s / 2, p)
                else -> c.drawPath(android.graphics.Path().apply { moveTo(x, y + s); lineTo(x + s / 2, y); lineTo(x + s, y + s); close() }, p)
            }
        }
        return bmp
    }

    /** A deep blue/violet planet with a ring. */
    private fun orbit(): Bitmap {
        val bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawPaint(Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 0f, S.toFloat(),
                android.graphics.Color.rgb(20, 15, 180), android.graphics.Color.rgb(80, 45, 60), android.graphics.Shader.TileMode.CLAMP)
        })
        val k = S / 900f
        val star = Paint().apply { color = android.graphics.Color.WHITE }
        val rnd = java.util.Random(4)
        repeat(120) { c.drawPoint(rnd.nextInt(S).toFloat(), rnd.nextInt(S).toFloat(), star) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = android.graphics.Color.rgb(140, 90, 230); c.drawOval(RectF(220 * k, 260 * k, 700 * k, 740 * k), p)
        p.color = android.graphics.Color.rgb(190, 140, 255); c.drawOval(RectF(300 * k, 330 * k, 620 * k, 560 * k), p)
        p.color = android.graphics.Color.rgb(255, 170, 90); p.style = Paint.Style.STROKE; p.strokeWidth = 14 * k
        c.drawArc(RectF(120 * k, 430 * k, 800 * k, 600 * k), 200f, 140f, false, p)
        return bmp
    }
}
