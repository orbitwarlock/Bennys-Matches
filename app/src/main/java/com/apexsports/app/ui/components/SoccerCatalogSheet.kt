package com.apexsports.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.domain.model.CustomLeagueDefinition
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoccerCatalogSheet(
    espnRepository: EspnRepository,
    hiddenLeagues: Set<League> = emptySet(),
    onToggleBuiltInLeague: ((League) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<List<CustomLeagueDefinition>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }

    fun loadCatalog() {
        scope.launch {
            loading = true
            catalog = espnRepository.discoverSoccerCatalog()
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadCatalog() }

    val filtered = remember(query, catalog) {
        if (query.isBlank()) catalog
        else {
            val q = query.trim().lowercase()
            catalog.filter {
                it.fullName.lowercase().contains(q) ||
                    it.label.lowercase().contains(q) ||
                    it.slug.lowercase().contains(q)
            }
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
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ESPN Soccer Catalog", style = MaterialTheme.typography.titleLarge, color = ApexColors.TextPrimary)
                    Text(
                        "${catalog.size} competitions â€¢ Built-in + live ESPN soccer/all feed",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexColors.TextSecondary
                    )
                }
                TextButton(onClick = { loadCatalog() }) {
                    Text("Refresh", color = ApexColors.AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search soccer leagues...", color = ApexColors.TextTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ApexColors.TextPrimary,
                    unfocusedBorderColor = ApexColors.TertiarySurface,
                    focusedTextColor = ApexColors.TextPrimary,
                    unfocusedTextColor = ApexColors.TextPrimary,
                    focusedContainerColor = ApexColors.TrueBlack,
                    unfocusedContainerColor = ApexColors.TrueBlack
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (loading) {
                Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(filtered, key = { i, l -> "sc_${l.id}_$i" }) { _, leagueDef ->
                        val builtIn = League.fromId(leagueDef.id)?.takeIf { it.isSoccer && it != League.SOCCER_ALL }
                        val isEnabled = builtIn != null && builtIn !in hiddenLeagues
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ApexColors.TrueBlack)
                                .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    leagueDef.fullName,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApexColors.TextPrimary,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (builtIn != null) "${leagueDef.label} â€¢ Supported on Scores"
                                    else "${leagueDef.label} â€¢ Live ESPN feed",
                                    color = if (builtIn != null) ApexColors.SuccessGreen else ApexColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            if (builtIn != null && onToggleBuiltInLeague != null) {
                                Switch(
                                    checked = isEnabled,
                                    onCheckedChange = { onToggleBuiltInLeague(builtIn) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ApexColors.TrueBlack,
                                        checkedTrackColor = ApexColors.TextPrimary,
                                        uncheckedThumbColor = ApexColors.TextSecondary,
                                        uncheckedTrackColor = ApexColors.SecondarySurface
                                    )
                                )
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                "No leagues matched \"$query\".",
                                color = ApexColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
