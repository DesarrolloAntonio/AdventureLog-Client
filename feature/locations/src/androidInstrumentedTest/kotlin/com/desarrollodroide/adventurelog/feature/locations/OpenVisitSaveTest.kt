package com.desarrollodroide.adventurelog.feature.locations

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.testing.testLocation
import com.desarrollodroide.adventurelog.core.testing.testVisit
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.AddEditLocationContent
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** A visit filled in but not confirmed with Add or Update was dropped without a word on saving. */
@OptIn(ExperimentalTestApi::class)
class OpenVisitSaveTest {

    private var saved: LocationFormData? = null
    private var said: String? = null

    private fun ComposeUiTest.form(place: Location? = null) = setContent {
        AddEditLocationContent(
            openVisits = true,
            isEditMode = place != null,
            existingLocation = place,
            categories = emptyList(),
            onNavigateBack = {},
            onSave = { saved = it },
            onVisitIncomplete = { said = it },
            onGenerateDescription = { _, _ -> },
            isGeneratingDescription = false,
        )
    }

    private fun ComposeUiTest.pickTheFifteenth() {
        onAllNodes(hasContentDescription("Select date"))[0].performScrollTo().performClick()
        // The calendar names its days in the phone's language; the number is in all of them.
        onAllNodes(hasText("15", substring = true) and hasClickAction())[0].performClick()
        onNodeWithText("OK").performClick()
        waitForIdle()
    }

    @Test
    fun aNewVisitNotYetAddedIsSavedWithThePlace() = runComposeUiTest {
        form()
        pickTheFifteenth()

        onNodeWithText("Create place").performClick()
        waitForIdle()

        assertNotNull(saved)
        assertEquals(listOf("15"), saved!!.visits.map { it.startDate.takeLast(2) })
    }

    @Test
    fun aVisitChangedWithoutUpdateIsSavedChanged() = runComposeUiTest {
        form(testLocation("Alfama", visits = listOf(testVisit("v1", "2026-07-06"))))
        onNodeWithContentDescription("Edit").performScrollTo().performClick()
        onNode(hasSetTextAction() and hasText("Add notes about this visit")).performScrollTo().performTextInput("rain")

        onNodeWithText("Save changes").performClick()
        waitForIdle()

        assertNotNull(saved)
        assertEquals(listOf("v1" to "rain"), saved!!.visits.map { it.id to it.notes })
    }

    @Test
    fun aVisitWithoutItsHoursIsAskedForAndNothingIsSaved() = runComposeUiTest {
        form()
        pickTheFifteenth()
        onNodeWithText("All day").performScrollTo().performClick()

        onNodeWithText("Create place").performClick()
        waitForIdle()

        assertNull(saved)
        assertEquals("Set the start and end time of the visit, or turn on All day", said)
    }

    @Test
    fun aClearedVisitIsNotSaved() = runComposeUiTest {
        form()
        pickTheFifteenth()
        onNodeWithText("Clear").performScrollTo().performClick()

        onNodeWithText("Create place").performClick()
        waitForIdle()

        assertEquals(emptyList<Any>(), saved!!.visits)
    }
}
