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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.adventurelog.core.constants.ThemeMode
import com.desarrollodroide.adventurelog.core.domain.repository.SettingsRepository
import com.desarrollodroide.adventurelog.core.domain.repository.UserRepository
import com.desarrollodroide.adventurelog.feature.ui.network.LocalNetworkGate
import com.desarrollodroide.adventurelog.theme.AppTheme
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private val DefaultLightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DefaultDarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

class MainActivity : ComponentActivity(), KoinComponent {

    private val settingsRepository: SettingsRepository by inject()
    private val userRepository: UserRepository by inject()

    /** The theme on screen, looked up by the system bars' styles. */
    private var darkTheme = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        darkTheme = resolveInitialDarkTheme()
        applyEdgeToEdge()

        setContent {
            val themeMode by settingsRepository.getThemeMode().collectAsStateWithLifecycle()
            val useDynamicColors by settingsRepository.getUseDynamicColors().collectAsStateWithLifecycle()

            // isSystemInDarkTheme, not resources.configuration: the manifest keeps uiMode changes
            // from recreating the activity, so only Compose's observed configuration notices the
            // phone switching to dark while the app is open.
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.AUTO -> systemDark
            }

            DisposableEffect(isDarkTheme) {
                darkTheme = isDarkTheme
                applyEdgeToEdge()
                onDispose {}
            }

            AppTheme(
                darkTheme = isDarkTheme,
                useDynamicColors = useDynamicColors,
            ) {
                // Before anything asks the server who is signed in: on Android 17 a server on the
                // local network does not answer until the user has allowed the app onto it.
                LocalNetworkGate(storedServerUrl = { userRepository.getUserSessionOnce()?.serverUrl }) {
                    App()
                }
            }
        }
    }

    private fun resolveInitialDarkTheme(): Boolean = when (settingsRepository.getThemeMode().value) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.AUTO ->
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * The styles of the first call are applied again at every configuration change, whatever a
     * later call asked for, so they have to look [darkTheme] up: holding the value they were built
     * with, turning the phone after a theme change left dark status-bar icons on a dark page.
     */
    private fun applyEdgeToEdge() {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ) { darkTheme },
            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = DefaultLightScrim,
                darkScrim = DefaultDarkScrim,
            ) { darkTheme },
        )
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