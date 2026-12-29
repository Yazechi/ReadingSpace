package com.readingspace.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class ReadingSpacePalette(
    val id: String,
    val label: String,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val hairline: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val ok: Color,
    val warn: Color,
    val danger: Color
)

val ObsidianPalette = ReadingSpacePalette(
    id = "obsidian",
    label = "Archival Obsidian",
    isDark = true,
    background = Color(0xFF0B0C10),
    surface = Color(0xFF12141B),
    elevated = Color(0xFF1A1D27),
    hairline = Color(0xFF232734),
    ink = Color(0xFFF3F4F6),
    inkMuted = Color(0xFF9CA3AF),
    inkSubtle = Color(0xFF6B7280),
    accent = Color(0xFFE04F54),
    accentSoft = Color(0x28E04F54),
    onAccent = Color(0xFFFFFFFF),
    ok = Color(0xFF3FB950),
    warn = Color(0xFFE5A000),
    danger = Color(0xFFE5484D)
)

val DaylightPalette = ReadingSpacePalette(
    id = "daylight",
    label = "Studio Daylight",
    isDark = false,
    background = Color(0xFFF7F8FA),
    surface = Color(0xFFFFFFFF),
    elevated = Color(0xFFECEFF4),
    hairline = Color(0xFFDCE0E8),
    ink = Color(0xFF121419),
    inkMuted = Color(0xFF565E6D),
    inkSubtle = Color(0xFF838B9A),
    accent = Color(0xFFD6393F),
    accentSoft = Color(0x1AD6393F),
    onAccent = Color(0xFFFFFFFF),
    ok = Color(0xFF1A7F37),
    warn = Color(0xFF9A6700),
    danger = Color(0xFFCF222E)
)

val DuskSlatePalette = ReadingSpacePalette(
    id = "dusk-slate",
    label = "Dusk Slate",
    isDark = true,
    background = Color(0xFF151821),
    surface = Color(0xFF1D222E),
    elevated = Color(0xFF262C3C),
    hairline = Color(0xFF31394D),
    ink = Color(0xFFE6EAF3),
    inkMuted = Color(0xFF99A5BD),
    inkSubtle = Color(0xFF6A758D),
    accent = Color(0xFF6B92F6),
    accentSoft = Color(0x286B92F6),
    onAccent = Color(0xFF0E121B),
    ok = Color(0xFF4CC38A),
    warn = Color(0xFFE2A336),
    danger = Color(0xFFE5534B)
)

val WarmPaperPalette = ReadingSpacePalette(
    id = "warm-paper",
    label = "Warm Paper",
    isDark = false,
    background = Color(0xFFF4EFE4),
    surface = Color(0xFFFAF6EE),
    elevated = Color(0xFFEAE2D2),
    hairline = Color(0xFFD8CEB9),
    ink = Color(0xFF29231C),
    inkMuted = Color(0xFF685C4E),
    inkSubtle = Color(0xFF8E8172),
    accent = Color(0xFFB54836),
    accentSoft = Color(0x1FB54836),
    onAccent = Color(0xFFFFFFFF),
    ok = Color(0xFF2E6F40),
    warn = Color(0xFF8F5D12),
    danger = Color(0xFFB4322A)
)

val AllAppThemes: List<ReadingSpacePalette> = listOf(
    ObsidianPalette,
    DaylightPalette,
    DuskSlatePalette,
    WarmPaperPalette
)

fun paletteById(id: String): ReadingSpacePalette =
    AllAppThemes.find { it.id == id } ?: ObsidianPalette

@Immutable
data class NovelCanvasColors(
    val id: String,
    val label: String,
    val background: Color,
    val ink: Color,
    val muted: Color,
    val hairline: Color,
    val highlight: Color
)

val NovelCanvasThemes: List<NovelCanvasColors> = listOf(
    NovelCanvasColors(
        id = "daylight",
        label = "Daylight",
        background = Color(0xFFFAFAFA),
        ink = Color(0xFF1A1B1E),
        muted = Color(0xFF666B75),
        hairline = Color(0xFFE5E7EB),
        highlight = Color(0x1AE5484D)
    ),
    NovelCanvasColors(
        id = "warm-paper",
        label = "Warm Paper",
        background = Color(0xFFF4EFE4),
        ink = Color(0xFF2B241C),
        muted = Color(0xFF6F6253),
        hairline = Color(0xFFDCD2BF),
        highlight = Color(0x1FB54836)
    ),
    NovelCanvasColors(
        id = "dusk-slate",
        label = "Dusk Slate",
        background = Color(0xFF1A1E29),
        ink = Color(0xFFDDE2EE),
        muted = Color(0xFF8F9BB3),
        hairline = Color(0xFF2D3446),
        highlight = Color(0x286B92F6)
    ),
    NovelCanvasColors(
        id = "oled-ink",
        label = "OLED Ink",
        background = Color(0xFF000000),
        ink = Color(0xFFD7D7DC),
        muted = Color(0xFF7B7D85),
        hairline = Color(0xFF1E1F24),
        highlight = Color(0x2EE5484D)
    )
)

fun novelCanvasById(id: String): NovelCanvasColors =
    NovelCanvasThemes.find { it.id == id } ?: NovelCanvasThemes[1]

val LocalReadingSpacePalette = staticCompositionLocalOf { ObsidianPalette }

object ReadingSpaceTheme {
    val palette: ReadingSpacePalette
        @Composable get() = LocalReadingSpacePalette.current
}

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

@Composable
fun ReadingSpaceTheme(
    themeId: String,
    content: @Composable () -> Unit
) {
    val p = paletteById(themeId)
    val colorScheme = if (p.isDark) {
        darkColorScheme(
            primary = p.accent,
            onPrimary = p.onAccent,
            primaryContainer = p.accentSoft,
            onPrimaryContainer = p.ink,
            secondary = p.inkMuted,
            onSecondary = p.background,
            background = p.background,
            onBackground = p.ink,
            surface = p.surface,
            onSurface = p.ink,
            surfaceVariant = p.elevated,
            onSurfaceVariant = p.inkMuted,
            outline = p.hairline,
            error = p.danger,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = p.accent,
            onPrimary = p.onAccent,
            primaryContainer = p.accentSoft,
            onPrimaryContainer = p.ink,
            secondary = p.inkMuted,
            onSecondary = p.surface,
            background = p.background,
            onBackground = p.ink,
            surface = p.surface,
            onSurface = p.ink,
            surfaceVariant = p.elevated,
            onSurfaceVariant = p.inkMuted,
            outline = p.hairline,
            error = p.danger,
            onError = Color.White
        )
    }

    CompositionLocalProvider(LocalReadingSpacePalette provides p) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
