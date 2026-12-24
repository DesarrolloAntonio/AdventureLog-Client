package com.desarrollodroide.adventurelog.feature.world

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.desarrollodroide.adventurelog.core.model.Country
import com.desarrollodroide.adventurelog.feature.ui.components.MaxContentWidth
import com.desarrollodroide.adventurelog.feature.world.ui.screen.GlobeCountrySearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class GlobeCountrySearchTest {
    private val countries = listOf(
        Country(1, "Japan", "JP", "", 47, 1, null, "Tokyo", 139.7, 35.7),
        Country(2, "Tuvalu", "TV", "", 9, 0, null, "Funafuti", null, null),
    )

    @Test
    fun searchAndCountryRowsStayWithinTheTabletContentWidth() = runComposeUiTest {
        setContent { GlobeCountrySearch(countries, onBack = {}, onSelect = {}) }

        val search = onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        val row = onNodeWithText("Tuvalu").getUnclippedBoundsInRoot()
        assertTrue(search.right - search.left <= MaxContentWidth)
        assertTrue(row.right - row.left <= MaxContentWidth)
    }

    @Test
    fun unvisitedIslandWithoutCoordinatesOpensByCode() = runComposeUiTest {
        val selected = mutableListOf<String>()
        setContent { GlobeCountrySearch(countries, onBack = {}, onSelect = { selected += it.countryCode }) }

        onNode(hasSetTextAction()).performTextInput("tv")
        onNodeWithText("Japan").assertDoesNotExist()
        onNodeWithText("Tuvalu").assertIsDisplayed().assertHasClickAction().performClick()
        assertEquals(listOf("TV"), selected)
    }

    @Test
    fun clearingAnEmptySearchRestoresCountries() = runComposeUiTest {
        setContent { GlobeCountrySearch(countries, onBack = {}, onSelect = {}) }

        onNode(hasSetTextAction()).performTextInput("No such country")
        onNodeWithText("No countries found").assertIsDisplayed()
        onNodeWithContentDescription("Clear the search").performClick()
        onNodeWithText("No countries found").assertDoesNotExist()
        onNodeWithText("Japan").assertHasClickAction()
        onNodeWithText("Tuvalu").assertHasClickAction()
    }
}
