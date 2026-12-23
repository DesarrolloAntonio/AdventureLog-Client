package com.desarrollodroide.adventurelog.feature.collections

import com.desarrollodroide.adventurelog.core.model.Collection
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionItemUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionDetailUseCase
import com.desarrollodroide.adventurelog.core.testing.CollectionsRepositoryStub
import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.SaveLodgingUseCase
import com.desarrollodroide.adventurelog.core.model.Lodging
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.AddEditLodgingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddEditLodgingViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeRepo : CollectionsRepositoryStub() {
        var timezone: String? = "unset"
        var price: String? = "unset"
        var priceCurrency: String? = "unset"
        var collection: Either<ApiResponse, Collection> = Either.Right(emptyCollection())
        var checkIn: String? = "unset"
        var checkOut: String? = "unset"
        var updates = 0
        var result: Either<ApiResponse, Lodging> = Either.Right(
            Lodging(id = "l1", user = "u", name = "Hotel", createdAt = "", updatedAt = "")
        )

        override suspend fun getCollection(collectionId: String): Either<ApiResponse, Collection> = collection

        override suspend fun updateLodging(
            lodgingId: String,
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
        ): Either<ApiResponse, Lodging> {
            this.timezone = timezone
            this.price = price
            this.priceCurrency = priceCurrency
            this.checkIn = checkIn
            this.checkOut = checkOut
            updates++
            return result
        }


        override suspend fun createLodging(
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
        ): Either<ApiResponse, Lodging> {
            this.timezone = timezone
            this.price = price
            this.priceCurrency = priceCurrency
            this.checkIn = checkIn
            this.checkOut = checkOut
            return created ?: result
        }

        /** What the server answers a create with, when it differs from [result]. */
        var created: Either<ApiResponse, Lodging>? = null
    }

    private fun viewModel(repo: FakeRepo) = AddEditLodgingViewModel(
        SaveLodgingUseCase(repo),
        GetCollectionItemUseCase(GetCollectionDetailUseCase(repo))
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test
    fun theDefaultTypeIsAHotel() {
        val vm = viewModel(FakeRepo())
        assertEquals("hotel", vm.state.value.type)
    }

    @Test
    fun withNoDatesNoTimezoneIsSent() = runTest(dispatcher) {
        val repo = FakeRepo()
        val vm = viewModel(repo)
        vm.onNameChange("Hotel Monasterio")

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        // Nothing to qualify, so nothing to send. Blank strings are what the server rejects.
        assertNull(repo.timezone)
        assertNull(repo.price)
        assertNull(repo.checkIn)
    }

    @Test
    fun withDatesTheDevicesZoneIsSentAndItIsNotUTC() = runTest(dispatcher) {
        // "UTC" is not among the server's timezone choices - that is what made the first
        // transportation POST fail with a 400, and lodging carries the same field.
        val repo = FakeRepo()
        val vm = viewModel(repo)
        vm.onNameChange("Hotel Monasterio")
        vm.onCheckInChange("2026-10-10")

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertNotEquals(null, repo.timezone)
        assertNotEquals("UTC", repo.timezone)
        assertTrue(repo.timezone!!.contains("/"))
        assertEquals("2026-10-10", repo.checkIn)
    }

    @Test
    fun aRefusedSaveKeepsTheForm() = runTest(dispatcher) {
        val repo = FakeRepo().apply { result = Either.Left(ApiResponse.HttpError) }
        val vm = viewModel(repo)
        vm.onNameChange("Hotel Monasterio")
        vm.onLocationChange("Cusco, Peru")

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertFalse(vm.state.value.saved)
        assertEquals("Cusco, Peru", vm.state.value.location)
    }

    @Test
    fun theCurrencyOfThePriceIsSentBack() = runTest(dispatcher) {
        // Given a price and no currency, the server rewrites the currency to the account's
        // default: an 80 EUR stay came back as 80 USD (measured).
        val repo = FakeRepo()
        repo.collection = Either.Right(emptyCollection(
            Lodging(id = "l1", user = "u", name = "Hotel", price = "80.00", priceCurrency = "EUR", createdAt = "", updatedAt = "")
        ))
        val vm = viewModel(repo)
        vm.load("c1", "l1")
        testScheduler.advanceUntilIdle()

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertEquals("EUR", repo.priceCurrency)
    }

    // QA RL-09: Cancel left without asking. These decide whether it asks.

    @Test
    fun aNewStayWithSomethingTypedHasChangesToLose() {
        val vm = viewModel(FakeRepo())
        vm.onPriceChange("80")
        assertTrue(vm.hasChanges())
    }

    @Test
    fun aLoadedStayIsOnlyChangedWhenSomethingIsEdited() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.collection = Either.Right(emptyCollection(
            Lodging(id = "l1", user = "u", name = "Hotel", price = "80.00", priceCurrency = "EUR", createdAt = "", updatedAt = "")
        ))
        val vm = viewModel(repo)
        assertFalse(vm.hasChanges())

        vm.load("c1", "l1")
        testScheduler.advanceUntilIdle()
        assertFalse(vm.hasChanges())

        vm.onTypeChange("hostel")
        assertTrue(vm.hasChanges())
    }

    // The times of a stay: check-in from 15:00, check-out by 12:00. The form kept the date only, so
    // saving a stay from the app dropped them.

    @Test
    fun aStaysTimesAreShownInItsZoneAndSentBackUnchanged() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.collection = Either.Right(emptyCollection(
            Lodging(id = "l1", user = "u", name = "Castilla Termal Solares", checkIn = "2027-01-14T14:00:00Z",
                checkOut = "2027-01-17T11:00:00Z", timezone = "Europe/Madrid", createdAt = "", updatedAt = "")
        ))
        val vm = viewModel(repo)
        vm.load("c1", "l1")
        testScheduler.advanceUntilIdle()

        assertEquals("2027-01-14T15:00", vm.state.value.checkIn)
        assertEquals("2027-01-17T12:00", vm.state.value.checkOut)

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertEquals("2027-01-14T14:00:00Z", repo.checkIn)
        assertEquals("2027-01-17T11:00:00Z", repo.checkOut)
        assertEquals("Europe/Madrid", repo.timezone)
    }

    @Test
    fun aTimeChosenOnTheFormIsSentAsThatTimeInTheStaysZone() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.collection = Either.Right(emptyCollection(
            Lodging(id = "l1", user = "u", name = "Hotel", checkIn = "2027-01-14T14:00:00Z",
                checkOut = "2027-01-15T11:00:00Z", timezone = "Europe/Madrid", createdAt = "", updatedAt = "")
        ))
        val vm = viewModel(repo)
        vm.load("c1", "l1")
        testScheduler.advanceUntilIdle()

        vm.onCheckOutChange("2027-01-17T12:00")
        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertEquals("2027-01-17T11:00:00Z", repo.checkOut)
    }

    @Test
    fun aStayWithDatesOnlyKeepsThemAsDates() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.collection = Either.Right(emptyCollection(
            Lodging(id = "l1", user = "u", name = "Hotel", checkIn = "2026-10-10", checkOut = "2026-10-13",
                createdAt = "", updatedAt = "")
        ))
        val vm = viewModel(repo)
        vm.load("c1", "l1")
        testScheduler.advanceUntilIdle()

        assertEquals("2026-10-10", vm.state.value.checkIn)
        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertEquals("2026-10-10", repo.checkIn)
        assertEquals("2026-10-13", repo.checkOut)
    }

    // Server 0.14 drops check_out on create and stores the day after check-in (measured twice).

    @Test
    fun aNewStaysCheckOutIsSentAgainWhenTheServerDropsIt() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.created = Either.Right(
            Lodging(id = "l9", user = "u", name = "Hotel", checkIn = "2027-01-14T14:00:00Z",
                checkOut = "2027-01-15T14:00:00Z", createdAt = "", updatedAt = "")
        )
        val vm = viewModel(repo)
        vm.onNameChange("Hotel")
        vm.onCheckInChange("2027-01-14")
        vm.onCheckOutChange("2027-01-17")

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertEquals(1, repo.updates)
        assertEquals("2027-01-17", repo.checkOut)
        assertTrue(vm.state.value.saved)
    }

    @Test
    fun aNewStayTheServerKeptWholeIsNotSentTwice() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.created = Either.Right(
            Lodging(id = "l9", user = "u", name = "Hotel", checkIn = "2027-01-14", checkOut = "2027-01-17",
                createdAt = "", updatedAt = "")
        )
        val vm = viewModel(repo)
        vm.onNameChange("Hotel")
        vm.onCheckInChange("2027-01-14")
        vm.onCheckOutChange("2027-01-17")

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertEquals(0, repo.updates)
    }

    @Test
    fun aPriceTypedWithACommaIsSentWithAPoint() = runTest(dispatcher) {
        // The decimal pad of a Spanish iPhone only has the comma, and the server answers 400 to it.
        val repo = FakeRepo()
        val vm = viewModel(repo)
        vm.onNameChange("Hotel")
        vm.onPriceChange(" 85,50 ")

        vm.save("c1")
        testScheduler.advanceUntilIdle()

        assertEquals("85.50", repo.price)
    }
}

private fun emptyCollection(vararg stays: Lodging) = Collection(
    id = "c1", description = "", userId = "u", name = "QA_Col", isPublic = false, locations = emptyList(),
    createdAt = "", startDate = null, endDate = null, transportations = emptyList(), notes = emptyList(),
    updatedAt = "", checklists = emptyList(), isArchived = false, sharedWith = emptyList(), link = "",
    lodging = stays.toList()
)
