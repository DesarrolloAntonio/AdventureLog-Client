package com.desarrollodroide.adventurelog.feature.world

import com.desarrollodroide.adventurelog.core.model.Country

/** Same search on World and in the globe. An exact code (TV) precedes a name match (Latvia). */
internal fun List<Country>.matchingCountries(query: String): List<Country> {
    val term = query.trim()
    if (term.isEmpty()) return this
    return filter { country ->
        country.countryCode.equals(term, ignoreCase = true) ||
            country.name.contains(term, ignoreCase = true) ||
            country.capital?.contains(term, ignoreCase = true) == true
    }.sortedByDescending { it.countryCode.equals(term, ignoreCase = true) }
}
