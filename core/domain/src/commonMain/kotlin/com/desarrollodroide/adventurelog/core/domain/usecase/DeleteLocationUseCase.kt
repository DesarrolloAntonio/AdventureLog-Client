package com.desarrollodroide.adventurelog.core.domain.usecase

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.CollectionsRepository
import com.desarrollodroide.adventurelog.core.domain.repository.LocationsRepository

class DeleteLocationUseCase(
    private val locationsRepository: LocationsRepository,
    private val collectionsRepository: CollectionsRepository
) {
    suspend operator fun invoke(locationId: String): Either<String, Unit> {
        return when (val result = locationsRepository.deleteLocation(locationId)) {
            is Either.Left -> {
                when (result.value) {
                    is ApiResponse.IOException -> Either.Left(CANT_REACH_SERVER)
                    is ApiResponse.HttpError -> Either.Left("Failed to delete location. Please try again.")
                    is ApiResponse.Forbidden -> Either.Left("That place belongs to someone else, so it cannot be deleted from here.")
                    is ApiResponse.InvalidCredentials -> Either.Left("Session expired. Please log in again.")
                }
            }
            is Either.Right -> {
                // The trips it was in now hold one place fewer, and their cards say how many.
                collectionsRepository.refreshCollections()
                Either.Right(result.value)
            }
        }
    }
}
