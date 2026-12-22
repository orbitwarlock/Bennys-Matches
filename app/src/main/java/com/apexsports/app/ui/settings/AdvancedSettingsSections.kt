package com.apexsports.app.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.core.AppUpdater
import com.apexsports.app.core.BackupManager
import com.apexsports.app.core.BackupPayload
import com.apexsports.app.core.PlaylistRefreshJobService
import com.apexsports.app.core.TvTransferManager
import com.apexsports.app.core.TvTransferPayload
import com.apexsports.app.domain.model.DiagnosticEntry
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PlaylistRefreshSchedule
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.domain.model.UpdateCheckResult
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.widget.MatchdayScoreWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AdvancedSectionGroup {
    DISCOVERY,
    SPOILERS,
    INTEGRATIONS,
    SYSTEM
}

@Composable
fun AdvancedSettingsSections(
    container: AppContainer,
    group: AdvancedSectionGroup? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(SpoilerSettings())
    val quickWatch by container.settingsRepository.quickWatchEnabled.collectAsStateWithLifecycle(true)
    val ppvEnabled by container.settingsRepository.ppvDiscoveryEnabled.collectAsStateWithLifecycle(true)
    val refreshSchedule by container.settingsRepository.playlistRefreshSchedule.collectAsStateWithLifecycle(PlaylistRefreshSchedule.DAILY)

    // ICKX / TheSportsDB / Boxerbook API Credentials
    var ickxInput by remember { mutableStateOf("") }
    var ickxStatus by remember { mutableStateOf(if (container.secureStorage.getIckxToken().isNotBlank()) "Connected (encrypted)" else "Not configured") }

    var tsdbInput by remember { mutableStateOf("") }
    var tsdbStatus by remember {
        val saved = container.secureStorage.getTheSportsDbApiKey()
        mutableStateOf(if (saved.isNotBlank()) "Connected (encrypted)" else "Using free public tier (key 3)")
    }

    var boxerbookInput by remember { mutableStateOf("") }
    var boxerbookStatus by remember {
        mutableStateOf(if (container.secureStorage.getBoxerbookApiKey().isNotBlank()) "Connected (encrypted)" else "Not configured")
    }

    // Backup / Restore
    var backupPass by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val payload = BackupPayload(
                        playlists = container.iptvRepository.playlists.first(),
                        favoriteTeams = container.settingsRepository.favoriteTeams.first(),
                        leagueOrderIds = container.settingsRepository.leagueOrder.first().map { it.id },
                        hiddenLeagueIds = container.settingsRepository.hiddenLeagues.first().map { it.id },
                        reminders = container.reminderManager.getAllReminders(),
                        themeId = container.settingsRepository.appTheme.first().id,
                        preferredRegionCode = container.settingsRepository.preferredRegion.first().code,
                        refreshIntervalSeconds = container.settingsRepository.refreshInterval.first().seconds,
                        quickWatchEnabled = container.settingsRepository.quickWatchEnabled.first(),
                        backgroundPlayEnabled = container.settingsRepository.backgroundPlayEnabled.first()
                    )
                    val encrypted = BackupManager.encrypt(payload, backupPass)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(encrypted.toByteArray()) }
                    backupStatus = "Encrypted backup saved."
                    container.database.logDiagnostic("Backup", "Created encrypted backup.")
                }.onFailure { err ->
                    backupStatus = "Backup failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val encoded = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Empty file")
                    val payload = BackupManager.decrypt(encoded, backupPass)
                    val format = container.settingsRepository.preferredStreamFormat.first()
                    val added = container.iptvRepository.mergeRestoredPlaylists(payload.playlists, format)
                    container.settingsRepository.replaceFavoriteTeams(payload.favoriteTeams)
                    container.settingsRepository.setLeagueOrder(payload.leagueOrderIds.mapNotNull { League.fromId(it) })
                    container.settingsRepository.setHiddenLeagues(payload.hiddenLeagueIds.mapNotNull { League.fromId(it) }.toSet())
                    backupStatus = "Restored backup ($added new playlists merged)."
                    container.database.logDiagnostic("Backup", "Restored backup ($added playlists).")
                }.onFailure { err ->
                    backupStatus = "Restore failed: ${err.localizedMessage}"
                }
            }
        }
    }

    // TV Pairing
    var tvAddress by remember { mutableStateOf("") }
    var tvCode by remember { mutableStateOf("") }
    var includeIckxInTv by remember { mutableStateOf(false) }
    var tvStatus by remember { mutableStateOf<String?>(null) }
    var tvStatusIsError by remember { mutableStateOf(false) }
    var isSendingTv by remember { mutableStateOf(false) }

    // Diagnostics & Storage
    var dbSizeMb by remember { mutableStateOf("0.0 MB") }
    var epgCount by remember { mutableStateOf(0) }
    var diagEntries by remember { mutableStateOf<List<DiagnosticEntry>>(emptyList()) }

    fun refreshDiagnostics() {
        scope.launch(Dispatchers.IO) {
            dbSizeMb = "%.2f MB".format(container.database.getDatabaseSizeBytes() / (1024f * 1024f))
            epgCount = container.database.getEpgProgramCount()
            diagEntries = container.database.getDiagnostics(15)
        }
    }
    LaunchedEffect(Unit) { refreshDiagnostics() }

    // Auto Updater
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var updateProgress by remember { mutableFloatStateOf(0f) }
    var updateStatus by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Quick Watch, PPV & Background Refresh
        if (group == null || group == AdvancedSectionGroup.DISCOVERY) AdvCard("DISCOVERY & AUTO-REFRESH") {
            AdvSwitch("Quick Watch", "Pressing Watch starts the highest-ranked stream immediately.", quickWatch) {
                scope.launch { container.settingsRepository.setQuickWatchEnabled(it) }
            }
            AdvSwitch("PPV Discovery", "Detect and surface PPV categories across enabled playlists.", ppvEnabled) {
                scope.launch { container.settingsRepository.setPpvDiscoveryEnabled(it) }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
            Text("Playlist & Guide Refresh Schedule", style = MaterialTheme.typography.labelLarge, color = ApexColors.TextPrimary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaylistRefreshSchedule.entries.forEach { sched ->
                    val sel = sched == refreshSchedule
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) ApexColors.TextPrimary else ApexColors.TrueBlack)
                            .border(1.dp, if (sel) ApexColors.TextPrimary else ApexColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                scope.launch {
                                    container.settingsRepository.setPlaylistRefreshSchedule(sched)
                                    PlaylistRefreshJobService.schedule(context, sched)
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(sched.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) ApexColors.TrueBlack else ApexColors.TextSecondary)
                    }
                }
            }
        }

        // Spoiler Protection
        if (group == null || group == AdvancedSectionGroup.SPOILERS) AdvCard("SPOILER PROTECTION") {
            AdvSwitch("Hide Completed Scores", "Applied across Scores, Replays, and home widget.", spoilers.hideCompletedScores) {
                scope.launch { container.settingsRepository.setSpoilerSettings(spoilers.copy(hideCompletedScores = it)) }
            }
            AdvSwitch("Hide All Live Scores", "Watch live games without seeing the current score.", spoilers.hideAllLiveScores) {
                scope.launch { container.settingsRepository.setSpoilerSettings(spoilers.copy(hideAllLiveScores = it)) }
            }
            AdvSwitch("Hide Followed-Team Live Scores", "Only obscure scores for your favorite teams.", spoilers.hideFavoriteLiveScores) {
                scope.launch { container.settingsRepository.setSpoilerSettings(spoilers.copy(hideFavoriteLiveScores = it)) }
            }
            AdvSwitch("Hide Replay Scores by Default", "Reveal scores per event when ready.", spoilers.hideReplayScores) {
                scope.launch { container.settingsRepository.setSpoilerSettings(spoilers.copy(hideReplayScores = it)) }
            }
        }

        // ICKX Sports API Credential
        if (group == null || group == AdvancedSectionGroup.INTEGRATIONS) AdvCard("ICKX SPORTS API (OPTIONAL)") {
            Text(
                "Status: $ickxStatus. Paste your personal API token or full authenticated URL to enhance EPG matching, broadcasts, logos & combat sports.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            OutlinedTextField(
                value = ickxInput,
                onValueChange = { ickxInput = it },
                label = { Text("Token or ?token= URL") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val res = container.supplementarySportsClient.validateIckxToken(ickxInput)
                            ickxStatus = res.fold(
                                onSuccess = { count -> ickxInput = ""; "Connected ($count EPG channels)" },
                                onFailure = { err -> "Failed: ${err.localizedMessage}" }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Validate & Save", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = {
                        container.secureStorage.clearIckxToken()
                        ickxStatus = "Disconnected"
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ApexColors.LiveRed.copy(alpha = 0.5f))
                ) { Text("Disconnect", color = ApexColors.LiveRed) }
            }
        }

        // TheSportsDB API Credential
        if (group == null || group == AdvancedSectionGroup.INTEGRATIONS) AdvCard("THESPORTSDB API (OPTIONAL)") {
            Text(
                "Status: $tsdbStatus. Add your personal TheSportsDB API key for higher limits and broadcast network enrichment.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            OutlinedTextField(
                value = tsdbInput,
                onValueChange = { tsdbInput = it },
                label = { Text("TheSportsDB API Key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val res = container.supplementarySportsClient.validateTheSportsDbApiKey(tsdbInput)
                            tsdbStatus = res.fold(
                                onSuccess = { msg -> tsdbInput = ""; msg },
                                onFailure = { err -> "Failed: ${err.localizedMessage}" }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Validate & Save", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = {
                        container.secureStorage.clearTheSportsDbApiKey()
                        tsdbStatus = "Reset to public tier (key 3)"
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ApexColors.LiveRed.copy(alpha = 0.5f))
                ) { Text("Clear", color = ApexColors.LiveRed) }
            }
        }

        // Boxerbook API Credential
        if (group == null || group == AdvancedSectionGroup.INTEGRATIONS) AdvCard("BOXERBOOK API (OPTIONAL KEY)") {
            Text(
                "Status: $boxerbookStatus. Schedules & results work automatically with no key required. Add an optional free key for ID lookups & higher limits.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            OutlinedTextField(
                value = boxerbookInput,
                onValueChange = { boxerbookInput = it },
                label = { Text("Boxerbook API Key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val res = container.supplementarySportsClient.validateBoxerbookApiKey(boxerbookInput)
                            boxerbookStatus = res.fold(
                                onSuccess = { msg -> boxerbookInput = ""; msg },
                                onFailure = { err -> "Failed: ${err.localizedMessage}" }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Save Key", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = {
                        container.secureStorage.clearBoxerbookApiKey()
                        boxerbookStatus = "Disconnected"
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ApexColors.LiveRed.copy(alpha = 0.5f))
                ) { Text("Disconnect", color = ApexColors.LiveRed) }
            }
        }

        // Home Screen Widget
        if (group == null || group == AdvancedSectionGroup.INTEGRATIONS) AdvCard("HOME SCREEN WIDGET") {
            Text(
                "Add the resizable live score widget (up to 4 games with spoiler protection).",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            Button(
                onClick = {
                    val mgr = AppWidgetManager.getInstance(context)
                    val provider = ComponentName(context, MatchdayScoreWidget::class.java)
                    if (mgr.isRequestPinAppWidgetSupported) {
                        mgr.requestPinAppWidget(provider, null, null)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add Score Widget to Home Screen", fontWeight = FontWeight.Bold) }
        }

        // Encrypted Backup & Restore
        if (group == null || group == AdvancedSectionGroup.INTEGRATIONS) AdvCard("ENCRYPTED BACKUP & RESTORE") {
            Text(
                "AES-256-GCM passphrase backup of playlists, favorites, leagues, reminders & preferences (excludes caches & API tokens).",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            OutlinedTextField(
                value = backupPass,
                onValueChange = { backupPass = it },
                label = { Text("Passphrase (min 6 chars)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { saveBackupLauncher.launch("matchday-backup.mdb") },
                    enabled = backupPass.length >= 6,
                    colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Export", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { restoreBackupLauncher.launch(arrayOf("*/*")) },
                    enabled = backupPass.length >= 6,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Restore") }
            }
            backupStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = ApexColors.SuccessGreen) }
        }

        // Send to Android TV
        if (group == null || group == AdvancedSectionGroup.INTEGRATIONS) AdvCard("SEND TO ANDROID TV") {
            Text(
                "Transfer playlists & preferences locally to Sanchez Matchday TV (encrypted via pairing code, no cloud required).",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            OutlinedTextField(value = tvAddress, onValueChange = { tvAddress = it }, label = { Text("TV Address (e.g. 192.168.1.50:8765)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = tvCode, onValueChange = { tvCode = it }, label = { Text("Pairing Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            AdvSwitch("Include ICKX API Token", "Explicitly approve sending your encrypted API token.", includeIckxInTv) { includeIckxInTv = it }
            Button(
                onClick = {
                    if (isSendingTv) return@Button
                    isSendingTv = true
                    tvStatus = null
                    scope.launch {
                        val backup = BackupPayload(
                            playlists = container.iptvRepository.playlists.first(),
                            favoriteTeams = container.settingsRepository.favoriteTeams.first(),
                            leagueOrderIds = container.settingsRepository.leagueOrder.first().map { it.id },
                            hiddenLeagueIds = container.settingsRepository.hiddenLeagues.first().map { it.id }
                        )
                        val token = if (includeIckxInTv) container.secureStorage.getIckxToken().takeIf { it.isNotBlank() } else null
                        val res = TvTransferManager.sendToTv(tvAddress, tvCode, TvTransferPayload(backup, includeIckxInTv, token))
                        res.fold(
                            onSuccess = { msg ->
                                tvStatusIsError = false
                                tvStatus = msg
                            },
                            onFailure = { err ->
                                tvStatusIsError = true
                                tvStatus = err.localizedMessage ?: "Failed to connect to TV."
                            }
                        )
                        isSendingTv = false
                    }
                },
                enabled = !isSendingTv && tvAddress.isNotBlank() && tvCode.trim().length >= 4,
                colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSendingTv) {
                    CircularProgressIndicator(color = ApexColors.TrueBlack, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sending to TVâ€¦", fontWeight = FontWeight.Bold)
                } else {
                    Text("Send Configuration to TV", fontWeight = FontWeight.Bold)
                }
            }
            tvStatus?.let { msg ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (tvStatusIsError) ApexColors.LiveRedSoft else ApexColors.SuccessGreenSoft)
                        .border(
                            1.dp,
                            if (tvStatusIsError) ApexColors.LiveRed.copy(alpha = 0.6f) else ApexColors.SuccessGreen.copy(alpha = 0.6f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (tvStatusIsError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (tvStatusIsError) ApexColors.LiveRed else ApexColors.SuccessGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(msg, style = MaterialTheme.typography.labelSmall, color = ApexColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Storage & Redacted Diagnostics
        if (group == null || group == AdvancedSectionGroup.SYSTEM) AdvCard("STORAGE & DIAGNOSTICS") {
            Text("SQLite DB: $dbSizeMb â€¢ EPG listings: $epgCount", style = MaterialTheme.typography.bodyMedium, color = ApexColors.TextPrimary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            container.database.clearEpgCache()
                            container.database.clearScheduleCache()
                            container.replayRepository.invalidate()
                            refreshDiagnostics()
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Clear Caches", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            container.database.clearDiagnostics()
                            refreshDiagnostics()
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Clear Logs", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { refreshDiagnostics() },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text("Refresh", fontSize = 11.sp) }
            }
            diagEntries.take(8).forEach { entry ->
                Text(
                    text = "[${entry.category}] ${entry.message}",
                    fontSize = 10.sp,
                    color = if (entry.isError) ApexColors.LiveRed else ApexColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // App Updates
        if (group == null || group == AdvancedSectionGroup.SYSTEM) AdvCard("APP UPDATES") {
            Text(
                "Checks GitHub Pages manifest with SHA-256 checksum & signing cert verification.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            Button(
                onClick = {
                    scope.launch {
                        updateStatus = "Checking..."
                        val res = AppUpdater.checkForUpdates()
                        updateResult = res
                        updateStatus = when {
                            res.error != null -> "Check failed: ${res.error}"
                            res.updateAvailable -> "Update available: ${res.manifest?.versionName}"
                            else -> "Up to date (v${res.installedVersionName})"
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Check for Updates", fontWeight = FontWeight.Bold) }

            updateResult?.takeIf { it.updateAvailable && it.manifest != null }?.manifest?.let { manifest ->
                if (manifest.releaseNotes.isNotBlank()) {
                    Text(manifest.releaseNotes, style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary)
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            updateStatus = "Downloading..."
                            val res = AppUpdater.downloadVerifyAndPromptInstall(context, manifest) { p ->
                                updateProgress = p
                                updateStatus = "Downloading ${(p * 100).toInt()}%..."
                            }
                            updateStatus = res.fold(
                                onSuccess = { "Verified! Opening installer..." },
                                onFailure = { "Update error: ${it.localizedMessage}" }
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Download & Install ${manifest.versionName}") }
            }
            updateStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary) }
        }
    }
}

@Composable
private fun AdvCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = ApexColors.TextSecondary)
        content()
    }
}

@Composable
private fun AdvSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ApexColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ApexColors.TrueBlack,
                checkedTrackColor = ApexColors.TextPrimary,
                uncheckedThumbColor = ApexColors.TextSecondary,
                uncheckedTrackColor = ApexColors.SecondarySurface
            )
        )
    }
}
