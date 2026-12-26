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
import coil.compose.SubcomposeAsyncImage
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.ui.theme.ApexColors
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
    val awayTint = parseHexColor(game.awayTeam.colorHex, ApexColors.SecondarySurface)
    val homeTint = parseHexColor(game.homeTeam.colorHex, ApexColors.SecondarySurface)
    val cardShape = RoundedCornerShape(16.dp)

    val borderBrush = if (game.isLive) {
        Brush.horizontalGradient(
            colors = listOf(
                awayTint.copy(alpha = 0.55f),
                ApexColors.HairlineBorder,
                homeTint.copy(alpha = 0.55f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(ApexColors.HairlineBorder, ApexColors.HairlineBorder)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ApexColors.CardSurface)
            // Subtle team-color edge gradient along left/right edges like Apple Sports
            .background(
                Brush.horizontalGradient(
                    0.0f to awayTint.copy(alpha = 0.22f),
                    0.28f to Color.Transparent,
                    0.72f to Color.Transparent,
                    1.0f to homeTint.copy(alpha = 0.22f)
                )
            )
            .border(width = 1.dp, brush = borderBrush, shape = cardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
                // Top metadata strip: League badge + Favorite star | Live clock or Start time
                val broadcastText = matchedChannelLabel
                    ?: game.broadcasts.firstOrNull()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isFavoriteMatchup) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Favorite team",
                                tint = ApexColors.PrimaryCta,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = game.leagueSubtitle ?: game.league.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = ApexColors.TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                        if (isStartingSoon && game.isUpcoming) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ApexColors.PrimaryCta.copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "SOON",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    color = ApexColors.PrimaryCta
                                )
                            }
                        }
                    }

                    when {
                        game.isLive -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PulsingLiveDot(size = 6.dp)
                                Text(
                                    text = "Live • ${game.shortDetail.ifBlank { "In Progress" }}",
                                    style = TabularTextStyles.clock,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ApexColors.PrimaryCta,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        game.isFinal -> {
                            Text(
                                text = game.shortDetail.ifBlank { "FINAL" }.uppercase(),
                                style = TabularTextStyles.clock,
                                fontSize = 11.sp,
                                color = ApexColors.TextSecondary
                            )
                        }
                        else -> {
                            Text(
                                text = game.formattedLocalStartTime(),
                                style = TabularTextStyles.clock,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isStartingSoon) ApexColors.PrimaryCta else ApexColors.TextPrimary
                            )
                        }
                    }
                }

            Spacer(modifier = Modifier.height(10.dp))

            // Main content: Clean full-width team rows with aligned tabular scores
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                TeamRowItem(
                    team = game.awayTeam,
                    showScore = !game.isUpcoming,
                    hideScore = hideScores,
                    dimmed = !hideScores && game.isFinal && game.homeTeam.isWinner && !game.awayTeam.isWinner
                )
                TeamRowItem(
                    team = game.homeTeam,
                    showScore = !game.isUpcoming,
                    hideScore = hideScores,
                    dimmed = !hideScores && game.isFinal && game.awayTeam.isWinner && !game.homeTeam.isWinner
                )
                if (!game.oddsSummary.isNullOrBlank() || !game.weatherSummary.isNullOrBlank()) {
                    Text(
                        text = listOfNotNull(game.oddsSummary, game.weatherSummary).joinToString("  •  "),
                        fontSize = 10.sp,
                        color = ApexColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.75.dp, color = ApexColors.HairlineBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Footer row: Broadcast networks dot-list on left | Warm primary-accent Watch / Replay pill CTA on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val networksLine = when {
                    game.broadcasts.isNotEmpty() -> game.broadcasts.distinct().take(3).joinToString("  •  ")
                    !broadcastText.isNullOrBlank() -> broadcastText
                    !game.venue.isNullOrBlank() -> game.venue
                    else -> game.league.fullName
                }
                Text(
                    text = networksLine,
                    fontSize = 11.5.sp,
                    color = ApexColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                )

                val canQuickWatch = hasMatchedChannel && onQuickWatch != null && !game.isFinal
                val isReplayPill = game.isFinal
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasMatchedChannel && onChooseChannels != null && !isReplayPill) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(ApexColors.SecondarySurface)
                                .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(15.dp))
                                .clickable(onClick = onChooseChannels),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Choose channel & check signal",
                                tint = ApexColors.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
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
                                onLongClick = {
                                    onChooseChannels?.invoke()
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = if (isReplayPill) "Replay" else "Watch",
                            tint = if (canQuickWatch || !isReplayPill) ApexColors.OnPrimaryCta else ApexColors.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isReplayPill) "Replay" else "Watch",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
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
    dimmed: Boolean
) {
    val contentAlpha = if (dimmed) 0.52f else 1f
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TeamLogo(
            logoUrl = team.logoUrl,
            abbreviation = team.abbreviation,
            teamColorHex = team.colorHex,
            size = 30.dp
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            val fullTeamName = team.shortDisplayName.ifBlank { team.displayName }.ifBlank { team.abbreviation }
            Text(
                text = fullTeamName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ApexColors.TextPrimary.copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subText = team.record ?: team.abbreviation
            if (subText.isNotBlank()) {
                Text(
                    text = subText,
                    style = TabularTextStyles.record,
                    color = ApexColors.TextSecondary.copy(alpha = contentAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showScore) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.widthIn(min = 44.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = if (hideScore) "••" else team.score,
                    style = TabularTextStyles.scoreLarge,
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
            SubcomposeAsyncImage(
                model = logoUrl,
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
