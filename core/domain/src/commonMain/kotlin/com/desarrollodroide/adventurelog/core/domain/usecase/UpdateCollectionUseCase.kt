package com.desarrollodroide.adventurelog.core.domain.usecase

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.CollectionUpdateFailure
import com.desarrollodroide.adventurelog.core.domain.repository.CollectionsRepository
import com.desarrollodroide.adventurelog.core.model.Collection

class UpdateCollectionUseCase(
    private val collectionsRepository: CollectionsRepository
) {
    suspend operator fun invoke(
        collectionId: String,
        name: String,
        description: String,
        isPublic: Boolean,
        startDate: String? = null,
        endDate: String? = null,
        link: String? = null
    ): Either<String, Collection> {
        return when (val result = collectionsRepository.updateCollection(
            collectionId = collectionId,
            name = name,
            description = description,
            isPublic = isPublic,
            startDate = startDate,
            endDate = endDate,
            link = link
        )) {
            is Either.Left -> {
                val message = when (val failure = result.value) {
                    is CollectionUpdateFailure.PlannedDays ->
                        "The days you're taking off still have plans. Move or remove those first."
                    is CollectionUpdateFailure.Other -> when (failure.response) {
                        is ApiResponse.IOException -> CANT_REACH_SERVER
                        is ApiResponse.HttpError -> "Failed to update collection. Please try again."
                        is ApiResponse.Forbidden -> "That collection belongs to someone else, so only its owner can change it."
                        is ApiResponse.InvalidCredentials -> "Session expired. Please log in again."
                    }
                }
                Either.Left(message)
            }
            is Either.Right -> Either.Right(result.value)
        }
    }
}
