package com.desarrollodroide.adventurelog.feature.collections

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.ArchiveCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.DeleteCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.DuplicateCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.ExportCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetAllCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetArchivedCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionInvitesUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionsPagingUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetSharedCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.ObserveCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.RespondToCollectionInviteUseCase
import com.desarrollodroide.adventurelog.core.model.CollectionInvite
import com.desarrollodroide.adventurelog.core.model.UltraSlimCollection
import com.desarrollodroide.adventurelog.core.testing.CollectionsRepositoryStub
import com.desarrollodroide.adventurelog.core.testing.SharingRepositoryStub
import com.desarrollodroide.adventurelog.feature.collections.model.CollectionsTab
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.CollectionsViewModel
import com.desarrollodroide.adventurelog.feature.ui.util.PlatformFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Archived is a whole list held by the screen, not the paged one, so nothing told it when one of
 * its trips was deleted: the card stayed there and opened a trip that no longer existed.
 */
class DeletedTripLeavesItsListTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private class Repo : CollectionsRepositoryStub() {
        var refuses = false
        override suspend fun getInvites(): Either<ApiResponse, List<CollectionInvite>> = Either.Right(emptyList())
        override suspend fun getArchivedCollections(): Either<ApiResponse, List<UltraSlimCollection>> =
            Either.Right(listOf(trip, trip.copy(id = "c2", name = "Chile")))
        override suspend fun deleteCollection(collectionId: String): Either<ApiResponse, Unit> =
            if (refuses) Either.Left(ApiResponse.HttpError) else Either.Right(Unit)
        override suspend fun getAllCollections(forceRefresh: Boolean): Either<ApiResponse, List<UltraSlimCollection>> =
            Either.Right(emptyList())
    }

    private object NoFiles : PlatformFiles {
        override suspend fun open(bytes: ByteArray, fileName: String) = throw AssertionError("unused")
        override suspend fun share(bytes: ByteArray, fileName: String) = throw AssertionError("unused")
        override suspend fun placeFor(fileName: String) = throw AssertionError("unused")
        override suspend fun shareFile(path: String) = throw AssertionError("unused")
        override suspend fun delete() = Unit
    }

    private fun viewModel(repo: Repo) = CollectionsViewModel(
        getCollectionsPagingUseCase = GetCollectionsPagingUseCase(repo),
        getAllCollectionsUseCase = GetAllCollectionsUseCase(repo),
        deleteCollectionUseCase = DeleteCollectionUseCase(repo),
        observeCollectionsUseCase = ObserveCollectionsUseCase(repo),
        duplicateCollectionUseCase = DuplicateCollectionUseCase(repo),
        archiveCollectionUseCase = ArchiveCollectionUseCase(repo),
        exportCollectionUseCase = ExportCollectionUseCase(repo),
        platformFiles = NoFiles,
        getArchivedCollectionsUseCase = GetArchivedCollectionsUseCase(repo),
        getSharedCollectionsUseCase = GetSharedCollectionsUseCase(repo),
        getCollectionInvitesUseCase = GetCollectionInvitesUseCase(repo),
        respondToCollectionInviteUseCase = RespondToCollectionInviteUseCase(repo),
        sharingRepository = object : SharingRepositoryStub() {}
    )

    private fun archivedAfterDeleting(refuses: Boolean): List<String> {
        val repo = Repo().apply { this.refuses = refuses }
        val vm = viewModel(repo)
        vm.onTabSelected(CollectionsTab.ARCHIVED)
        dispatcher.scheduler.advanceUntilIdle()
        vm.deleteCollection("c1")
        dispatcher.scheduler.advanceUntilIdle()
        return vm.tabContent.value.collections.map { it.name }
    }

    @Test
    fun aTripDeletedFromArchivedLeavesTheList() = runTest(dispatcher) {
        assertEquals(listOf("Chile"), archivedAfterDeleting(refuses = false))
    }

    @Test
    fun aTripTheServerWouldNotDeleteStays() = runTest(dispatcher) {
        assertEquals(listOf("Peru", "Chile"), archivedAfterDeleting(refuses = true))
    }

    private companion object {
        val trip = UltraSlimCollection(
            id = "c1", name = "Peru", description = "", isPublic = false, isArchived = false,
            createdAt = "", updatedAt = "", startDate = null, endDate = null, adventureCount = 0,
            featuredImage = null, link = null
        )
    }
}
