package com.apexsports.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamProfileSheet(
    team: TeamInfo,
    league: League,
    database: MatchdayDatabase,
    isFavorite: Boolean,
    onToggleFavorite: (FavoriteTeam) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var games by remember(team.id, league.id) { mutableStateOf<List<Game>>(emptyList()) }

    LaunchedEffect(team.id, league.id) {
        games = withContext(Dispatchers.IO) {
            database.searchCachedGames(team.shortDisplayName.ifBlank { team.abbreviation }, limit = 12)
                .filter { it.league == league }
        }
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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamLogo(team.logoUrl, team.abbreviation, team.colorHex, size = 48.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(team.displayName, style = MaterialTheme.typography.titleLarge, color = ApexColors.TextPrimary)
                    Text(
                        "${league.fullName}${team.record?.let { " â€¢ $it" }.orEmpty()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexColors.TextSecondary
                    )
                }
            }

            Button(
                onClick = { onToggleFavorite(team.toFavoriteTeam(league)) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFavorite) ApexColors.SecondarySurface else ApexColors.TextPrimary,
                    contentColor = if (isFavorite) ApexColors.TextPrimary else ApexColors.TrueBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isFavorite) "Following (Tap to Unfollow)" else "Follow ${team.abbreviation}", fontWeight = FontWeight.Bold)
            }

            Text("RECENT & UPCOMING SCHEDULE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary)

            if (games.isEmpty()) {
                Text("No cached schedule games yet for ${team.displayName}.", color = ApexColors.TextSecondary)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(games, key = { idx, g -> "tp_${g.compositeKey}_$idx" }) { _, game ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ApexColors.TrueBlack)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(game.displayMatchup, fontWeight = FontWeight.SemiBold, color = ApexColors.TextPrimary, modifier = Modifier.weight(1f))
                            Text(
                                text = if (game.isUpcoming) game.formattedLocalStartTime()
                                else "${game.awayTeam.score}â€“${game.homeTeam.score} (${game.shortDetail})",
                                fontSize = 12.sp,
                                color = ApexColors.TextSecondary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
