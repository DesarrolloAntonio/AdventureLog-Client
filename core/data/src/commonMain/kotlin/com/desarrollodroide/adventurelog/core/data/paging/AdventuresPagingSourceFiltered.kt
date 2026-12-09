package com.desarrollodroide.adventurelog.core.data.paging

import app.cash.paging.PagingSource
import app.cash.paging.PagingState
import co.touchlab.kermit.Logger
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.network.datasource.AdventureLogNetwork
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel

/** The most places the server serves in one page. */
private const val MAX_PAGE_SIZE = 1000

/**
 * PagingSource that uses the filtered endpoint for server-side filtering, and sifts what the
 * server cannot filter: tags always, and everything else for a search.
 */
class AdventuresPagingSourceFiltered(
    private val networkDataSource: AdventureLogNetwork,
    private val pageSize: Int = 30,
    private val categoryNames: List<String>? = null,
    private val sortBy: String? = null,
    private val sortOrder: String? = null,
    private val isVisited: Boolean? = null,
    private val searchQuery: String? = null,
    private val includeCollections: Boolean = false,
    private val tags: List<String>? = null,
    private val onLocationsLoaded: (List<Location>) -> Unit = {}
) : PagingSource<Int, Location>() {
    
    private val logger = Logger.withTag("AdventuresPagingSourceFiltered")
    
    /**
     * A refresh starts over from the first page. A sifted page does not know which server page its
     * places came from (it may have read past several empty ones), so going back one page from
     * there read the same places again and showed them twice.
     */
    override fun getRefreshKey(state: PagingState<Int, Location>): Int? = null
    
    private val searching = !searchQuery.isNullOrBlank()

    /**
     * The server cannot filter by tag, so with tags chosen its pages are sifted here, and read at
     * its largest size: a tag few places carry would otherwise take a request per 30 places.
     * A search stays in small pages, since each of its hits costs a request of its own.
     */
    private val requestSize = if (!tags.isNullOrEmpty() && !searching) MAX_PAGE_SIZE else pageSize

    /**
     * Whether a place belongs in the list. The search endpoint ignores every filter, so for a
     * search the visit state, categories and collections are checked here too; the list endpoint
     * has applied those already.
     */
    private fun wanted(location: Location): Boolean {
        val tagged = tags.isNullOrEmpty() || location.tags.any { it in tags }
        if (!searching) return tagged
        return tagged &&
            (isVisited == null || location.isVisited == isVisited) &&
            (categoryNames.isNullOrEmpty() || location.category?.name in categoryNames) &&
            (includeCollections || location.collections.isEmpty())
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Location> {
        val firstPage = params.key ?: 1
        logger.d {
            "Loading filtered page $firstPage with filters: " +
            "categories=$categoryNames, sortBy=$sortBy, sortOrder=$sortOrder, " +
            "isVisited=$isVisited, search=$searchQuery, tags=$tags"
        }
        return try {
            loadMatching(firstPage)
        } catch (e: Exception) {
            logger.e(e) { "Error loading filtered adventures from page $firstPage: ${e.message}" }
            LoadResult.Error(e)
        }
    }

    /**
     * A sifted page can come back empty, and an empty page has no rows to ask for the next one:
     * this keeps reading until something matches or the server runs out.
     */
    private suspend fun loadMatching(firstPage: Int): LoadResult<Int, Location> {
        var page = firstPage
        while (true) {
            val batch = try {
                networkDataSource.getAdventuresFiltered(
                    page = page,
                    pageSize = requestSize,
                    categoryIds = categoryNames, // API expects names in the types parameter
                    sortBy = sortBy,
                    sortOrder = sortOrder,
                    isVisited = isVisited,
                    searchQuery = searchQuery,
                    includeCollections = includeCollections
                )
            } catch (e: HttpException) {
                // 0.14 answers a page past the end with 404 "Invalid page.".
                if (page > 1 && e.code == 404) emptyList() else throw e
            }
            // Whether the list goes on is the server's page, not what is left of it.
            val last = batch.size < requestSize
            val kept = batch.map { it.toDomainModel() }.filter(::wanted)
            onLocationsLoaded(kept)
            logger.d { "Kept ${kept.size} of ${batch.size} filtered places from page $page" }
            if (kept.isNotEmpty() || last) {
                return LoadResult.Page(
                    data = kept,
                    // The list only grows downwards; see getRefreshKey.
                    prevKey = null,
                    nextKey = if (last) null else page + 1
                )
            }
            page++
        }
    }
}
