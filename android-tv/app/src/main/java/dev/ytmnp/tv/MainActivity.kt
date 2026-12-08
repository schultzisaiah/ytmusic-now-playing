package dev.ytmnp.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.ytmnp.tv.media.NowPlayingRepo
import dev.ytmnp.tv.ui.NowPlayingHost
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The now-playing screen as an app, opened from the launcher. Useful for music apps
 * that keep playing in the background. YouTube stops when it leaves the foreground,
 * so for YouTube the overlay ([dev.ytmnp.tv.overlay.NowPlayingOverlayService]) is used.
 */
class MainActivity : ComponentActivity() {
    private val remote = Remote()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The visualizer listens to the device's output mix, which Android gates behind RECORD_AUDIO.
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        setContent {
            val idle by produceState(false, remote.lastInput) {
                value = false
                delay(Remote.IDLE_MS)
                value = true
            }
            NowPlayingHost(idle, remote.press) {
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
        // Without access (or with nothing playing) the prompt's button needs normal focus handling.
        if (!NowPlayingRepo.access.value || NowPlayingRepo.state.value == null) return super.onKeyDown(keyCode, event)
        return remote.onKeyDown(keyCode, event.repeatCount) || super.onKeyDown(keyCode, event)
    }
}
