package dev.ytmnp.mockplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/**
 * A stand-in for YouTube Music for TV, the way dev/mock/index.html stands in for
 * music.youtube.com. It publishes an ordinary MediaSession with made-up songs and
 * plays the synthetic 104-bpm loop, so the now-playing app, its screensaver and
 * the visualizer can all be built on the emulator.
 *
 * Profiles (intent extras, any start command) imitate what YT Music might or might
 * not expose, so the app's fallbacks get exercised too:
 *   --ez queue false    no queue on the session
 *   --ez thumbs false   no like/dislike custom actions
 *   --ez awake true     the player screen keeps the display on (blocks screensavers)
 *
 *   adb shell am start-foreground-service -n dev.ytmnp.mockplayer/.PlayerService -a play
 *   actions: play · pause · next · prev · stop
 */
class PlayerService : Service() {

    data class Song(val title: String, val artist: String, val album: String, val secs: Int, val cover: String, val year: Long = 2026)

    companion object {
        const val TAG = "MockMusic"
        val SONGS = listOf(
            Song("Glass Harbor", "The Midnight Orchard", "Neon Tide", 203, "neon", 2026),
            Song("Morning Signal", "Analog Saints", "Field Notes", 185, "field", 2025),
            Song("Harbor Lights", "Cassia Vale", "Ember Season", 260, "static"),
            Song("Open Water", "Hollow Pines", "Copper Sky", 231, "orbit"),
            Song("Paper Satellites", "Lumen Drive", "Night Ferry", 221, "field"),
            Song("Slow Fireworks", "Hollow Pines", "Copper Sky", 252, "neon"),
            Song("Cartography", "The Midnight Orchard", "Field Notes", 208, "field", 2025),
            Song("Saltwater Radio", "June Static", "Undertow", 179, "static"),
        )
        const val LIKE = "LIKE"
        const val DISLIKE = "DISLIKE"

        // Shared with PlayerActivity (same process).
        var instance: PlayerService? = null
        var keepAwake = false
    }

    private lateinit var session: MediaSession
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val covers = HashMap<String, Bitmap>()

    var index = 0; private set
    var playing = false; private set
    private var posMs = 0L                 // position when last paused/seeked
    private var since = 0L                 // elapsedRealtime when playback (re)started
    private var rating = ""                // "", LIKE or DISLIKE
    private var withQueue = true
    private var withThumbs = true
    var onChange: (() -> Unit)? = null

    val song get() = SONGS[index]
    fun cover(name: String): Bitmap = covers.getOrPut(name) {
        assets.open("$name.jpg").use { BitmapFactory.decodeStream(it) }
    }
    fun position(): Long = if (playing) posMs + SystemClock.elapsedRealtime() - since else posMs

    override fun onCreate() {
        super.onCreate()
        instance = this
        session = MediaSession(this, "MockMusic").apply {
            setCallback(callback)
            setSessionActivity(PendingIntent.getActivity(this@PlayerService, 0,
                Intent(this@PlayerService, PlayerActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            isActive = true
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("playback", "Playback", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        load(0)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let {
            if (it.hasExtra("queue")) withQueue = it.getBooleanExtra("queue", true)
            if (it.hasExtra("thumbs")) withThumbs = it.getBooleanExtra("thumbs", true)
            if (it.hasExtra("awake")) keepAwake = it.getBooleanExtra("awake", false)
            when (it.action) {
                "play" -> play()
                "pause" -> pause()
                "next" -> skip(1)
                "prev" -> skip(-1)
                "stop" -> { stopSelf(); return START_NOT_STICKY }
            }
            Log.i(TAG, "command ${it.action} queue=$withQueue thumbs=$withThumbs awake=$keepAwake")
        }
        publish()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        session.release()
        instance = null
        super.onDestroy()
    }

    private val callback = object : MediaSession.Callback() {
        override fun onPlay() = play()
        override fun onPause() = pause()
        override fun onSkipToNext() = skip(1)
        override fun onSkipToPrevious() {
            // Like most players: restart the song unless we're near its start.
            if (position() > 3000) seek(0) else skip(-1)
        }
        override fun onSeekTo(pos: Long) = seek(pos)
        override fun onSkipToQueueItem(id: Long) { load(id.toInt()); publish() }
        override fun onStop() = pause()
        override fun onCustomAction(action: String, extras: android.os.Bundle?) {
            rating = if (rating == action) "" else action
            Log.i(TAG, "rating → '$rating'")
            // YT Music skips a song you dislike; imitate that.
            if (rating == DISLIKE) skip(1) else publish()
        }
    }

    fun play() {
        if (playing) return
        if (player == null) {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                assets.openFd("a.wav").use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = true
                prepare()
            }
        }
        player?.start()
        playing = true
        since = SystemClock.elapsedRealtime()
        handler.removeCallbacks(endOfSong)
        handler.postDelayed(endOfSong, song.secs * 1000L - posMs)
        publish()
    }

    fun pause() {
        if (!playing) return
        posMs = position()
        playing = false
        player?.pause()
        handler.removeCallbacks(endOfSong)
        publish()
    }

    fun seek(pos: Long) {
        posMs = pos.coerceIn(0, song.secs * 1000L)
        since = SystemClock.elapsedRealtime()
        if (playing) { handler.removeCallbacks(endOfSong); handler.postDelayed(endOfSong, song.secs * 1000L - posMs) }
        publish()
    }

    fun skip(d: Int) {
        load((index + d).mod(SONGS.size))
        publish()
    }

    private val endOfSong = Runnable { skip(1) }

    private fun load(i: Int) {
        index = i
        posMs = 0
        since = SystemClock.elapsedRealtime()
        rating = ""
        if (playing) { handler.removeCallbacks(endOfSong); handler.postDelayed(endOfSong, song.secs * 1000L) }
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "v$i")
            .putString(MediaMetadata.METADATA_KEY_TITLE, song.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, song.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, song.album)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, song.title)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, song.artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, song.secs * 1000L)
            .putLong(MediaMetadata.METADATA_KEY_YEAR, song.year)
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover(song.cover))
            .build())
        Log.i(TAG, "now playing #$i ${song.title}")
    }

    private fun publish() {
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP or
            (if (withQueue) PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM else 0)
        val state = PlaybackState.Builder()
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, position(), if (playing) 1f else 0f)
            .setActions(actions)
            .setActiveQueueItemId(if (withQueue) index.toLong() else MediaSession.QueueItem.UNKNOWN_ID.toLong())
        if (withThumbs) {
            state.addCustomAction(PlaybackState.CustomAction.Builder(DISLIKE,
                if (rating == DISLIKE) "Remove dislike" else "Dislike", R.drawable.thumb_down).build())
            state.addCustomAction(PlaybackState.CustomAction.Builder(LIKE,
                if (rating == LIKE) "Remove like" else "Like", R.drawable.thumb_up).build())
        }
        session.setPlaybackState(state.build())

        if (withQueue) {
            // Like a real player: history before the current song, Up next after it.
            session.setQueue(SONGS.mapIndexed { i, s ->
                MediaSession.QueueItem(android.media.MediaDescription.Builder()
                    .setMediaId("v$i").setTitle(s.title).setSubtitle(s.artist)
                    .setIconBitmap(Bitmap.createScaledBitmap(cover(s.cover), 96, 96, true))
                    .setExtras(android.os.Bundle().apply { putLong(MediaMetadata.METADATA_KEY_DURATION, s.secs * 1000L) })
                    .build(), i.toLong())
            })
            session.setQueueTitle("Up next")
        } else {
            session.setQueue(null)
            session.setQueueTitle(null)
        }
        getSystemService(NotificationManager::class.java).notify(1, notification())
        onChange?.invoke()
    }

    private fun notification(): Notification {
        val s = if (::session.isInitialized) song else SONGS[0]
        return Notification.Builder(this, "playback")
            .setSmallIcon(R.drawable.thumb_up)
            .setContentTitle(s.title)
            .setContentText(s.artist)
            .setLargeIcon(cover(s.cover))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken))
            .setOngoing(true)
            .build()
    }
}
