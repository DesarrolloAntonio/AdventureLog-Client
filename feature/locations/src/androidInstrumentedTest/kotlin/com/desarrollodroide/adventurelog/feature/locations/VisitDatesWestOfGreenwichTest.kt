package com.desarrollodroide.adventurelog.feature.locations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.desarrollodroide.adventurelog.core.model.VisitFormData
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components.DateSection
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components.OpenVisit
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** In Chicago a visit was saved as the day before the one picked. */
class VisitDatesWestOfGreenwichTest {

    private val phoneZone = TimeZone.getDefault()

    @Before
    fun inChicago() = TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))

    @After
    fun restoreZone() = TimeZone.setDefault(phoneZone)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theDaysConfirmedAreTheDaysKept() = runComposeUiTest {
        var kept = LocationFormData(
            visits = listOf(
                VisitFormData(startDate = "2026-12-20", endDate = "2026-12-22", timezone = "America/Chicago", isAllDay = true)
            )
        )
        setContent {
            var form by remember { mutableStateOf(kept) }
            var open by remember { mutableStateOf(OpenVisit()) }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DateSection(
                    formData = form,
                    onFormDataChange = { form = it; kept = it },
                    openVisit = open,
                    onOpenVisitChange = { open = it },
                    initiallyExpanded = true
                )
            }
        }
        onNodeWithContentDescription("Edit").performScrollTo().performClick()

        // Each calendar opens on the visit's own day; OK keeps it.
        repeat(2) { field ->
            onAllNodes(hasContentDescription("Select date"))[field].performScrollTo().performClick()
            onNodeWithText("OK").performClick()
            waitForIdle()
        }
        onNodeWithText("Update").performScrollTo().performClick()

        waitForIdle()
        assertEquals(listOf("2026-12-20" to "2026-12-22"), kept.visits.map { it.startDate to it.endDate })
    }
}
