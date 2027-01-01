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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.domain.model.EventDetail
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailSheet(
    game: Game,
    espnRepository: EspnRepository,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var detail by remember(game.compositeKey) { mutableStateOf<EventDetail?>(null) }
    var loading by remember(game.compositeKey) { mutableStateOf(true) }
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(game.compositeKey) {
        loading = true
        detail = espnRepository.fetchEventDetail(game)
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ApexColors.CardSurface,
        contentColor = ApexColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "${game.leagueSubtitle ?: game.league.label} â€¢ ${game.displayMatchup}",
                style = MaterialTheme.typography.titleLarge,
                color = ApexColors.TextPrimary
            )
            Text(
                text = buildString {
                    append(if (game.isUpcoming) game.formattedLocalStartTime() else game.statusDetail)
                    game.venue?.let { append(" â€¢ $it") }
                },
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))

            val tabs = if (game.league == League.F1) {
                listOf("F1 Standings")
            } else if (game.league.isCombat) {
                listOf("Fight Card")
            } else {
                listOf("Stats", "Play-by-Play", "Standings")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexColors.TrueBlack)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = tab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) ApexColors.SecondarySurface else ApexColors.TrueBlack)
                            .clickable { tab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) ApexColors.TextPrimary else ApexColors.TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp)
                }
            } else {
                val loaded = detail ?: EventDetail(game)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        game.league == League.F1 -> {
                            itemsIndexed(loaded.f1Standings, key = { i, d -> "${d.code}_$i" }) { _, driver ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ApexColors.TrueBlack)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${driver.position}", fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary, modifier = Modifier.padding(end = 10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(driver.driverName, fontWeight = FontWeight.SemiBold, color = ApexColors.TextPrimary)
                                        Text(driver.constructorName, fontSize = 11.sp, color = ApexColors.TextSecondary)
                                    }
                                    Text("${driver.points} pts", style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                                }
                            }
                            if (loaded.f1Standings.isEmpty()) {
                                item { Text("Standings unavailable right now.", color = ApexColors.TextSecondary) }
                            }
                        }

                        game.league.isCombat -> {
                            if (game.bouts.isEmpty()) {
                                item { Text("No fight card breakdown returned yet.", color = ApexColors.TextSecondary) }
                            } else {
                                itemsIndexed(game.bouts, key = { i, b -> "${b.id}_$i" }) { _, bout ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ApexColors.TrueBlack)
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = buildString {
                                                append(bout.cardSegment)
                                                if (bout.isTitleFight) append(" â€¢ Championship")
                                                if (bout.isEstimatedTime) append(" â€¢ Est. time")
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ApexColors.WarningAmber
                                        )
                                        Text(
                                            text = "${bout.redCorner} vs ${bout.blueCorner}",
                                            fontWeight = FontWeight.Bold,
                                            color = ApexColors.TextPrimary
                                        )
                                        bout.weightClass?.let {
                                            Text(it, fontSize = 11.sp, color = ApexColors.TextSecondary)
                                        }
                                    }
                                }
                            }
                        }

                        tab == 0 -> {
                            // Period-by-period scoring
                            if (loaded.periodScores.isNotEmpty()) {
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ApexColors.TrueBlack)
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(" ", fontSize = 10.sp)
                                            Text(game.awayTeam.abbreviation, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
                                            Text(game.homeTeam.abbreviation, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
                                        }
                                        loaded.periodScores.forEach { ps ->
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(ps.label, fontSize = 10.sp, color = ApexColors.TextSecondary)
                                                Text(ps.awayScore, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                                                Text(ps.homeScore, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                            if (loaded.statComparisons.isEmpty()) {
                                item {
                                    Text(
                                        "Team box-score stats appear once the game begins.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ApexColors.TextSecondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)
                                    )
                                }
                            } else {
                                itemsIndexed(loaded.statComparisons, key = { i, s -> "${s.label}_$i" }) { _, stat ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(stat.awayValue, style = TabularTextStyles.clock, modifier = Modifier.weight(1f), color = ApexColors.TextPrimary)
                                        Text(stat.label, fontSize = 11.sp, color = ApexColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1.6f))
                                        Text(stat.homeValue, style = TabularTextStyles.clock, textAlign = TextAlign.End, modifier = Modifier.weight(1f), color = ApexColors.TextPrimary)
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                                }
                            }
                        }

                        tab == 1 -> {
                            if (loaded.playByPlay.isEmpty()) {
                                item { Text("No play-by-play entries available yet.", color = ApexColors.TextSecondary) }
                            } else {
                                itemsIndexed(loaded.playByPlay, key = { i, p -> "${p.id}_$i" }) { _, play ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (play.isScoringPlay) ApexColors.LiveRedSoft else ApexColors.TrueBlack)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = "${play.period} ${play.clock}".trim(),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (play.isScoringPlay) ApexColors.LiveRed else ApexColors.TextSecondary
                                        )
                                        Text(play.text, fontSize = 13.sp, color = ApexColors.TextPrimary)
                                    }
                                }
                            }
                        }

                        else -> {
                            if (loaded.standings.isEmpty()) {
                                item { Text("Standings not available for this league.", color = ApexColors.TextSecondary) }
                            } else {
                                itemsIndexed(loaded.standings, key = { i, r -> "${r.teamId}_$i" }) { _, row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (row.isHighlighted) ApexColors.SecondarySurface else ApexColors.TrueBlack)
                                            .border(
                                                width = if (row.isHighlighted) 1.dp else 0.dp,
                                                color = if (row.isHighlighted) ApexColors.AccentBlue else ApexColors.TrueBlack,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${row.rank}", fontSize = 12.sp, color = ApexColors.TextSecondary, modifier = Modifier.padding(end = 10.dp))
                                        Text(row.name, fontSize = 13.sp, fontWeight = if (row.isHighlighted) FontWeight.Bold else FontWeight.Normal, color = ApexColors.TextPrimary, modifier = Modifier.weight(1f))
                                        Text(row.statsSummary, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
