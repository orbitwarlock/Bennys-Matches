package com.apexsports.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.ui.navigation.ApexNavGraph
import com.apexsports.app.ui.theme.ApexPalettes
import com.apexsports.app.ui.theme.ApexSportsTheme

/**
 * Dedicated mobile (phone/tablet) entry point for Benny's Matches.
 * Compiled only into the `mobile` flavor APK (`com.apexsports.app`).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        super.onCreate(savedInstanceState)

        val shortcutRoute = intent?.getStringExtra("apex_shortcut_route")
        val container = (application as ApexSportsApp).container
        setContent {
            val savedTheme by container.settingsRepository.appTheme.collectAsStateWithLifecycle(
                initialValue = AppThemeOption.MIDNIGHT
            )
            val savedCardStyle by container.settingsRepository.eventCardStyle.collectAsStateWithLifecycle(
                initialValue = com.apexsports.app.domain.model.EventCardStyle.DIAGONAL
            )
            val palette = ApexPalettes.forOption(savedTheme)

            LaunchedEffect(palette.isLight) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = palette.isLight
                    isAppearanceLightNavigationBars = palette.isLight
                }
            }

            ApexSportsTheme(themeOption = savedTheme, eventCardStyle = savedCardStyle) {
                ApexNavGraph(container = container, initialShortcutRoute = shortcutRoute)
            }
        }
    }
}
