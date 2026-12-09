package dev.ytmnp.tv

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.ytmnp.tv.media.NowPlayingRepo
import dev.ytmnp.tv.ui.Press

/**
 * Remote input for the now-playing screen, shared by the app and the overlay.
 * OK = play/pause · ◀ ▶ = previous/next · ▲ = like. The controls fade after 3 s
 * without input (ambient idle); the first press after that only wakes them, except OK,
 * which always plays/pauses at once. (TV departure from the web: the Streamer's remote has
 * no play/pause button, and the screen is idle nearly all the time, so pausing took two presses.)
 */
class Remote {
    var lastInput by mutableLongStateOf(SystemClock.uptimeMillis())
        private set
    var press by mutableStateOf<Press?>(null)
        private set

    fun poke() { lastInput = SystemClock.uptimeMillis() }

    /** Handles a key-down for the screen. Returns false for keys it doesn't use. */
    fun onKeyDown(keyCode: Int, repeatCount: Int): Boolean {
        val wasIdle = SystemClock.uptimeMillis() - lastInput > IDLE_MS
        val action = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> "play"
            KeyEvent.KEYCODE_DPAD_LEFT -> "prev"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "next"
            KeyEvent.KEYCODE_DPAD_UP -> "like"
            KeyEvent.KEYCODE_DPAD_DOWN -> null
            else -> return false
        }
        poke()
        if ((wasIdle && action != "play") || action == null || repeatCount > 0) return true
        when (action) {
            "play" -> NowPlayingRepo.playPause()
            "prev" -> NowPlayingRepo.previous()
            "next" -> NowPlayingRepo.next()
            "like" -> NowPlayingRepo.like()
        }
        press = Press(action)
        return true
    }

    companion object {
        /** Controls fade after this long without input (the web's idleMs). */
        const val IDLE_MS = 3000L

        fun handles(keyCode: Int) = keyCode in setOf(
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)
    }
}
