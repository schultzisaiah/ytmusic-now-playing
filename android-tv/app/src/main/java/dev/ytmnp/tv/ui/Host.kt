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
import androidx.compose.ui.graphics.asImageBitmap
import dev.ytmnp.tv.media.Spectrum
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ytmnp.tv.media.NowPlayingRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shared by the app and the screensaver: state, colors and backdrop from the cover, audio, and the access prompt. */
@Composable
fun NowPlayingHost(idle: Boolean, press: Press?, onOpenSettings: (() -> Unit)?) {
    val ctx = LocalContext.current
    val np by NowPlayingRepo.state.collectAsStateWithLifecycle()
    val access by NowPlayingRepo.access.collectAsStateWithLifecycle()
    val art = np?.track?.art
    // Keyed on the song, not the bitmap: players re-send metadata (new Bitmap objects) often.
    val visuals by produceState(Visuals(Scheme.Default, null, null, 0), np?.track?.id, art != null) {
        value = withContext(Dispatchers.Default) {
            if (art == null) Visuals(Scheme.Default, null, null, 0)
            else {
                val backdrop = blurredBackdrop(art)
                // Same album → same cover → no background sweep or cover pop.
                val key = IntArray(backdrop.width * backdrop.height).also { backdrop.readPixels(it) }.contentHashCode()
                val prev = value
                if (key == prev.artKey && prev.backdrop != null) Visuals(prev.scheme, art.asImageBitmap(), prev.backdrop, key)
                else Visuals(Scheme.fromBitmap(art), art.asImageBitmap(), backdrop, key)
            }
        }
    }
    // The audio tap starts once RECORD_AUDIO is granted (the activity asks for it).
    val spectrum = remember { Spectrum() }
    DisposableEffect(Unit) { onDispose { spectrum.stop() } }
    LaunchedEffect(Unit) {
        while (!spectrum.running) { spectrum.start(ctx); delay(2000) }
    }
    if (!access) AccessPrompt(onOpenSettings) else NowPlayingScreen(np, visuals, idle, press, spectrum)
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
