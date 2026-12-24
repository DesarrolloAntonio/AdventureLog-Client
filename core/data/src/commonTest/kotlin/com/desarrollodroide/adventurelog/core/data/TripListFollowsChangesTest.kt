package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.network.model.response.CollectionDTO
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The trips list is paged, and it reads again only when the repository says something changed.
 * Duplicating a trip or joining one said nothing: the header counted it and no card showed it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TripListFollowsChangesTest {

    private class Server : AdventureLogNetworkStub() {
        override suspend fun duplicateCollection(collectionId: String) =
            CollectionDTO(id = "copy", name = "Copy of Peru")

        override suspend fun acceptCollectionInvite(collectionId: String) = Unit
        override suspend fun declineCollectionInvite(collectionId: String) = Unit
    }

    /** How many times the list was read, before and after [change]. */
    private fun TestScope.readsAround(change: suspend (CollectionsRepositoryImpl) -> Unit): Pair<Int, Int> {
        val repository = CollectionsRepositoryImpl(Server())
        var reads = 0
        backgroundScope.launch { repository.getCollectionsPagingData(null, null).collect { reads++ } }
        runCurrent()
        val before = reads
        backgroundScope.launch { change(repository) }
        runCurrent()
        return before to reads
    }

    @Test
    fun aDuplicatedTripMakesTheListReadAgain() = runTest {
        assertEquals(1 to 2, readsAround { it.duplicateCollection("peru") })
    }

    @Test
    fun aJoinedTripMakesTheListReadAgain() = runTest {
        assertEquals(1 to 2, readsAround { it.respondToInvite("peru", accept = true) })
    }

    @Test
    fun aDeclinedInvitationLeavesTheListAlone() = runTest {
        assertEquals(1 to 1, readsAround { it.respondToInvite("peru", accept = false) })
    }
}
