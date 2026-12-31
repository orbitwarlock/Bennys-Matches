package com.apexsports.app.ui.tv

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Exact ScoreBox-style 10-foot Android TV design tokens extracted from the user's reference videos:
 * - Deep charcoal-navy surfaces (`#0E1018` rail, `#131620` main canvas, `#1C1F2B` cards)
 * - Electric ScoreBox Purple accent (`#7C3AED` / `#8B5CF6`) for active tiles, toggles & primary CTAs
 * - High-contrast solid WHITE (`#FFFFFF`) D-pad focus rings & focused Settings nav pills
 * - Vivid diagonal team-color hero splits (minimal darkening so blue/red clashes pop across the room!)
 * - Zero blur shaders for locked 60fps on Onn 4K TV boxes
 */
object TvTokens {
    // Semantic
    val Live = Color(0xFFF04B4B)
    val OnLive = Color(0xFF1C1C1C)
    val Verified = Color(0xFF22C55E)
    val OnVerified = Color(0xFF052E16)
    val FocusRing = Color(0xFFFFFFFF)

    // ScoreBox Purple primary accent
    val Primary = Color(0xFFA78BFA)
    val OnPrimary = Color(0xFF180A36)
    val PrimaryContainer = Color(0xFF7C3AED)
    val OnPrimaryContainer = Color(0xFFFFFFFF)
    val Secondary = Color(0xFFC4B5FD)
    val OnSecondary = Color(0xFF1E1338)
    val SecondaryContainer = Color(0xFF2D254D)
    val OnSecondaryContainer = Color(0xFFE2D9FF)
    val Tertiary = Color(0xFFFBBF24)
    val Error = Color(0xFFEF4444)
    val ErrorContainer = Color(0xFF3F1317)

    // Deep slate/navy surfaces
    val RailBackground = Color(0xFF0B0D14)
    val Background = Color(0xFF131620)
    val Surface = Color(0xFF131620)
    val SurfaceContainerLowest = Color(0xFF0D0F17)
    val SurfaceContainerLow = Color(0xFF171A25)
    val SurfaceContainer = Color(0xFF1D202C)
    val SurfaceContainerHigh = Color(0xFF262A38)
    val SurfaceContainerHighest = Color(0xFF313647)

    val OnSurface = Color(0xFFF4F6FB)
    val OnSurfaceVariant = Color(0xFFAEB5C9)
    val Outline = Color(0xFF7D8499)
    val OutlineVariant = Color(0xFF34394B)

    // Corner radii
    val RadiusSm = 6.dp
    val RadiusDefault = 10.dp
    val RadiusMd = 12.dp
    val RadiusLg = 16.dp
    val RadiusXl = 18.dp
    val RadiusFull = 9999.dp

    // Spacing
    val GutterXs = 4.dp
    val GutterSm = 8.dp
    val GutterMd = 14.dp
    val GutterLg = 22.dp
    val GutterXl = 28.dp
    val PageMargin = 22.dp

    // Rail width
    val SlimRailWidth = 48.dp
    val ExpandedRailWidth = 236.dp

    val MonoFamily = FontFamily.Monospace
}

/**
 * Vivid diagonal team-color split background matching ScoreBoxTV hero & vertical matchup panel.
 * Single GPU pass, zero blur shaders, sharp diagonal seam with optional subtle dark edge vignette.
 */
@Composable
fun TvDiagonalSplitBackground(
    awayColor: Color,
    homeColor: Color,
    diagonalRatio: Float = 0.08f,
    verticalSplit: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Reuse Path objects across draws to eliminate per-frame GC allocations on low-RAM TV boxes
    val pathAway = remember { Path() }
    val pathHome = remember { Path() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        pathAway.reset()
        pathHome.reset()
        if (verticalSplit) {
            val slant = h * diagonalRatio
            val midY = h * 0.50f
            pathAway.moveTo(0f, 0f)
            pathAway.lineTo(w, 0f)
            pathAway.lineTo(w, midY - slant)
            pathAway.lineTo(0f, midY + slant)
            pathAway.close()

            pathHome.moveTo(0f, midY + slant)
            pathHome.lineTo(w, midY - slant)
            pathHome.lineTo(w, h)
            pathHome.lineTo(0f, h)
            pathHome.close()
        } else {
            val slant = w * diagonalRatio
            val midX = w * 0.50f
            pathAway.moveTo(0f, 0f)
            pathAway.lineTo(midX + slant, 0f)
            pathAway.lineTo(midX - slant, h)
            pathAway.lineTo(0f, h)
            pathAway.close()

            pathHome.moveTo(midX + slant, 0f)
            pathHome.lineTo(w, 0f)
            pathHome.lineTo(w, h)
            pathHome.lineTo(midX - slant, h)
            pathHome.close()
        }
        drawPath(pathAway, color = awayColor)
        drawPath(pathHome, color = homeColor)
    }
}

/**
 * Soft brand-tinted gradient for channel/network heroes when focusing Recently Watched or Followed Networks.
 */
fun tvChannelHeroBrush(accent: Color): Brush = Brush.horizontalGradient(
    0.0f to accent.copy(alpha = 0.72f),
    0.45f to darkenColor(accent, 0.35f),
    1.0f to Color(0xFF10131C)
)

/**
 * Ensure team colors pop vividly like ScoreBox (brighten overly dark colors, gently deepen neon whites).
 */
fun vividTeamColor(raw: Color, fallback: Color): Color {
    val lum = 0.299f * raw.red + 0.587f * raw.green + 0.114f * raw.blue
    return when {
        lum < 0.08f -> fallback
        lum > 0.85f -> Color(0xFFE5E7EB) // Clean light gray/white for white-kit teams (e.g., Fulham)
        else -> Color(raw.red * 0.90f, raw.green * 0.90f, raw.blue * 0.90f, 1f)
    }
}

/** Returns dark charcoal on light/white team panels and crisp white on dark panels. */
fun contrastTextOn(bg: Color): Color {
    val lum = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
    return if (lum > 0.58f) Color(0xFF11131B) else Color.White
}

/** GPU-only focus zoom (smooth 95ms ease, zero relayout, locked 60fps on Onn 4K TV boxes). */
@Composable
fun Modifier.tvFocusScale(focused: Boolean, scale: Float = 1.035f): Modifier {
    val animScale by animateFloatAsState(
        targetValue = if (focused) scale else 1f,
        animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing),
        label = "tvFocusScale"
    )
    return this.graphicsLayer {
        scaleX = animScale
        scaleY = animScale
    }
}

@Composable
fun TvCornerPill(
    label: String,
    icon: ImageVector? = null,
    primary: Boolean = false,
    iconTint: Color? = null,
    badgeDotColor: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.FocusRing
        primary -> TvTokens.PrimaryContainer
        else -> TvTokens.SurfaceContainerHigh.copy(alpha = 0.90f)
    }
    val fg = when {
        focused -> Color(0xFF0B0D14)
        primary -> TvTokens.OnPrimaryContainer
        else -> TvTokens.OnSurface
    }
    val borderColor = when {
        focused -> TvTokens.FocusRing
        primary -> TvTokens.Primary.copy(alpha = 0.85f)
        else -> TvTokens.OutlineVariant.copy(alpha = 0.70f)
    }
    Row(
        modifier = modifier
            .tvFocusScale(focused, 1.05f)
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(bg)
            .border(if (focused) 2.5.dp else 1.dp, borderColor, RoundedCornerShape(TvTokens.RadiusFull))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = if (primary) 16.dp else 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (badgeDotColor != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(badgeDotColor))
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused) Color(0xFF0B0D14) else (iconTint ?: fg),
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (focused) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun TvStatusScrimPill(
    text: String,
    dotColor: Color? = null,
    textColor: Color = TvTokens.OnSurface,
    alpha: Float = 0.88f,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(TvTokens.SurfaceContainerLowest.copy(alpha = alpha))
            .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.45f), RoundedCornerShape(TvTokens.RadiusFull))
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dotColor != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        }
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

fun tvChannelQualityTag(channelName: String): String {
    val up = channelName.uppercase()
    return when {
        "4K" in up || "UHD" in up || "2160" in up -> "4K"
        "FHD" in up || "1080" in up || "60FPS" in up || "60 FPS" in up -> "1080P"
        "HD" in up || "720" in up -> "720P"
        else -> "SD"
    }
}

fun tvChannelQualityMono(channelName: String): String {
    val up = channelName.uppercase()
    val fps = if ("50" in up && "FPS" in up) "50 FPS" else "60 FPS"
    return when {
        "4K" in up || "UHD" in up || "2160" in up -> "4K · $fps"
        "FHD" in up || "1080" in up -> "1080P · $fps"
        "HD" in up || "720" in up -> "720P · $fps"
        else -> "LIVE"
    }
}

fun darkenColor(c: Color, factor: Float = 0.45f): Color = Color(
    red = (c.red * factor).coerceIn(0f, 1f),
    green = (c.green * factor).coerceIn(0f, 1f),
    blue = (c.blue * factor).coerceIn(0f, 1f),
    alpha = 1f
)

@Composable
fun TvLiveDot(size: Dp = 7.dp, color: Color = TvTokens.Live) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}
