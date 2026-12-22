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
    val swatchPreview: Color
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
        swatchPreview = Color(0xFFFF3B30)
    )

    val Slate = ApexThemePalette(
        isLight = false,
        background = Color(0xFF0B0F17),
        cardSurface = Color(0xFF161E2B),
        secondarySurface = Color(0xFF222E42),
        tertiarySurface = Color(0xFF31415C),
        hairlineBorder = Color(0xFF263348),
        textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFF94A3B8),
        textTertiary = Color(0xFF64748B),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x28FF453A),
        accentBlue = Color(0xFF38BDF8),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2234D399),
        warningAmber = Color(0xFFFBBF24),
        swatchPreview = Color(0xFF38BDF8)
    )

    val Emerald = ApexThemePalette(
        isLight = false,
        background = Color(0xFF06110C),
        cardSurface = Color(0xFF102019),
        secondarySurface = Color(0xFF193227),
        tertiarySurface = Color(0xFF244738),
        hairlineBorder = Color(0xFF1D392D),
        textPrimary = Color(0xFFF0FDF4),
        textSecondary = Color(0xFF86A796),
        textTertiary = Color(0xFF567666),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x28FF453A),
        accentBlue = Color(0xFF30D158),
        successGreen = Color(0xFF30D158),
        successGreenSoft = Color(0x2630D158),
        warningAmber = Color(0xFFFFD60A),
        swatchPreview = Color(0xFF30D158)
    )

    val Sunset = ApexThemePalette(
        isLight = false,
        background = Color(0xFF100B09),
        cardSurface = Color(0xFF201815),
        secondarySurface = Color(0xFF322520),
        tertiarySurface = Color(0xFF47362E),
        hairlineBorder = Color(0xFF362822),
        textPrimary = Color(0xFFFFF7ED),
        textSecondary = Color(0xFFB59E92),
        textTertiary = Color(0xFF7C685E),
        liveRed = Color(0xFFFF6934),
        liveRedSoft = Color(0x2BFF6934),
        accentBlue = Color(0xFFFF9F0A),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2234D399),
        warningAmber = Color(0xFFFF9F0A),
        swatchPreview = Color(0xFFFF9F0A)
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

    val Christmas = ApexThemePalette(
        isLight = false,
        background = Color(0xFF061610),
        cardSurface = Color(0xFF0E261D),
        secondarySurface = Color(0xFF173A2C),
        tertiarySurface = Color(0xFF23523F),
        hairlineBorder = Color(0xFF1E4636),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFB5C9C0),
        textTertiary = Color(0xFF6F8F81),
        liveRed = Color(0xFFE11D48),
        liveRedSoft = Color(0x2EE11D48),
        accentBlue = Color(0xFFFACC15),
        successGreen = Color(0xFF22C55E),
        successGreenSoft = Color(0x2622C55E),
        warningAmber = Color(0xFFFACC15),
        swatchPreview = Color(0xFFE11D48)
    )

    val Snowfall = ApexThemePalette(
        isLight = false,
        background = Color(0xFF06121C),
        cardSurface = Color(0xFF0E2030),
        secondarySurface = Color(0xFF173147),
        tertiarySurface = Color(0xFF234561),
        hairlineBorder = Color(0xFF1F3E57),
        textPrimary = Color(0xFFF4F9FD),
        textSecondary = Color(0xFFA7C4DA),
        textTertiary = Color(0xFF6A8CA6),
        liveRed = Color(0xFFFF4D6D),
        liveRedSoft = Color(0x2EFF4D6D),
        accentBlue = Color(0xFF7DD3FC),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2634D399),
        warningAmber = Color(0xFFFCD34D),
        swatchPreview = Color(0xFFE0F2FE)
    )

    val CandyCane = ApexThemePalette(
        isLight = false,
        background = Color(0xFF160508),
        cardSurface = Color(0xFF260B10),
        secondarySurface = Color(0xFF3A121A),
        tertiarySurface = Color(0xFF521B26),
        hairlineBorder = Color(0xFF441620),
        textPrimary = Color(0xFFFFF5F7),
        textSecondary = Color(0xFFD6A8B2),
        textTertiary = Color(0xFF96636E),
        liveRed = Color(0xFFFF3B5C),
        liveRedSoft = Color(0x30FF3B5C),
        accentBlue = Color(0xFFFF6B81),
        successGreen = Color(0xFF22C55E),
        successGreenSoft = Color(0x2622C55E),
        warningAmber = Color(0xFFFBBF24),
        swatchPreview = Color(0xFFFF3B5C)
    )

    val Royal = ApexThemePalette(
        isLight = false,
        background = Color(0xFF0C091A),
        cardSurface = Color(0xFF17122E),
        secondarySurface = Color(0xFF241D45),
        tertiarySurface = Color(0xFF352B63),
        hairlineBorder = Color(0xFF2B2252),
        textPrimary = Color(0xFFF5F3FF),
        textSecondary = Color(0xFFA59DC7),
        textTertiary = Color(0xFF6E6594),
        liveRed = Color(0xFFFF4D6D),
        liveRedSoft = Color(0x29FF4D6D),
        accentBlue = Color(0xFFA78BFA),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2234D399),
        warningAmber = Color(0xFFFBBF24),
        swatchPreview = Color(0xFFA78BFA)
    )

    val Arctic = ApexThemePalette(
        isLight = false,
        background = Color(0xFF07131A),
        cardSurface = Color(0xFF10222D),
        secondarySurface = Color(0xFF183242),
        tertiarySurface = Color(0xFF23475C),
        hairlineBorder = Color(0xFF1D3B4D),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFF94B4C7),
        textTertiary = Color(0xFF5D7F94),
        liveRed = Color(0xFFFF5252),
        liveRedSoft = Color(0x28FF5252),
        accentBlue = Color(0xFF22D3EE),
        successGreen = Color(0xFF2DD4BF),
        successGreenSoft = Color(0x242DD4BF),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF22D3EE)
    )

    val Crimson = ApexThemePalette(
        isLight = false,
        background = Color(0xFF0E0709),
        cardSurface = Color(0xFF1E1014),
        secondarySurface = Color(0xFF301920),
        tertiarySurface = Color(0xFF47252F),
        hairlineBorder = Color(0xFF381D25),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFC4A0AA),
        textTertiary = Color(0xFF87646E),
        liveRed = Color(0xFFF43F5E),
        liveRedSoft = Color(0x2CF43F5E),
        accentBlue = Color(0xFFFB7185),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2234D399),
        warningAmber = Color(0xFFFBBF24),
        swatchPreview = Color(0xFFF43F5E)
    )

    fun forOption(option: AppThemeOption): ApexThemePalette = when (option) {
        AppThemeOption.MIDNIGHT -> Midnight
        AppThemeOption.SLATE -> Slate
        AppThemeOption.EMERALD -> Emerald
        AppThemeOption.SUNSET -> Sunset
        AppThemeOption.CHRISTMAS -> Christmas
        AppThemeOption.SNOWFALL -> Snowfall
        AppThemeOption.CANDYCANE -> CandyCane
        AppThemeOption.ROYAL -> Royal
        AppThemeOption.ARCTIC -> Arctic
        AppThemeOption.CRIMSON -> Crimson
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
