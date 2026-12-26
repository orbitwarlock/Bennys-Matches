package com.apexsports.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.apexsports.app.domain.model.AppThemeOption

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
    val onPrimaryCta: Color = background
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
        swatchPreview = Color(0xFF1C1C1E)
    )

    val PitchEmerald = ApexThemePalette(
        isLight = false,
        background = Color(0xFF082419),
        cardSurface = Color(0xFF143326),
        secondarySurface = Color(0xFF1C4232),
        tertiarySurface = Color(0xFF285742),
        hairlineBorder = Color(0xFF24523E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9BBBA9),
        textTertiary = Color(0xFF6B8F7C),
        liveRed = Color(0xFFFF3B30),
        liveRedSoft = Color(0x33FF3B30),
        accentBlue = Color(0xFFF6DC90),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2E34D399),
        warningAmber = Color(0xFFF6DC90),
        swatchPreview = Color(0xFF143326),
        primaryCta = Color(0xFFF6DC90),
        onPrimaryCta = Color(0xFF0B1F16)
    )

    val Cobalt = ApexThemePalette(
        isLight = false,
        background = Color(0xFF0F386C),
        cardSurface = Color(0xFF1B4D8C),
        secondarySurface = Color(0xFF2760A8),
        tertiarySurface = Color(0xFF3574C2),
        hairlineBorder = Color(0xFF3E7CC7),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFC4DCF7),
        textTertiary = Color(0xFF8EB4DE),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x33FF453A),
        accentBlue = Color(0xFF93C5FD),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2A34D399),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF1B4D8C),
        primaryCta = Color(0xFF93C5FD),
        onPrimaryCta = Color(0xFF0B1F3A)
    )

    val Coral = ApexThemePalette(
        isLight = false,
        background = Color(0xFF5E241C),
        cardSurface = Color(0xFF763026),
        secondarySurface = Color(0xFF8F3D31),
        tertiarySurface = Color(0xFFA84C3E),
        hairlineBorder = Color(0xFFB55849),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFF7D4CE),
        textTertiary = Color(0xFFD9A39A),
        liveRed = Color(0xFFFF5252),
        liveRedSoft = Color(0x33FF5252),
        accentBlue = Color(0xFFFDBA74),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x284ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF763026),
        primaryCta = Color(0xFFFDBA74),
        onPrimaryCta = Color(0xFF32120E)
    )

    val Teal = ApexThemePalette(
        isLight = false,
        background = Color(0xFF0D4A54),
        cardSurface = Color(0xFF16616D),
        secondarySurface = Color(0xFF1F7887),
        tertiarySurface = Color(0xFF2B8FA0),
        hairlineBorder = Color(0xFF3895A4),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFC2E8EE),
        textTertiary = Color(0xFF8BC4CE),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x33FF453A),
        accentBlue = Color(0xFF5EEAD4),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2A4ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF16616D),
        primaryCta = Color(0xFF5EEAD4),
        onPrimaryCta = Color(0xFF082F36)
    )

    val Violet = ApexThemePalette(
        isLight = false,
        background = Color(0xFF321F64),
        cardSurface = Color(0xFF432B82),
        secondarySurface = Color(0xFF5539A1),
        tertiarySurface = Color(0xFF6749BA),
        hairlineBorder = Color(0xFF7658C4),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFDED4FA),
        textTertiary = Color(0xFFB3A3E0),
        liveRed = Color(0xFFFF4D6D),
        liveRedSoft = Color(0x33FF4D6D),
        accentBlue = Color(0xFFDDD6FE),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x284ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF432B82),
        primaryCta = Color(0xFFDDD6FE),
        onPrimaryCta = Color(0xFF1E123B)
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
        swatchPreview = Color(0xFFFFFFFF)
    )

    val MatchdayObsidian = ApexThemePalette(
        isLight = false,
        background = Color(0xFF06120E),
        cardSurface = Color(0xFF0E2119),
        secondarySurface = Color(0xFF153025),
        tertiarySurface = Color(0xFF1E4234),
        hairlineBorder = Color(0xFF1C3A2E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9EBBA9),
        textTertiary = Color(0xFF698A77),
        liveRed = Color(0xFFFF3B30),
        liveRedSoft = Color(0x33FF3B30),
        accentBlue = Color(0xFFF6DC90),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2E34D399),
        warningAmber = Color(0xFFF6DC90),
        swatchPreview = Color(0xFF0E2119),
        primaryCta = Color(0xFFF6DC90),
        onPrimaryCta = Color(0xFF082419)
    )

    val CrimsonArena = ApexThemePalette(
        isLight = false,
        background = Color(0xFF140709),
        cardSurface = Color(0xFF240D11),
        secondarySurface = Color(0xFF35141A),
        tertiarySurface = Color(0xFF471C24),
        hairlineBorder = Color(0xFF441921),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFD9B4B9),
        textTertiary = Color(0xFFA2767C),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x36FF453A),
        accentBlue = Color(0xFFFFD166),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2A4ADE80),
        warningAmber = Color(0xFFFFD166),
        swatchPreview = Color(0xFF240D11),
        primaryCta = Color(0xFFFFD166),
        onPrimaryCta = Color(0xFF210A0E)
    )

    val ArcticNight = ApexThemePalette(
        isLight = false,
        background = Color(0xFF071320),
        cardSurface = Color(0xFF0F2238),
        secondarySurface = Color(0xFF17314F),
        tertiarySurface = Color(0xFF21426A),
        hairlineBorder = Color(0xFF213F63),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFAECAE6),
        textTertiary = Color(0xFF7496B8),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x33FF453A),
        accentBlue = Color(0xFF7DD3FC),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2A34D399),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF0F2238),
        primaryCta = Color(0xFF7DD3FC),
        onPrimaryCta = Color(0xFF061A2B)
    )

    val ChampionshipGold = ApexThemePalette(
        isLight = false,
        background = Color(0xFF100E09),
        cardSurface = Color(0xFF1C1911),
        secondarySurface = Color(0xFF2A2519),
        tertiarySurface = Color(0xFF393221),
        hairlineBorder = Color(0xFF3B331F),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFD6C9A5),
        textTertiary = Color(0xFF9C8F6D),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x33FF453A),
        accentBlue = Color(0xFFF8CF58),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x284ADE80),
        warningAmber = Color(0xFFF8CF58),
        swatchPreview = Color(0xFF1C1911),
        primaryCta = Color(0xFFF8CF58),
        onPrimaryCta = Color(0xFF1C1606)
    )

    val MintCarbon = ApexThemePalette(
        isLight = false,
        background = Color(0xFF090E10),
        cardSurface = Color(0xFF121C1F),
        secondarySurface = Color(0xFF1B2A2F),
        tertiarySurface = Color(0xFF253940),
        hairlineBorder = Color(0xFF20353B),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFA7C4C8),
        textTertiary = Color(0xFF6B8A8F),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x33FF453A),
        accentBlue = Color(0xFF34F5C5),
        successGreen = Color(0xFF34F5C5),
        successGreenSoft = Color(0x2834F5C5),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF121C1F),
        primaryCta = Color(0xFF34F5C5),
        onPrimaryCta = Color(0xFF05241D)
    )

    fun forOption(option: AppThemeOption): ApexThemePalette = when (option) {
        AppThemeOption.MIDNIGHT -> Midnight
        AppThemeOption.MATCHDAY_OBSIDIAN -> MatchdayObsidian
        AppThemeOption.PITCH_EMERALD -> PitchEmerald
        AppThemeOption.CRIMSON_ARENA -> CrimsonArena
        AppThemeOption.ARCTIC_NIGHT -> ArcticNight
        AppThemeOption.COBALT -> Cobalt
        AppThemeOption.CHAMPIONSHIP_GOLD -> ChampionshipGold
        AppThemeOption.MINT_CARBON -> MintCarbon
        AppThemeOption.CORAL -> Coral
        AppThemeOption.TEAL -> Teal
        AppThemeOption.VIOLET -> Violet
        AppThemeOption.LIGHT -> Light
    }
}

val LocalApexPalette = staticCompositionLocalOf { ApexPalettes.Midnight }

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
