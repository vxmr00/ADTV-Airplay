package io.github.jqssun.airplay.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import io.github.jqssun.airplay.R

// "Pochette" (record sleeve) visual identity for the TV: every track repaints the screen with
// flat colours taken from its cover art; titles are set like a gig poster.

val SleeveDisplay = FontFamily(Font(R.font.pochette_display, FontWeight.ExtraBold))
val SleeveText = FontFamily(
    Font(R.font.pochette_text_regular, FontWeight.Normal),
    Font(R.font.pochette_text_medium, FontWeight.Medium),
    Font(R.font.pochette_text_semibold, FontWeight.SemiBold),
)

/** ground = background, ink = text, hot = accent (artist, progress). */
data class SleevePalette(val ground: Color, val ink: Color, val hot: Color) {
    val inkSoft: Color get() = ink.copy(alpha = 0.62f)
    val inkFaint: Color get() = ink.copy(alpha = 0.22f)

    companion object {
        // the app's own sleeve: shown when nothing is playing or a cover has no usable colours
        val Default = SleevePalette(
            ground = Color(0xFF2B1640),
            ink = Color(0xFFF6D6B4),
            hot = Color(0xFFFF7A2F),
        )
    }
}

/**
 * Pick ground / ink / hot from a cover. Grounds stay dark (a TV in a living room at night),
 * ink keeps at least 7:1 against the ground, the accent at least 3:1.
 */
fun sleevePaletteOf(cover: Bitmap?): SleevePalette {
    if (cover == null) return SleevePalette.Default
    return runCatching {
        val p = Palette.from(cover).maximumColorCount(16).generate()
        val dominant = p.dominantSwatch?.rgb ?: return SleevePalette.Default

        var ground = p.darkMutedSwatch?.rgb ?: p.darkVibrantSwatch?.rgb ?: dominant
        // keep the ground dark: blend towards black until it is a night-friendly background
        var steps = 0
        while (ColorUtils.calculateLuminance(ground) > 0.06 && steps++ < 12) {
            ground = ColorUtils.blendARGB(ground, android.graphics.Color.BLACK, 0.15f)
        }

        var ink = p.lightMutedSwatch?.rgb ?: p.lightVibrantSwatch?.rgb ?: android.graphics.Color.WHITE
        steps = 0
        while (ColorUtils.calculateContrast(ink, ground) < 7.0 && steps++ < 12) {
            ink = ColorUtils.blendARGB(ink, android.graphics.Color.WHITE, 0.2f)
        }

        var hot = p.vibrantSwatch?.rgb ?: p.lightVibrantSwatch?.rgb ?: p.mutedSwatch?.rgb ?: ink
        steps = 0
        while (ColorUtils.calculateContrast(hot, ground) < 3.0 && steps++ < 12) {
            hot = ColorUtils.blendARGB(hot, android.graphics.Color.WHITE, 0.15f)
        }
        SleevePalette(Color(ground), Color(ink), Color(hot))
    }.getOrDefault(SleevePalette.Default)
}

/** Ink colour for text drawn on top of [background] (used on filled, focused controls). */
fun SleevePalette.onFill(background: Color): Color =
    if (ColorUtils.calculateContrast(ground.toArgb(), background.toArgb()) >= 4.5) ground else Color.Black
