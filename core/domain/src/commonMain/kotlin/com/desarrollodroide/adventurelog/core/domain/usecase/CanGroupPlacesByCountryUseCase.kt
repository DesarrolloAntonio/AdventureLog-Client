package com.desarrollodroide.adventurelog.core.domain.usecase

import com.desarrollodroide.adventurelog.core.domain.repository.LocationsRepository

/** Whether Places can offer "Sort by country": see [LocationsRepository.placeListCarriesCountries]. */
class CanGroupPlacesByCountryUseCase(
    private val locationsRepository: LocationsRepository
) {
    suspend operator fun invoke(): Boolean = locationsRepository.placeListCarriesCountries()
}
