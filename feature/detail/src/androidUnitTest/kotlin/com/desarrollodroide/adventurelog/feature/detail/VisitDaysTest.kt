package com.desarrollodroide.adventurelog.feature.detail

import com.desarrollodroide.adventurelog.feature.detail.ui.components.visitDays
import kotlin.test.Test
import kotlin.test.assertEquals

/** The days of an all-day visit on a place's page: it said only the first one. */
class VisitDaysTest {

    @Test
    fun `a visit of several days says the first and the last`() {
        assertEquals("20–22 Dec 2026", visitDays("2026-12-20T00:00:00Z", "2026-12-22T00:00:00Z"))
        assertEquals("28 Nov – 3 Dec 2026", visitDays("2026-11-28", "2026-12-03"))
        assertEquals("30 Dec 2026 – 2 Jan 2027", visitDays("2026-12-30", "2027-01-02"))
        // The same month of another year is not the same month.
        assertEquals("20 Dec 2026 – 3 Dec 2027", visitDays("2026-12-20", "2027-12-03"))
    }

    @Test
    fun `a visit of one day says it once`() {
        assertEquals("20 Dec 2026", visitDays("2026-12-20T00:00:00Z", "2026-12-20T23:59:59Z"))
        assertEquals("20 Dec 2026", visitDays("2026-12-20", null))
        assertEquals("20 Dec 2026", visitDays("2026-12-20", ""))
    }

    @Test
    fun `an end that makes no sense is left out`() {
        assertEquals("20 Dec 2026", visitDays("2026-12-20", "2026-12-18"))
        assertEquals("20 Dec 2026", visitDays("2026-12-20", "someday"))
        assertEquals("someday", visitDays("someday", "2026-12-22"))
    }
}
