package com.desarrollodroide.adventurelog.feature.collections

import androidx.lifecycle.SavedStateHandle
import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionDetailUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionItemUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SaveChecklistUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SaveLodgingUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SaveNoteUseCase
import com.desarrollodroide.adventurelog.core.model.Collection
import com.desarrollodroide.adventurelog.core.testing.CollectionsRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.testCollection
import com.desarrollodroide.adventurelog.core.testing.testLodging
import com.desarrollodroide.adventurelog.core.testing.testNote
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.AddEditChecklistViewModel
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.AddEditLodgingViewModel
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.AddEditNoteViewModel
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.ChecklistLine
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
import kotlin.test.assertTrue

/**
 * What was typed is still there after the system closes the app in the background.
 *
 * Android gives a new view model the saved state of the one it closed, so a second view model on
 * the same handle is that return.
 */
class TypedFormsSurviveTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun before() = Dispatchers.setMain(dispatcher)
    @AfterTest fun after() = Dispatchers.resetMain()

    private class Repo : CollectionsRepositoryStub() {
        var collection: Either<ApiResponse, Collection> = Either.Right(testCollection("QA_Trip"))
        override suspend fun getCollection(collectionId: String) = collection
    }

    private val repo = Repo()
    private val handle = SavedStateHandle()
    private val items = GetCollectionItemUseCase(GetCollectionDetailUseCase(repo))

    private fun note() = AddEditNoteViewModel(SaveNoteUseCase(repo), items, handle)
    private fun checklist() = AddEditChecklistViewModel(SaveChecklistUseCase(repo), items, handle)
    private fun lodging() = AddEditLodgingViewModel(SaveLodgingUseCase(repo), items, handle)

    private fun serverNote(content: String) {
        repo.collection = Either.Right(testCollection("QA_Trip").copy(notes = listOf(testNote("Tickets", id = "n1").copy(content = content))))
    }

    @Test
    fun aNewNoteComesBackAsItWasTyped() {
        note().apply {
            onNameChange("Tickets")
            onContentChange("Gate 4, \"platform\" 2\nSeat 12")
            onDateChange("2027-05-01")
            onPublicChange(true)
        }

        val back = note()
        val form = back.state.value
        assertEquals(listOf("Tickets", "Gate 4, \"platform\" 2\nSeat 12", "2027-05-01"), listOf(form.name, form.content, form.date))
        assertTrue(form.isPublic)
        assertTrue(back.hasChanges(), "leaving would lose it, so it has to ask")
    }

    @Test
    fun aNewListKeepsItsLinesAndTheOneHalfTyped() {
        checklist().apply {
            onNameChange("Packing")
            onDraftChange("Passport"); addLine()
            onDraftChange("Charger"); addLine()
            toggleLine(1)
            onDraftChange("Sun cr")
        }

        val form = checklist().state.value
        assertEquals("Packing", form.name)
        assertEquals(listOf(ChecklistLine("Passport", false), ChecklistLine("Charger", true)), form.lines)
        assertEquals("Sun cr", form.draft)
    }

    @Test
    fun aNewStayComesBackAsItWasTyped() {
        lodging().apply {
            onNameChange("Casa"); onTypeChange("bnb"); onCheckInChange("2027-05-01T15:00"); onPriceChange("85,50")
        }

        val form = lodging().state.value
        assertEquals(listOf("Casa", "bnb", "2027-05-01T15:00", "85,50"), listOf(form.name, form.type, form.checkIn, form.price))
    }

    /** The note is read again on the way back, and what was typed goes over it. */
    @Test
    fun anEditedNoteComesBackWithItsChanges() = runTest(dispatcher) {
        serverNote("Gate 4")
        note().apply { load("c1", "n1"); advanceUntilIdle(); onContentChange("Gate 7") }

        val back = note().apply { load("c1", "n1") }
        assertTrue(back.state.value.isLoading, "no form until the note is in hand")
        advanceUntilIdle()

        assertEquals("Gate 7", back.state.value.content)
        assertEquals("Tickets", back.state.value.name)
        assertFalse(back.state.value.isLoading)
        assertTrue(back.hasChanges())
    }

    @Test
    fun anEditSurvivesAFirstReadThatFails() = runTest(dispatcher) {
        serverNote("Gate 4")
        note().apply { load("c1", "n1"); advanceUntilIdle(); onContentChange("Gate 7") }

        val server = repo.collection
        repo.collection = Either.Left(ApiResponse.IOException)
        val back = note().apply { load("c1", "n1") }
        advanceUntilIdle()
        assertEquals("", back.state.value.content)

        repo.collection = server
        back.retryLoad("c1")
        advanceUntilIdle()
        assertEquals("Gate 7", back.state.value.content)
    }

    /** Only what was typed is kept: a copy of the server's would hide what changed there since. */
    @Test
    fun aNoteOnlyLookedAtComesBackAsTheServerHasIt() = runTest(dispatcher) {
        serverNote("Gate 4")
        note().apply { load("c1", "n1"); advanceUntilIdle() }

        serverNote("Gate 9")
        val back = note().apply { load("c1", "n1") }
        advanceUntilIdle()

        assertEquals("Gate 9", back.state.value.content)
        assertFalse(back.hasChanges())
    }

    @Test
    fun anEditedStayKeepsItsChangesAndItsZone() = runTest(dispatcher) {
        repo.collection = Either.Right(testCollection("QA_Trip").copy(lodging = listOf(testLodging("Casa", id = "l1").copy(priceCurrency = "JPY"))))
        lodging().apply { load("c1", "l1"); advanceUntilIdle(); onPriceChange("90") }

        val back = lodging().apply { load("c1", "l1") }
        advanceUntilIdle()

        assertEquals("90", back.state.value.price)
        assertEquals("JPY", back.state.value.priceCurrency)
        assertTrue(back.hasChanges())
    }
}
