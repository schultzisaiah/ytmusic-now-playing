package dev.ytmnp.probe

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Experiment: can a full-screen overlay sit on top of YouTube while it keeps
 * playing? (YouTube stops when another *activity* comes to the front.)
 *
 *   adb shell appops set dev.ytmnp.probe SYSTEM_ALERT_WINDOW allow
 *   adb shell am broadcast -n dev.ytmnp.probe/.OverlayReceiver -a show --ez focusable false
 *   adb shell am broadcast -n dev.ytmnp.probe/.OverlayReceiver -a hide
 *
 * focusable=false leaves YouTube with window focus (the remote still drives it);
 * focusable=true takes focus, as a real now-playing screen handling keys would.
 * Both log the session state every second under the YTMNP tag.
 */
class OverlayReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        when (intent.action) {
            "show" -> Overlay.show(app, intent.getBooleanExtra("focusable", false))
            "hide" -> Overlay.hide(app)
        }
    }
}

object Overlay {
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var text: TextView? = null

    fun show(ctx: Context, focusable: Boolean) {
        hide(ctx)
        val wm = ctx.getSystemService(WindowManager::class.java)
        val tv = TextView(ctx).apply {
            typeface = Typeface.MONOSPACE
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(64, 48, 64, 48)
        }
        val root = object : FrameLayout(ctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) Log.i(TAG, "overlay: key ${KeyEvent.keyCodeToString(event.keyCode)}")
                if (event.keyCode == KeyEvent.KEYCODE_BACK) { hide(ctx); return true }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(Color.argb(215, 20, 16, 40))
            addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            isFocusable = focusable
            isFocusableInTouchMode = focusable
        }
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_FULLSCREEN
        if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT)
        try {
            wm.addView(root, lp)
        } catch (e: Exception) {
            Log.w(TAG, "overlay: addView failed", e)
            return
        }
        if (focusable) root.requestFocus()
        view = root
        text = tv
        Log.i(TAG, "overlay: shown focusable=$focusable")
        val tick = object : Runnable {
            override fun run() {
                if (view == null) return
                val c = Probe.main(ctx)
                val line = if (c == null) "no session" else
                    "${c.packageName}  ${c.playbackState?.state}  pos=${c.playbackState?.position}  ${c.metadata?.description?.title}"
                tv.text = "YTMNP overlay test  (focusable=$focusable)\n\n$line\n\nBack closes this overlay."
                Log.i(TAG, "overlay: $line")
                main.postDelayed(this, 1000)
            }
        }
        main.post(tick)
    }

    fun hide(ctx: Context) {
        val v = view ?: return
        view = null
        text = null
        try { ctx.getSystemService(WindowManager::class.java).removeView(v) } catch (_: Exception) {}
        Log.i(TAG, "overlay: hidden")
    }
}
