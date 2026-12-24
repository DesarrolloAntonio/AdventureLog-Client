package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.domain.repository.AccountDataCache
import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.CountriesRepository
import com.desarrollodroide.adventurelog.core.model.Country
import com.desarrollodroide.adventurelog.core.model.Region
import com.desarrollodroide.adventurelog.core.model.VisitedCity
import com.desarrollodroide.adventurelog.core.model.VisitedRegion
import com.desarrollodroide.adventurelog.core.network.datasource.AdventureLogNetwork
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.io.IOException
import co.touchlab.kermit.Logger

private val logger = Logger.withTag("CountriesRepositoryImpl")

class CountriesRepositoryImpl(
    private val networkDataSource: AdventureLogNetwork
) : CountriesRepository, AccountDataCache {

    /** The countries as the server sent them. What is shown comes from [showCountries]. */
    private var countries: List<Country> = emptyList()
    private val _countriesFlow = MutableStateFlow<List<Country>>(emptyList())
    override val countriesFlow: StateFlow<List<Country>> = _countriesFlow.asStateFlow()
    
    private val _visitedRegionsFlow = MutableStateFlow<List<VisitedRegion>>(emptyList())
    override val visitedRegionsFlow: StateFlow<List<VisitedRegion>> = _visitedRegionsFlow.asStateFlow()
    
    private val _visitedCitiesFlow = MutableStateFlow<List<VisitedCity>>(emptyList())
    override val visitedCitiesFlow: StateFlow<List<VisitedCity>> = _visitedCitiesFlow.asStateFlow()
    
    /** Until the visits are read, the server's own counts are all there is to show. */
    private var visitsKnown = false

    /**
     * Orders the reads of the visits and the ticks. Answers do not come back in the order they were
     * asked for, and one that left before a tick would undo it.
     */
    private var clock = 0
    private var shownRead = 0
    private val ticks = mutableMapOf<String, Tick>()

    /** A region ticked or, with no [visit], unticked. */
    private class Tick(val at: Int, val visit: VisitedRegion?)

    /** Countries carry the account's own visit counts, and the regions and cities are its visits. */
    override fun clearAccountData() {
        countries = emptyList()
        visitsKnown = false
        shownRead = ++clock
        ticks.clear()
        _countriesFlow.value = emptyList()
        _visitedRegionsFlow.value = emptyList()
        _visitedCitiesFlow.value = emptyList()
    }

    override suspend fun getCountries(): Either<ApiResponse, List<Country>> {
        // If we already have countries cached, return them
        if (_countriesFlow.value.isNotEmpty()) {
            return Either.Right(_countriesFlow.value)
        }
        
        return try {
            showCountries(networkDataSource.getCountries().map { it.toDomainModel() })
            Either.Right(_countriesFlow.value)
        } catch (e: HttpException) {
            logger.e { "HTTP Error during getCountries: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error during getCountries: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error during getCountries: ${e.message}" }
            Either.Left(ApiResponse.HttpError)
        }
    }
    
    override suspend fun getRegions(countryCode: String): Either<ApiResponse, List<Region>> {
        return try {
            val regions = networkDataSource.getRegions(countryCode).map { it.toDomainModel() }
            Either.Right(regions)
        } catch (e: HttpException) {
            logger.e { "HTTP Error during getRegions: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error during getRegions: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error during getRegions: ${e.message}" }
            Either.Left(ApiResponse.HttpError)
        }
    }
    
    override suspend fun getVisitedRegions(): Either<ApiResponse, List<VisitedRegion>> {
        val read = ++clock
        return try {
            logger.d { "Fetching visited regions from network..." }
            val visitedRegionsDTO = networkDataSource.getVisitedRegions()
            logger.d { "Received ${visitedRegionsDTO.size} visited regions DTOs" }
            
            val visitedRegions = visitedRegionsDTO.map { dto ->
                logger.d { "Mapping DTO: id=${dto.id}, userId=${dto.userId}, region=${dto.region}, name=${dto.name}" }
                dto.toDomainModel()
            }
            
            showVisits(read, visitedRegions)
            logger.d { "Successfully mapped ${visitedRegions.size} visited regions" }
            Either.Right(_visitedRegionsFlow.value)
        } catch (e: HttpException) {
            logger.e { "HTTP Error during getVisitedRegions: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error during getVisitedRegions: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error during getVisitedRegions: ${e.message}" }
            e.printStackTrace()
            Either.Left(ApiResponse.HttpError)
        }
    }
    
    override suspend fun getVisitedCities(): Either<ApiResponse, List<VisitedCity>> {
        return try {
            val visitedCities = networkDataSource.getVisitedCities().map { it.toDomainModel() }
            _visitedCitiesFlow.value = visitedCities
            Either.Right(visitedCities)
        } catch (e: HttpException) {
            logger.e { "HTTP Error during getVisitedCities: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error during getVisitedCities: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error during getVisitedCities: ${e.message}" }
            Either.Left(ApiResponse.HttpError)
        }
    }
    
    override suspend fun refreshCountries(): Either<ApiResponse, List<Country>> {
        return try {
            showCountries(networkDataSource.getCountries().map { it.toDomainModel() })

            // Try to refresh visited regions and cities, but don't fail if they return errors
            try {
                getVisitedRegions()
            } catch (e: Exception) {
                logger.e { "Failed to refresh visited regions: ${e.message}" }
            }
            
            try {
                getVisitedCities()
            } catch (e: Exception) {
                logger.e { "Failed to refresh visited cities: ${e.message}" }
            }
            
            Either.Right(_countriesFlow.value)
        } catch (e: HttpException) {
            logger.e { "HTTP Error during refreshCountries: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error during refreshCountries: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error during refreshCountries: ${e.message}" }
            Either.Left(ApiResponse.HttpError)
        }
    }

    /**
     * A country's count is its visited regions, which is how the server makes it. Counting them here
     * keeps the world list and the country's page from disagreeing, whatever order things arrive in.
     * A region's id starts with its country's code: "JP-23".
     */
    private fun showCountries(latest: List<Country> = countries) {
        countries = latest
        if (!visitsKnown) {
            _countriesFlow.value = latest
            return
        }
        val visits = _visitedRegionsFlow.value.groupingBy { it.countryCode }.eachCount()
        _countriesFlow.value = latest.map { it.copy(numVisits = visits[it.countryCode.uppercase()] ?: 0) }
    }

    private val VisitedRegion.countryCode get() = regionId.substringBefore('-').uppercase()

    /** Shows the visits [read] brought, with the ticks made since it was asked for on top. */
    private fun showVisits(read: Int, visits: List<VisitedRegion>) {
        if (read < shownRead) return
        shownRead = read
        visitsKnown = true
        val since = ticks.filterValues { it.at > read }
        _visitedRegionsFlow.value = visits.filterNot { it.regionId in since } + since.values.mapNotNull { it.visit }
        showCountries()
    }

    /** The country's page reads the visits, so a tick follows the tap and not a round trip. */
    private fun showTick(regionId: String, visit: VisitedRegion?) {
        ticks[regionId] = Tick(++clock, visit)
        val before = _visitedRegionsFlow.value
        _visitedRegionsFlow.value = before.filterNot { it.regionId == regionId } + listOfNotNull(visit)
        if (!visitsKnown) {
            // Nothing to count from, so the server's count moves by the tick.
            val change = _visitedRegionsFlow.value.size - before.size
            val code = regionId.substringBefore('-')
            countries = countries.map {
                if (it.countryCode.equals(code, ignoreCase = true)) {
                    it.copy(numVisits = (it.numVisits + change).coerceAtLeast(0))
                } else {
                    it
                }
            }
        }
        showCountries()
    }

    override suspend fun markRegionVisited(regionId: String): Either<ApiResponse, VisitedRegion> {
        return try {
            val visited = networkDataSource.markRegionVisited(regionId).toDomainModel()
            showTick(regionId, visited)
            Either.Right(visited)
        } catch (e: HttpException) {
            logger.e { "HTTP Error marking region visited: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error marking region visited: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error marking region visited: ${e.message}" }
            Either.Left(ApiResponse.HttpError)
        }
    }

    override suspend fun unmarkRegionVisited(regionId: String): Either<ApiResponse, Unit> {
        return try {
            networkDataSource.unmarkRegionVisited(regionId)
            showTick(regionId, null)
            Either.Right(Unit)
        } catch (e: HttpException) {
            logger.e { "HTTP Error removing visited region: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error removing visited region: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error removing visited region: ${e.message}" }
            Either.Left(ApiResponse.HttpError)
        }
    }

    override suspend fun refreshVisitedRegions(): Either<ApiResponse, Pair<Int, Int>> {
        return try {
            val found = networkDataSource.refreshVisitedRegions()
            // The sweep may have added records, so the visits and the counts are both stale.
            refreshCountries()
            Either.Right(found)
        } catch (e: HttpException) {
            logger.e { "HTTP Error refreshing visited regions: ${e.code}" }
            when (e.code) {
                401 -> Either.Left(ApiResponse.InvalidCredentials)
                403 -> Either.Left(ApiResponse.Forbidden)
                else -> Either.Left(ApiResponse.HttpError)
            }
        } catch (e: IOException) {
            logger.e { "IO Error refreshing visited regions: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        } catch (e: Exception) {
            logger.e { "Unexpected error refreshing visited regions: ${e.message}" }
            Either.Left(ApiResponse.HttpError)
        }
    }
}
