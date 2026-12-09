package com.desarrollodroide.adventurelog.core.data

import app.cash.paging.PagingConfig
import app.cash.paging.PagingSourceLoadParamsRefresh
import app.cash.paging.PagingState
import app.cash.paging.PagingSourceLoadResultPage
import com.desarrollodroide.adventurelog.core.data.paging.AdventuresPagingSourceFiltered
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.CategoryDTO
import com.desarrollodroide.adventurelog.core.network.model.response.LocationDTO
import com.desarrollodroide.adventurelog.core.network.model.response.UserDetailsDTO
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * The Places list's filtered pages.
 *
 * The server cannot filter by tag, so the pages it sends are sifted here. A page can then come
 * back with nothing in it, and an empty page has no rows to ask for the next one: the source has
 * to keep reading until it finds a match or runs out. Search has the opposite gap: its endpoint
 * ignores every filter, so those are applied to its hits here too.
 */
class FilteredPagesTest {

    private class Server(
        private val total: Int,
        private val tagged: Map<Int, List<String>> = emptyMap(),
        private val visited: Set<Int> = emptySet(),
        private val hiking: Set<Int> = emptySet(),
    ) : AdventureLogNetworkStub() {
        val pagesAsked = mutableListOf<Int>()
        val sizesAsked = mutableListOf<Int>()

        override suspend fun getAdventuresFiltered(
            page: Int, pageSize: Int, categoryIds: List<String>?, sortBy: String?, sortOrder: String?,
            isVisited: Boolean?, searchQuery: String?, includeCollections: Boolean,
        ): List<LocationDTO> {
            pagesAsked += page
            sizesAsked += pageSize
            val size = minOf(pageSize, 1000)
            val from = (page - 1) * size
            // A search answers every hit whatever the filters, as /api/search/ does.
            val matching = (0 until total).filter { searchQuery != null || isVisited == null || (it in visited) == isVisited }
            if (page > 1 && from >= matching.size) throw HttpException(404, "Invalid page.")
            return matching.drop(from).take(size).map(::place)
        }

        private fun place(i: Int) = LocationDTO(
            id = "p$i", name = "Place $i", createdAt = "2026-12-09T00:00:00Z", updatedAt = "2026-12-09T00:00:00Z",
            user = UserDetailsDTO(uuid = "u1", username = "jdoe"),
            tags = tagged[i] ?: emptyList(),
            isVisited = i in visited,
            category = if (i in hiking) CategoryDTO(id = "c1", name = "hiking", displayName = "Hiking", icon = "🥾") else null,
        )
    }

    private fun source(server: Server, tags: List<String>? = null, search: String? = null, visited: Boolean? = null,
                       categories: List<String>? = null) =
        AdventuresPagingSourceFiltered(
            networkDataSource = server, pageSize = 30, categoryNames = categories, isVisited = visited,
            searchQuery = search, includeCollections = true, tags = tags,
        )

    private suspend fun AdventuresPagingSourceFiltered.page(key: Int? = null) =
        assertIs<PagingSourceLoadResultPage<Int, Location>>(
            load(PagingSourceLoadParamsRefresh(key = key, loadSize = 30, placeholdersEnabled = false))
        )

    @Test
    fun onlyPlacesCarryingAChosenTagAreKept() = runTest {
        val server = Server(total = 2500, tagged = mapOf(5 to listOf("waterfalls"), 7 to listOf("coast"), 1800 to listOf("waterfalls")))
        val waterfalls = source(server, tags = listOf("waterfalls"))

        val first = waterfalls.page()
        assertEquals(listOf("p5"), first.data.map { it.id })
        assertEquals(2, first.nextKey)

        val second = waterfalls.page(key = first.nextKey)
        assertEquals(listOf("p1800"), second.data.map { it.id })
    }

    @Test
    fun aPageWithoutAMatchDoesNotEndTheList() = runTest {
        val server = Server(total = 2500, tagged = mapOf(1800 to listOf("waterfalls")))

        val first = source(server, tags = listOf("waterfalls")).page()

        assertEquals(listOf("p1800"), first.data.map { it.id })
        assertEquals(listOf(1, 2), server.pagesAsked)
    }

    @Test
    fun tagsAreReadFromTheServersLargestPages() = runTest {
        val server = Server(total = 40, tagged = mapOf(35 to listOf("coast")))

        val first = source(server, tags = listOf("coast")).page()

        assertEquals(listOf("p35"), first.data.map { it.id })
        assertEquals(listOf(1000), server.sizesAsked)
        assertNull(first.nextKey)
    }

    @Test
    fun noMatchAnywhereIsAnEmptyListAndNotAnError() = runTest {
        val server = Server(total = 2000)

        val first = source(server, tags = listOf("waterfalls")).page()

        assertEquals(emptyList(), first.data)
        assertNull(first.nextKey)
        // Page 3 does not exist: the server says 404 "Invalid page." past the end.
        assertEquals(listOf(1, 2, 3), server.pagesAsked)
    }

    @Test
    fun aSearchKeepsTheFiltersItsEndpointIgnores() = runTest {
        val server = Server(total = 6, visited = setOf(0, 1, 2), hiking = setOf(1, 3, 4), tagged = mapOf(4 to listOf("coast")))

        assertEquals(listOf("p3", "p4", "p5"), source(server, search = "place", visited = false).page().data.map { it.id })
        assertEquals(listOf("p1", "p3", "p4"), source(server, search = "place", categories = listOf("hiking")).page().data.map { it.id })
        assertEquals(listOf("p4"), source(server, search = "place", tags = listOf("coast")).page().data.map { it.id })
    }

    @Test
    fun aSearchIsStillReadInSmallPages() = runTest {
        // Every search hit costs a request of its own, so a tag does not turn a page into 1000.
        val server = Server(total = 6, tagged = mapOf(4 to listOf("coast")))

        source(server, search = "place", tags = listOf("coast")).page()

        assertEquals(listOf(30), server.sizesAsked)
    }

    @Test
    fun withoutTagsTheServersFilteredPageComesBackWhole() = runTest {
        val server = Server(total = 50, visited = setOf(1, 2))

        val first = source(server, visited = true).page()

        assertEquals(listOf("p1", "p2"), first.data.map { it.id })
        assertEquals(listOf(30), server.sizesAsked)
    }

    @Test
    fun aRefreshStartsOverAndNeverRepeatsAPlace() = runTest {
        // The first match is on server page 2. Refreshing at "page 2 minus one" used to read page 1,
        // find nothing, carry on into page 2 and show the same places twice.
        val server = Server(total = 2500, tagged = mapOf(1800 to listOf("waterfalls")))
        val source = source(server, tags = listOf("waterfalls"))

        val first = source.page()
        val state = PagingState(listOf(first), anchorPosition = 0, config = PagingConfig(pageSize = 30), leadingPlaceholderCount = 0)

        assertNull(first.prevKey)
        assertNull(source.getRefreshKey(state))
        assertNull(source.page(key = first.nextKey).prevKey)
    }
}

