package com.desarrollodroide.adventurelog.feature.locations

import androidx.compose.runtime.saveable.SaverScope
import com.desarrollodroide.adventurelog.core.model.VisitFormData
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components.OpenVisit
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components.OpenVisitSaver
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components.isTouched
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components.missing
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components.withOpenVisit
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The visit in the date fields of the place form that nobody has confirmed yet. */
class OpenVisitTest {

    private val lisbon = VisitFormData(id = "v1", startDate = "2026-07-06", endDate = "2026-07-08")
    private val porto = VisitFormData(id = "v2", startDate = "2026-08-01")

    @Test
    fun `empty fields hold no visit`() {
        assertFalse(OpenVisit().isTouched(emptyList()))
        // Settings alone are not a visit, or every new place would ask for a date.
        assertFalse(OpenVisit(VisitFormData(timezone = "Asia/Tokyo", isAllDay = false)).isTouched(emptyList()))
    }

    @Test
    fun `a date or a note is something to lose`() {
        assertTrue(OpenVisit(VisitFormData(startDate = "2026-12-20")).isTouched(emptyList()))
        assertTrue(OpenVisit(VisitFormData(notes = "rain")).isTouched(emptyList()))
    }

    @Test
    fun `a visit opened and left as it was is not a change`() {
        assertFalse(OpenVisit(porto, editingIndex = 1).isTouched(listOf(lisbon, porto)))
        assertTrue(OpenVisit(porto.copy(notes = "rain"), editingIndex = 1).isTouched(listOf(lisbon, porto)))
    }

    @Test
    fun `it says what is missing`() {
        assertNull(OpenVisit(lisbon).missing())
        assertNotNull(OpenVisit(VisitFormData(notes = "rain")).missing())
        assertNotNull(OpenVisit(lisbon.copy(isAllDay = false, startTime = "10:00")).missing())
        assertNull(OpenVisit(lisbon.copy(isAllDay = false, startTime = "10:00", endTime = "11:00")).missing())
    }

    @Test
    fun `a new one goes last and a changed one stays in its place`() {
        val form = LocationFormData(visits = listOf(lisbon, porto))
        val added = VisitFormData(startDate = "2026-12-20")

        assertEquals(listOf(lisbon, porto, added), form.withOpenVisit(OpenVisit(added)).visits)
        assertEquals(
            listOf(lisbon.copy(notes = "rain"), porto),
            form.withOpenVisit(OpenVisit(lisbon.copy(notes = "rain"), editingIndex = 0)).visits,
        )
    }

    @Test
    fun `it survives the process being killed`() {
        val open = OpenVisit(lisbon.copy(notes = "rain"), editingIndex = 0)
        val saved = with(OpenVisitSaver) { SaverScope { true }.save(open) }!!
        assertEquals(open, OpenVisitSaver.restore(saved))
    }
}
