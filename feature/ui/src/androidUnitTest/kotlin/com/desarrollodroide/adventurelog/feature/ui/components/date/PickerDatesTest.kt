package com.desarrollodroide.adventurelog.feature.ui.components.date

import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PickerDatesTest {

    private val phoneZone = TimeZone.getDefault()

    @AfterTest
    fun restoreZone() = TimeZone.setDefault(phoneZone)

    /** 20 December 2026 at 00:00 UTC: what the picker hands over when that day is tapped. */
    private val tapped = 1_797_724_800_000L

    @Test
    fun `the day tapped is the day kept, whatever the phone's zone`() {
        listOf("America/Chicago", "Pacific/Honolulu", "Europe/Madrid", "UTC", "Pacific/Auckland").forEach { zone ->
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            assertEquals("2026-12-20", pickedDay(tapped).toString(), zone)
        }
    }

    @Test
    fun `a day goes to the picker and back unchanged`() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))
        assertEquals(tapped, pickerMillis("2026-12-20"))
        assertEquals(tapped, pickerMillis("2026-12-20T15:00"))
        assertEquals("2026-12-20", pickedDay(pickerMillis("2026-12-20")!!).toString())
    }

    @Test
    fun `no date, or one that is not a date, leaves the picker empty`() {
        assertNull(pickerMillis(null))
        assertNull(pickerMillis(""))
        assertNull(pickerMillis("soon"))
    }
}
