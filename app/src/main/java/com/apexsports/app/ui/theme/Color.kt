package com.apexsports.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.domain.model.SportsTextureStyle

data class ApexThemePalette(
    val isLight: Boolean,
    val background: Color,
    val cardSurface: Color,
    val secondarySurface: Color,
    val tertiarySurface: Color,
    val hairlineBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val liveRed: Color,
    val liveRedSoft: Color,
    val accentBlue: Color,
    val successGreen: Color,
    val successGreenSoft: Color,
    val warningAmber: Color,
    val swatchPreview: Color,
    val primaryCta: Color = textPrimary,
    val onPrimaryCta: Color = background,
    val textureStyle: SportsTextureStyle = SportsTextureStyle.NONE
)

object ApexPalettes {
    val Midnight = ApexThemePalette(
        isLight = false,
        background = Color(0xFF000000),
        cardSurface = Color(0xFF1C1C1E),
        secondarySurface = Color(0xFF2C2C2E),
        tertiarySurface = Color(0xFF3A3A3C),
        hairlineBorder = Color(0xFF2C2C2E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF8E8E93),
        textTertiary = Color(0xFF636366),
        liveRed = Color(0xFFFF3B30),
        liveRedSoft = Color(0x28FF3B30),
        accentBlue = Color(0xFF0A84FF),
        successGreen = Color(0xFF30D158),
        successGreenSoft = Color(0x2230D158),
        warningAmber = Color(0xFFFFD60A),
        swatchPreview = Color(0xFF1C1C1E),
        textureStyle = SportsTextureStyle.NONE
    )

    val PitchEmerald = ApexThemePalette(
        isLight = false,
        background = Color(0xFF0B3522),
        cardSurface = Color(0xFF134630),
        secondarySurface = Color(0xFF1D5A3F),
        tertiarySurface = Color(0xFF276E4E),
        hairlineBorder = Color(0xFF2C7555),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFB5DBC6),
        textTertiary = Color(0xFF80B096),
        liveRed = Color(0xFFFF3B30),
        liveRedSoft = Color(0x33FF3B30),
        accentBlue = Color(0xFFF6DC90),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2E4ADE80),
        warningAmber = Color(0xFFF6DC90),
        swatchPreview = Color(0xFF134630),
        primaryCta = Color(0xFFF6DC90),
        onPrimaryCta = Color(0xFF0A2418),
        textureStyle = SportsTextureStyle.SOCCER_PITCH
    )

    val Light = ApexThemePalette(
        isLight = true,
        background = Color(0xFFF2F2F7),
        cardSurface = Color(0xFFFFFFFF),
        secondarySurface = Color(0xFFE5E5EA),
        tertiarySurface = Color(0xFFD1D1D6),
        hairlineBorder = Color(0xFFE2E2E7),
        textPrimary = Color(0xFF111111),
        textSecondary = Color(0xFF636366),
        textTertiary = Color(0xFF8E8E93),
        liveRed = Color(0xFFFF3B30),
        liveRedSoft = Color(0x1AFF3B30),
        accentBlue = Color(0xFF007AFF),
        successGreen = Color(0xFF1F9D45),
        successGreenSoft = Color(0x1A1F9D45),
        warningAmber = Color(0xFFB26A00),
        swatchPreview = Color(0xFFFFFFFF),
        textureStyle = SportsTextureStyle.NONE
    )

    // --- Bright New Sports-Textured Themes ---

    val HardwoodCourt = ApexThemePalette(
        isLight = false,
        background = Color(0xFF3E2614),
        cardSurface = Color(0xFF54351C),
        secondarySurface = Color(0xFF6B4426),
        tertiarySurface = Color(0xFF825430),
        hairlineBorder = Color(0xFF8A5C38),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFF5D8BA),
        textTertiary = Color(0xFFD4AC83),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x36FF453A),
        accentBlue = Color(0xFFFFD166),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x284ADE80),
        warningAmber = Color(0xFFFFD166),
        swatchPreview = Color(0xFF6B4426),
        primaryCta = Color(0xFFFFD166),
        onPrimaryCta = Color(0xFF2B180A),
        textureStyle = SportsTextureStyle.BASKETBALL_COURT
    )

    val GridironTurf = ApexThemePalette(
        isLight = false,
        background = Color(0xFF10492B),
        cardSurface = Color(0xFF185E39),
        secondarySurface = Color(0xFF227548),
        tertiarySurface = Color(0xFF2D8C58),
        hairlineBorder = Color(0xFF379E66),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFC8F0D8),
        textTertiary = Color(0xFF91CFA9),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x36FF453A),
        accentBlue = Color(0xFFFDE047),
        successGreen = Color(0xFF86EFAC),
        successGreenSoft = Color(0x2C86EFAC),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF185E39),
        primaryCta = Color(0xFFFDE047),
        onPrimaryCta = Color(0xFF0A2E1B),
        textureStyle = SportsTextureStyle.FOOTBALL_GRIDIRON
    )

    val DiamondClay = ApexThemePalette(
        isLight = false,
        background = Color(0xFF153B66),
        cardSurface = Color(0xFF1E4E82),
        secondarySurface = Color(0xFF29629E),
        tertiarySurface = Color(0xFF3576BA),
        hairlineBorder = Color(0xFF4284C9),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFCCE3FA),
        textTertiary = Color(0xFF95BCE3),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x36FF453A),
        accentBlue = Color(0xFFFBBF24),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2A4ADE80),
        warningAmber = Color(0xFFFBBF24),
        swatchPreview = Color(0xFF1E4E82),
        primaryCta = Color(0xFFFBBF24),
        onPrimaryCta = Color(0xFF0C2440),
        textureStyle = SportsTextureStyle.BASEBALL_DIAMOND
    )

    val RinkIce = ApexThemePalette(
        isLight = false,
        background = Color(0xFF144B6E),
        cardSurface = Color(0xFF1E618A),
        secondarySurface = Color(0xFF2978A8),
        tertiarySurface = Color(0xFF358FC4),
        hairlineBorder = Color(0xFF47A0D6),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFD0ECFA),
        textTertiary = Color(0xFF9ACBE6),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x33FF453A),
        accentBlue = Color(0xFF7DD3FC),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2A4ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF1E618A),
        primaryCta = Color(0xFFBAE6FD),
        onPrimaryCta = Color(0xFF0B2F47),
        textureStyle = SportsTextureStyle.HOCKEY_RINK
    )

    val ArenaSky = ApexThemePalette(
        isLight = false,
        background = Color(0xFF155694),
        cardSurface = Color(0xFF1F6BB3),
        secondarySurface = Color(0xFF2B80CE),
        tertiarySurface = Color(0xFF3A95E6),
        hairlineBorder = Color(0xFF4CA3F0),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFD1E8FF),
        textTertiary = Color(0xFF9AC6F2),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x36FF453A),
        accentBlue = Color(0xFFA7F3D0),
        successGreen = Color(0xFF6EE7B7),
        successGreenSoft = Color(0x2E6EE7B7),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF1F6BB3),
        primaryCta = Color(0xFFA7F3D0),
        onPrimaryCta = Color(0xFF0B2F52),
        textureStyle = SportsTextureStyle.STADIUM_RAYS
    )

    val MiamiHeat = ApexThemePalette(
        isLight = false,
        background = Color(0xFF5C1E42),
        cardSurface = Color(0xFF752854),
        secondarySurface = Color(0xFF8F3468),
        tertiarySurface = Color(0xFFA8427C),
        hairlineBorder = Color(0xFFBA528D),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFFAD4EA),
        textTertiary = Color(0xFFE09DC4),
        liveRed = Color(0xFFFF5A5F),
        liveRedSoft = Color(0x36FF5A5F),
        accentBlue = Color(0xFFFDBA74),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2A4ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF752854),
        primaryCta = Color(0xFFFDBA74),
        onPrimaryCta = Color(0xFF361026),
        textureStyle = SportsTextureStyle.STADIUM_RAYS
    )

    fun forOption(option: AppThemeOption): ApexThemePalette = when (option) {
        AppThemeOption.MIDNIGHT -> Midnight
        AppThemeOption.PITCH_EMERALD -> PitchEmerald
        AppThemeOption.LIGHT -> Light
        AppThemeOption.HARDWOOD_COURT -> HardwoodCourt
        AppThemeOption.GRIDIRON_TURF -> GridironTurf
        AppThemeOption.DIAMOND_CLAY -> DiamondClay
        AppThemeOption.RINK_ICE -> RinkIce
        AppThemeOption.ARENA_SKY -> ArenaSky
        AppThemeOption.MIAMI_HEAT -> MiamiHeat
    }
}

val LocalApexPalette = staticCompositionLocalOf { ApexPalettes.PitchEmerald }

object ApexColors {
    val TrueBlack: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.background
    val CardSurface: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.cardSurface
    val SecondarySurface: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.secondarySurface
    val TertiarySurface: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.tertiarySurface
    val HairlineBorder: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.hairlineBorder
    val TextPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.textPrimary
    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.textSecondary
    val TextTertiary: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.textTertiary
    val LiveRed: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.liveRed
    val LiveRedSoft: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.liveRedSoft
    val AccentBlue: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.accentBlue
    val SuccessGreen: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.successGreen
    val SuccessGreenSoft: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.successGreenSoft
    val WarningAmber: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.warningAmber
    val PrimaryCta: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.primaryCta
    val OnPrimaryCta: Color
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.onPrimaryCta
    val TextureStyle: SportsTextureStyle
        @Composable @ReadOnlyComposable get() = LocalApexPalette.current.textureStyle
}

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF2C2C2E)): Color {
    if (hex.isNullOrBlank()) return fallback
    val cleaned = hex.trim().removePrefix("#")
    val normalized = when (cleaned.length) {
        3 -> buildString {
            cleaned.forEach { append(it).append(it) }
        }
        6 -> cleaned
        8 -> return runCatching { Color(cleaned.toLong(16)) }.getOrDefault(fallback)
        else -> return fallback
    }
    return runCatching {
        Color(("FF$normalized").toLong(16))
    }.getOrDefault(fallback)
}
