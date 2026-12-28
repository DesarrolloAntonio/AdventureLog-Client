package com.desarrollodroide.adventurelog.core.data.paging

import app.cash.paging.PagingSource
import app.cash.paging.PagingSourceLoadParams
import app.cash.paging.PagingSourceLoadResult
import app.cash.paging.PagingSourceLoadResultError
import app.cash.paging.PagingSourceLoadResultPage
import app.cash.paging.PagingState
import co.touchlab.kermit.Logger
import com.desarrollodroide.adventurelog.core.model.UltraSlimCollection
import com.desarrollodroide.adventurelog.core.network.datasource.AdventureLogNetwork
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel

/**
 * Every trip in a single page. The server has no search for trips and the list is searched and
 * sorted in memory, so it needs all of them from the start.
 */
class CollectionsPagingSource(
    private val networkDataSource: AdventureLogNetwork,
    private val sortField: String? = null,
    private val sortDirection: String? = null
) : PagingSource<Int, UltraSlimCollection>() {

    private val logger = Logger.withTag("CollectionsPagingSource")

    override suspend fun load(
        params: PagingSourceLoadParams<Int>
    ): PagingSourceLoadResult<Int, UltraSlimCollection> {
        return try {
            val collections = readAllPages { page, pageSize -> networkDataSource.getCollections(page, pageSize) }
                .map { it.toDomainModel() }
            logger.d { "Loaded ${collections.size} collections, sorted by $sortField $sortDirection" }

            PagingSourceLoadResultPage(
                data = sortCollections(collections, sortField, sortDirection),
                prevKey = null,
                nextKey = null
            ) as PagingSourceLoadResult<Int, UltraSlimCollection>
        } catch (e: Exception) {
            logger.e(e) { "Error loading collections: ${e.message}" }
            PagingSourceLoadResultError<Int, UltraSlimCollection>(e) as PagingSourceLoadResult<Int, UltraSlimCollection>
        }
    }

    private fun sortCollections(
        collections: List<UltraSlimCollection>,
        sortField: String?,
        sortDirection: String?
    ): List<UltraSlimCollection> {
        val sorted = when (sortField) {
            "NAME" -> {
                collections.sortedBy { it.name.lowercase() }
            }
            "START_DATE" -> {
                collections.sortedBy { collection ->
                    // Simple string comparison for dates in ISO format (YYYY-MM-DD)
                    // Null dates go to the end
                    collection.startDate ?: "9999-12-31"
                }
            }
            "UPDATED_AT" -> {
                collections.sortedBy { it.updatedAt }
            }
            else -> {
                // Default: sort by updated date descending
                collections.sortedByDescending { it.updatedAt }
            }
        }

        return if (sortDirection == "ASCENDING") {
            sorted
        } else {
            sorted.reversed()
        }
    }

    override fun getRefreshKey(state: PagingState<Int, UltraSlimCollection>): Int? = null
}
