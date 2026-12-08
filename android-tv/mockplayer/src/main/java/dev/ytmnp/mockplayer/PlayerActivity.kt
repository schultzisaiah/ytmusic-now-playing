package dev.ytmnp.mockplayer

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A plain "player screen", so there's something on screen like YT Music's own.
 * OK = play/pause, ◀ ▶ = previous/next. With the `awake` profile it keeps the
 * display on, the way a full-screen player might, which stops screensavers.
 */
class PlayerActivity : Activity() {
    private lateinit var art: ImageView
    private lateinit var label: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, PlayerService::class.java))
        art = ImageView(this)
        label = TextView(this).apply { setTextColor(Color.WHITE); textSize = 28f; gravity = Gravity.CENTER; setPadding(0, 48, 0, 0) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(24, 24, 24))
            addView(art, LinearLayout.LayoutParams(900, 900))
            addView(label)
        })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onPause() {
        PlayerService.instance?.onChange = null
        super.onPause()
    }

    private fun render() {
        val svc = PlayerService.instance
        if (svc == null) { art.postDelayed({ render() }, 200); return }
        svc.onChange = { runOnUiThread { render() } }
        art.setImageBitmap(svc.cover(svc.song.cover))
        label.text = "${if (svc.playing) "▶" else "❚❚"}  ${svc.song.title}\n${svc.song.artist}"
        if (PlayerService.keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val svc = PlayerService.instance ?: return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (svc.playing) svc.pause() else svc.play()
            KeyEvent.KEYCODE_DPAD_RIGHT -> svc.skip(1)
            KeyEvent.KEYCODE_DPAD_LEFT -> svc.skip(-1)
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }
}
