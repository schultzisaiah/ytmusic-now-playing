package dev.ytmnp.tv.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Empty on purpose: being an enabled listener is what grants getActiveSessions(). */
class NowPlayingListener : NotificationListenerService()

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val year: Long,
    val durationMs: Long,
    val art: Bitmap?,
    /**
     * A cheap fingerprint of [art]'s pixels. YouTube announces a new song's title first and
     * its art a moment later (and re-sends the same art as new Bitmap objects), so the
     * screen keys its cover and colors on this, not on the track or the Bitmap identity.
     */
    val artSig: Int = 0,
)

data class Playback(val playing: Boolean, val positionMs: Long, val updatedAt: Long, val speed: Float) {
    /** Extrapolated from the last report, like the system's own media UI does. */
    fun positionAt(now: Long = SystemClock.elapsedRealtime()): Long =
        if (playing) positionMs + ((now - updatedAt) * speed).toLong() else positionMs
}

/**
 * The Up next panel is switched off for now: YouTube's TV app doesn't share a queue, and nothing suggests it will
 * soon. Off, the queue is neither read nor listened for, so `NowPlaying.queue` is always null and the player
 * lays out on its own (the no-queue path). The panel itself (`ui/Queue.kt`) is kept; set this to true to bring it back.
 */
const val QUEUE_ENABLED = false

/** A queue row. [durMs] is 0 when the player doesn't put a duration in the item's extras. */
data class QueueEntry(val id: Long, val title: String, val artist: String, val icon: Bitmap?, val durMs: Long = 0)

data class NowPlaying(
    val pkg: String,
    val track: Track,
    val playback: Playback,
    val canSeek: Boolean,
    /** Null when the player doesn't share its queue. */
    val queue: List<QueueEntry>?,
    val activeQueueId: Long,
    val like: PlaybackState.CustomAction?,
    val dislike: PlaybackState.CustomAction?,
    val liked: Boolean,
    val disliked: Boolean,
)

/**
 * Follows the most relevant media session on the device (YouTube Music first,
 * then whatever is playing) and exposes it as a StateFlow. Reference-counted:
 * the activity and the screensaver each call start()/stop().
 */
object NowPlayingRepo {
    private const val YT_MUSIC = "com.google.android.youtube.tvmusic"

    private val _state = MutableStateFlow<NowPlaying?>(null)
    val state: StateFlow<NowPlaying?> = _state
    private val _access = MutableStateFlow(true)
    val access: StateFlow<Boolean> = _access

    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context
    private var users = 0
    private var controller: MediaController? = null
    private var msm: MediaSessionManager? = null

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { pick(it ?: emptyList()) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // A different session may have become the one that's playing.
            refresh()
        }
        override fun onQueueChanged(queue: MutableList<android.media.session.MediaSession.QueueItem>?) {
            if (QUEUE_ENABLED) publish()
        }
        override fun onSessionDestroyed() = refresh()
    }

    fun start(ctx: Context) {
        app = ctx.applicationContext
        if (users++ == 0) connect()
    }

    fun stop() {
        if (--users > 0) return
        main.removeCallbacks(retry)
        msm?.removeOnActiveSessionsChangedListener(sessionsChanged)
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun listener() = ComponentName(app, NowPlayingListener::class.java)

    fun hasAccess(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: ""
        return flat.contains(ComponentName(ctx, NowPlayingListener::class.java).flattenToString())
    }

    /** Polls while access is missing, so granting it in Settings takes effect right away. */
    private val retry = Runnable { if (users > 0) connect() }

    private fun connect() {
        val m = app.getSystemService(MediaSessionManager::class.java)
        try {
            m.addOnActiveSessionsChangedListener(sessionsChanged, listener(), main)
            msm = m
            _access.value = true
            refresh()
        } catch (e: SecurityException) {
            _access.value = false
            main.postDelayed(retry, 1500)
        }
    }

    private fun refresh() {
        val m = msm ?: return
        try { pick(m.getActiveSessions(listener())) } catch (e: SecurityException) {
            _access.value = false
            main.postDelayed(retry, 1500)
        }
    }

    private fun pick(all: List<MediaController>) {
        fun playing(c: MediaController) = c.playbackState?.state == PlaybackState.STATE_PLAYING
        val best = all.firstOrNull { playing(it) && it.packageName == YT_MUSIC }
            ?: all.firstOrNull { playing(it) }
            ?: all.firstOrNull { it.packageName == controller?.packageName }
            ?: all.firstOrNull { it.packageName == YT_MUSIC }
            ?: all.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = best
            best?.registerCallback(callback, main)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        val md = c?.metadata
        val st = c?.playbackState
        if (c == null) {
            // Going back a track, YouTube tears its session down and recreates it. Hold the
            // last song briefly so a song change doesn't flash an empty screen.
            if (_state.value != null) { lastGood = _state.value; lastGoodAt = SystemClock.elapsedRealtime() }
            main.removeCallbacks(clear)
            main.postDelayed(clear, HOLD_MS)
            return
        }
        main.removeCallbacks(clear)        // YouTube's song change goes: no metadata → a title-less update with the old art →
        // the new title (and, when going back, the old art) → the new art. Keep showing the
        // current song through the first two steps instead of flashing an empty one. A
        // session that really ends is dropped via onSessionDestroyed → refresh → no controller.
        val current = _state.value ?: lastGood?.takeIf { SystemClock.elapsedRealtime() - lastGoodAt < HOLD_MS }
        if (md == null) {
            if (current == null || current.pkg != c.packageName) _state.value = null
            return
        }

        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val album = md.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val id = md.getString(MediaMetadata.METADATA_KEY_MEDIA_ID) ?: "$title\u0000$artist"
        val visible = title.filterNot { it.isWhitespace() || Character.getType(it) == Character.FORMAT.toInt() }
        if (visible.isEmpty() && current != null && current.pkg == c.packageName) {
            _state.value = current.copy(playback = Playback(
                playing = st?.state == PlaybackState.STATE_PLAYING,
                positionMs = st?.position?.coerceAtLeast(0) ?: 0,
                updatedAt = st?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
                speed = st?.playbackSpeed?.takeIf { it > 0 } ?: 1f))
            return
        }
        val track = Track(id, title, artist, album, md.getLong(MediaMetadata.METADATA_KEY_YEAR), md.getLong(MediaMetadata.METADATA_KEY_DURATION), art, artSignature(art))
        val prev = _state.value?.track
        if (prev == null || prev.id != track.id || prev.artSig != track.artSig)
            android.util.Log.i("YTMNP", "meta: '${track.title}' / '${track.album}' art=${art?.width}x${art?.height} sig=${track.artSig}")

        val playback = Playback(
            playing = st?.state == PlaybackState.STATE_PLAYING,
            positionMs = st?.position?.coerceAtLeast(0) ?: 0,
            updatedAt = st?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            speed = st?.playbackSpeed?.takeIf { it > 0 } ?: 1f,
        )

        // Like/dislike are custom actions, if the player offers them at all. Matched on the
        // action id / label; "Remove …" labels mean the rating is set (Mock Music's convention,
        // to be checked against YT Music on a real device).
        val custom = st?.customActions.orEmpty()
        fun find(word: String) = custom.firstOrNull {
            val s = (it.action + " " + it.name).lowercase()
            s.contains(word) && (word == "dislike" || !s.contains("dislike"))
        }
        val like = find("like")
        val dislike = find("dislike")
        fun active(a: PlaybackState.CustomAction?) = a?.name?.toString()?.startsWith("Remove", ignoreCase = true) == true

        _state.value = NowPlaying(
            pkg = c.packageName,
            track = track,
            playback = playback,
            canSeek = (st?.actions ?: 0) and PlaybackState.ACTION_SEEK_TO != 0L,
            queue = if (!QUEUE_ENABLED) null else c.queue?.map {
                val d = it.description
                QueueEntry(it.queueId, d.title?.toString() ?: "", d.subtitle?.toString() ?: "", d.iconBitmap,
                    d.extras?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0)
            },
            activeQueueId = if (QUEUE_ENABLED) st?.activeQueueItemId ?: -1 else -1,
            like = like, dislike = dislike, liked = active(like), disliked = active(dislike),
        )
    }

    /** 16 pixels on a 4×4 grid plus the size: enough to tell covers apart, cheap to compute. */
    private fun artSignature(b: Bitmap?): Int {
        if (b == null || b.isRecycled) return 0
        var h = b.width * 31 + b.height
        for (y in 0 until 4) for (x in 0 until 4) {
            h = h * 31 + runCatching { b.getPixel((b.width * (2 * x + 1)) / 8, (b.height * (2 * y + 1)) / 8) }.getOrDefault(0)
        }
        return h
    }

    private const val HOLD_MS = 2500L
    private var lastGood: NowPlaying? = null
    private var lastGoodAt = 0L
    private val clear = Runnable { _state.value = null; lastGood = null }

    // ---- commands

    fun playPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }
    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }
    fun seekBy(deltaMs: Long) {
        val s = _state.value ?: return
        if (!s.canSeek) return
        controller?.transportControls?.seekTo((s.playback.positionAt() + deltaMs).coerceIn(0, s.track.durationMs))
    }
    fun like() { _state.value?.like?.let { controller?.transportControls?.sendCustomAction(it, null) } }
    fun dislike() { _state.value?.dislike?.let { controller?.transportControls?.sendCustomAction(it, null) } }
}
