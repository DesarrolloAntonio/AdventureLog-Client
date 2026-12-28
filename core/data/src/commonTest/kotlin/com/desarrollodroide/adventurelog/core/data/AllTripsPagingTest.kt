package com.desarrollodroide.adventurelog.core.data

import app.cash.paging.PagingSourceLoadParamsRefresh
import app.cash.paging.PagingSourceLoadResultError
import app.cash.paging.PagingSourceLoadResultPage
import com.desarrollodroide.adventurelog.core.data.paging.CollectionsPagingSource
import com.desarrollodroide.adventurelog.core.model.UltraSlimCollection
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.UltraSlimCollectionDTO
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * The trips list searches and sorts what it has in memory, so it needs every trip, and a server
 * serves at most 1000 a page whatever is asked for: an account with more saw only the first 1000.
 */
class AllTripsPagingTest {

    private class Server(private val total: Int, private val failsOnPage: Int? = null) : AdventureLogNetworkStub() {
        val pagesAsked = mutableListOf<Int>()

        override suspend fun getCollections(page: Int, pageSize: Int): List<UltraSlimCollectionDTO> {
            pagesAsked += page
            if (page == failsOnPage) throw HttpException(500, "Server error")
            val size = minOf(pageSize, 1000)
            val from = (page - 1) * size
            if (page > 1 && from >= total) throw HttpException(404, "Invalid page.")
            return (from until minOf(from + size, total)).map(::trip)
        }

        // The names run against the server's order, so the last trip served is the first by name.
        private fun trip(i: Int) = UltraSlimCollectionDTO(
            id = "t$i", name = "Trip ${(99_999 - i)}", createdAt = "2026-12-27T00:00:00Z", updatedAt = "2026-12-27T00:00:00Z",
        )
    }

    private suspend fun load(server: Server) =
        CollectionsPagingSource(server, sortField = "NAME", sortDirection = "ASCENDING")
            .load(PagingSourceLoadParamsRefresh(key = null, loadSize = 1000, placeholdersEnabled = false))

    private suspend fun list(server: Server) =
        assertIs<PagingSourceLoadResultPage<Int, UltraSlimCollection>>(load(server))

    @Test
    fun everyTripIsListedOnceAndInOrder() = runTest {
        val list = list(Server(total = 2345))

        assertEquals((2344 downTo 0).map { "t$it" }, list.data.map { it.id })
        assertNull(list.nextKey)
    }

    @Test
    fun aLastPageThatIsExactlyFullIsNotAnError() = runTest {
        val server = Server(total = 1000)

        assertEquals(1000, list(server).data.size)
        assertEquals(listOf(1, 2), server.pagesAsked)
    }

    @Test
    fun fewTripsAreASingleRequest() = runTest {
        val server = Server(total = 12)

        assertEquals(12, list(server).data.size)
        assertEquals(listOf(1), server.pagesAsked)
    }

    @Test
    fun aPageThatFailsIsAnErrorAndNotAShorterList() = runTest {
        assertIs<PagingSourceLoadResultError<Int, UltraSlimCollection>>(load(Server(total = 2345, failsOnPage = 2)))
    }
}
