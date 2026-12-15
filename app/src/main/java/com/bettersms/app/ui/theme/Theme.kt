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
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.bettersms.app.R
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

/** Bundled sans fonts (SIL Open Font License); SYSTEM uses the phone's own font. */
enum class AppFont(val label: String, val family: FontFamily) {
    SYSTEM("System", FontFamily.Default),
    INTER(
        "Inter",
        FontFamily(
            Font(R.font.inter_regular, FontWeight.Normal), Font(R.font.inter_medium, FontWeight.Medium),
            Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold),
        ),
    ),
    MANROPE(
        "Manrope",
        FontFamily(
            Font(R.font.manrope_regular, FontWeight.Normal), Font(R.font.manrope_medium, FontWeight.Medium),
            Font(R.font.manrope_semibold, FontWeight.SemiBold), Font(R.font.manrope_bold, FontWeight.Bold),
        ),
    ),
    PLUS_JAKARTA(
        "Plus Jakarta Sans",
        FontFamily(
            Font(R.font.plusjakarta_regular, FontWeight.Normal), Font(R.font.plusjakarta_medium, FontWeight.Medium),
            Font(R.font.plusjakarta_semibold, FontWeight.SemiBold), Font(R.font.plusjakarta_bold, FontWeight.Bold),
        ),
    ),
    ;

    companion object {
        fun of(index: Int): AppFont = entries.getOrElse(index) { INTER }
    }
}

/** Dark frosted palette: black base, accent glow behind translucent glass, one accent. */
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
    /** Translucent glass fills and their rim. */
    val glass: Color,
    val glassStrong: Color,
    val glassBorder: Color,
    /** Tint laid over the blur of frosted bars and dialogs. */
    val frostTint: Color,
    /** Used instead of blur where the phone can't blur (Android 11 and older). */
    val frostFallback: Color,
    /** Soft glows painted behind everything so the glass has something to frost. */
    val glowA: Color,
    val glowB: Color,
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
    glass = Color.White.copy(alpha = 0.06f),
    glassStrong = Color.White.copy(alpha = 0.10f),
    glassBorder = Color.White.copy(alpha = 0.10f),
    frostTint = Color(0xFF0A0A0C).copy(alpha = 0.55f),
    frostFallback = Color(0xFF121215).copy(alpha = 0.94f),
    glowA = accent.color.copy(alpha = 0.42f),
    glowB = lerp(accent.color, Color.White, 0.25f).copy(alpha = 0.20f),
)

val LocalPalette = staticCompositionLocalOf { paletteFor(Accent.BLUE) }

object AppTheme {
    val colors: Palette
        @Composable get() = LocalPalette.current
}

private fun typographyFor(family: FontFamily): Typography {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = family)
    return Typography(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = TextStyle(fontFamily = family, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        headlineMedium = t.headlineMedium.f(),
        headlineSmall = t.headlineSmall.f().copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.f().copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.f().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.f(),
        bodyLarge = t.bodyLarge.f(), bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(),
        labelLarge = t.labelLarge.f().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
    )
}

@Composable
fun BetterSmsTheme(accent: Int = 0, font: Int = 1, content: @Composable () -> Unit) {
    val p = paletteFor(Accent.of(accent))
    val typography = remember(font) { typographyFor(AppFont.of(font).family) }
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
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
