package com.desarrollodroide.adventurelog

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.GetAllLocationsUseCase
import com.desarrollodroide.adventurelog.feature.locations.model.TagCount
import com.desarrollodroide.adventurelog.feature.locations.model.tagCounts
import org.koin.mp.KoinPlatform

/**
 * The tags the library already uses, for the place form to suggest as a tag is typed. Read from
 * the whole library, as the Filters sheet does, since servers before 0.14 have no tag list.
 * Null when the library didn't load; the form then just takes what's typed.
 */
object IosTags {
    private val allLocations: GetAllLocationsUseCase by lazy { KoinPlatform.getKoin().get() }

    suspend fun library(): List<TagCount>? = when (val all = allLocations()) {
        is Either.Left -> null
        is Either.Right -> tagCounts(all.value)
    }
}
