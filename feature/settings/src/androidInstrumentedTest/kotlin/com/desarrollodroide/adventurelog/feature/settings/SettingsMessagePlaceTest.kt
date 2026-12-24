package com.desarrollodroide.adventurelog.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.desarrollodroide.adventurelog.core.constants.ThemeMode
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.EmailsSectionState
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.ProfileSectionState
import com.desarrollodroide.adventurelog.feature.settings.viewmodel.StorageSectionState
import com.desarrollodroide.adventurelog.feature.settings.ui.screen.SettingsContent
import com.desarrollodroide.adventurelog.feature.ui.components.LocalShellBottomOverlay
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings said "Password changed." and the rest under the shell's floating toolbar. */
@OptIn(ExperimentalTestApi::class)
class SettingsMessagePlaceTest {

    @Test
    fun aMessageStandsAboveTheFloatingToolbar() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalShellBottomOverlay provides 88.dp) {
                Box(Modifier.fillMaxSize().testTag("page")) {
                    SettingsContent(
                        themeMode = ThemeMode.LIGHT, onThemeModeChanged = {},
                        dynamicColors = false, onDynamicColorsChanged = {},
                        serverUrl = "https://example.test", user = null,
                        profile = ProfileSectionState(), onChangeProfile = {}, onSaveIdentity = { _, _, _, _ -> },
                        isChangingPassword = false, onChangePassword = { _, _, _ -> },
                        emails = EmailsSectionState(), onAddEmail = {}, onVerifyEmail = {},
                        onSetPrimaryEmail = {}, onRemoveEmail = {}, onReloadEmails = {},
                        storage = StorageSectionState(), onReloadStorage = {},
                        onLogout = {}, messages = flowOf("Password changed."),
                    )
                }
            }
        }

        val message = onNodeWithText("Password changed.").getUnclippedBoundsInRoot()
        val page = onNodeWithTag("page").getUnclippedBoundsInRoot()
        assertTrue("$message is under the toolbar of $page", message.bottom <= page.bottom - 88.dp)
    }
}
