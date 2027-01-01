package com.apexsports.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.ui.theme.ApexSportsTheme
import com.apexsports.app.ui.theme.ApexPalettes
import com.apexsports.app.ui.tv.TvTokens
import com.apexsports.app.ui.tv.TvPerformanceMonitor
import com.apexsports.app.ui.tv.BennysTvApp

/**
 * Dedicated 10-foot Android TV entry point for Benny's Matches TV.
 * Compiled only into the `tv` flavor APK (`com.apexsports.app.tv`).
 * Keeps screen on and avoids phone edge-to-edge/status-bar overhead.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val container = (application as ApexSportsApp).container
        setContent {
            val savedTheme by container.settingsRepository.appTheme.collectAsStateWithLifecycle(
                initialValue = AppThemeOption.MIDNIGHT
            )
            val savedCardStyle by container.settingsRepository.eventCardStyle.collectAsStateWithLifecycle(
                initialValue = com.apexsports.app.domain.model.EventCardStyle.DIAGONAL
            )
            ApexSportsTheme(themeOption = savedTheme, eventCardStyle = savedCardStyle) {
                SideEffect { TvTokens.applyPalette(ApexPalettes.forOption(savedTheme)) }
                TvPerformanceMonitor()
                BennysTvApp(container = container)
            }
        }
    }
}
