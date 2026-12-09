package dev.ytmnp.tv

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The cover's outline, as on the web (its S key cycles the first three). [Cycle] isn't a
 * shape itself: each song change moves on to the next of the three ([ShapeCycle]).
 */
enum class CoverShape(val label: String) {
    Cookie("Cookie"), Rounded("Rounded"), Circle("Circle"), Cycle("Cycle");

    companion object {
        /** The real shapes, in cycling order. */
        val Shapes = listOf(Cookie, Rounded, Circle)
    }
}

/**
 * Where the Cycle setting is: the next shape on every new song. App-wide (not per screen),
 * so reopening the overlay on the same song keeps its shape.
 */
object ShapeCycle {
    private var lastTrack: String? = null
    private var index = 0

    fun shapeFor(trackId: String): CoverShape {
        if (trackId.isNotEmpty() && trackId != lastTrack) {
            if (lastTrack != null) index = (index + 1) % CoverShape.Shapes.size
            lastTrack = trackId
        }
        return CoverShape.Shapes[index]
    }
}

/**
 * The app's settings, shared by the settings screen, the overlay service and the
 * screensaver (all in one process). Each is a StateFlow, so a change shows up live
 * everywhere, including in the settings screen's preview.
 */
object Prefs {
    private var sp: SharedPreferences? = null

    private val _autoOpen = MutableStateFlow(true)
    private val _settleSec = MutableStateFlow(8)
    private val _shape = MutableStateFlow(CoverShape.Cookie)
    private val _visualizer = MutableStateFlow(true)
    private val _shareCode = MutableStateFlow(true)

    /** Open over YouTube Music by itself once you've settled in. */
    val autoOpen: StateFlow<Boolean> = _autoOpen
    /** How long without a remote press counts as "settled". */
    val settleSec: StateFlow<Int> = _settleSec
    val shape: StateFlow<CoverShape> = _shape
    val visualizer: StateFlow<Boolean> = _visualizer
    /** The song's QR code, top-right. */
    val shareCode: StateFlow<Boolean> = _shareCode

    val SETTLE_CHOICES = listOf(8, 15, 30, 60)

    fun init(ctx: Context) {
        if (sp != null) return
        val p = ctx.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        sp = p
        _autoOpen.value = p.getBoolean("autoOpen", true)
        _settleSec.value = p.getInt("settleSec", 8).takeIf { it in SETTLE_CHOICES } ?: 8
        _shape.value = CoverShape.entries.firstOrNull { it.name == p.getString("shape", null) } ?: CoverShape.Cookie
        _visualizer.value = p.getBoolean("visualizer", true)
        _shareCode.value = p.getBoolean("shareCode", true)
    }

    fun setAutoOpen(v: Boolean) { _autoOpen.value = v; sp?.edit()?.putBoolean("autoOpen", v)?.apply() }
    fun setSettleSec(v: Int) { _settleSec.value = v; sp?.edit()?.putInt("settleSec", v)?.apply() }
    fun setShape(v: CoverShape) { _shape.value = v; sp?.edit()?.putString("shape", v.name)?.apply() }
    fun setVisualizer(v: Boolean) { _visualizer.value = v; sp?.edit()?.putBoolean("visualizer", v)?.apply() }
    fun setShareCode(v: Boolean) { _shareCode.value = v; sp?.edit()?.putBoolean("shareCode", v)?.apply() }
}
