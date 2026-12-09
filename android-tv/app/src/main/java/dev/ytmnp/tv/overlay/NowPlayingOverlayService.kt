package dev.ytmnp.tv.overlay

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.ytmnp.tv.Prefs
import dev.ytmnp.tv.Remote
import dev.ytmnp.tv.media.NowPlayingRepo
import dev.ytmnp.tv.ui.NowPlayingHost
import kotlinx.coroutines.delay

/**
 * Now Playing as an overlay on top of whatever is playing.
 *
 * YouTube (which plays YouTube Music on Google TV) stops as soon as another activity
 * or a screensaver comes to the front, and keeps the screen awake while it plays, so
 * neither a normal screen nor a DreamService can show over it. An accessibility
 * overlay can: YouTube stays in front and keeps playing underneath.
 *
 * The service sees every remote key, which gives a real idle timer: once you've
 * settled into listening (something playing and no remote press for [settleMs], 8 s by
 * default; both are settings) and the screen holds still (music, not a video: see
 * [lookAtScreen]), the overlay appears. Dismissing it with Back keeps it away for the rest
 * of the track. While it's up the service handles the remote itself (OK, ◀ ▶, ▲, like the
 * app) so YouTube never sees those keys; Back dismisses it, and Home or other
 * navigation keys dismiss it and pass through. Media keys always pass through.
 *
 * The window is not focusable, so YouTube keeps window focus and doesn't pause.
 *
 * Testing (shell only: the receiver requires android.permission.DUMP):
 *   adb shell am broadcast -a dev.ytmnp.tv.OVERLAY --es do show|hide
 *   adb shell am broadcast -a dev.ytmnp.tv.OVERLAY --es do idle --ei seconds 8
 */
class NowPlayingOverlayService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val remote = Remote()
    private var window: OverlayWindow? = null
    private var lastKey = SystemClock.uptimeMillis()
    /** Debug override for the settle time (adb `--es do idle`); otherwise it's the setting. */
    private var settleOverrideMs: Long? = null
    private val settleMs get() = settleOverrideMs ?: Prefs.settleSec.value * 1000L
    private var nothingSince = 0L
    private var pausedSince = 0L
    private var heldBack = 0L
    /** After Back: no auto-open for the rest of this track. */
    private var snoozeTrack: String? = null

    override fun onServiceConnected() {
        // Belt and braces: also request key filtering at runtime (the XML declares it too).
        serviceInfo = serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS }
        Log.i(TAG, "overlay service flags=${serviceInfo.flags} capabilities=${serviceInfo.capabilities}")
        Prefs.init(this)
        NowPlayingRepo.start(this)
        registerReceiver(debug, IntentFilter(ACTION), "android.permission.DUMP", main, Context.RECEIVER_EXPORTED)
        main.post(check)
        Log.i(TAG, "overlay service connected; opens after ${settleMs / 1000}s settled")
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(debug) }
        window?.remove(immediately = true)
        window = null
        NowPlayingRepo.stop()
        super.onDestroy()
    }

    /**
     * The app in front, from window changes. Only activities count: the volume panel, toasts,
     * dialogs and our own overlay also send window events but don't change what you're using.
     * Null until the first one arrives (then opening isn't held back on it).
     */
    private var foreground: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        // Needs the package to be visible to us (<queries> in the manifest), or this fails for real apps too.
        val activity = runCatching { packageManager.getActivityInfo(android.content.ComponentName(pkg, cls), 0) }.isSuccess
        if (activity && pkg != foreground) { foreground = pkg; Log.i(TAG, "foreground: $pkg") }
        else if (!activity && pkg != skipped) { skipped = pkg; Log.i(TAG, "window event not an activity, ignored: $pkg/$cls") }
    }
    private var skipped: String? = null

    /** Whether the player's own app is the one in front (YouTube Music plays inside YouTube, so they count as one). */
    private fun playerInFront(sessionPkg: String): Boolean {
        val fg = foreground ?: return true
        fun family(p: String) = if (p.startsWith("com.google.android.youtube")) "youtube" else p
        return family(fg) == family(sessionPkg)
    }
    override fun onInterrupt() {}

    override fun onKeyEvent(event: KeyEvent): Boolean {
        lastKey = SystemClock.uptimeMillis()
        Log.i(TAG, "key ${KeyEvent.keyCodeToString(event.keyCode)} ${event.action} overlay=${window != null}")
        if (window == null) return false // not showing: every key goes to the TV as usual
        val code = event.keyCode
        return when {
            isMediaKey(code) -> { remote.poke(); false }
            code == KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_UP) { snooze(); hide() }
                true
            }
            Remote.handles(code) -> {
                if (event.action == KeyEvent.ACTION_DOWN) remote.onKeyDown(code, event.repeatCount)
                true
            }
            else -> {
                // Home, Guide, Settings, app buttons…: get out of the way and let them through.
                if (event.action == KeyEvent.ACTION_DOWN) hide()
                false
            }
        }
    }

    /** Every second: open once settled into a music track; close if nothing is playing any more. */
    private val check = object : Runnable {
        override fun run() {
            val np = NowPlayingRepo.state.value
            // Music only: YouTube plays videos through the same session, and watching a video
            // looks exactly like "idle while playing". YouTube Music tracks carry an album;
            // videos don't, unless YouTube is playing them in audio mode (see lookAtScreen).
            val music = np != null && (np.track.album.isNotBlank() || np.track.id == audioModeTrack)
            val playing = np?.playback?.playing == true
            val now = SystemClock.uptimeMillis()
            val interactive = getSystemService(PowerManager::class.java).isInteractive
            // Back's snooze lasts for that track only: a different one ends it (so going back to it later opens again).
            if (snoozeTrack != null && np != null && np.track.id != snoozeTrack) snoozeTrack = null
            val snoozed = snoozeTrack != null && np?.track?.id == snoozeTrack
            // Turned off in the app's settings: never opens by itself. Only over the player's own
            // app: music keeps playing while you browse or sit in Settings, and that's no time to pop up.
            val ready = window == null && Prefs.autoOpen.value && playing && interactive && !snoozed &&
                now - lastKey >= settleMs && np != null
            val settled = ready && playerInFront(np!!.pkg)
            // Say once per settle when it's only the app in front holding it back (it fails silently otherwise).
            if (ready && !settled && heldBack != lastKey) { heldBack = lastKey; Log.i(TAG, "overlay: not opening, $foreground is in front (player: ${np?.pkg})") }
            if (settled && np != null && checkedSettle != lastKey to np.track.id) {
                // One look per settle (and per track): a still screen (and, without an album,
                // YouTube's audio-mode layout) opens it; otherwise wait for the next settle.
                checkedSettle = lastKey to np.track.id
                lookAtScreen(np.track.id, lastKey, needAudioLayout = np.track.album.isBlank())
            }
            if (window != null) {
                nothingSince = if (np == null) (if (nothingSince == 0L) now else nothingSince) else 0L
                pausedSince = if (np != null && !playing) (if (pausedSince == 0L) now else pausedSince) else 0L
                if (nothingSince != 0L && now - nothingSince > 10_000) hide()
                // Paused (from a phone, the queue ran out, YouTube's "still watching?"): don't sit
                // there keeping the TV awake over a prompt you can't see. Resuming opens it again.
                else if (pausedSince != 0L && now - pausedSince > PAUSED_CLOSE_MS) { Log.i(TAG, "overlay: paused a while, closing"); hide() }
                // Playback moved on to a video (no album, not audio mode): get out of the way.
                else if (np != null && !music) { Log.i(TAG, "overlay: not a music track, closing"); hide() }
            }
            main.postDelayed(this, 1000)
        }
    }

    /** The track recognised as playing in YouTube's audio mode (treated as music). */
    private var audioModeTrack: String? = null
    private var checkedSettle: Pair<Long, String>? = null

    /**
     * Looks at the screen before opening, since the session alone can't tell listening from
     * watching: YouTube plays videos (podcasts too) through the same session, sometimes
     * with an album. Opens only if the picture holds still across [STILL_SHOTS] screenshots
     * [STILL_GAP_MS] apart, and, for a track without an album, if the first one shows
     * YouTube's audio-mode layout (a flat background with the thumbnail as a card in the
     * middle). The screenshots are small copies, analysed on the device and discarded.
     */
    private fun lookAtScreen(trackId: String, settledAt: Long, needAudioLayout: Boolean) {
        val title = NowPlayingRepo.state.value?.track?.title
        val shots = ArrayList<android.graphics.Bitmap>()
        fun stillCurrent() = window == null && lastKey == settledAt && NowPlayingRepo.state.value?.track?.id == trackId
        fun next() {
            screenshot { shot ->
                if (shot == null || !stillCurrent()) return@screenshot
                if (shots.isEmpty() && needAudioLayout) {
                    val audio = AudioModeLayout.matches(android.graphics.Bitmap.createScaledBitmap(shot, 96, 54, true))
                    Log.i(TAG, "overlay: audio-mode check for '$title': ${if (audio) "yes" else "no"}")
                    if (!audio) return@screenshot
                }
                val moved = shots.lastOrNull()?.let { ScreenMotion.changed(it, shot) }
                if (moved != null && moved > ScreenMotion.MOVING) {
                    Log.i(TAG, "overlay: '$title' is a moving picture (${"%.1f".format(moved * 100)}% changed), not opening")
                    return@screenshot
                }
                shots += shot
                if (shots.size < STILL_SHOTS) { main.postDelayed({ if (stillCurrent()) next() }, STILL_GAP_MS); return@screenshot }
                Log.i(TAG, "overlay: '$title' holds still, opening")
                if (needAudioLayout) audioModeTrack = trackId
                show()
            }
        }
        next()
    }

    /** One screenshot as a small software bitmap ([ScreenMotion.W]×[ScreenMotion.H]), or null. */
    private fun screenshot(then: (android.graphics.Bitmap?) -> Unit) {
        takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(shot: ScreenshotResult) {
                val hw = shot.hardwareBuffer
                val small = try {
                    android.graphics.Bitmap.wrapHardwareBuffer(hw, shot.colorSpace)?.let { full ->
                        android.graphics.Bitmap.createScaledBitmap(full.copy(android.graphics.Bitmap.Config.ARGB_8888, false),
                            ScreenMotion.W, ScreenMotion.H, true)
                    }
                } finally { hw.close() }
                then(small)
            }
            override fun onFailure(code: Int) { Log.i(TAG, "overlay: screenshot failed ($code)"); then(null) }
        })
    }

    /** Back means "not now": no opening by itself again until the next track. */
    private fun snooze() {
        snoozeTrack = NowPlayingRepo.state.value?.track?.id
        Log.i(TAG, "overlay snoozed until the next track")
    }

    private fun show() {
        if (window != null) return
        remote.poke() // open with the controls showing, then let them fade
        window = OverlayWindow(this, remote).also { it.add() }
        Log.i(TAG, "overlay shown")
    }

    private fun hide() {
        val w = window ?: return
        window = null
        lastKey = SystemClock.uptimeMillis() // the idle timer starts over
        w.remove(immediately = false)
        Log.i(TAG, "overlay hidden")
    }

    private val debug = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getStringExtra("do")) {
                "show" -> show()
                "hide" -> hide()
                "perf" -> { dev.ytmnp.tv.ui.Perf.off = i.getIntExtra("off", 0); Log.i(TAG, "perf off=${dev.ytmnp.tv.ui.Perf.off}") }
                "dumpart" -> NowPlayingRepo.state.value?.track?.art?.let { bmp ->
                    // Debug: save the exact art bitmap the player provides, to inspect cropping.
                    val f = java.io.File(getExternalFilesDir(null), "art.png")
                    f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    Log.i(TAG, "art ${bmp.width}x${bmp.height} saved to $f")
                }
                "dumpshapes" -> {
                    // Debug: export the decoration outlines for the userscript (same shapes on both).
                    val f = java.io.File(getExternalFilesDir(null), "shapes.json")
                    val json = dev.ytmnp.tv.ui.decoOutlines().joinToString(",", "[", "]") { pts ->
                        pts.joinToString(",", "[", "]") { "%.4f".format(java.util.Locale.US, it) }
                    }
                    f.writeText(json)
                    Log.i(TAG, "shapes saved to $f")
                }
                "idle" -> { settleOverrideMs = i.getIntExtra("seconds", 8) * 1000L; Log.i(TAG, "opens after ${settleMs / 1000}s settled") }
            }
        }
    }

    private fun isMediaKey(code: Int) = KeyEvent.isMediaSessionKey(code) ||
        code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE

    companion object {
        const val TAG = "YTMNP"
        const val ACTION = "dev.ytmnp.tv.OVERLAY"
        /** Screenshots that must match (no moving picture) before it opens by itself, and their spacing. */
        const val STILL_SHOTS = 3
        const val STILL_GAP_MS = 700L
        /** Paused this long with the overlay up: close it and let the TV idle and sleep as usual. */
        const val PAUSED_CLOSE_MS = 90_000L
    }
}

/**
 * The overlay window: a non-focusable accessibility overlay hosting the shared
 * now-playing screen. Accessibility overlays aren't LifecycleOwners, so this provides
 * the owners Compose expects.
 *
 * The window is OPAQUE. The TV outputs 4K from a 1080p UI, and a translucent layer on
 * top of YouTube forced SurfaceFlinger to GPU-composite both our layer and YouTube's
 * (each upscaled to 4K) on every frame, on the same weak GPU we render with. Opaque and
 * full screen, it hides everything below, so the display hardware composites it alone.
 * The .6 s fade in (and .45 s out) is done with the window's own alpha, so the layer is
 * only blended for those moments.
 */
private class OverlayWindow(private val service: AccessibilityService, private val remote: Remote) :
    LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    private val wm = service.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var fader: android.animation.ValueAnimator? = null

    fun add() {
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        val v = ComposeView(service).apply {
            setViewTreeLifecycleOwner(this@OverlayWindow)
            setViewTreeSavedStateRegistryOwner(this@OverlayWindow)
            setContent {
                val idle by produceState(false, remote.lastInput) {
                    value = false
                    delay(Remote.IDLE_MS)
                    value = true
                }
                NowPlayingHost(idle, remote.press, onOpenSettings = null)
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE).apply { alpha = 0f }
        wm.addView(v, params)
        view = v
        lp = params
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        fade(to = 1f, ms = 600) {}
    }

    /** Animates the window's alpha (CSS `ease`). */
    private fun fade(to: Float, ms: Long, then: () -> Unit) {
        val v = view ?: return
        val params = lp ?: return
        fader?.cancel()
        fader = android.animation.ValueAnimator.ofFloat(params.alpha, to).apply {
            duration = ms
            interpolator = android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
            addUpdateListener {
                params.alpha = it.animatedValue as Float
                runCatching { wm.updateViewLayout(v, params) }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { then() }
            })
            start()
        }
    }

    fun remove(immediately: Boolean) {
        val v = view ?: return
        val done = {
            view = null
            fader?.cancel()
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            runCatching { wm.removeView(v) }
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        if (immediately) done() else fade(to = 0f, ms = 450) { v.post { done() } }
    }
}
