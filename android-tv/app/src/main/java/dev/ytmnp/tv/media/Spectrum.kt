package dev.ytmnp.tv.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.util.Log
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The system-wide output mix (audio session 0), shaped like the userscript's Web
 * Audio analyser: per-bin smoothing (0.72), a decibel window mapped to 0–1, log-
 * spaced bands from 32 Hz to 16 kHz, and the same level/peak dynamics.
 *
 * Needs RECORD_AUDIO. When it isn't granted or the device refuses, [running] stays
 * false and the visualizer is simply flat (like the web version before a gesture).
 */
class Spectrum {
    var running = false; private set
    /** Bars the visualizer currently wants (set from its width). */
    var wanted = 64
    private var viz: Visualizer? = null
    private var fft = ByteArray(0)
    private var mag = FloatArray(0)      // smoothed linear magnitude per bin
    private var norm = FloatArray(0)     // 0..1 after the dB window
    private var rateHz = 44100f

    // Per-band state, sized by the visualizer's bar count.
    var n = 0; private set
    var levels = FloatArray(0); private set
    var peaks = FloatArray(0); private set
    private var hold = FloatArray(0)
    private var vel = FloatArray(0)
    private var bands = Array(0) { FloatArray(2) }

    /** Smoothed bass energy (40–130 Hz), 0..1. Drives the cover's beat. */
    var bass = 0f; private set

    /**
     * The settings preview with nothing playing: a made-up 104-bpm groove (kick, snare,
     * off-beat hats, drifting chords) instead of the output mix, so the demo moves.
     */
    @Volatile var demo = false

    fun start(ctx: Context) {
        if (viz != null) return
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        var v: Visualizer? = null
        try {
            v = Visualizer(0)
            // Session 0's visualizer is shared by every app. If another one already has it
            // enabled, the capture size can't change: keep whatever size is in use.
            try { v.captureSize = Visualizer.getCaptureSizeRange()[1] } catch (e: IllegalStateException) {
                Log.i("YTMNP", "spectrum: output mix already tapped elsewhere; capture size stays ${v.captureSize}")
            }
            // As played, not normalized: normalized capture rescales the signal to full range
            // (like automatic gain), so quiet passages showed as loud bars that never dropped.
            v.scalingMode = Visualizer.SCALING_MODE_AS_PLAYED
            v.enabled = true
            viz = v
            fft = ByteArray(v.captureSize)
            mag = FloatArray(v.captureSize / 2)
            norm = FloatArray(v.captureSize / 2)
            rateHz = v.samplingRate / 1000f
            running = true
            Log.i("YTMNP", "spectrum: started, capture ${v.captureSize}, rate $rateHz")
        } catch (e: Throwable) {
            Log.w("YTMNP", "visualizer unavailable", e)
            v?.release()
            viz = null
            running = false
        }
    }

    fun stop() {
        viz?.release()
        viz = null
        running = false
    }

    private fun ensureBands(count: Int) {
        if (count == n && bands.size == n) return
        n = count
        levels = FloatArray(n); peaks = FloatArray(n); hold = FloatArray(n); vel = FloatArray(n)
        val size = fft.size.toFloat()
        val fmin = 32.0; val fmax = 16000.0
        bands = Array(n) { i ->
            val f0 = fmin * (fmax / fmin).pow(i.toDouble() / n)
            val f1 = fmin * (fmax / fmin).pow((i + 1.0) / n)
            floatArrayOf((f0 * size / rateHz).toFloat(), (f1 * size / rateHz).toFloat())
        }
    }

    /** One frame: read the FFT, update levels/peaks for [count] bands. Returns false when silent/off. */
    fun frame(count: Int): Boolean {
        if (demo) { demoFrame(count); return true }
        val v = viz
        if (v == null || !running) { bass *= 0.9f; decay(count); return false }
        ensureBands(count)
        if (v.getFft(fft) != Visualizer.SUCCESS) return false

        // Bin k (1..N/2-1) is (re, im) at fft[2k], fft[2k+1]; fft[0] is DC.
        val bins = mag.size
        for (k in 1 until bins) {
            val m = hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
            mag[k] = SMOOTHING * mag[k] + (1 - SMOOTHING) * m
            val db = 20f * log10(max(mag[k], 1e-3f) / 128f)
            norm[k] = ((db - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
        }

        val b0 = floor(40f * fft.size / rateHz).toInt().coerceAtLeast(1)
        val b1 = kotlin.math.ceil(130f * fft.size / rateHz).toInt().coerceAtLeast(b0 + 1)
        var sum = 0f
        for (k in b0 until b1) sum += norm[k]
        bass += (sum / (b1 - b0) - bass) * 0.35f

        for (i in 0 until n) {
            var x = sample(bands[i][0], bands[i][1])
            x = min(1f, x.pow(1.45f) * (0.88f + 0.3f * (i.toFloat() / n)))
            val l = levels[i]
            levels[i] = if (x > l) l + (x - l) * 0.6f else l - (l - x) * 0.22f
            if (levels[i] >= peaks[i]) { peaks[i] = levels[i]; hold[i] = 24f; vel[i] = 0f }
            else if (hold[i] > 0) hold[i]--
            else { vel[i] += 0.0009f; peaks[i] = max(0f, peaks[i] - vel[i]) }
        }
        return true
    }

    private fun demoFrame(count: Int) {
        if (n != count) {
            n = count
            levels = FloatArray(n); peaks = FloatArray(n); hold = FloatArray(n); vel = FloatArray(n)
            bands = Array(0) { FloatArray(2) } // the real bands are rebuilt when the tap takes over
        }
        val t = android.os.SystemClock.elapsedRealtime() / 1000.0
        val beatLen = 60.0 / 104
        val beat = floor(t / beatLen).toInt()
        val ph = ((t % beatLen) / beatLen).toFloat()
        val kick = kotlin.math.exp(-ph * 9f)
        val snare = if (beat % 2 == 1) kotlin.math.exp(-ph * 7f) else 0f
        val hat = kotlin.math.exp(-((ph + 0.5f) % 1f) * 14f)
        bass += (0.42f + 0.5f * kick - bass) * 0.35f
        for (i in 0 until n) {
            val x = i.toFloat() / n
            val wobble = (kotlin.math.sin(t * 2.1 + i * 0.7) * kotlin.math.sin(t * 1.37 + i * 0.31)).toFloat()
            val chords = 0.2f * kotlin.math.sin(t * 0.9 + x * 9).toFloat().pow(2) * kotlin.math.exp(-((x - 0.4f) / 0.2f).pow(2))
            var v = (0.6f * (1 - x).pow(0.6f) + 0.1f) * (0.82f + 0.18f * wobble) + chords +
                kick * 0.35f * (1 - x).pow(6) + snare * 0.22f * kotlin.math.exp(-((x - 0.45f) / 0.15f).pow(2)) + hat * 0.3f * x * x
            v = min(1f, v.coerceIn(0f, 1f).pow(1.45f) * (0.88f + 0.3f * x))
            val l = levels[i]
            levels[i] = if (v > l) l + (v - l) * 0.6f else l - (l - v) * 0.22f
            if (levels[i] >= peaks[i]) { peaks[i] = levels[i]; hold[i] = 24f; vel[i] = 0f }
            else if (hold[i] > 0) hold[i]--
            else { vel[i] += 0.0009f; peaks[i] = max(0f, peaks[i] - vel[i]) }
        }
    }

    private fun decay(count: Int) {
        if (n != count) return
        for (i in 0 until n) { levels[i] *= 0.9f; peaks[i] = max(0f, peaks[i] - 0.01f) }
    }

    /**
     * Max over the band's bins. With a 1024-point FFT the low bands are narrower
     * than one bin (the web uses 8192), so those interpolate at the band centre
     * instead of all reading the same bin.
     */
    private fun sample(a: Float, b: Float): Float {
        if (b - a < 1f) {
            val c = ((a + b) / 2).coerceIn(1f, (norm.size - 1).toFloat())
            val k = floor(c).toInt()
            val t = c - k
            return norm[k] * (1 - t) + norm[min(k + 1, norm.size - 1)] * t
        }
        var m = 0f
        val e = min(kotlin.math.ceil(b).toInt(), norm.size)
        for (k in max(1, floor(a).toInt()) until e) if (norm[k] > m) m = norm[k]
        return m
    }

    private fun log10(x: Float) = (ln(x.toDouble()) / ln(10.0)).toFloat()

    companion object {
        private const val SMOOTHING = 0.72f
        // Android's byte FFT has far less range than Web Audio's float one (−88…−24 dB
        // there). Full scale here is ~+3 dB (|re,im| up to 181/128); this window keeps
        // loud bass below the clip point so the bars move like the web version's.
        private const val MIN_DB = -48f
        private const val MAX_DB = 6f
    }
}
