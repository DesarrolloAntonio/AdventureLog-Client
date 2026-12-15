package com.desarrollodroide.adventurelog.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.desarrollodroide.adventurelog.feature.collections.ui.components.AddToCollectionMenu
import org.junit.Test

private data object ListKey : NavKey

private data object DetailKey : NavKey

/**
 * Turning a tablet upright takes the open collection from beside its list to the whole screen, and
 * Navigation 3 moves the page there rather than building it again. The add menu came through with
 * its icon gone, and crashed the app the next time it closed.
 *
 * The navigation is the real one on purpose: it hands the page over a few frames after the window
 * has changed, and a menu rebuilt before that was moved, and broken, all the same.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3AdaptiveApi::class)
class AddMenuPaneSwitchTest {

    @Test
    fun theMenuOpensAndClosesAfterTheTabletIsTurned() = runComposeUiTest {
        var twoPanes by mutableStateOf(true)
        setContent {
            val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
                .copy(maxHorizontalPartitions = 2)
            val listDetail = rememberListDetailSceneStrategy<NavKey>(directive = directive)
            NavDisplay(
                backStack = listOf(ListKey, DetailKey),
                sceneStrategies = if (twoPanes) listOf(listDetail) else emptyList(),
                onBack = {},
                entryProvider = entryProvider {
                    entry<ListKey>(metadata = ListDetailSceneStrategy.listPane()) { Text("The list") }
                    entry<DetailKey>(metadata = ListDetailSceneStrategy.detailPane()) {
                        Box(Modifier.fillMaxSize()) {
                            AddToCollectionMenu(
                                onAddPlace = {},
                                onAddTransportation = {},
                                onAddLodging = {},
                                onAddNote = {},
                                onAddChecklist = {},
                                scene = LocalNavAnimatedContentScope.current,
                            )
                        }
                    }
                },
            )
        }
        onNodeWithText("The list").assertIsDisplayed()

        twoPanes = false
        waitForIdle()
        onNodeWithText("The list").assertDoesNotExist()
        onNodeWithContentDescription("Add to collection").performClick()
        onNodeWithText("Checklist").assertIsDisplayed()
        onNodeWithContentDescription("Add to collection").performClick()
        waitForIdle()

        onNodeWithText("Checklist").assertDoesNotExist()
    }
}
