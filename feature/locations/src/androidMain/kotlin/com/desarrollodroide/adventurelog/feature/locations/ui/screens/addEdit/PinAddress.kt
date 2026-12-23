package com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit

import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData

/**
 * The form once the address of the spot tapped on the map is known. It takes the place of the
 * address shown, which belonged to the spot before; words typed by hand in this form stay.
 */
internal fun LocationFormData.withPinAddress(address: String, typedByHand: Boolean): LocationFormData =
    if (typedByHand && location.isNotEmpty()) this else copy(location = address)
