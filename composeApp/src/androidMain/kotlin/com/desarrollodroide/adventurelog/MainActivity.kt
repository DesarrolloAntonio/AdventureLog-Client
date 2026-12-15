package com.desarrollodroide.adventurelog

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.view.WindowCompat
import com.desarrollodroide.adventurelog.core.constants.ThemeMode
import com.desarrollodroide.adventurelog.core.domain.repository.SettingsRepository
import com.desarrollodroide.adventurelog.core.domain.repository.UserRepository
import com.desarrollodroide.adventurelog.feature.ui.network.LocalNetworkGate
import com.desarrollodroide.adventurelog.theme.AppTheme
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class MainActivity : ComponentActivity(), KoinComponent {
    
    private val settingsRepository: SettingsRepository by inject()
    private val userRepository: UserRepository by inject()

    /** The theme on screen, kept for the status bar's icons. */
    private var darkTheme = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Transparent system bars. The style set here is applied again at every configuration
        // change, whatever a later call asked for, so it has to look the theme up: fixed at dark,
        // turning the phone left white status-bar icons on a light page.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            // Observe the theme mode
            val themeMode by settingsRepository.getThemeMode().collectAsState()

            // isSystemInDarkTheme, not resources.configuration: the manifest keeps uiMode changes
            // from recreating the activity, so only Compose's observed configuration notices the
            // phone switching to dark while the app is open. Reading the resources left dark
            // status-bar icons on a dark screen (measured).
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.AUTO -> systemDark
            }
            
            // Update status bar based on theme changes
            LaunchedEffect(isDarkTheme) {
                darkTheme = isDarkTheme
                // Update the status bar icon color (light icons on dark background or vice versa)
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !isDarkTheme
            }
            
            AppTheme {
                // Before anything asks the server who is signed in: on Android 17 a server on the
                // local network does not answer until the user has allowed the app onto it.
                LocalNetworkGate(storedServerUrl = { userRepository.getUserSessionOnce()?.serverUrl }) {
                    App()
                }
            }
        }
    }
}

@Preview(uiMode = Configuration.UI_MODE_NIGHT_NO, showSystemUi = true)
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES, showSystemUi = true)
@Composable
fun DefaultPreview() {
    AppTheme {
        App()
    }
}