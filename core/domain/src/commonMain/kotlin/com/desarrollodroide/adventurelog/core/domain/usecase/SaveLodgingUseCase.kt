package com.desarrollodroide.adventurelog.core.domain.usecase

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.CollectionsRepository
import com.desarrollodroide.adventurelog.core.model.Lodging

class SaveLodgingUseCase(
    private val collectionsRepository: CollectionsRepository
) {
    suspend operator fun invoke(
        lodgingId: String?,
        collectionId: String,
        name: String,
        type: String,
        description: String,
        checkIn: String?,
        checkOut: String?,
        timezone: String?,
        reservationNumber: String,
        price: String?,
        priceCurrency: String?,
        link: String,
        location: String,
        isPublic: Boolean
    ): Either<String, Lodging> {
        val result = if (lodgingId == null) {
            val created = collectionsRepository.createLodging(
                collectionId, name, type, description, checkIn, checkOut, timezone,
                reservationNumber, price, priceCurrency, link, location, isPublic
            )
            // Server 0.14 drops check_out on create and stores the day after check-in (measured
            // twice): a three-night stay came back as one. Sent again, it keeps it.
            if (created is Either.Right && checkOut != null && !sameDay(created.value.checkOut, checkOut)) {
                collectionsRepository.updateLodging(
                    created.value.id, name, type, description, checkIn, checkOut, timezone,
                    reservationNumber, price, priceCurrency, link, location, isPublic
                )
            } else {
                created
            }
        } else {
            collectionsRepository.updateLodging(
                lodgingId, name, type, description, checkIn, checkOut, timezone,
                reservationNumber, price, priceCurrency, link, location, isPublic
            )
        }
        return when (result) {
            is Either.Right -> Either.Right(result.value)
            is Either.Left -> Either.Left(result.value.lodgingMessage())
        }
    }
}

class DeleteLodgingUseCase(
    private val collectionsRepository: CollectionsRepository
) {
    suspend operator fun invoke(lodgingId: String): Either<String, Unit> =
        when (val result = collectionsRepository.deleteLodging(lodgingId)) {
            is Either.Right -> Either.Right(Unit)
            is Either.Left -> Either.Left(result.value.lodgingMessage())
        }
}

/** Whether the server kept [sent]: the same day for a bare date, the same minute for a time. */
private fun sameDay(kept: String?, sent: String): Boolean {
    val length = if (sent.length <= 10) 10 else 16
    return kept?.take(length) == sent.take(length)
}

private fun ApiResponse.lodgingMessage(): String = when (this) {
    is ApiResponse.IOException -> CANT_REACH_SERVER
    is ApiResponse.HttpError -> "Could not save that, try again later"
    is ApiResponse.Forbidden -> "You don't have permission to do that."
    is ApiResponse.InvalidCredentials -> "Session expired, please log in again"
}
