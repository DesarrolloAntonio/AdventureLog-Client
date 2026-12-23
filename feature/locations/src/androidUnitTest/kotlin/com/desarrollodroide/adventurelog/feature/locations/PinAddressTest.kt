package com.desarrollodroide.adventurelog.feature.locations

import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.withPinAddress
import kotlin.test.Test
import kotlin.test.assertEquals

/** The address in the place form after the pin moves. */
class PinAddressTest {

    @Test
    fun `the address of the new spot replaces the old one`() {
        // The old one stayed, and the place was saved with one spot's address and another's
        // coordinates.
        val form = LocationFormData(location = "Calle Mayor, Madrid").withPinAddress("Rua Augusta, Lisboa", typedByHand = false)

        assertEquals("Rua Augusta, Lisboa", form.location)
    }

    @Test
    fun `an address typed by hand is kept`() {
        val form = LocationFormData(location = "Grandma's house").withPinAddress("Rua Augusta, Lisboa", typedByHand = true)

        assertEquals("Grandma's house", form.location)
    }

    @Test
    fun `an emptied address is filled in`() {
        assertEquals("Rua Augusta, Lisboa", LocationFormData().withPinAddress("Rua Augusta, Lisboa", typedByHand = true).location)
    }
}
