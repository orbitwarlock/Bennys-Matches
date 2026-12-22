package com.apexsports.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.model.Game
import com.apexsports.app.ui.components.LiveBadge
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun SearchScreen(
    container: AppContainer,
    onSelectGame: (Game) -> Unit,
    onQuickWatch: (Game) -> Unit,
    onRemindGame: (Game) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Game>>(emptyList()) }

    LaunchedEffect(query) {
        delay(120L)
        results = withContext(Dispatchers.IO) {
            container.database.searchCachedGames(query, limit = 80)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 10.dp)
        ) {
            Text("Search", style = MaterialTheme.typography.displayLarge)
            Text(
                "Instant offline index across cached teams, leagues, events & fighters",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search Lakers, Arsenal, Chiefs, UFC, F1...", color = ApexColors.TextTertiary) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, "Clear", tint = ApexColors.TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ApexColors.TertiarySurface,
                unfocusedBorderColor = ApexColors.HairlineBorder,
                focusedContainerColor = ApexColors.CardSurface,
                unfocusedContainerColor = ApexColors.CardSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (results.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (query.isBlank()) "Browse Scores to populate the local search index."
                    else "No cached games match \"$query\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApexColors.TextSecondary
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(results, key = { idx, g -> "${g.compositeKey}_$idx" }) { _, game ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ApexColors.CardSurface)
                            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
                            .clickable { onSelectGame(game) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = game.leagueSubtitle ?: game.league.label,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ApexColors.TextSecondary
                                )
                                if (game.isLive) LiveBadge()
                                if (game.isPpv) {
                                    Text(
                                        text = "PPV",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ApexColors.WarningAmber
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = game.displayMatchup,
                                style = MaterialTheme.typography.titleMedium,
                                color = ApexColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(if (game.isUpcoming) game.formattedLocalStartTime() else game.shortDetail)
                                    if (game.broadcasts.isNotEmpty()) {
                                        append(" â€¢ ${game.broadcasts.take(2).joinToString(", ")}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ApexColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (game.isUpcoming) {
                            IconButton(onClick = { onRemindGame(game) }) {
                                Icon(
                                    Icons.Rounded.NotificationsActive,
                                    contentDescription = "Remind",
                                    tint = ApexColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(onClick = { onQuickWatch(game) }) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Watch",
                                tint = ApexColors.TextPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
