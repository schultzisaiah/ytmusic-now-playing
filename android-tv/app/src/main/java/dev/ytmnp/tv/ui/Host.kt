package dev.ytmnp.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.ytmnp.tv.media.Spectrum
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import dev.ytmnp.tv.media.ArtLookup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ytmnp.tv.media.NowPlayingRepo
import dev.ytmnp.tv.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shared by the app, the overlay and the screensaver: state, colors and backdrop from the cover, audio, and the access prompt. */
@Composable
fun NowPlayingHost(idle: Boolean, press: Press?, onOpenSettings: (() -> Unit)?) {
    val np by NowPlayingRepo.state.collectAsStateWithLifecycle()
    val access by NowPlayingRepo.access.collectAsStateWithLifecycle()
    val visuals = rememberVisuals(np)
    val spectrum = rememberSpectrum()
    if (!access) AccessPrompt(onOpenSettings) else NowPlayingScreen(np, visuals, idle, press, spectrum)
}

/** The output-mix tap, running while the visualizer is on (once RECORD_AUDIO is granted; the activity asks for it). */
@Composable
fun rememberSpectrum(): Spectrum {
    val ctx = LocalContext.current
    val spectrum = remember { Spectrum() }
    val on by Prefs.visualizer.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { spectrum.stop() } }
    LaunchedEffect(on) {
        if (!on) { spectrum.stop(); return@LaunchedEffect }
        while (!spectrum.running) { spectrum.start(ctx); delay(2000) }
    }
    return spectrum
}

/** Colors, cover and backdrop for what's playing, prepared off the main thread. */
@Composable
fun rememberVisuals(np: dev.ytmnp.tv.media.NowPlaying?): Visuals {
    val ctx = LocalContext.current
    val art = np?.track?.art
    val track = np?.track
    // The settings preview's made-up songs: their own covers, never looked up on iTunes.
    val lookup = np?.pkg != Demo.PKG
    // Keyed on the art's fingerprint, not the song: YouTube sends the new title first and
    // the new art a moment later (keying on the song left the cover one track behind).
    // First frame: computed up front from what's known (no default colors, no settle delay),
    // so opening the overlay never shows a color transition.
    val initial = remember { initialVisuals(track, art, lookup) }
    val visuals by produceState(initial, np?.track?.artSig, np?.track?.album) {
        if (art == null || track == null) { value = Visuals(Scheme.Default, null, null, 0); return@produceState }
        // Seen this song before: its finished visuals, right away (works even while YouTube still has the old art).
        TrackVisuals.get(track.id)?.let { done -> value = done; return@produceState }
        if (!lookup) {
            value = withContext(Dispatchers.Default) { VisualsCache.get(art, value) }.forTrack(track.id, track.artSig, true)
            TrackVisuals.put(track.id, value)
            return@produceState
        }
        // A song change while showing: let YouTube settle (new title first, new art ~0.2 s later).
        // A new key restarts this, so it acts as a debounce.
        if (value.trackId != track.id) delay(300)
        // YouTube shares only a cropped 16:9 thumbnail; the full square cover comes from ArtLookup.
        ArtLookup.peek(ctx, track.artist, track.album, track.title)?.let { cached ->
            value = withContext(Dispatchers.Default) { VisualsCache.get(cached, value).forTrack(track.id, track.artSig, true) }
            TrackVisuals.put(track.id, value)
            return@produceState
        }
        // Meanwhile, YouTube's image as a placeholder: colors and background from it (sharp),
        // the cover itself softly blurred. Redone if YouTube's art changed for this track.
        if (value.trackId != track.id || value.sig != track.artSig || value.final)
            value = withContext(Dispatchers.Default) { placeholder(track, art, value) }
        val pop = value.popKey
        // Then the full cover (new colors, quiet crossfade), or YouTube's image sharpening in place.
        val full = withTimeoutOrNull(4000) { ArtLookup.find(ctx, track.artist, track.album, track.title, art) }
        value = withContext(Dispatchers.Default) { VisualsCache.get(full ?: art, value) }.withPop(pop).forTrack(track.id, track.artSig, true)
        TrackVisuals.put(track.id, value)
    }
    return visuals
}

/** Finished visuals per track, app-wide, so reopening the overlay (or replaying a song) is instant. */
private object TrackVisuals {
    private val map = android.util.LruCache<String, Visuals>(48)
    fun get(id: String): Visuals? = map.get(id)
    fun put(id: String, v: Visuals) { map.put(id, v) }
}

/** What to show on the very first frame: the song's finished visuals, else the placeholder. */
private fun initialVisuals(track: dev.ytmnp.tv.media.Track?, art: Bitmap?, lookup: Boolean): Visuals =
    track?.let { TrackVisuals.get(it.id) }
        ?: if (!lookup && track != null && art != null) VisualsCache.get(art, null).forTrack(track.id, track.artSig, true) else if (track != null && art != null) placeholder(track, art, null) else Visuals(Scheme.Default, null, null, 0)

/** YouTube's image: colors and backdrop from it (sharp), the cover softly blurred. */
private fun placeholder(track: dev.ytmnp.tv.media.Track, art: Bitmap, current: Visuals?): Visuals =
    VisualsCache.get(art, current).withArt(softCover(art)).forTrack(track.id, track.artSig, false)

/** The placeholder cover: YouTube's image, centre-cropped and smoothly blurred (96 px, σ ≈ 5 px). */
private fun softCover(strip: Bitmap): ImageBitmap {
    val side = minOf(strip.width, strip.height)
    val square = Bitmap.createBitmap(strip, (strip.width - side) / 2, (strip.height - side) / 2, side, side)
    return softBlur(square, 96, 5).asImageBitmap()
}

/**
 * Finished visuals per cover bitmap (colors, the cover as an ImageBitmap, the backdrop).
 * A replayed song (or the next track of the same album) reuses the exact same objects,
 * so nothing downstream sees a "new" cover: no crossfade, sweep or color shift.
 */
private object VisualsCache {
    private val map = object : LinkedHashMap<Bitmap, Visuals>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Bitmap, Visuals>?) = size > 24
    }

    @Synchronized
    fun get(art: Bitmap, current: Visuals?): Visuals = map.getOrPut(art) {
        val scheme = Scheme.fromBitmap(art)
        val backdrop = blurredBackdrop(art, scheme.s)
        // Same image as what's showing (YouTube re-sends art as new Bitmap objects) → reuse it.
        val key = IntArray(backdrop.width * backdrop.height).also { backdrop.readPixels(it) }.contentHashCode()
        if (current != null && key == current.artKey && current.backdrop != null) current
        else Visuals(scheme, art.asImageBitmap(), backdrop, key)
    }
}

@Composable
private fun AccessPrompt(onOpenSettings: (() -> Unit)?) {
    val ctx = LocalContext.current
    val c = Scheme.Default
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(c.s), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).background(c.s2, RoundedCornerShape(28.dp)).padding(40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Let Now Playing see what's playing", style = TextStyle(fontFamily = Fonts.flex(ctx, 600, 56f), fontSize = 28.sp, color = c.onS))
            Text("Android shares the current song with apps that have notification access. " +
                "Turn it on for Now Playing in Settings › Privacy › Special app access › Notification access.",
                style = TextStyle(fontFamily = Fonts.flex(ctx, 400, 36f), fontSize = 18.sp, color = c.onSv, lineHeight = 26.sp))
            if (onOpenSettings != null) {
                Button(onOpenSettings, Modifier.focusRequester(focus).align(Alignment.End),
                    colors = ButtonDefaults.buttonColors(containerColor = c.pc, contentColor = c.onPc)) {
                    Text("Open settings", style = TextStyle(fontFamily = Fonts.flex(ctx, 600, 36f), fontSize = 18.sp))
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            }
        }
    }
}
