package com.apexsports.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.BuildConfig
import com.apexsports.app.core.AppUpdater
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.launch

/**
 * Shared in-app Update popup for both Mobile and Android TV.
 * Automatically appears whenever a newer GitHub release is detected on launch,
 * letting the user hit **Update** (downloads + SHA-256 verifies + installs immediately)
 * or **Later** without digging into Settings.
 */
@Composable
fun UpdateAvailableDialog() {
    val available by AppUpdater.availableUpdate.collectAsStateWithLifecycle()
    val manifest = available?.takeIf { it.updateAvailable }?.manifest ?: return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateBtnFocus = remember { FocusRequester() }
    var downloadPct by remember(manifest.versionCode) { mutableStateOf<Int?>(null) }
    var errorMsg by remember(manifest.versionCode) { mutableStateOf<String?>(null) }

    LaunchedEffect(manifest.versionCode) {
        withFrameNanos { }
        runCatching { updateBtnFocus.requestFocus() }
    }

    val appLabel = if (BuildConfig.IS_TV) "Benny's Matches TV" else "Benny's Matches"

    AlertDialog(
        onDismissRequest = { if (downloadPct == null) AppUpdater.dismissBanner() },
        containerColor = ApexColors.CardSurface,
        titleContentColor = ApexColors.TextPrimary,
        textContentColor = ApexColors.TextSecondary,
        title = {
            Text(
                text = "Update Available · v${manifest.versionName}",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$appLabel v${manifest.versionName} is ready (you're on v${BuildConfig.VERSION_NAME}).",
                    fontSize = 13.sp,
                    color = ApexColors.TextPrimary
                )
                if (manifest.releaseNotes.isNotBlank()) {
                    Text(
                        text = manifest.releaseNotes,
                        fontSize = 12.sp,
                        color = ApexColors.TextSecondary
                    )
                }
                downloadPct?.let { pct ->
                    Spacer(modifier = Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = ApexColors.SuccessGreen,
                        trackColor = ApexColors.SecondarySurface
                    )
                    Text(
                        text = "Downloading update… $pct%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ApexColors.SuccessGreen
                    )
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = ApexColors.LiveRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (downloadPct != null) return@Button
                    errorMsg = null
                    downloadPct = 0
                    scope.launch {
                        val res = AppUpdater.downloadVerifyAndPromptInstall(context, manifest) { p ->
                            downloadPct = (p * 100f).toInt().coerceIn(0, 100)
                        }
                        downloadPct = null
                        res.onSuccess {
                            AppUpdater.dismissBanner()
                        }.onFailure { err ->
                            errorMsg = "Update failed: ${err.localizedMessage}"
                        }
                    }
                },
                enabled = downloadPct == null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexColors.TextPrimary,
                    contentColor = ApexColors.TrueBlack
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.focusRequester(updateBtnFocus)
            ) {
                Text(
                    text = if (downloadPct != null) "Downloading…" else "Update",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { AppUpdater.dismissBanner() },
                enabled = downloadPct == null
            ) {
                Text("Later", color = ApexColors.TextSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
