package com.apexsports.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.domain.model.EventCardStyle
import kotlin.math.sin
import kotlin.random.Random

val LocalEventCardStyle = staticCompositionLocalOf { EventCardStyle.DIAGONAL }

@Composable
fun ApexSportsTheme(
    themeOption: AppThemeOption = AppThemeOption.MIDNIGHT,
    eventCardStyle: EventCardStyle = EventCardStyle.DIAGONAL,
    content: @Composable () -> Unit
) {
    val palette = ApexPalettes.forOption(themeOption)
    val colorScheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.textPrimary,
            onPrimary = palette.cardSurface,
            primaryContainer = palette.secondarySurface,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentBlue,
            onSecondary = palette.cardSurface,
            secondaryContainer = palette.secondarySurface,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.liveRed,
            onTertiary = palette.cardSurface,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.cardSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.secondarySurface,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairlineBorder,
            outlineVariant = palette.tertiarySurface,
            error = palette.liveRed,
            onError = palette.cardSurface
        )
    } else {
        darkColorScheme(
            primary = palette.textPrimary,
            onPrimary = palette.background,
            primaryContainer = palette.secondarySurface,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentBlue,
            onSecondary = palette.textPrimary,
            secondaryContainer = palette.secondarySurface,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.liveRed,
            onTertiary = palette.textPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.cardSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.secondarySurface,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairlineBorder,
            outlineVariant = palette.tertiarySurface,
            error = palette.liveRed,
            onError = palette.textPrimary
        )
    }

    CompositionLocalProvider(
        LocalApexPalette provides palette,
        LocalEventCardStyle provides eventCardStyle
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = apexTypography(palette),
            content = content
        )
    }
}

private data class SnowFlake(
    val xFraction: Float,
    val initialY: Float,
    val radiusDp: Float,
    val speed: Float,
    val driftAmp: Float,
    val driftPhase: Float,
    val alpha: Float
)

/**
 * Lightweight, touch-transparent falling snow overlay rendered over the Snowfall Christmas theme.
 * Zero allocations per frame and precomputed flake parameters.
 */
@Composable
fun SnowfallOverlay() {
    val flakes = remember {
        val rng = Random(20261225)
        List(42) {
            SnowFlake(
                xFraction = rng.nextFloat(),
                initialY = rng.nextFloat(),
                radiusDp = 1.2f + rng.nextFloat() * 2.4f,
                speed = 0.035f + rng.nextFloat() * 0.065f,
                driftAmp = 0.008f + rng.nextFloat() * 0.018f,
                driftPhase = rng.nextFloat() * 6.283f,
                alpha = 0.22f + rng.nextFloat() * 0.42f
            )
        }
    }
    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                elapsedSeconds = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val t = elapsedSeconds
        for (i in flakes.indices) {
            val f = flakes[i]
            val yFrac = (f.initialY + t * f.speed) % 1f
            val xFrac = (f.xFraction + sin(t * 0.9f + f.driftPhase) * f.driftAmp).coerceIn(0f, 1f)
            drawCircle(
                color = Color.White.copy(alpha = f.alpha),
                radius = f.radiusDp * density,
                center = Offset(xFrac * w, yFrac * h)
            )
        }
    }
}
