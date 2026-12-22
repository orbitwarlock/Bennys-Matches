package com.apexsports.app.ui.guide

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class GuideRow(
    val channel: IptvChannel,
    val nowProgram: EpgProgram?,
    val nextProgram: EpgProgram?
)

@Composable
fun GuideScreen(
    container: AppContainer,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onBack: () -> Unit
) {
    val allChannels by container.iptvRepository.channels.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<GuideRow>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var totalEpgCount by remember { mutableStateOf(0) }

    LaunchedEffect(allChannels, query) {
        isLoading = rows.isEmpty()
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val windowEnd = now + 4 * 3600_000L
                val q = query.trim().lowercase()

                val filtered = allChannels.asSequence()
                    .filter { ch ->
                        if (q.isNotEmpty()) {
                            ch.name.lowercase().contains(q) || ch.groupTitle.lowercase().contains(q)
                        } else true
                    }
                    .take(2000)
                    .toList()

                val tvgSet = filtered.mapNotNull { it.tvgId?.lowercase()?.takeIf(String::isNotBlank) }.toSet()
                val programs = if (tvgSet.isNotEmpty()) {
                    container.database.getProgramsForTvgIds(tvgSet, now, windowEnd)
                        .groupBy { it.channelTvgId }
                } else emptyMap()

                val built = filtered.map { ch ->
                    val list = programs[ch.tvgId?.lowercase().orEmpty()].orEmpty().sortedBy { it.startEpochMillis }
                    val current = list.firstOrNull { now in it.startEpochMillis..it.endEpochMillis }
                    val next = list.firstOrNull { it.startEpochMillis > (current?.endEpochMillis ?: now) }
                    GuideRow(ch, current, next)
                }
                    .sortedWith(compareByDescending<GuideRow> { it.nowProgram != null }.thenBy { it.channel.name.lowercase() })
                    .take(150)

                val epgCount = runCatching { container.database.getEpgProgramCount() }.getOrDefault(0)
                built to epgCount
            }.getOrDefault(emptyList<GuideRow>() to 0)
        }
        rows = result.first
        totalEpgCount = result.second
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp).clip(CircleShape).background(ApexColors.CardSurface)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ApexColors.TextPrimary)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("TV Guide", style = MaterialTheme.typography.titleLarge, color = ApexColors.TextPrimary)
                Text(
                    if (totalEpgCount > 0) "Now & Next â€¢ $totalEpgCount synced listings"
                    else "Add an XMLTV EPG URL in Settings â†’ Playlists & Guide",
                    style = MaterialTheme.typography.labelSmall,
                    color = ApexColors.TextSecondary
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Filter guide channelsâ€¦", color = ApexColors.TextTertiary) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ApexColors.TextPrimary,
                unfocusedBorderColor = ApexColors.TertiarySurface,
                focusedTextColor = ApexColors.TextPrimary,
                unfocusedTextColor = ApexColors.TextPrimary,
                focusedContainerColor = ApexColors.CardSurface,
                unfocusedContainerColor = ApexColors.CardSurface
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp)
            }

            rows.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Tv, null, tint = ApexColors.TextTertiary, modifier = Modifier.size(44.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (query.isBlank()) "No guide listings yet" else "No channels matched \"$query\"",
                    style = MaterialTheme.typography.titleMedium,
                    color = ApexColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Connect a playlist and sync an XMLTV EPG guide under Settings â†’ Playlists & Guide.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApexColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(rows, key = { i, r -> "epg_${r.channel.id}_$i" }) { _, row ->
                    val now = System.currentTimeMillis()
                    val progress = row.nowProgram?.let { p ->
                        val total = (p.endEpochMillis - p.startEpochMillis).coerceAtLeast(1L)
                        ((now - p.startEpochMillis).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    } ?: 0f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ApexColors.CardSurface)
                            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
                            .clickable { onWatchChannel(row.channel, listOf(row.channel), "TV Guide") }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Tv, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    row.channel.name,
                                    fontWeight = FontWeight.Bold,
                                    color = ApexColors.TextPrimary,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (row.channel.playlistName.isNotBlank()) {
                                    Text(row.channel.playlistName, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = ApexColors.AccentBlue)
                                }
                            }
                            if (row.nowProgram != null) {
                                Text(
                                    text = "NOW â€¢ ${row.nowProgram.title} (${formatTime(row.nowProgram.startEpochMillis)}â€“${formatTime(row.nowProgram.endEpochMillis)})",
                                    fontSize = 12.sp,
                                    color = ApexColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = ApexColors.LiveRed,
                                    trackColor = ApexColors.SecondarySurface,
                                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                                )
                            } else {
                                Text("No current EPG data", fontSize = 11.sp, color = ApexColors.TextTertiary)
                            }
                            row.nextProgram?.let { next ->
                                Text(
                                    text = "NEXT â€¢ ${next.title} (${formatTime(next.startEpochMillis)})",
                                    fontSize = 11.sp,
                                    color = ApexColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.Rounded.PlayArrow, "Watch", tint = ApexColors.TextPrimary)
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))
