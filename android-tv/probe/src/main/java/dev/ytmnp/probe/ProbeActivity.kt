package dev.ytmnp.probe

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.widget.ScrollView
import android.widget.TextView

/**
 * Shows the live session dump. Remote keys drive the session through the
 * standard MediaController, so we learn which controls actually work:
 *   OK = play/pause · ◀ ▶ = prev/next · 1–9 = send custom action n
 */
class ProbeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var text: TextView
    private lateinit var scroll: ScrollView
    private val viz = VisualizerProbe()
    private var lastLogged = ""
    private var lastKey = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        text = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(48, 32, 48, 32)
        }
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(text) }
        setContentView(scroll)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) viz.start()
    }

    private val tick = object : Runnable {
        override fun run() {
            val body = Probe.dump(this@ProbeActivity)
            text.text = buildString {
                appendLine("YTMNP probe  ·  OK play/pause · ◀▶ prev/next · ▲▼ scroll · 1–9 custom action")
                appendLine(viz.report())
                if (lastKey.isNotEmpty()) appendLine("last command: $lastKey")
                appendLine()
                append(body)
            }
            // Log only when something other than the position changes.
            val stable = Probe.dump(this@ProbeActivity, withPosition = false)
            if (stable != lastLogged) {
                lastLogged = stable
                stable.lines().forEach { Log.i(TAG, it) }
                Log.i(TAG, viz.report())
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) viz.start()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() { viz.stop(); super.onDestroy() }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val c = Probe.main(this)
        val t = c?.transportControls
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (c?.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING) t?.pause() else t?.play()
                lastKey = "play/pause → ${c?.packageName}"
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { t?.skipToNext(); lastKey = "next → ${c?.packageName}" }
            KeyEvent.KEYCODE_DPAD_LEFT -> { t?.skipToPrevious(); lastKey = "previous → ${c?.packageName}" }
            KeyEvent.KEYCODE_DPAD_DOWN -> { scroll.smoothScrollBy(0, 400); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { scroll.smoothScrollBy(0, -400); return true }
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                val n = keyCode - KeyEvent.KEYCODE_1
                val a = c?.playbackState?.customActions?.getOrNull(n)
                if (a != null) { t?.sendCustomAction(a, null); lastKey = "custom[${n + 1}] '${a.action}'" }
                else lastKey = "custom[${n + 1}] doesn't exist"
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        Log.i(TAG, "command: $lastKey")
        return true
    }
}
