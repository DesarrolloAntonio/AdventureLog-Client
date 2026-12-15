package com.desarrollodroide.adventurelog.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.desarrollodroide.adventurelog.feature.home.ui.screen.PanePage
import com.desarrollodroide.adventurelog.feature.ui.map.AppMap
import com.desarrollodroide.adventurelog.feature.ui.map.GeoPoint
import com.desarrollodroide.adventurelog.feature.ui.map.MapMarker
import com.desarrollodroide.adventurelog.feature.ui.map.rememberAppMapCamera
import org.junit.Test

private data object MapListKey : NavKey

private data object MapDetailKey : NavKey

/**
 * Turning a tablet upright moves the open page from beside its list to the whole screen. With a
 * MapLibre map on it - every map in the F-Droid build - Compose drew the page a second time
 * instead of moving it, and the app crashed. Without Koin, as here, [AppMap] is MapLibre's.
 *
 * Frame by frame and at the device's pace, because the native map answers on its own threads.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3AdaptiveApi::class)
class MapPaneSwitchTest {

    private fun turnedThreeTimes(detail: @Composable () -> Unit) = runComposeUiTest {
        var twoPanes by mutableStateOf(true)
        setContent {
            val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
                .copy(maxHorizontalPartitions = 2)
            val listDetail = rememberListDetailSceneStrategy<NavKey>(directive = directive)
            NavDisplay(
                backStack = listOf(MapListKey, MapDetailKey),
                sceneStrategies = if (twoPanes) listOf(listDetail) else emptyList(),
                onBack = {},
                entryProvider = entryProvider {
                    entry<MapListKey>(metadata = ListDetailSceneStrategy.listPane()) { Text("The list") }
                    entry<MapDetailKey>(metadata = ListDetailSceneStrategy.detailPane()) {
                        PanePage(twoPanes) { detail() }
                    }
                },
            )
        }
        mainClock.autoAdvance = false
        repeat(3) {
            repeat(90) { mainClock.advanceTimeByFrame(); Thread.sleep(8) }
            twoPanes = !twoPanes
        }
        repeat(90) { mainClock.advanceTimeByFrame(); Thread.sleep(8) }

        onNodeWithText("The list").assertDoesNotExist()
        onNodeWithText("The place").assertIsDisplayed()
    }

    @Composable
    private fun TheMap(markers: List<MapMarker> = emptyList()) = AppMap(
        camera = rememberAppMapCamera(GeoPoint(38.7, -9.2), 10f),
        modifier = Modifier.fillMaxWidth().height(200.dp),
        markers = markers,
    )

    @Test
    fun aPageWithAMapSurvivesTheTurn() = turnedThreeTimes {
        Column {
            Text("The place")
            TheMap()
        }
    }

    @Test
    fun aMapWithAPinInsideAListSurvivesTheTurn() = turnedThreeTimes {
        LazyColumn {
            item { Text("The place") }
            item {
                TheMap(listOf(MapMarker(key = "m", position = GeoPoint(38.7, -9.2), content = { Text("x") })))
            }
        }
    }
}
