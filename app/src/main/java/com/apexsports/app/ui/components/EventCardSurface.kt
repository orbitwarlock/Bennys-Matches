package com.apexsports.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import com.apexsports.app.domain.model.EventCardStyle

/**
 * Zero-allocation vector event card backgrounds drawn once via drawWithCache.
 * Uses adaptive luminance scrims so bright team colors (yellows, light blues) stay crisp
 * behind white text, while staying silky smooth at 60fps on Onn 4K Android TV boxes.
 */
fun Modifier.eventCardSurfaceBackground(
    style: EventCardStyle,
    awayTint: Color,
    homeTint: Color,
    cardSurface: Color,
    isLightTheme: Boolean = false
): Modifier = this.drawWithCache {
    val w = size.width
    val h = size.height
    val maxLum = maxOf(awayTint.luminance(), homeTint.luminance())
    val scrimTop = if (maxLum > 0.42f) 0.30f else 0.14f
    val scrimBottom = if (maxLum > 0.42f) 0.56f else 0.44f
    val awayStrong = awayTint.copy(alpha = 0.88f)
    val homeStrong = homeTint.copy(alpha = 0.88f)
    val darkMatte = if (isLightTheme) cardSurface else Color(0xFF14161A)
    val scrim = Brush.verticalGradient(
        colors = listOf(Color.Black.copy(alpha = scrimTop), Color.Black.copy(alpha = scrimBottom))
    )
    val dividerColor = Color.White.copy(alpha = 0.46f)

    // Precompute any polygons once per size change
    val diagLeftPath = if (style == EventCardStyle.DIAGONAL) {
        Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.56f, 0f)
            lineTo(w * 0.44f, h)
            lineTo(0f, h)
            close()
        }
    } else null

    val diagRightPath = if (style == EventCardStyle.DIAGONAL) {
        Path().apply {
            moveTo(w * 0.56f, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(w * 0.44f, h)
            close()
        }
    } else null

    val wedgeLeftPath = if (style == EventCardStyle.JERSEY_WEDGES) {
        Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.14f, 0f)
            lineTo(w * 0.08f, h)
            lineTo(0f, h)
            close()
        }
    } else null

    val wedgeRightPath = if (style == EventCardStyle.JERSEY_WEDGES) {
        Path().apply {
            moveTo(w * 0.92f, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(w * 0.86f, h)
            close()
        }
    } else null

    val gradientBrush = if (style == EventCardStyle.GRADIENT) {
        Brush.horizontalGradient(
            0.0f to awayTint.copy(alpha = 0.42f),
            0.45f to cardSurface,
            0.55f to cardSurface,
            1.0f to homeTint.copy(alpha = 0.42f)
        )
    } else null

    val sideGlowAway = if (style == EventCardStyle.SIDE_BARS) {
        Brush.radialGradient(
            colors = listOf(awayTint.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(w * 0.08f, h * 0.30f),
            radius = maxOf(w * 0.34f, h * 0.9f)
        )
    } else null

    val sideGlowHome = if (style == EventCardStyle.SIDE_BARS) {
        Brush.radialGradient(
            colors = listOf(homeTint.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(w * 0.08f, h * 0.72f),
            radius = maxOf(w * 0.34f, h * 0.9f)
        )
    } else null

    val frameGlowAway = if (style == EventCardStyle.GLOW_FRAME) {
        Brush.radialGradient(
            colors = listOf(awayTint.copy(alpha = 0.26f), Color.Transparent),
            center = Offset(0f, h * 0.5f),
            radius = w * 0.45f
        )
    } else null

    val frameGlowHome = if (style == EventCardStyle.GLOW_FRAME) {
        Brush.radialGradient(
            colors = listOf(homeTint.copy(alpha = 0.26f), Color.Transparent),
            center = Offset(w, h * 0.5f),
            radius = w * 0.45f
        )
    } else null

    val bandAwayBrush = if (style == EventCardStyle.ROW_BANDS) {
        Brush.horizontalGradient(
            0.0f to awayTint.copy(alpha = 0.78f),
            0.70f to awayTint.copy(alpha = 0.22f),
            1.0f to Color.Transparent
        )
    } else null

    val bandHomeBrush = if (style == EventCardStyle.ROW_BANDS) {
        Brush.horizontalGradient(
            0.0f to homeTint.copy(alpha = 0.78f),
            0.70f to homeTint.copy(alpha = 0.22f),
            1.0f to Color.Transparent
        )
    } else null

    onDrawBehind {
        when (style) {
            EventCardStyle.DIAGONAL -> {
                drawRect(cardSurface)
                diagLeftPath?.let { drawPath(it, color = awayStrong) }
                diagRightPath?.let { drawPath(it, color = homeStrong) }
                drawLine(
                    color = dividerColor,
                    start = Offset(w * 0.56f, 0f),
                    end = Offset(w * 0.44f, h),
                    strokeWidth = 2.4f
                )
                drawRect(scrim)
            }

            EventCardStyle.SPLIT_50_50 -> {
                drawRect(cardSurface)
                drawRect(color = awayStrong, topLeft = Offset.Zero, size = Size(w * 0.5f, h))
                drawRect(color = homeStrong, topLeft = Offset(w * 0.5f, 0f), size = Size(w * 0.5f, h))
                drawLine(
                    color = dividerColor,
                    start = Offset(w * 0.5f, 0f),
                    end = Offset(w * 0.5f, h),
                    strokeWidth = 2.2f
                )
                drawRect(scrim)
            }

            EventCardStyle.ROW_BANDS -> {
                drawRect(darkMatte)
                bandAwayBrush?.let { drawRect(it, topLeft = Offset.Zero, size = Size(w, h * 0.5f)) }
                bandHomeBrush?.let { drawRect(it, topLeft = Offset(0f, h * 0.5f), size = Size(w, h * 0.5f)) }
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(0f, h * 0.5f),
                    end = Offset(w, h * 0.5f),
                    strokeWidth = 1f
                )
            }

            EventCardStyle.SIDE_BARS -> {
                drawRect(darkMatte)
                sideGlowAway?.let { drawRect(it) }
                sideGlowHome?.let { drawRect(it) }
            }

            EventCardStyle.GLOW_FRAME -> {
                drawRect(darkMatte)
                frameGlowAway?.let { drawRect(it) }
                frameGlowHome?.let { drawRect(it) }
            }

            EventCardStyle.JERSEY_WEDGES -> {
                drawRect(darkMatte)
                wedgeLeftPath?.let { drawPath(it, color = awayStrong) }
                wedgeRightPath?.let { drawPath(it, color = homeStrong) }
            }

            EventCardStyle.GRADIENT -> {
                drawRect(cardSurface)
                gradientBrush?.let { drawRect(it) }
            }
        }
    }
}

fun eventCardBorderBrush(
    style: EventCardStyle,
    awayTint: Color,
    homeTint: Color,
    isLive: Boolean,
    isFocused: Boolean,
    defaultBorder: Color
): Brush {
    if (isFocused) {
        return Brush.linearGradient(listOf(Color.White, Color.White))
    }
    if (style == EventCardStyle.GLOW_FRAME) {
        return Brush.linearGradient(listOf(awayTint, homeTint))
    }
    if (isLive) {
        return Brush.horizontalGradient(
            listOf(awayTint.copy(alpha = 0.72f), Color.White.copy(alpha = 0.30f), homeTint.copy(alpha = 0.72f))
        )
    }
    val subtle = if (style == EventCardStyle.DIAGONAL || style == EventCardStyle.SPLIT_50_50) {
        Color.White.copy(alpha = 0.24f)
    } else defaultBorder
    return Brush.linearGradient(listOf(subtle, subtle))
}
