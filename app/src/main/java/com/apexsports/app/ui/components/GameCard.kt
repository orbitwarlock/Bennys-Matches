package com.apexsports.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Tv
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

@Composable
fun GameCard(
    game: Game,
    hasMatchedChannel: Boolean,
    matchedChannelLabel: String?,
    isFavoriteMatchup: Boolean = false,
    isStartingSoon: Boolean = false,
    hideScores: Boolean = false,
    onQuickWatch: (() -> Unit)? = null,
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
            // Top metadata strip: League badge + Live/Status pill + Broadcast indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = game.leagueSubtitle ?: game.league.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                    if (isFavoriteMatchup) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favorite team",
                            tint = ApexColors.WarningAmber,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (game.isLive) {
                        LiveBadge()
                    } else if (isStartingSoon && game.isUpcoming) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ApexColors.WarningAmber.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "SOON",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = ApexColors.WarningAmber
                            )
                        }
                    }
                }

                // Broadcast network / one-tap Watch or Replay pill
                val broadcastText = matchedChannelLabel
                    ?: game.broadcasts.firstOrNull()
                if (game.isFinal || !broadcastText.isNullOrBlank()) {
                    val canQuickWatch = hasMatchedChannel && onQuickWatch != null && !game.isFinal
                    val isReplayPill = game.isFinal
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    canQuickWatch && game.isLive -> ApexColors.SuccessGreen
                                    isReplayPill -> ApexColors.SecondarySurface
                                    hasMatchedChannel -> ApexColors.SuccessGreenSoft
                                    else -> ApexColors.SecondarySurface
                                }
                            )
                            .then(
                                if (canQuickWatch) Modifier.clickable { onQuickWatch?.invoke() }
                                else Modifier
                            )
                            .padding(horizontal = if (canQuickWatch || isReplayPill) 8.dp else 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (canQuickWatch || isReplayPill) Icons.Rounded.PlayArrow else Icons.Rounded.Tv,
                            contentDescription = if (isReplayPill) "Replay" else if (canQuickWatch) "Watch live" else null,
                            tint = when {
                                canQuickWatch && game.isLive -> ApexColors.TrueBlack
                                isReplayPill -> ApexColors.TextPrimary
                                hasMatchedChannel -> ApexColors.SuccessGreen
                                else -> ApexColors.TextSecondary
                            },
                            modifier = Modifier.size(if (canQuickWatch || isReplayPill) 12.dp else 11.dp)
                        )
                        Text(
                            text = when {
                                isReplayPill -> "Replay"
                                canQuickWatch && game.isLive -> "Watch · $broadcastText"
                                hasMatchedChannel -> broadcastText.orEmpty()
                                else -> game.broadcasts.take(2).joinToString(" / ")
                            },
                            fontSize = 10.sp,
                            fontWeight = if ((canQuickWatch && game.isLive) || isReplayPill) FontWeight.Bold else FontWeight.SemiBold,
                            color = when {
                                canQuickWatch && game.isLive -> ApexColors.TrueBlack
                                isReplayPill -> ApexColors.TextPrimary
                                hasMatchedChannel -> ApexColors.SuccessGreen
                                else -> ApexColors.TextSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Main content row: Teams on Left, Score/Clock on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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

                Spacer(modifier = Modifier.width(12.dp))

                // Subtle vertical divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(54.dp)
                        .background(ApexColors.HairlineBorder)
                )

                Spacer(modifier = Modifier.width(12.dp))

                // Right column: Clock / Period / Start time
                Column(
                    modifier = Modifier.width(76.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    when {
                        game.isLive -> {
                            Text(
                                text = game.shortDetail.ifBlank { "In Progress" },
                                style = TabularTextStyles.clock,
                                color = ApexColors.LiveRed,
                                textAlign = TextAlign.End,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        game.isFinal -> {
                            Text(
                                text = game.shortDetail.ifBlank { "FINAL" }.uppercase(),
                                style = TabularTextStyles.clock,
                                color = ApexColors.TextSecondary,
                                textAlign = TextAlign.End,
                                maxLines = 2
                            )
                        }

                        else -> {
                            Text(
                                text = game.formattedLocalStartTime(),
                                style = TabularTextStyles.clock,
                                fontSize = 13.sp,
                                color = if (isStartingSoon) ApexColors.WarningAmber else ApexColors.TextPrimary,
                                textAlign = TextAlign.End,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isStartingSoon) "Starting soon" else "Scheduled",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isStartingSoon) ApexColors.WarningAmber else ApexColors.TextTertiary,
                                fontSize = 10.sp
                            )
                        }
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
