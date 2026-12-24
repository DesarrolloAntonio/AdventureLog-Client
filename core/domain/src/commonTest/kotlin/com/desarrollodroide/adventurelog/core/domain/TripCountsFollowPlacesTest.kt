package com.desarrollodroide.adventurelog.core.domain

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.CreateLocationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.DeleteLocationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.RemoveLocationFromCollectionUseCase
import com.desarrollodroide.adventurelog.core.model.Category
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.UltraSlimCollection
import com.desarrollodroide.adventurelog.core.model.VisitFormData
import com.desarrollodroide.adventurelog.core.testing.CollectionsRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.LocationsRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.testCategory
import com.desarrollodroide.adventurelog.core.testing.testLocation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The number of places on a trip's card comes from the list of trips, so that list is read again. */
class TripCountsFollowPlacesTest {

    private class Trips : CollectionsRepositoryStub() {
        var reads = 0
        override suspend fun refreshCollections(): Either<ApiResponse, List<UltraSlimCollection>> {
            reads++
            return Either.Right(emptyList())
        }
    }

    private class Places(private val refusal: ApiResponse? = null) : LocationsRepositoryStub() {
        private fun <T> answer(value: T): Either<ApiResponse, T> = refusal?.let { Either.Left(it) } ?: Either.Right(value)

        override suspend fun createLocation(
            name: String, description: String, category: Category, rating: Double, link: String,
            location: String, latitude: String?, longitude: String?, isPublic: Boolean,
            visits: List<VisitFormData>, price: Double?, priceCurrency: String?,
            activityTypes: List<String>, collectionIds: List<String>
        ) = answer(testLocation(name))
        override suspend fun deleteLocation(adventureId: String) = answer(Unit)
        override suspend fun fetchLocation(objectId: String) = answer(testLocation("QA", id = objectId).copy(collections = listOf("c1")))
        override suspend fun updateLocationCollections(locationId: String, collections: List<String>): Either<ApiResponse, Location> =
            answer(testLocation("QA", id = locationId))
    }

    private suspend fun create(places: Places, trips: Trips, vararg collections: String) =
        CreateLocationUseCase(places, trips)(
            name = "QA", description = "", category = testCategory("General"), rating = 0.0, link = "", location = "",
            latitude = null, longitude = null, isPublic = false, tags = emptyList(), collectionIds = collections.toList()
        )

    @Test
    fun aPlaceCreatedInATripIsCounted() = runTest {
        val trips = Trips()
        create(Places(), trips, "c1")
        assertEquals(1, trips.reads)
    }

    @Test
    fun aPlaceCreatedInNoTripChangesNone() = runTest {
        val trips = Trips()
        create(Places(), trips)
        assertEquals(0, trips.reads)
    }

    @Test
    fun aDeletedPlaceIsNoLongerCounted() = runTest {
        val trips = Trips()
        DeleteLocationUseCase(Places(), trips)("p1")
        assertEquals(1, trips.reads)
    }

    @Test
    fun aPlaceTakenOffATripIsNoLongerCounted() = runTest {
        val trips = Trips()
        RemoveLocationFromCollectionUseCase(Places(), trips)("p1", "c1")
        assertEquals(1, trips.reads)
    }

    @Test
    fun nothingIsReadAgainWhenTheServerRefused() = runTest {
        val trips = Trips()
        val places = Places(refusal = ApiResponse.IOException)
        create(places, trips, "c1")
        DeleteLocationUseCase(places, trips)("p1")
        RemoveLocationFromCollectionUseCase(places, trips)("p1", "c1")
        assertEquals(0, trips.reads)
    }
}
