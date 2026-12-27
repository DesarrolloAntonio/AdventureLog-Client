package com.desarrollodroide.adventurelog.feature.mapgoogle

import com.desarrollodroide.adventurelog.feature.ui.map.GoogleMapsStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class GoogleMapsStatusTest {

    @Test
    fun `a build without a key does not try Google at all`() {
        listOf(null, "", "  ").forEach { key ->
            assertEquals(GoogleMapsStatus.NO_KEY, googleMapsStatus(key) { error("asked the Maps SDK") })
        }
    }

    @Test
    fun `with a key the phone decides`() {
        assertEquals(GoogleMapsStatus.AVAILABLE, googleMapsStatus("a-key") { true })
        assertEquals(GoogleMapsStatus.UNAVAILABLE, googleMapsStatus("a-key") { false })
    }
}
