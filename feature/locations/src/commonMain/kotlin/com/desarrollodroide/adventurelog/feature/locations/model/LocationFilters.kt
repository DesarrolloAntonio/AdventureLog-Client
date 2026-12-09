package com.desarrollodroide.adventurelog.feature.locations.model

import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.SortDirection
import com.desarrollodroide.adventurelog.core.model.userTags

data class LocationFilters(
    val categoryNames: List<String> = emptyList(),
    val sortField: LocationSortField = LocationSortField.UPDATED_AT,
    val sortDirection: SortDirection = SortDirection.DESCENDING,
    val visitedFilter: VisitedFilter = VisitedFilter.ALL,
    // The server reads this as "only locations that belong to no collection" when false, so
    // defaulting it off hid every location filed under a collection the moment any filter was
    // applied. True matches both the server default and the web client.
    val includeCollections: Boolean = true,
    /** Places carrying any of these tags; empty means every place, as the Map's tag chips read. */
    val tags: List<String> = emptyList(),
)

/** A tag the library uses, and on how many places, for the Filters sheet. */
data class TagCount(val name: String, val count: Int)

/** Every tag people typed on these places, by name, with how many carry each. */
fun tagCounts(locations: List<Location>): List<TagCount> =
    locations.flatMap { it.tags.userTags().distinct() }
        .groupingBy { it }
        .eachCount()
        .map { (name, count) -> TagCount(name, count) }
        .sortedBy { it.name.lowercase() }

enum class LocationSortField(val apiValue: String) {
    UPDATED_AT("updated_at"),

    /**
     * Latest visit date. The server accepts only name/type/date/rating/updated_at and silently
     * falls back to name for anything else, so `created_at` sorted by name without saying so.
     */
    VISIT_DATE("date"),
    NAME("name"),
    RATING("rating"),

    /**
     * Grouped under their countries. The server has no such order, so the list groups the whole
     * library itself ([countryGroups]); the paged request asks for names meanwhile.
     */
    COUNTRY("name")
}

enum class VisitedFilter {
    ALL,
    VISITED,
    NOT_VISITED
}
