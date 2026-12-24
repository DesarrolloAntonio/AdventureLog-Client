package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.network.model.response.CountryDTO
import com.desarrollodroide.adventurelog.core.network.model.response.VisitedCityDTO
import com.desarrollodroide.adventurelog.core.network.model.response.VisitedRegionDTO
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A region ticked on a country's page counts in the country the world list shows.
 * Measured: Aichi ticked, the page read 4/47 and the list still said 3/47 until a pull to refresh.
 */
class RegionTickCountsTest {

    private class Server : AdventureLogNetworkStub() {
        override suspend fun getCountries() = listOf(
            CountryDTO(id = 1, name = "Japan", countryCode = "JP", flagUrl = "", numRegions = "47", numVisits = "3"),
            CountryDTO(id = 2, name = "Spain", countryCode = "ES", flagUrl = "", numRegions = "19", numVisits = "1")
        )
        override suspend fun markRegionVisited(regionId: String) = VisitedRegionDTO(id = 9, region = regionId, name = regionId)
        override suspend fun unmarkRegionVisited(regionId: String) = Unit
    }

    private fun visits(repository: CountriesRepositoryImpl) =
        repository.countriesFlow.value.associate { it.countryCode to it.numVisits }

    @Test
    fun tickingAndUntickingARegionMovesItsCountrysCountAndNoOther() = runTest {
        val repository = CountriesRepositoryImpl(Server())
        repository.getCountries()

        repository.markRegionVisited("JP-23")
        assertEquals(mapOf("JP" to 4, "ES" to 1), visits(repository))

        repository.unmarkRegionVisited("JP-23")
        assertEquals(mapOf("JP" to 3, "ES" to 1), visits(repository))
    }

    @Test
    fun aRegionTickedTwiceCountsOnce() = runTest {
        val repository = CountriesRepositoryImpl(Server())
        repository.getCountries()

        repository.markRegionVisited("JP-23")
        repository.markRegionVisited("JP-23")

        assertEquals(4, visits(repository)["JP"])
    }

    /** The sweep adds visits on the server, so the counts have to be read again with them. */
    @Test
    fun aSettingsSweepBringsTheCountsAlongWithTheVisits() = runTest {
        var swept = false
        val repository = CountriesRepositoryImpl(object : AdventureLogNetworkStub() {
            override suspend fun getCountries() = listOf(
                CountryDTO(
                    id = 1, name = "Japan", countryCode = "JP", flagUrl = "",
                    numRegions = "47", numVisits = if (swept) "1" else "0"
                )
            )
            override suspend fun getVisitedRegions() =
                if (swept) listOf(VisitedRegionDTO(id = 9, region = "JP-23", name = "Aichi")) else emptyList()
            override suspend fun getVisitedCities() = emptyList<VisitedCityDTO>()
            override suspend fun refreshVisitedRegions(): Pair<Int, Int> {
                swept = true
                return 1 to 0
            }
        })
        repository.getCountries()

        repository.refreshVisitedRegions()

        assertEquals(listOf("JP-23"), repository.visitedRegionsFlow.value.map { it.regionId })
        assertEquals(1, visits(repository)["JP"])
    }

    /** Reads its visits when a request arrives, as a server does; each answer waits for its gate. */
    private class SlowServer : AdventureLogNetworkStub() {
        val visited = mutableSetOf<String>()
        var countriesGate = opened()
        var regionsGate = opened()
        var tickGate = opened()

        override suspend fun getCountries(): List<CountryDTO> {
            val visits = visited.size
            countriesGate.await()
            return listOf(CountryDTO(id = 1, name = "Japan", countryCode = "JP", flagUrl = "", numRegions = "47", numVisits = "$visits"))
        }

        override suspend fun getVisitedRegions(): List<VisitedRegionDTO> {
            val regions = visited.toList()
            regionsGate.await()
            return regions.mapIndexed { index, region -> VisitedRegionDTO(id = index, region = region, name = region) }
        }

        override suspend fun getVisitedCities() = emptyList<VisitedCityDTO>()

        override suspend fun markRegionVisited(regionId: String): VisitedRegionDTO {
            visited += regionId
            tickGate.await()
            return VisitedRegionDTO(id = 9, region = regionId, name = regionId)
        }

        override suspend fun unmarkRegionVisited(regionId: String) {
            visited -= regionId
            tickGate.await()
        }

        private fun opened() = CompletableDeferred(Unit)
    }

    /** The world list's count beside the regions the country's page ticks. They must never differ. */
    private fun assertCountAndTicks(expected: Int, repository: CountriesRepositoryImpl) {
        assertEquals(
            mapOf("count" to expected, "ticks" to expected),
            mapOf("count" to visits(repository)["JP"], "ticks" to repository.visitedRegionsFlow.value.size)
        )
    }

    @Test
    fun countriesReadBeforeATickDoNotUndoIt() = runTest {
        val server = SlowServer()
        val repository = CountriesRepositoryImpl(server).apply { refreshCountries() }

        server.countriesGate = CompletableDeferred()
        val pull = launch { repository.refreshCountries() }
        runCurrent()
        repository.markRegionVisited("JP-23")
        server.countriesGate.complete(Unit)
        pull.join()

        assertCountAndTicks(1, repository)
    }

    @Test
    fun aTickTheCountriesAlreadyBroughtCountsOnce() = runTest {
        val server = SlowServer()
        val repository = CountriesRepositoryImpl(server).apply { refreshCountries() }

        server.tickGate = CompletableDeferred()
        server.regionsGate = CompletableDeferred()
        val tick = launch { repository.markRegionVisited("JP-23") }
        runCurrent()
        val pull = launch { repository.refreshCountries() }
        runCurrent()
        server.tickGate.complete(Unit)
        tick.join()
        assertCountAndTicks(1, repository)
        server.regionsGate.complete(Unit)
        pull.join()

        assertCountAndTicks(1, repository)
    }

    @Test
    fun visitsReadBeforeATickDoNotUndoIt() = runTest {
        val server = SlowServer()
        val repository = CountriesRepositoryImpl(server).apply { refreshCountries() }

        server.regionsGate = CompletableDeferred()
        val read = launch { repository.getVisitedRegions() }
        runCurrent()
        repository.markRegionVisited("JP-23")
        server.regionsGate.complete(Unit)
        read.join()

        assertCountAndTicks(1, repository)
    }

    @Test
    fun visitsReadBeforeARegionIsUntickedDoNotBringItBack() = runTest {
        val server = SlowServer().apply { visited += "JP-23" }
        val repository = CountriesRepositoryImpl(server).apply { refreshCountries() }

        server.regionsGate = CompletableDeferred()
        val read = launch { repository.getVisitedRegions() }
        runCurrent()
        repository.unmarkRegionVisited("JP-23")
        server.regionsGate.complete(Unit)
        read.join()

        assertCountAndTicks(0, repository)
    }

    /** Two screens read the visits; the one that asked first can be the last to hear. */
    @Test
    fun anOlderReadOfTheVisitsDoesNotReplaceANewerOne() = runTest {
        val server = SlowServer()
        val repository = CountriesRepositoryImpl(server).apply { refreshCountries() }

        val older = CompletableDeferred<Unit>()
        server.regionsGate = older
        val read = launch { repository.getVisitedRegions() }
        runCurrent()
        server.visited += "JP-23"
        server.regionsGate = CompletableDeferred(Unit)
        repository.getVisitedRegions()
        older.complete(Unit)
        read.join()

        assertCountAndTicks(1, repository)
    }

    /** Saving a visited place makes the server mark its region, and nobody ticked anything here. */
    @Test
    fun aRegionTheServerMarkedCountsAsSoonAsTheVisitsAreRead() = runTest {
        val server = SlowServer()
        val repository = CountriesRepositoryImpl(server).apply { refreshCountries() }

        server.visited += "JP-23"
        repository.getVisitedRegions()

        assertCountAndTicks(1, repository)
    }

    /** With the visits unread there is only the server's own count to show. */
    @Test
    fun theServersCountStandsWhileTheVisitsCannotBeRead() = runTest {
        val repository = CountriesRepositoryImpl(object : AdventureLogNetworkStub() {
            override suspend fun getCountries() = Server().getCountries()
            override suspend fun getVisitedRegions(): List<VisitedRegionDTO> = throw IOException("offline")
            override suspend fun getVisitedCities() = emptyList<VisitedCityDTO>()
        })

        repository.refreshCountries()

        assertEquals(mapOf("JP" to 3, "ES" to 1), visits(repository))
    }
}
