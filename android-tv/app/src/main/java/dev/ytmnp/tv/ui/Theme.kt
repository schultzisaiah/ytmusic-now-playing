package dev.ytmnp.tv.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

/** Google Sans Flex at a given weight with ROND 100, or the system font if it isn't bundled. */
object Fonts {
    private val cache = HashMap<Int, FontFamily>()
    private var available: Boolean? = null

    @OptIn(ExperimentalTextApi::class)
    fun flex(ctx: Context, weight: Int): FontFamily = cache.getOrPut(weight) {
        if (available == null) available = ctx.assets.list("")?.contains("gsf.ttf") == true
        if (available != true) FontFamily.Default
        else FontFamily(Font(
            "gsf.ttf", ctx.assets, FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("ROND", 100f)),
        ))
    }
}

/** Material Symbols paths, the same ones the userscript uses. */
object Icons {
    private fun icon(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(d), fill = SolidColor(Color.White)).build()

    val Play = icon("play", "M8 5.14v13.72a1 1 0 0 0 1.52.85l10.6-6.86a1 1 0 0 0 0-1.7L9.52 4.29A1 1 0 0 0 8 5.14z")
    val Pause = icon("pause", "M7 5h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zm7 0h3a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-3a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z")
    val Prev = icon("prev", "M7 6a1 1 0 0 1 1 1v10a1 1 0 0 1-2 0V7a1 1 0 0 1 1-1zm3.6 6.82 7.83 5.2A1 1 0 0 0 20 17.2V6.8a1 1 0 0 0-1.57-.82l-7.83 5.2a1 1 0 0 0 0 1.64z")
    val Next = icon("next", "M17 6a1 1 0 0 1 1 1v10a1 1 0 0 1-2 0V7a1 1 0 0 1 1-1zm-3.6 6.82-7.83 5.2A1 1 0 0 1 4 17.2V6.8a1 1 0 0 1 1.57-.82l7.83 5.2a1 1 0 0 1 0 1.64z")
    val LikeOn = icon("likeOn", "M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z")
    val LikeOff = icon("likeOff", "M9 21h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.58 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2zM9 9l4.34-4.34L12 10h9v2l-3 7H9V9zM1 9h4v12H1z")
    val DislikeOn = icon("dislikeOn", "M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm4 0v12h4V3h-4z")
    val DislikeOff = icon("dislikeOff", "M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm0 12-4.34 4.34L12 14H3v-2l3-7h9v10zm4-12h4v12h-4z")
}

/**
 * A RoundedPolygon (e.g. MaterialShapes.Cookie12Sided) as a Compose Shape, fitted to
 * the size and turned by [degrees] around the centre. Rotating the outline rather
 * than the view keeps the cover art upright while its shape spins.
 */
class PolygonShape(private val polygon: RoundedPolygon, private val degrees: Float = 0f, private val scale: Float = 1f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = polygon.toPath(android.graphics.Path())
        val b = RectF().also { path.computeBounds(it, true) }
        val m = Matrix()
        m.setRectToRect(b, RectF(0f, 0f, size.width, size.height), Matrix.ScaleToFit.FILL)
        m.postRotate(degrees, size.width / 2, size.height / 2)
        if (scale != 1f) m.postScale(scale, scale, size.width / 2, size.height / 2)
        path.transform(m)
        return Outline.Generic(path.asComposePath())
    }
}
