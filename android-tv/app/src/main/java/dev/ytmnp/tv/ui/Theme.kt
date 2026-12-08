package dev.ytmnp.tv.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Google Sans Flex at a weight and width with ROND 100, or the system font if it isn't bundled.
 *
 * [cssPx] is the text's size in the web version's CSS px: browsers set the `opsz`
 * axis to it automatically (font-optical-sizing: auto), which makes display sizes
 * noticeably tighter. Android doesn't, so it's set here to match.
 */
object Fonts {
    private data class Key(val weight: Int, val wdth: Float, val opsz: Int)
    private val cache = HashMap<Key, FontFamily>()
    private var available: Boolean? = null

    @OptIn(ExperimentalTextApi::class)
    fun flex(ctx: Context, weight: Int, cssPx: Float, wdth: Float = 100f): FontFamily {
        val opsz = cssPx.toInt().coerceIn(1, 144)
        return cache.getOrPut(Key(weight, wdth, opsz)) {
            if (available == null) available = ctx.assets.list("")?.contains("gsf.ttf") == true
            if (available != true) FontFamily.Default
            else FontFamily(Font(
                "gsf.ttf", ctx.assets, FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(wdth),
                    FontVariation.Setting("opsz", opsz.toFloat()), FontVariation.Setting("ROND", 100f)),
            ))
        }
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
    val History = icon("history", "M13 3a9 9 0 0 0-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42A8.954 8.954 0 0 0 13 21a9 9 0 0 0 0-18zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z")
    val DislikeOff = icon("dislikeOff", "M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm0 12-4.34 4.34L12 14H3v-2l3-7h9v10zm4-12h4v12h-4z")
}
