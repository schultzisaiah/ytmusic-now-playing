package dev.ytmnp.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.ytmnp.tv.media.NowPlayingRepo
import dev.ytmnp.tv.ui.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What the launcher opens: settings next to a live preview ([SettingsScreen]). "Full
 * screen" grows the preview into the now-playing screen, for music apps that keep
 * playing in the background; YouTube stops when it leaves the foreground, so for
 * YouTube the overlay ([dev.ytmnp.tv.overlay.NowPlayingOverlayService]) is the real thing.
 */
class MainActivity : ComponentActivity() {
    private val remote = Remote()
    private var fullScreen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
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
            BackHandler(fullScreen) { fullScreen = false }
            SettingsScreen(fullScreen, idle, remote.press, onFullScreen = { remote.poke(); fullScreen = true }, open = ::openSettings)
        }
        // Stay on while music plays in full screen: that's the ambient view.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                NowPlayingRepo.state.collect { s ->
                    if (s?.playback?.playing == true) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    private fun openSettings(action: String) {
        // Some TV builds lack a specific settings page; fall back to Settings itself.
        runCatching { startActivity(Intent(action)) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    override fun onStart() { super.onStart(); NowPlayingRepo.start(this) }
    override fun onStop() { NowPlayingRepo.stop(); super.onStop() }

    /** In full screen the remote drives the player (as in the overlay), not the settings list behind it. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (fullScreen && Remote.handles(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN) remote.onKeyDown(event.keyCode, event.repeatCount)
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
