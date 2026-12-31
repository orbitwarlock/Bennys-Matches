package com.apexsports.app.ui.tv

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.tan

/**
 * Exact design tokens from Benny's Matches Broadcast UI (DESIGN.md & tailwind.config.js).
 * Zero blur shaders, tonal slate elevation, crisp #FFFFFF D-pad focus rings for 10-foot TV.
 */
object TvTokens {
    // Semantic
    val Live = Color(0xFFF04B4B)
    val OnLive = Color(0xFF1C1C1C)
    val Verified = Color(0xFF22C55E)
    val OnVerified = Color(0xFF052E16)
    val FocusRing = Color(0xFFFFFFFF)

    // Primary / Secondary / Tertiary (dark mode)
    val Primary = Color(0xFFB4C5FF)
    val OnPrimary = Color(0xFF002A78)
    val PrimaryContainer = Color(0xFF2563EB)
    val OnPrimaryContainer = Color(0xFFEEEFFF)
    val Secondary = Color(0xFFB4C5FF)
    val OnSecondary = Color(0xFF182D63)
    val SecondaryContainer = Color(0xFF33467E)
    val OnSecondaryContainer = Color(0xFFA4B6F5)
    val Tertiary = Color(0xFFFFB596)
    val Error = Color(0xFFFFB4AB)
    val ErrorContainer = Color(0xFF93000A)

    // Dark tonal surfaces (never pure #000000)
    val Background = Color(0xFF11131B)
    val Surface = Color(0xFF11131B)
    val SurfaceContainerLowest = Color(0xFF0C0E16)
    val SurfaceContainerLow = Color(0xFF191B23)
    val SurfaceContainer = Color(0xFF1D1F27)
    val SurfaceContainerHigh = Color(0xFF282A32)
    val SurfaceContainerHighest = Color(0xFF32343D)

    val OnSurface = Color(0xFFE1E2ED)
    val OnSurfaceVariant = Color(0xFFC3C6D7)
    val Outline = Color(0xFF8D90A0)
    val OutlineVariant = Color(0xFF434655)

    // Corner radii
    val RadiusSm = 6.dp
    val RadiusDefault = 10.dp
    val RadiusMd = 12.dp
    val RadiusLg = 16.dp
    val RadiusXl = 20.dp
    val RadiusFull = 9999.dp

    // Spacing (4dp/8dp grid)
    val GutterXs = 4.dp
    val GutterSm = 8.dp
    val GutterMd = 16.dp
    val GutterLg = 24.dp
    val GutterXl = 32.dp
    val PageMargin = 28.dp

    // Typography helpers (system geometric + monospace fallback; tabular numerals enforced via TabularTextStyles)
    val MonoFamily = FontFamily.Monospace
}

/**
 * Ultra-cheap Canvas diagonal team-color split background matching the Stitch hero & card specs
 * (`108deg` horizontal hero clash, `172deg` vertical matchup panel, `112deg` replay card top).
 * Renders in a single draw pass with zero offscreen allocations or blur shaders.
 */
@Composable
fun TvDiagonalSplitBackground(
    awayColor: Color,
    homeColor: Color,
    diagonalRatio: Float = 0.09f,
    verticalSplit: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val pathAway = Path()
        val pathHome = Path()
        if (verticalSplit) {
            // Top team (away) vs bottom team (home) with slight angled seam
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
            // Left team (away) vs right team (home) with angled broadcast seam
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
 * Corner pill button matching Stitch `button-with-icon` spec (rounded-full, SurfaceContainerHigh,
 * crisp 2dp white focus ring on D-pad focus).
 */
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
        primary && focused -> TvTokens.Primary
        primary -> TvTokens.PrimaryContainer
        else -> TvTokens.SurfaceContainerHigh
    }
    val fg = when {
        primary && focused -> TvTokens.OnPrimary
        primary -> TvTokens.OnPrimaryContainer
        else -> TvTokens.OnSurface
    }
    val borderColor = when {
        focused -> TvTokens.FocusRing
        primary -> TvTokens.FocusRing.copy(alpha = 0.85f)
        else -> TvTokens.OutlineVariant.copy(alpha = 0.65f)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(TvTokens.RadiusFull))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = if (primary) 18.dp else 14.dp, vertical = 8.dp),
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
                tint = iconTint ?: fg,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Non-interactive translucent scrim pill (for clock, status bugs, live counts).
 */
@Composable
fun TvStatusScrimPill(
    text: String,
    dotColor: Color? = null,
    textColor: Color = TvTokens.OnSurface,
    alpha: Float = 0.85f,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(TvTokens.SurfaceContainerLowest.copy(alpha = alpha))
            .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.45f), RoundedCornerShape(TvTokens.RadiusFull))
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
        "HD" in up || "720" in up -> "HD"
        else -> "SD"
    }
}

fun tvChannelQualityMono(channelName: String): String {
    val up = channelName.uppercase()
    val fps = if ("50" in up && "FPS" in up) "50 FPS" else "60 FPS"
    return when {
        "4K" in up || "UHD" in up || "2160" in up -> "4K · $fps"
        "FHD" in up || "1080" in up -> "1080P · $fps"
        "HD" in up || "720" in up -> "HD · $fps"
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
