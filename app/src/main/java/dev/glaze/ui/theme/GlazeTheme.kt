package dev.glaze.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glaze.R

/**
 * Flat surfaces, one tint. Follows the system's light/dark setting.
 * bg: the page. surface: grouped cards. surface2: tracks, fills, thumbnails.
 */
data class Palette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val separator: Color,
    val tint: Color,
    val primary: Color,
    val onPrimary: Color,
    val danger: Color,
)

val LightPalette = Palette(
    dark = false,
    bg = Color(0xFFFFFFFF), surface = Color(0xFFF4F4F5), surface2 = Color(0xFFE9E9EC), surface3 = Color(0xFFFFFFFF),
    text = Color(0xFF111113), text2 = Color(0xFF6B6B72), text3 = Color(0xFFA2A2A9), separator = Color(0xFFE6E6EA),
    tint = Color(0xFF0A7AFF), primary = Color(0xFF111113), onPrimary = Color(0xFFFFFFFF), danger = Color(0xFFE5484D),
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF0B0B0C), surface = Color(0xFF18181A), surface2 = Color(0xFF26262A), surface3 = Color(0xFF353539),
    text = Color(0xFFF2F2F3), text2 = Color(0xFF9A9AA1), text3 = Color(0xFF606067), separator = Color(0xFF2A2A2E),
    tint = Color(0xFF3B8EFF), primary = Color(0xFFF2F2F3), onPrimary = Color(0xFF111113), danger = Color(0xFFFF6B70),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** The current palette. */
val P: Palette @Composable get() = LocalPalette.current

object Shapes {
    val Card = RoundedCornerShape(16.dp)
    val Inner = RoundedCornerShape(12.dp)
    val Stage = RoundedCornerShape(22.dp)
    val Control = RoundedCornerShape(9.dp)
}

/** Schibsted Grotesk (SIL OFL), from FaceTypes; variable weight 400–900. */
val Schibsted = FontFamily(
    Font(R.font.schibsted_grotesk, FontWeight.W400),
    Font(R.font.schibsted_grotesk, FontWeight.W500),
    Font(R.font.schibsted_grotesk, FontWeight.W600),
    Font(R.font.schibsted_grotesk, FontWeight.W700),
    Font(R.font.schibsted_grotesk_italic, FontWeight.W400, FontStyle.Italic),
)

/** Text styles carry no colour: they take LocalContentColor, which the theme sets to the palette's text. */
object T {
    private fun s(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) =
        TextStyle(fontFamily = Schibsted, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp)

    val LargeTitle = s(32, 38, FontWeight.W700, -0.8f)
    val Title = s(22, 28, FontWeight.W600, -0.4f)
    val Headline = s(17, 22, FontWeight.W600, -0.2f)
    val Body = s(16, 22, FontWeight.W400)
    val BodyMedium = s(16, 22, FontWeight.W500)
    val Callout = s(15, 20, FontWeight.W400)
    val Subhead = s(14, 19, FontWeight.W400)
    val Label = s(13, 18, FontWeight.W500, 0.05f)
    val Footnote = s(13, 18, FontWeight.W400)
    val Caption = s(12, 16, FontWeight.W400, 0.1f)
    val Numbers = s(14, 18, FontWeight.W500, 0.1f).copy(fontFeatureSettings = "tnum")
}

@Composable
fun GlazeTheme(content: @Composable () -> Unit) {
    val palette = if (isSystemInDarkTheme()) DarkPalette else LightPalette
    val scheme = if (palette.dark) darkColorScheme(
        primary = palette.tint, onPrimary = Color.White, surface = palette.bg, onSurface = palette.text,
        surfaceVariant = palette.surface, onSurfaceVariant = palette.text2, background = palette.bg, onBackground = palette.text,
        outline = palette.separator, error = palette.danger, surfaceContainerHigh = palette.surface,
    ) else lightColorScheme(
        primary = palette.tint, onPrimary = Color.White, surface = palette.bg, onSurface = palette.text,
        surfaceVariant = palette.surface, onSurfaceVariant = palette.text2, background = palette.bg, onBackground = palette.text,
        outline = palette.separator, error = palette.danger, surfaceContainerHigh = palette.surface,
    )
    CompositionLocalProvider(LocalPalette provides palette, LocalContentColor provides palette.text) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MaterialTheme.typography.copy(bodyLarge = T.Body, bodyMedium = T.Callout, labelLarge = T.Label, titleLarge = T.Title),
            content = content,
        )
    }
}
