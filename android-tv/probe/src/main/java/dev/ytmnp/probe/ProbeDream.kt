package dev.ytmnp.probe

import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.util.Log
import android.widget.TextView

/** Minimal screensaver: logs when it starts and shows the session dump. */
class ProbeDream : DreamService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var text: TextView

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        text = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.BLACK)
            setPadding(48, 32, 48, 32)
        }
        setContentView(text)
    }

    private val tick = object : Runnable {
        override fun run() {
            text.text = "YTMNP probe screensaver\n\n" + Probe.dump(this@ProbeDream)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        Log.i(TAG, "DREAM STARTED")
        Probe.dump(this, withPosition = false).lines().forEach { Log.i(TAG, "dream: $it") }
        handler.post(tick)
    }

    override fun onDreamingStopped() {
        Log.i(TAG, "DREAM STOPPED")
        handler.removeCallbacks(tick)
        super.onDreamingStopped()
    }
}
