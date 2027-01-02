package com.apexsports.app.ui.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.TweenSpec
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.apexsports.app.ui.theme.ApexThemePalette
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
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
    var Live by mutableStateOf(Color(0xFFF04B4B))
        private set
    val OnLive = Color(0xFF1C1C1C)
    var Verified by mutableStateOf(Color(0xFF22C55E))
        private set
    val OnVerified = Color(0xFF052E16)
    var FocusRing by mutableStateOf(Color(0xFFFFFFFF))
        private set
    var FocusRingText by mutableStateOf(Color(0xFF0B0D14))
        private set

    // ScoreBox Purple primary accent
    var Primary by mutableStateOf(Color(0xFFA78BFA))
        private set
    var OnPrimary by mutableStateOf(Color(0xFF180A36))
        private set
    var PrimaryContainer by mutableStateOf(Color(0xFF7C3AED))
        private set
    var OnPrimaryContainer by mutableStateOf(Color(0xFFFFFFFF))
        private set
    var Secondary by mutableStateOf(Color(0xFFC4B5FD))
        private set
    var OnSecondary by mutableStateOf(Color(0xFF1E1338))
        private set
    var SecondaryContainer by mutableStateOf(Color(0xFF2D254D))
        private set
    var OnSecondaryContainer by mutableStateOf(Color(0xFFE2D9FF))
        private set
    var Tertiary by mutableStateOf(Color(0xFFFBBF24))
        private set
    var Error by mutableStateOf(Color(0xFFEF4444))
        private set
    var ErrorContainer by mutableStateOf(Color(0xFF3F1317))
        private set

    // Deep slate/navy surfaces
    var RailBackground by mutableStateOf(Color(0xFF0B0D14))
        private set
    var Background by mutableStateOf(Color(0xFF131620))
        private set
    var Surface by mutableStateOf(Color(0xFF131620))
        private set
    var SurfaceContainerLowest by mutableStateOf(Color(0xFF0D0F17))
        private set
    var SurfaceContainerLow by mutableStateOf(Color(0xFF171A25))
        private set
    var SurfaceContainer by mutableStateOf(Color(0xFF1D202C))
        private set
    var SurfaceContainerHigh by mutableStateOf(Color(0xFF262A38))
        private set
    var SurfaceContainerHighest by mutableStateOf(Color(0xFF313647))
        private set

    var OnSurface by mutableStateOf(Color(0xFFF4F6FB))
        private set
    var OnSurfaceVariant by mutableStateOf(Color(0xFFAEB5C9))
        private set
    var Outline by mutableStateOf(Color(0xFF7D8499))
        private set
    var OutlineVariant by mutableStateOf(Color(0xFF34394B))
        private set

    /**
     * Connect the existing saved application theme to every TV surface.
     * Compose snapshot state triggers recomposition only where a token is read.
     * Focus highlights remain white with dark text for remote accessibility.
     */
    fun applyPalette(p: ApexThemePalette) {
        Live = p.liveRed
        Verified = p.successGreen
        FocusRing = if (p.isLight) Color(0xFF005EC4) else Color.White
        FocusRingText = if (p.isLight) Color.White else Color(0xFF0B0D14)
        Primary = p.accentBlue
        OnPrimary = p.onPrimaryCta
        PrimaryContainer = p.primaryCta
        OnPrimaryContainer = p.onPrimaryCta
        Secondary = p.accentBlue
        OnSecondary = p.textPrimary
        SecondaryContainer = p.secondarySurface
        OnSecondaryContainer = p.textPrimary
        Tertiary = p.warningAmber
        Error = p.liveRed
        ErrorContainer = p.liveRedSoft
        RailBackground = p.background
        Background = p.background
        Surface = p.background
        SurfaceContainerLowest = p.background
        SurfaceContainerLow = p.cardSurface
        SurfaceContainer = p.cardSurface
        SurfaceContainerHigh = p.secondarySurface
        SurfaceContainerHighest = p.tertiarySurface
        OnSurface = p.textPrimary
        OnSurfaceVariant = p.textSecondary
        Outline = p.textTertiary
        OutlineVariant = p.hairlineBorder
    }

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

/**
 * Shared Android TV motion tokens calibrated for responsive 60 Hz Onn 4K hardware:
 * GPU-only alpha/scale/translation, fast snappy exits, and interruptible transitions
 * that never queue behind rapid D-pad input.
 */
object TvMotion {
    const val FOCUS_SCALE_MS = 110
    const val FOCUS_COLOR_MS = 110
    const val CONTENT_SWAP_MS = 150
    const val DRAWER_OPEN_MS = 195
    const val DRAWER_CLOSE_MS = 150
    const val MODAL_ENTER_MS = 200
    const val MODAL_EXIT_MS = 140
    const val TOAST_ENTER_MS = 165
    const val TOAST_EXIT_MS = 140

    val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EaseIn = FastOutLinearInEasing

    fun <T> focusScaleSpec(): TweenSpec<T> = tween(durationMillis = FOCUS_SCALE_MS, easing = EaseOut)
    fun <T> contentSwapSpec(): TweenSpec<T> = tween(durationMillis = CONTENT_SWAP_MS, easing = EaseOut)
    fun <T> drawerOpenSpec(): TweenSpec<T> = tween(durationMillis = DRAWER_OPEN_MS, easing = EaseOut)
    fun <T> drawerCloseSpec(): TweenSpec<T> = tween(durationMillis = DRAWER_CLOSE_MS, easing = EaseOut)
    fun <T> modalEnterSpec(): TweenSpec<T> = tween(durationMillis = MODAL_ENTER_MS, easing = EaseOut)
    fun <T> modalExitSpec(): TweenSpec<T> = tween(durationMillis = MODAL_EXIT_MS, easing = EaseIn)
    fun <T> toastEnterSpec(): TweenSpec<T> = tween(durationMillis = TOAST_ENTER_MS, easing = EaseOut)
    fun <T> toastExitSpec(): TweenSpec<T> = tween(durationMillis = TOAST_EXIT_MS, easing = EaseIn)
}

/**
 * Single-tree GPU-only reveal (`alpha` + subtle horizontal nudge) whenever [key] changes.
 * Keeps only ONE screen or category in composition (zero double memory/layout cost on 2 GB TVs)
 * and cancels any prior in-flight transition immediately on rapid D-pad switches.
 */
@Composable
fun Modifier.tvScreenReveal(
    key: Any?,
    shiftDp: Dp = 10.dp,
    durationMs: Int = TvMotion.CONTENT_SWAP_MS
): Modifier {
    val progress = remember { Animatable(1f) }
    val shiftPx = with(LocalDensity.current) { shiftDp.toPx() }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = TvMotion.EaseOut)
        )
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = 0.82f + 0.18f * p
        translationX = shiftPx * (1f - p)
    }
}

/** GPU-only focus zoom: reads animation value strictly inside graphicsLayer so callers never recompose per frame. */
@Composable
fun Modifier.tvFocusScale(focused: Boolean, scale: Float = 1.035f): Modifier {
    val animScale = animateFloatAsState(
        targetValue = if (focused) scale else 1f,
        animationSpec = TvMotion.focusScaleSpec(),
        label = "tvFocusScale"
    )
    return this.graphicsLayer {
        val s = animScale.value
        scaleX = s
        scaleY = s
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
        focused -> TvTokens.FocusRingText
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
                tint = if (focused) TvTokens.FocusRingText else (iconTint ?: fg),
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
