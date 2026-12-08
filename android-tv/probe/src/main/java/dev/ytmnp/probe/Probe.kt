package dev.ytmnp.probe

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.audiofx.Visualizer
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import kotlin.math.hypot

const val TAG = "YTMNP"

/** Reads everything another app can learn about the active media sessions. */
object Probe {

    fun hasAccess(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: ""
        return flat.contains(ComponentName(ctx, ProbeListener::class.java).flattenToString())
    }

    fun controllers(ctx: Context): List<MediaController> = try {
        val msm = ctx.getSystemService(MediaSessionManager::class.java)
        msm.getActiveSessions(ComponentName(ctx, ProbeListener::class.java))
    } catch (e: SecurityException) {
        emptyList()
    }

    /** The YT Music controller if there is one, else the first active one. */
    fun main(ctx: Context): MediaController? {
        val all = controllers(ctx)
        return all.firstOrNull { it.packageName.contains("tvmusic") } ?: all.firstOrNull()
    }

    fun dump(ctx: Context, withPosition: Boolean = true): String = buildString {
        appendLine("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        if (!hasAccess(ctx)) {
            appendLine()
            appendLine("NO NOTIFICATION ACCESS. Grant it in Settings › Privacy › Special app access › Notification access,")
            appendLine("or: adb shell cmd notification allow_listener ${ComponentName(ctx, ProbeListener::class.java).flattenToString()}")
            return@buildString
        }
        val all = controllers(ctx)
        appendLine("${all.size} active session(s)")
        all.forEachIndexed { i, c -> appendLine(); append(session(ctx, i, c, withPosition)) }
    }

    private fun session(ctx: Context, i: Int, c: MediaController, withPosition: Boolean) = buildString {
        appendLine("#$i ${c.packageName}  tag=${c.tag}  ratingType=${c.ratingType}  flags=${c.flags}")
        val pi = c.playbackInfo
        appendLine("  playbackInfo: type=${pi.playbackType} volumeControl=${pi.volumeControl} volume=${pi.currentVolume}/${pi.maxVolume}")
        appendLine("  sessionActivity: ${c.sessionActivity}")

        val st = c.playbackState
        if (st == null) appendLine("  state: null") else {
            appendLine("  state: ${stateName(st.state)} speed=${st.playbackSpeed}" +
                (if (withPosition) " pos=${st.position}ms updated=${st.lastPositionUpdateTime}" else "") +
                " activeQueueItemId=${st.activeQueueItemId}")
            appendLine("  actions: ${actionNames(st.actions)}")
            if (st.errorMessage != null) appendLine("  error: ${st.errorMessage}")
            st.customActions.forEachIndexed { n, a ->
                appendLine("  custom[${n + 1}]: action='${a.action}' name='${a.name}' icon=${iconName(ctx, c.packageName, a.icon)}${bundle(a.extras)}")
            }
            st.extras?.let { appendLine("  state extras:${bundle(it)}") }
        }

        val md = c.metadata
        if (md == null) appendLine("  metadata: null") else {
            appendLine("  metadata (${md.keySet().size} keys):")
            for (k in md.keySet().sorted()) appendLine("    $k = ${metaValue(md, k)}")
        }

        val q = c.queue
        appendLine("  queueTitle: ${c.queueTitle}")
        if (q == null) appendLine("  queue: null") else {
            appendLine("  queue: ${q.size} item(s)")
            q.take(8).forEach { item ->
                val d = item.description
                appendLine("    [${item.queueId}] ${d.title} — ${d.subtitle}  icon=${d.iconBitmap?.let { "${it.width}x${it.height}" }} iconUri=${d.iconUri} mediaId=${d.mediaId}${bundle(d.extras)}")
            }
            if (q.size > 8) appendLine("    …")
        }
        c.extras?.let { appendLine("  session extras:${bundle(it)}") }
    }

    private fun metaValue(md: MediaMetadata, k: String): String {
        // No public generic getter: try the typed ones (wrong-type reads return null/0).
        md.getBitmap(k)?.let { return "Bitmap ${it.width}x${it.height}" }
        md.getText(k)?.let { return "\"${it.toString().take(160)}\"" }
        md.getRating(k)?.let { return "Rating $it" }
        return "Long ${md.getLong(k)}"
    }

    private fun bundle(b: Bundle?): String {
        if (b == null || b.isEmpty) return ""
        @Suppress("DEPRECATION")
        return " {" + b.keySet().sorted().joinToString { "$it=${b.get(it)}" } + "}"
    }

    private fun iconName(ctx: Context, pkg: String, id: Int): String = try {
        ctx.packageManager.getResourcesForApplication(pkg).getResourceEntryName(id)
    } catch (e: Exception) { id.toString() }

    private fun stateName(s: Int) = when (s) {
        PlaybackState.STATE_NONE -> "NONE"
        PlaybackState.STATE_STOPPED -> "STOPPED"
        PlaybackState.STATE_PAUSED -> "PAUSED"
        PlaybackState.STATE_PLAYING -> "PLAYING"
        PlaybackState.STATE_FAST_FORWARDING -> "FF"
        PlaybackState.STATE_REWINDING -> "REW"
        PlaybackState.STATE_BUFFERING -> "BUFFERING"
        PlaybackState.STATE_ERROR -> "ERROR"
        PlaybackState.STATE_CONNECTING -> "CONNECTING"
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS -> "SKIP_PREV"
        PlaybackState.STATE_SKIPPING_TO_NEXT -> "SKIP_NEXT"
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> "SKIP_QUEUE_ITEM"
        else -> s.toString()
    }

    private val ACTIONS = listOf(
        PlaybackState.ACTION_STOP to "STOP", PlaybackState.ACTION_PAUSE to "PAUSE",
        PlaybackState.ACTION_PLAY to "PLAY", PlaybackState.ACTION_PLAY_PAUSE to "PLAY_PAUSE",
        PlaybackState.ACTION_REWIND to "REWIND", PlaybackState.ACTION_FAST_FORWARD to "FF",
        PlaybackState.ACTION_SKIP_TO_PREVIOUS to "PREV", PlaybackState.ACTION_SKIP_TO_NEXT to "NEXT",
        PlaybackState.ACTION_SEEK_TO to "SEEK_TO", PlaybackState.ACTION_SET_RATING to "SET_RATING",
        PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM to "SKIP_TO_QUEUE_ITEM",
        PlaybackState.ACTION_PLAY_FROM_MEDIA_ID to "PLAY_FROM_MEDIA_ID",
        PlaybackState.ACTION_PLAY_FROM_SEARCH to "PLAY_FROM_SEARCH",
        PlaybackState.ACTION_SET_PLAYBACK_SPEED to "SET_SPEED",
    )

    private fun actionNames(a: Long) = ACTIONS.filter { a and it.first != 0L }.joinToString(" ") { it.second }.ifEmpty { "(none)" }
}

/** Taps the global output mix (session 0) and reports whether it hears anything. */
class VisualizerProbe {
    private var viz: Visualizer? = null
    var status = "not started"; private set
    private var peak = 0.0
    private var frames = 0
    private var nonSilent = 0

    fun start() {
        if (viz != null) return
        try {
            val v = Visualizer(0)
            v.captureSize = Visualizer.getCaptureSizeRange()[1]
            v.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer, w: ByteArray, rate: Int) {}
                override fun onFftDataCapture(v: Visualizer, fft: ByteArray, rate: Int) {
                    var m = 0.0
                    var i = 2
                    while (i + 1 < fft.size) { m = maxOf(m, hypot(fft[i].toDouble(), fft[i + 1].toDouble())); i += 2 }
                    frames++
                    if (m > 1.5) nonSilent++
                    peak = maxOf(peak, m)
                }
            }, Visualizer.getMaxCaptureRate(), false, true)
            v.enabled = true
            viz = v
            status = "running"
        } catch (e: Throwable) {
            status = "FAILED: ${e::class.java.simpleName}: ${e.message}"
            Log.w(TAG, "visualizer", e)
        }
    }

    fun report() = "visualizer(session 0): $status · frames=$frames nonSilent=$nonSilent peak=${"%.1f".format(peak)}"

    fun stop() { viz?.release(); viz = null }
}
