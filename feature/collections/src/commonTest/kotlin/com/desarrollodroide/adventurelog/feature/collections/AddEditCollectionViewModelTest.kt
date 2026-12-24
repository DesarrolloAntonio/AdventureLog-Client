package com.desarrollodroide.adventurelog.feature.collections

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.CollectionUpdateFailure
import com.desarrollodroide.adventurelog.core.domain.usecase.CreateCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionDetailUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.UpdateCollectionUseCase
import com.desarrollodroide.adventurelog.core.model.Collection
import com.desarrollodroide.adventurelog.core.testing.CollectionsRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.testCollection
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.data.CollectionFormData
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.AddEditCollectionViewModel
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

/** The collection form's save. */
class AddEditCollectionViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private class Repo : CollectionsRepositoryStub() {
        val answer = CompletableDeferred<Either<ApiResponse, Collection>>()
        var sentLink: String? = "never sent"
        var reading = CompletableDeferred<Either<ApiResponse, Collection>>()

        override suspend fun createCollection(
            name: String, description: String, isPublic: Boolean, startDate: String?, endDate: String?, link: String?
        ): Either<ApiResponse, Collection> {
            sentLink = link
            return answer.await()
        }

        override suspend fun getCollection(collectionId: String): Either<ApiResponse, Collection> = reading.await()

        val updated = mutableListOf<String>()
        var refusal: CollectionUpdateFailure = CollectionUpdateFailure.Other(ApiResponse.HttpError)
        override suspend fun updateCollection(
            collectionId: String, name: String, description: String, isPublic: Boolean, startDate: String?, endDate: String?, link: String?
        ): Either<CollectionUpdateFailure, Collection> {
            updated += name
            return Either.Left(refusal)
        }
    }

    private fun viewModel(repo: Repo, id: String? = null) = AddEditCollectionViewModel(
        collectionId = id,
        createCollectionUseCase = CreateCollectionUseCase(repo),
        getCollectionDetailUseCase = GetCollectionDetailUseCase(repo),
        updateCollectionUseCase = UpdateCollectionUseCase(repo)
    )

    @Test
    fun aSaveInFlightOrRefusedNeverTakesTheFormAway() = runTest(dispatcher) {
        // The route swaps the form for a spinner while isLoading, and rebuilt it empty afterwards:
        // offline, the name typed was gone.
        val repo = Repo()
        val vm = viewModel(repo)

        vm.saveCollection(CollectionFormData(name = "Peru"))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSaving)
        assertFalse(vm.uiState.value.isLoading)

        repo.answer.complete(Either.Left(ApiResponse.IOException))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.isSaving)
        assertEquals("Can't reach the server. Check your connection.", vm.uiState.value.errorMessage)
    }

    @Test
    fun readingACollectionToEditStillShowsTheSpinner() = runTest(dispatcher) {
        val vm = viewModel(Repo(), id = "c1")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isLoading)
    }

    @Test
    fun aLinkTypedWhileCreatingIsSent() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(repo)

        vm.saveCollection(CollectionFormData(name = "Peru", link = "https://example.org/peru"))
        advanceUntilIdle()

        assertEquals("https://example.org/peru", repo.sentLink)
    }

    @Test
    fun aCollectionThatCouldNotBeReadIsNeverSavedOver() = runTest(dispatcher) {
        // The form came up empty, and saving it renamed the trip, dropped its description and made
        // it private.
        val repo = Repo()
        val vm = viewModel(repo, id = "c1")
        repo.reading.complete(Either.Left(ApiResponse.IOException))
        advanceUntilIdle()

        vm.saveCollection(CollectionFormData(name = "Typed into an empty form"))
        advanceUntilIdle()

        assertEquals(emptyList(), repo.updated)
    }

    @Test
    fun aCollectionThatCouldNotBeReadCanBeReadAgain() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(repo, id = "c1")
        repo.reading.complete(Either.Left(ApiResponse.IOException))
        advanceUntilIdle()
        assertEquals("Can't reach the server. Check your connection.", vm.uiState.value.loadError)
        assertNull(vm.uiState.value.initialData)

        repo.reading = CompletableDeferred(Either.Right(testCollection("Peru", id = "c1")))
        vm.retryLoad()
        advanceUntilIdle()
        assertNull(vm.uiState.value.loadError)
        assertEquals("Peru", vm.uiState.value.initialData?.name)

        vm.saveCollection(CollectionFormData(name = "Peru 2027"))
        advanceUntilIdle()
        assertEquals(listOf("Peru 2027"), repo.updated)
    }

    @Test
    fun aTripsDatesAreClearedTogether() = runTest(dispatcher) {
        // A trip has both or neither: the server refuses one alone, and only said it had failed.
        val repo = Repo()
        val vm = viewModel(repo, id = "c1")
        repo.reading.complete(Either.Right(testCollection("Peru", id = "c1", startDate = "2027-05-01", endDate = "2027-05-03")))
        advanceUntilIdle()

        vm.saveCollection(CollectionFormData(name = "Peru", startDate = "2027-05-01", endDate = ""))
        advanceUntilIdle()
        assertEquals(emptyList(), repo.updated)
        assertEquals("Keep both dates, or clear both.", vm.uiState.value.errorMessage)

        // Dismissed, it is news again: the second Save said nothing on iOS.
        vm.clearError()
        assertNull(vm.uiState.value.errorMessage)

        vm.saveCollection(CollectionFormData(name = "Peru"))
        advanceUntilIdle()
        assertEquals(listOf("Peru"), repo.updated)
    }

    @Test
    fun daysWithPlansThatWouldBeCutAreExplained() = runTest(dispatcher) {
        val repo = Repo().apply { refusal = CollectionUpdateFailure.PlannedDays }
        val vm = viewModel(repo, id = "c1")
        repo.reading.complete(Either.Right(testCollection("Peru", id = "c1", startDate = "2027-05-01", endDate = "2027-05-05")))
        advanceUntilIdle()

        vm.saveCollection(CollectionFormData(name = "Peru", startDate = "2027-05-01", endDate = "2027-05-03"))
        advanceUntilIdle()

        assertEquals("The days you're taking off still have plans. Move or remove those first.", vm.uiState.value.errorMessage)
    }
}
