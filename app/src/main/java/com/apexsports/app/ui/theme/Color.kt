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
        swatchPreview = Color(0xFF1C1C1E)
    )

    val PitchEmerald = ApexThemePalette(
        isLight = false,
        background = Color(0xFF0E4228),
        cardSurface = Color(0xFF1B5B3B),
        secondarySurface = Color(0xFF256F49),
        tertiarySurface = Color(0xFF33855A),
        hairlineBorder = Color(0xFF39885E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFC2E2D1),
        textTertiary = Color(0xFF8BB8A0),
        liveRed = Color(0xFFFF453A),
        liveRedSoft = Color(0x33FF453A),
        accentBlue = Color(0xFF34D399),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2E4ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF1B5B3B)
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
        accentBlue = Color(0xFF60A5FA),
        successGreen = Color(0xFF34D399),
        successGreenSoft = Color(0x2A34D399),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF1B4D8C)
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
        accentBlue = Color(0xFFFB923C),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x284ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF763026)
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
        accentBlue = Color(0xFF2DD4BF),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x2A4ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF16616D)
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
        accentBlue = Color(0xFFC4B5FD),
        successGreen = Color(0xFF4ADE80),
        successGreenSoft = Color(0x284ADE80),
        warningAmber = Color(0xFFFDE047),
        swatchPreview = Color(0xFF432B82)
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

    fun forOption(option: AppThemeOption): ApexThemePalette = when (option) {
        AppThemeOption.MIDNIGHT -> Midnight
        AppThemeOption.PITCH_EMERALD -> PitchEmerald
        AppThemeOption.COBALT -> Cobalt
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
