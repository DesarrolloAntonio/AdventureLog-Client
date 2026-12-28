package com.desarrollodroide.adventurelog.feature.collections

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.components.DateSection
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.data.CollectionFormData
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** In Chicago a trip's end was saved as the day before the one picked. */
class TripDatesWestOfGreenwichTest {

    private val phoneZone = TimeZone.getDefault()

    @Before
    fun inChicago() = TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))

    @After
    fun restoreZone() = TimeZone.setDefault(phoneZone)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theDayConfirmedIsTheDayKept() = runComposeUiTest {
        var kept = CollectionFormData(startDate = "2026-12-20")
        setContent {
            var form by remember { mutableStateOf(kept) }
            DateSection(formData = form, onFormDataChange = { form = it; kept = it })
        }
        onNodeWithText("Date information").performClick()

        // The end's calendar opens on the start day.
        onAllNodes(hasContentDescription("Select date"))[1].performClick()
        onNodeWithText("OK").performClick()

        waitForIdle()
        assertEquals("2026-12-20", kept.endDate)
    }
}
