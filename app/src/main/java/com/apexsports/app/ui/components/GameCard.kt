package com.apexsports.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.apexsports.app.domain.model.EventCardStyle
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.LocalEventCardStyle
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameCard(
    game: Game,
    hasMatchedChannel: Boolean,
    matchedChannelLabel: String?,
    isFavoriteMatchup: Boolean = false,
    isStartingSoon: Boolean = false,
    hideScores: Boolean = false,
    onQuickWatch: (() -> Unit)? = null,
    onChooseChannels: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardStyle = LocalEventCardStyle.current
    val awayTint = parseHexColor(game.awayTeam.colorHex, Color(0xFF1E4E82))
    val homeTint = parseHexColor(game.homeTeam.colorHex, Color(0xFF2C3E50))
    val cardShape = RoundedCornerShape(14.dp)

    val borderBrush = eventCardBorderBrush(
        style = cardStyle,
        awayTint = awayTint,
        homeTint = homeTint,
        isLive = game.isLive,
        isFocused = false,
        defaultBorder = ApexColors.HairlineBorder
    )
    val borderWidth = if (cardStyle == EventCardStyle.GLOW_FRAME) 1.75.dp else 1.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .eventCardSurfaceBackground(
                style = cardStyle,
                awayTint = awayTint,
                homeTint = homeTint,
                cardSurface = ApexColors.CardSurface
            )
            .border(width = borderWidth, brush = borderBrush, shape = cardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left: Slim 2-row Teams + Tabular Scores (zero clutter — odds, records, venue & TV live in Event Detail!)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                TeamRowItem(
                    team = game.awayTeam,
                    showScore = !game.isUpcoming,
                    hideScore = hideScores,
                    dimmed = !hideScores && game.isFinal && game.homeTeam.isWinner && !game.awayTeam.isWinner,
                    accentBarColor = if (cardStyle == EventCardStyle.SIDE_BARS) awayTint else null
                )
                TeamRowItem(
                    team = game.homeTeam,
                    showScore = !game.isUpcoming,
                    hideScore = hideScores,
                    dimmed = !hideScores && game.isFinal && game.awayTeam.isWinner && !game.homeTeam.isWinner,
                    accentBarColor = if (cardStyle == EventCardStyle.SIDE_BARS) homeTint else null
                )
            }

            // Vertical subtle divider separating teams/scores from status/action
            Box(
                modifier = Modifier
                    .width(0.75.dp)
                    .height(42.dp)
                    .background(ApexColors.HairlineBorder)
            )

            // Right: Compact Status (LIVE / FINAL / Time) + Watch / Replay Pill
            val canQuickWatch = hasMatchedChannel && onQuickWatch != null && !game.isFinal
            val isReplayPill = game.isFinal
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isFavoriteMatchup) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favorite",
                            tint = ApexColors.PrimaryCta,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    when {
                        game.isLive -> {
                            PulsingLiveDot(size = 5.dp)
                            Text(
                                text = game.shortDetail.ifBlank { "LIVE" },
                                style = TabularTextStyles.clock,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF7B72),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        game.isFinal -> {
                            Text(
                                text = "FINAL",
                                style = TabularTextStyles.clock,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ApexColors.TextSecondary
                            )
                        }
                        else -> {
                            Text(
                                text = game.formattedLocalStartTime(),
                                style = TabularTextStyles.clock,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isStartingSoon) ApexColors.PrimaryCta else ApexColors.TextSecondary
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (hasMatchedChannel && onChooseChannels != null && !isReplayPill) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ApexColors.SecondarySurface)
                                .border(0.75.dp, ApexColors.HairlineBorder, RoundedCornerShape(12.dp))
                                .clickable(onClick = onChooseChannels),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Choose channel & check signal",
                                tint = ApexColors.TextSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (canQuickWatch || !isReplayPill) ApexColors.PrimaryCta
                                else ApexColors.SecondarySurface
                            )
                            .combinedClickable(
                                onClick = {
                                    when {
                                        canQuickWatch -> onQuickWatch?.invoke()
                                        onChooseChannels != null -> onChooseChannels()
                                        else -> onClick()
                                    }
                                },
                                onLongClick = { onChooseChannels?.invoke() }
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = if (isReplayPill) "Replay" else "Watch",
                            tint = if (canQuickWatch || !isReplayPill) ApexColors.OnPrimaryCta else ApexColors.TextPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isReplayPill) "Replay" else "Watch",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (canQuickWatch || !isReplayPill) ApexColors.OnPrimaryCta else ApexColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamRowItem(
    team: TeamInfo,
    showScore: Boolean,
    hideScore: Boolean = false,
    dimmed: Boolean,
    accentBarColor: Color? = null
) {
    val contentAlpha = if (dimmed) 0.52f else 1f
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (accentBarColor != null) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentBarColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        TeamLogo(
            logoUrl = team.logoUrl,
            abbreviation = team.abbreviation,
            teamColorHex = team.colorHex,
            size = 22.dp
        )

        Spacer(modifier = Modifier.width(8.dp))

        val fullTeamName = team.shortDisplayName.ifBlank { team.displayName }.ifBlank { team.abbreviation }
        Text(
            text = fullTeamName,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = ApexColors.TextPrimary.copy(alpha = contentAlpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (showScore) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier.widthIn(min = 32.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = if (hideScore) "••" else team.score,
                    style = TabularTextStyles.scoreLarge,
                    fontSize = 16.sp,
                    color = if (hideScore) ApexColors.TextTertiary
                    else ApexColors.TextPrimary.copy(alpha = contentAlpha),
                    textAlign = TextAlign.End,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun TeamLogo(
    logoUrl: String?,
    abbreviation: String,
    teamColorHex: String?,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val fallbackBg = parseHexColor(teamColorHex, ApexColors.SecondarySurface).copy(alpha = 0.4f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(ApexColors.SecondarySurface.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val request = remember(logoUrl, context) {
                ImageRequest.Builder(context)
                    .data(logoUrl)
                    .memoryCacheKey(logoUrl)
                    .diskCacheKey(logoUrl)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = abbreviation,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size)
                    .padding(3.dp),
                error = {
                    TeamAbbrevFallback(abbreviation, fallbackBg, size)
                },
                loading = {
                    TeamAbbrevFallback(abbreviation, fallbackBg, size)
                }
            )
        } else {
            TeamAbbrevFallback(abbreviation, fallbackBg, size)
        }
    }
}

@Composable
private fun TeamAbbrevFallback(
    abbreviation: String,
    backgroundColor: Color,
    size: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = abbreviation.take(3),
            fontSize = (size.value * 0.28f).sp,
            fontWeight = FontWeight.Bold,
            color = ApexColors.TextPrimary,
            maxLines = 1
        )
    }
}
