package com.desarrollodroide.adventurelog.feature.collections

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.CreateTransportationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GenerateDescriptionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionDetailUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetTransportationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SearchLocationsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.UpdateTransportationUseCase
import com.desarrollodroide.adventurelog.core.model.Transportation
import com.desarrollodroide.adventurelog.core.testing.CollectionsRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.GeocodeRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.LocationsRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.TransportationRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.testTransportation
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.data.TransportationFormData
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.AddEditTransportationViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaveTransportationTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun before() = Dispatchers.setMain(dispatcher)
    @AfterTest fun after() = Dispatchers.resetMain()

    private class Repo : TransportationRepositoryStub() {
        var created = 0
        var read: Either<String, Transportation> = Either.Left("Can't reach the server.")
        override suspend fun getTransportation(transportationId: String): Either<String, Transportation> = read
        var answer = CompletableDeferred<Either<String, Transportation>>()
        override suspend fun createTransportation(
            name: String, type: String, description: String, rating: Double, link: String, fromLocation: String,
            toLocation: String, departureDate: String, arrivalDate: String, departureTimezone: String,
            arrivalTimezone: String, flightNumber: String, distance: String, originLatitude: String?,
            originLongitude: String?, destinationLatitude: String?, destinationLongitude: String?, isPublic: Boolean,
            images: List<String>, attachments: List<String>, collectionId: String?
        ): Either<String, Transportation> {
            created++
            return answer.await()
        }
    }

    private fun viewModel(repo: Repo, transportationId: String? = null) = AddEditTransportationViewModel(
        createTransportationUseCase = CreateTransportationUseCase(repo),
        updateTransportationUseCase = UpdateTransportationUseCase(repo),
        getTransportationUseCase = GetTransportationUseCase(repo),
        generateDescriptionUseCase = GenerateDescriptionUseCase(object : LocationsRepositoryStub() {}),
        searchLocationsUseCase = SearchLocationsUseCase(object : GeocodeRepositoryStub() {}),
        getCollectionDetailUseCase = GetCollectionDetailUseCase(object : CollectionsRepositoryStub() {}),
        transportationId = transportationId
    )

    /** With no connection the form was a spinner for good, and the reason a message that went by. */
    @Test
    fun `a transport that cannot be read says so until it can`() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(repo, transportationId = "t1")
        advanceUntilIdle()
        assertEquals("Can't reach the server.", vm.uiState.value.loadError)

        repo.read = Either.Right(testTransportation("QA_Transport"))
        vm.retryLoad()
        assertNull(vm.uiState.value.loadError)
        advanceUntilIdle()

        assertEquals("QA_Transport", vm.uiState.value.existingTransportation?.name)
    }

    private val form = TransportationFormData(name = "QA_Transport")

    @Test
    fun `a second tap on Create does not make a second transport`() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(repo)

        vm.saveTransportation(form)
        vm.saveTransportation(form)
        advanceUntilIdle()   // on its way
        assertTrue(vm.uiState.value.isSaving)
        vm.saveTransportation(form)
        repo.answer.complete(Either.Right(testTransportation("QA_Transport")))
        advanceUntilIdle()   // saved, the form is closing
        vm.saveTransportation(form)
        advanceUntilIdle()

        assertEquals(1, repo.created)
    }

    @Test
    fun `a refused transport can be sent again`() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(repo)
        repo.answer.complete(Either.Left("Can't reach the server."))
        vm.saveTransportation(form)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSaving)

        repo.answer = CompletableDeferred(Either.Right(testTransportation("QA_Transport")))
        vm.saveTransportation(form)
        advanceUntilIdle()

        assertEquals(2, repo.created)
        assertTrue(vm.uiState.value.isSaved)
    }

    @Test
    fun `a transport with no arrival opens with none`() {
        // It opened with the departure's day, and the next save stored it.
        val opened = TransportationFormData.fromTransportation(
            testTransportation("QA_Transport").copy(date = "2026-10-05T00:00:00Z", endDate = null)
        )

        assertEquals("", opened.arrivalDate)
    }
}
