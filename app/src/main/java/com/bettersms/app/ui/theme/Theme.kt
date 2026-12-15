package com.bettersms.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The one bright colour the user picks; everything else is black and greys. */
enum class Accent(val label: String, val color: Color) {
    BLUE("Blue", Color(0xFF4D8DFF)),
    TEAL("Teal", Color(0xFF2DD4BF)),
    GREEN("Green", Color(0xFF4ADE80)),
    ORANGE("Orange", Color(0xFFFF9F43)),
    PINK("Pink", Color(0xFFFF6B9A)),
    PURPLE("Purple", Color(0xFFA78BFA)),
    ;

    companion object {
        fun of(index: Int): Accent = entries.getOrElse(index) { BLUE }
    }
}

/** AMOLED palette: true black background, a few greys for depth, one accent. */
@Immutable
data class Palette(
    val background: Color,
    /** Grouped sections and cards. */
    val surface: Color,
    /** Inputs, chips, incoming bubbles. */
    val surfaceHigh: Color,
    val dialog: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    /** Text/icons drawn on the accent colour. */
    val onAccent: Color,
    val danger: Color,
    val warning: Color,
    val success: Color,
) {
    val accentSoft: Color get() = accent.copy(alpha = 0.16f)
}

fun paletteFor(accent: Accent): Palette = Palette(
    background = Color.Black,
    surface = Color(0xFF111113),
    surfaceHigh = Color(0xFF1C1C1F),
    dialog = Color(0xFF161618),
    border = Color(0xFF2A2A2E),
    divider = Color(0xFF1A1A1D),
    textPrimary = Color(0xFFF2F2F3),
    textSecondary = Color(0xFFA1A1AA),
    textTertiary = Color(0xFF6E6E76),
    accent = accent.color,
    onAccent = if (accent.color.luminance() > 0.3f) Color.Black else Color.White,
    danger = Color(0xFFFF5C5C),
    warning = Color(0xFFFFB020),
    success = Color(0xFF34D399),
)

val LocalPalette = staticCompositionLocalOf { paletteFor(Accent.BLUE) }

object AppTheme {
    val colors: Palette
        @Composable get() = LocalPalette.current
}

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun BetterSmsTheme(accent: Int = 0, content: @Composable () -> Unit) {
    val p = paletteFor(Accent.of(accent))
    val scheme = darkColorScheme(
        primary = p.accent,
        onPrimary = p.onAccent,
        secondary = p.accent,
        background = p.background,
        onBackground = p.textPrimary,
        surface = p.dialog,
        onSurface = p.textPrimary,
        surfaceVariant = p.surfaceHigh,
        onSurfaceVariant = p.textSecondary,
        surfaceContainer = p.dialog,
        surfaceContainerHigh = p.dialog,
        surfaceContainerHighest = p.dialog,
        outline = p.border,
        error = p.danger,
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
