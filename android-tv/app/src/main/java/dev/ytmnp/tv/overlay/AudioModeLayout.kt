package dev.ytmnp.tv.overlay

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Recognises YouTube's audio-mode player screen in a small (96×54) screenshot: a flat
 * background (the four edge bands are each nearly one color, and the same color) around
 * a card with real image detail in the middle.
 *
 * Full-screen video fails the edges test; letterboxed video fails on its top/bottom or
 * left/right content; a protected video that screenshots as black fails the centre test.
 */
object AudioModeLayout {
    private class Stats(val r: Float, val g: Float, val b: Float, val spread: Float)

    private fun stats(b: Bitmap, x0: Float, y0: Float, x1: Float, y1: Float): Stats {
        val xs = (b.width * x0).toInt() until (b.width * x1).toInt()
        val ys = (b.height * y0).toInt() until (b.height * y1).toInt()
        var n = 0; var sr = 0.0; var sg = 0.0; var sb = 0.0; var qr = 0.0; var qg = 0.0; var qb = 0.0
        for (y in ys) for (x in xs) {
            val p = b.getPixel(x, y)
            val r = (p shr 16 and 255).toDouble(); val g = (p shr 8 and 255).toDouble(); val bl = (p and 255).toDouble()
            sr += r; sg += g; sb += bl; qr += r * r; qg += g * g; qb += bl * bl; n++
        }
        if (n == 0) return Stats(0f, 0f, 0f, 0f)
        val mr = sr / n; val mg = sg / n; val mb = sb / n
        val spread = sqrt(((qr / n - mr * mr) + (qg / n - mg * mg) + (qb / n - mb * mb)) / 3).toFloat()
        return Stats(mr.toFloat(), mg.toFloat(), mb.toFloat(), spread)
    }

    fun matches(b: Bitmap): Boolean {
        // Edge bands, clear of the centred card (which spans ~33–67% × 26–60%).
        val bands = listOf(
            stats(b, 0.02f, 0.05f, 0.25f, 0.95f),  // left
            stats(b, 0.75f, 0.05f, 0.98f, 0.95f),  // right
            stats(b, 0.25f, 0.02f, 0.75f, 0.18f),  // top
            stats(b, 0.25f, 0.82f, 0.75f, 0.98f),  // bottom (below the title and channel)
        )
        val centre = stats(b, 0.36f, 0.30f, 0.64f, 0.56f)
        val flat = bands.all { it.spread < 8f }
        val sameColor = bands.all { s -> bands.all { t -> abs(s.r - t.r) + abs(s.g - t.g) + abs(s.b - t.b) < 30f } }
        val detail = centre.spread > 18f
        return flat && sameColor && detail
    }
}

/**
 * Tells a moving picture from a still screen with two small (192×108) screenshots taken
 * a moment apart: the share of pixels that changed noticeably. Video changes far more than
 * [MOVING], even a talking head in front of a plain wall.
 *
 * The band under the centred card ([TEXT_TOP]–[TEXT_BOTTOM] of the height) is left out:
 * YouTube's player scrolls a long title there. Measured on the Streamer in audio mode: 0.67%
 * changed over the whole screen, nearly all in rows 64–68%; 0.05% without the band.
 */
object ScreenMotion {
    const val W = 192
    const val H = 108
    /** A pixel counts as changed past this summed RGB difference (ignores dithering and scaling noise). */
    private const val PIXEL = 30
    /** Moving if more than this share of the measured pixels changed (~70 px). */
    const val MOVING = 0.004f
    /** The title and channel under the card, where YouTube scrolls a long title. */
    private const val TEXT_TOP = 0.60f
    private const val TEXT_BOTTOM = 0.76f

    fun changed(a: Bitmap, b: Bitmap): Float {
        val pa = IntArray(W * H).also { a.getPixels(it, 0, W, 0, 0, W, H) }
        val pb = IntArray(W * H).also { b.getPixels(it, 0, W, 0, 0, W, H) }
        val skip = (H * TEXT_TOP).toInt() until (H * TEXT_BOTTOM).toInt()
        var count = 0
        var n = 0
        for (y in 0 until H) {
            if (y in skip) continue
            for (x in 0 until W) {
                val p = pa[y * W + x]; val q = pb[y * W + x]
                val d = abs((p shr 16 and 255) - (q shr 16 and 255)) + abs((p shr 8 and 255) - (q shr 8 and 255)) + abs((p and 255) - (q and 255))
                if (d > PIXEL) count++
                n++
            }
        }
        return count.toFloat() / n
    }
}
