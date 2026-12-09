package dev.ytmnp.tv.ui

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ytmnp.tv.CoverShape
import dev.ytmnp.tv.Prefs
import dev.ytmnp.tv.media.NowPlayingRepo
import dev.ytmnp.tv.overlay.NowPlayingOverlayService
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** M3 emphasized easing, for the preview growing to full screen and back. */
private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * What the launcher opens: a live preview of the now-playing screen (what's playing, or Mock Music's
 * made-up songs when nothing is) next to a short list of settings. The page takes its
 * colors from the preview's cover, like the screen itself. Every change shows in the
 * preview at once. "Full screen" grows the preview to fill the TV; Back shrinks it back.
 *
 * [fullScreen] is owned by the activity, which routes the remote to [remote] meanwhile.
 */
@Composable
fun SettingsScreen(fullScreen: Boolean, idle: Boolean, press: Press?, onFullScreen: () -> Unit, open: (String) -> Unit) {
    val ctx = LocalContext.current
    val real by NowPlayingRepo.state.collectAsStateWithLifecycle()
    val access by NowPlayingRepo.access.collectAsStateWithLifecycle()
    val demo = Demo.rememberNowPlaying()
    // What's playing, or the demo. (On Google TV, YouTube pauses when this app comes to the
    // front, so the demo is the usual case; pressing OK in full screen resumes the real song.)
    val live = real?.takeIf { access && it.playback.playing }
    val shown = live ?: demo
    val visuals = rememberVisuals(shown)
    val spectrum = rememberSpectrum()
    val vizOn by Prefs.visualizer.collectAsStateWithLifecycle()
    SideEffect { spectrum.demo = vizOn && shown?.pkg == Demo.PKG }
    val c = animatedScheme(visuals.scheme)

    val auto by Prefs.autoOpen.collectAsStateWithLifecycle()
    val settle by Prefs.settleSec.collectAsStateWithLifecycle()
    val shape by Prefs.shape.collectAsStateWithLifecycle()
    val share by Prefs.shareCode.collectAsStateWithLifecycle()
    val overlayOn by produceState(overlayEnabled(ctx)) {
        // Settings is a different app: check again whenever we may be back from it.
        while (true) { value = overlayEnabled(ctx); delay(1500) }
    }

    val conf = LocalConfiguration.current
    val screenW = conf.screenWidthDp.dp
    val screenH = conf.screenHeightDp.dp
    var card by remember { mutableStateOf<Rect?>(null) }
    val grow = remember { Animatable(if (fullScreen) 1f else 0f) }
    LaunchedEffect(fullScreen) { grow.animateTo(if (fullScreen) 1f else 0f, tween(if (fullScreen) 600 else 500, easing = Emphasized)) }
    val first = remember { FocusRequester() }
    val fullButton = remember { FocusRequester() }
    var returnFocus by remember { mutableStateOf(false) }
    LaunchedEffect(fullScreen) {
        if (fullScreen) returnFocus = true
        else if (returnFocus) runCatching { fullButton.requestFocus() }
    }

    Box(Modifier.fillMaxSize().background(c.s)) {
        Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 40.dp, top = 12.dp, bottom = 12.dp).graphicsLayer { alpha = 1f - grow.value },
            horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            // ---- the preview
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                Text("Playwall", style = TextStyle(fontFamily = Fonts.flex(ctx, 750, 80f), fontWeight = FontWeight(750),
                    fontSize = 40.sp, letterSpacing = (-0.02).em, color = c.onS))
                Spacer(Modifier.height(6.dp))
                Status(status(access, auto, overlayOn, settle), c)
                Spacer(Modifier.height(24.dp))
                Box(Modifier.fillMaxWidth().aspectRatio(screenW / screenH)
                    .onGloballyPositioned { card = it.boundsInRoot() }
                    .border(1.dp, c.out.copy(alpha = 0.35f), RoundedCornerShape(24.dp)))
                Spacer(Modifier.height(12.dp))
                Text(if (live != null) "Preview  ·  playing now" else "Preview  ·  made-up songs",
                    style = TextStyle(fontFamily = Fonts.flex(ctx, 500, 26f), fontSize = 13.sp, color = c.onSv))
            }

            // ---- the settings
            // Soft top and bottom edges, for when the setup rows make the list scroll.
            Column(Modifier.width(388.dp).fillMaxHeight()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val e = 28.dp.toPx() / size.height
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, e to Color.Black, 1 - e to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                }
                .verticalScroll(rememberScrollState())
                // Room for the focused row to grow (×1.035) without the layer above slicing its sides.
                .padding(vertical = 20.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
                Spacer(Modifier.height(8.dp))
                if (!access || (auto && !overlayOn)) {
                    Section("Set up", c)
                    if (!access) LinkRow(Icons.Bell, "Allow notification access", "So it can see what's playing", c, warn = true) {
                        open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    }
                    if (auto && !overlayOn) LinkRow(Icons.Accessibility, "Turn on the overlay",
                        "Accessibility › Playwall", c, warn = true) {
                        open(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Section("Opening", c)
                SwitchRow(Icons.Screen, "Open by itself", if (auto) "Over YouTube Music, when you're idle" else "Off: only when you open it here",
                    auto, c, Modifier.focusRequester(first)) { Prefs.setAutoOpen(!auto) }
                AnimatedVisibility(auto, enter = fadeIn(tween(300)) + expandVertically(tween(400, easing = Emphasized)),
                    exit = fadeOut(tween(200)) + shrinkVertically(tween(350, easing = Emphasized))) {
                    val choices = Prefs.SETTLE_CHOICES
                    ChoiceRow(Icons.Timer, "Idle for", "", choices.indexOf(settle), choices.size, c,
                        onPick = { Prefs.setSettleSec(choices[it]) }) { i, on, ink ->
                        Text(settleLabel(choices[i]), style = TextStyle(fontFamily = Fonts.flex(ctx, if (on) 650 else 500, 26f),
                            fontSize = 13.sp, color = ink, fontFeatureSettings = "tnum"))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Section("Look", c)
                ChoiceRow(Icons.Shape, "Cover shape", if (shape == CoverShape.Cycle) "New each song" else shape.label, shape.ordinal, CoverShape.entries.size, c,
                    onPick = { Prefs.setShape(CoverShape.entries[it]) }) { i, _, ink ->
                    ShapeGlyph(CoverShape.entries[i], ink, Modifier.size(if (CoverShape.entries[i] == CoverShape.Cycle) 22.dp else 18.dp))
                }
                SwitchRow(Icons.Viz, "Visualizer", "Bars that move with the music", vizOn, c) { Prefs.setVisualizer(!vizOn) }
                SwitchRow(Icons.Qr, "Song QR code", "Scan to open the song on a phone", share, c) { Prefs.setShareCode(!share) }
                Spacer(Modifier.height(6.dp))
                LinkRow(Icons.Fullscreen, "Full screen", "Back returns here", c, Modifier.focusRequester(fullButton), onClick = onFullScreen)
                Spacer(Modifier.height(8.dp))
            }
        }

        // The preview: the real screen at full size, scaled into the card (or grown to full screen).
        val rect = card
        if (rect != null) {
            val density = LocalDensity.current
            Box(Modifier.requiredSize(screenW, screenH).graphicsLayer {
                val f = grow.value
                val full = Rect(0f, 0f, size.width, size.height)
                val scale = (rect.width / size.width) * (1 - f) + f
                val cx = rect.center.x * (1 - f) + full.center.x * f
                val cy = rect.center.y * (1 - f) + full.center.y * f
                scaleX = scale; scaleY = scale
                translationX = cx - size.width / 2
                translationY = cy - size.height / 2
                // The corner radius is in the layer's own (unscaled) units.
                val radius = with(density) { 24.dp.toPx() } * (1 - f) / scale
                this.shape = RoundedCornerShape(radius)
                clip = true
            }) {
                NowPlayingScreen(shown, visuals, idle = fullScreen && idle, press = if (fullScreen) press else null, spectrum)
            }
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
}

private fun settleLabel(sec: Int) = if (sec < 60) "$sec s" else "${sec / 60} min"

private fun status(access: Boolean, auto: Boolean, overlayOn: Boolean, settle: Int): Pair<String, Boolean> = when {
    !access -> "Needs notification access to see what's playing" to false
    !auto -> "Won't open by itself" to true
    !overlayOn -> "Turn on its overlay to open over YouTube Music" to false
    else -> "Opens over YouTube Music after ${settleLabel(settle)} without a remote press" to true
}

private fun overlayEnabled(ctx: Context): Boolean {
    val me = ComponentName(ctx, NowPlayingOverlayService::class.java)
    val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return list.split(':').any { ComponentName.unflattenFromString(it) == me }
}

@Composable
private fun Status(s: Pair<String, Boolean>, c: Scheme) {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        val dot by animateColorAsState(if (s.second) c.p else c.t, tween(400), label = "dot")
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(s.first, style = TextStyle(fontFamily = Fonts.flex(ctx, 500, 30f), fontSize = 15.sp, color = c.onSv))
    }
}

@Composable
private fun Section(title: String, c: Scheme) {
    val ctx = LocalContext.current
    Text(title, Modifier.padding(start = 16.dp, top = 2.dp, bottom = 4.dp),
        style = TextStyle(fontFamily = Fonts.flex(ctx, 650, 24f), fontSize = 12.sp, letterSpacing = 0.06.em, color = c.p))
}

/**
 * A row in the list. Focused, it fills with the primary container, grows a little and
 * rounds into a pill (the M3 Expressive shape change), all on the spring.
 */
@Composable
private fun SettingRow(
    icon: ImageVector, title: String, detail: String, c: Scheme, modifier: Modifier = Modifier,
    warn: Boolean = false, onKey: ((Int) -> Boolean)? = null, onClick: () -> Unit,
    trailing: @Composable (focused: Boolean, ink: Color) -> Unit,
) {
    val ctx = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) c.pc else c.s1.copy(alpha = 0f), tween(250), label = "rowBg")
    val ink by animateColorAsState(if (focused) c.onPc else c.onS, tween(250), label = "rowInk")
    val sub by animateColorAsState(if (focused) c.onPc.copy(alpha = 0.78f) else c.onSv, tween(250), label = "rowSub")
    val scale by animateFloatAsState(if (focused) 1.035f else 1f, tween(450, easing = Ease.Spring), label = "rowScale")
    val radius by animateDpAsState(if (focused) 36.dp else 16.dp, tween(450, easing = Ease.Spring), label = "rowRadius")
    val badge = if (warn) c.t else c.p
    Row(modifier
        .fillMaxWidth()
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(RoundedCornerShape(radius))
        .background(bg)
        .onFocusChanged { focused = it.isFocused }
        .onPreviewKeyEvent { e ->
            if (onKey == null || e.type != KeyEventType.KeyDown) false
            else when (e.key) { Key.DirectionLeft -> onKey(-1); Key.DirectionRight -> onKey(1); else -> false }
        }
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val iconBg by animateColorAsState(if (focused) c.onPc.copy(alpha = 0.12f) else badge.copy(alpha = 0.16f), tween(250), label = "iconBg")
        Box(Modifier.size(36.dp).background(iconBg, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (focused) c.onPc else badge)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyle(fontFamily = Fonts.flex(ctx, 600, 34f), fontWeight = FontWeight(600), fontSize = 17.sp, color = ink),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, style = TextStyle(fontFamily = Fonts.flex(ctx, 450, 26f), fontSize = 13.sp, color = sub, lineHeight = 17.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        trailing(focused, ink)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, detail: String, on: Boolean, c: Scheme, modifier: Modifier = Modifier, toggle: () -> Unit) =
    SettingRow(icon, title, detail, c, modifier, onClick = toggle) { focused, _ ->
        Switch(on, onCheckedChange = null,
            thumbContent = if (on) ({ Icon(Icons.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = if (focused) c.onPc else c.p, checkedThumbColor = if (focused) c.pc else c.onP,
                checkedIconColor = if (focused) c.onPc else c.p, checkedBorderColor = Color.Transparent,
                uncheckedTrackColor = c.s3, uncheckedThumbColor = c.out, uncheckedBorderColor = c.out))
    }

@Composable
private fun LinkRow(icon: ImageVector, title: String, detail: String, c: Scheme, modifier: Modifier = Modifier, warn: Boolean = false, onClick: () -> Unit) =
    SettingRow(icon, title, detail, c, modifier, warn = warn, onClick = onClick) { _, ink ->
        Icon(Icons.Arrow, null, Modifier.size(20.dp), tint = ink.copy(alpha = 0.8f))
    }

/**
 * A setting with a few options, shown as a connected button group: the chosen one is a
 * filled pill, the others quiet. ◀ ▶ pick (with chevrons showing while focused), OK cycles.
 */
@Composable
private fun ChoiceRow(
    icon: ImageVector, title: String, detail: String, selected: Int, count: Int, c: Scheme,
    modifier: Modifier = Modifier, onPick: (Int) -> Unit, item: @Composable (i: Int, on: Boolean, ink: Color) -> Unit,
) = SettingRow(icon, title, detail, c, modifier,
    onKey = { d -> val n = selected + d; if (n in 0 until count) onPick(n); true },
    onClick = { onPick((selected + 1) % count) }) { focused, ink ->
    val hint by animateFloatAsState(if (focused) 1f else 0f, tween(250), label = "hint")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.ChevronLeft, null, Modifier.size(16.dp).graphicsLayer { alpha = hint * (if (selected > 0) 0.9f else 0.3f) }, tint = ink)
        Row(Modifier.background(if (focused) c.onPc.copy(alpha = 0.1f) else c.s2, RoundedCornerShape(50)).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (i in 0 until count) {
                val on = i == selected
                val fill by animateColorAsState(if (on) (if (focused) c.onPc else c.p) else Color.Transparent, tween(300), label = "chip")
                val chipInk by animateColorAsState(if (on) (if (focused) c.pc else c.onP) else ink.copy(alpha = 0.75f), tween(300), label = "chipInk")
                val r by animateDpAsState(if (on) 16.dp else 6.dp, tween(450, easing = Ease.Spring), label = "chipR")
                Box(Modifier.height(28.dp).clip(RoundedCornerShape(r)).background(fill).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center) { item(i, on, chipInk) }
            }
        }
        Icon(Icons.ChevronRight, null, Modifier.size(16.dp).graphicsLayer { alpha = hint * (if (selected < count - 1) 0.9f else 0.3f) }, tint = ink)
    }
}

/**
 * The cover shapes as small glyphs (the cookie's scallops deepened so they read at icon
 * size). Cycle reads as "repeat": a circular arrow turning slowly around a small shape
 * that becomes each of the three in turn (holding a moment, then morphing to the next).
 */
@Composable
private fun ShapeGlyph(shape: CoverShape, color: Color, modifier: Modifier) {
    val phase = if (shape != CoverShape.Cycle) null else rememberInfiniteTransition(label = "cycle")
        // One loop = two cycles of the three shapes (8.4 s) = exactly one turn of the arrow, so
        // the loop restarts where it began: the shape back at the first and the arrow at 360° = 0°.
        .animateFloat(0f, 6f, infiniteRepeatable(tween(8400, easing = LinearEasing)), label = "cyclePhase")
    Canvas(modifier) {
        val shapes = CoverShape.Shapes
        val at = phase?.value ?: 0f
        val from = if (phase == null) shape else shapes[at.toInt() % 3]
        val to = if (phase == null) shape else shapes[(at.toInt() + 1) % 3]
        // Hold for the first 55% of each step, then ease into the next shape.
        val mix = ((at % 1f - 0.55f) / 0.45f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        fun r(s: CoverShape, t: Float) = when (s) {
            CoverShape.Circle -> 0.94f
            CoverShape.Rounded -> (abs(cos(t)).pow(4.5f) + abs(sin(t)).pow(4.5f)).pow(-1f / 4.5f) * 0.86f
            else -> 0.88f + 0.12f * cos(12 * t)
        }
        // Cycle: the shape sits small inside the arrow.
        val k = if (phase == null) 1f else 0.38f
        val p = Path()
        for (i in 0 until 120) {
            val t = i / 120f * 2 * PI.toFloat()
            val rr = (r(from, t) + (r(to, t) - r(from, t)) * mix) * k
            val x = size.width * (0.5f + 0.5f * rr * cos(t)); val y = size.height * (0.5f + 0.5f * rr * sin(t))
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        drawPath(p, color)
        if (phase == null) return@Canvas

        // The arrow: a thin 270° arc ending in a small chevron, one continuous round-capped line.
        // It turns slowly and steadily, one full turn per loop of [phase], never stopping or jumping.
        val stroke = 1.35.dp.toPx()
        val radius = size.minDimension / 2 - stroke / 2 - 0.5.dp.toPx()
        val line = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round)
        rotate(at / 6f * 360f) {
            val start = -80f
            val sweep = 270f
            val endDeg = start + sweep
            val arrow = Path().apply {
                arcTo(androidx.compose.ui.geometry.Rect(center, radius), start, sweep, forceMoveTo = true)
                // The chevron's axis follows the curve: aimed along the chord over its own
                // length, i.e. the tangent turned back by half the angle the arms span.
                val armLen = 2.6.dp.toPx()
                val end = Math.toRadians(endDeg.toDouble())
                val back = armLen / radius / 2                       // radians to turn the axis back
                val axis = end + PI / 2 - back                       // clockwise direction of travel, eased onto the curve
                val tip = center + androidx.compose.ui.geometry.Offset(cos(end).toFloat(), sin(end).toFloat()) * radius
                val spread = Math.toRadians(35.0)                    // each arm 35° off the axis: a 70° head
                fun arm(sign: Int) = tip - androidx.compose.ui.geometry.Offset(
                    cos(axis + sign * spread).toFloat(), sin(axis + sign * spread).toFloat()) * armLen
                val a1 = arm(1); val a2 = arm(-1)
                moveTo(a1.x, a1.y); lineTo(tip.x, tip.y); lineTo(a2.x, a2.y)
            }
            drawPath(arrow, color, style = line)
        }
    }
}
