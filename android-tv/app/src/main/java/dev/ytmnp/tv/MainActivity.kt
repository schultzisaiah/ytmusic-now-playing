package dev.ytmnp.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.ytmnp.tv.media.NowPlayingRepo
import dev.ytmnp.tv.ui.NowPlayingHost
import dev.ytmnp.tv.ui.Press
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The now-playing screen, opened from the launcher.
 * Remote: OK = play/pause · ◀ ▶ = previous/next · ▲ = like.
 * The controls fade after 3 s without input (ambient idle); the first key press
 * after that only wakes them.
 */
class MainActivity : ComponentActivity() {
    private var lastInput by mutableLongStateOf(SystemClock.uptimeMillis())
    private var press by mutableStateOf<Press?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The visualizer listens to the device's output mix, which Android gates behind RECORD_AUDIO.
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        setContent {
            val idle by produceState(false, lastInput) {
                value = false
                delay(IDLE_MS)
                value = true
            }
            NowPlayingHost(idle, press) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        // Stay on while music plays: this screen is the ambient view.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                NowPlayingRepo.state.collect { s ->
                    if (s?.playback?.playing == true) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    override fun onStart() { super.onStart(); NowPlayingRepo.start(this) }
    override fun onStop() { NowPlayingRepo.stop(); super.onStop() }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Without access the prompt's button needs normal focus handling.
        if (!NowPlayingRepo.access.value || NowPlayingRepo.state.value == null) return super.onKeyDown(keyCode, event)
        val wasIdle = SystemClock.uptimeMillis() - lastInput > IDLE_MS
        lastInput = SystemClock.uptimeMillis()
        val action = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> "play"
            KeyEvent.KEYCODE_DPAD_LEFT -> "prev"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "next"
            KeyEvent.KEYCODE_DPAD_UP -> "like"
            KeyEvent.KEYCODE_DPAD_DOWN -> null
            else -> return super.onKeyDown(keyCode, event)
        }
        if (wasIdle || action == null || event.repeatCount > 0) return true
        when (action) {
            "play" -> NowPlayingRepo.playPause()
            "prev" -> NowPlayingRepo.previous()
            "next" -> NowPlayingRepo.next()
            "like" -> NowPlayingRepo.like()
        }
        press = Press(action)
        return true
    }

    companion object { const val IDLE_MS = 3000L }
}
