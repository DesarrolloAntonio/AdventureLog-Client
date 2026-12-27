package com.desarrollodroide.adventurelog.core.data.paging

import com.desarrollodroide.adventurelog.core.network.ktor.HttpException

/** The most items the server serves in one page, whatever size is asked for. */
internal const val MAX_PAGE_SIZE = 1000

/**
 * Everything a paged list holds, read page by page (issue #65). A full page may have more behind
 * it; when it did not, the next page answers 404 "Invalid page.".
 */
internal suspend fun <T> readAllPages(readPage: suspend (page: Int, pageSize: Int) -> List<T>): List<T> {
    val all = mutableListOf<T>()
    var page = 1
    while (true) {
        val batch = try {
            readPage(page, MAX_PAGE_SIZE)
        } catch (e: HttpException) {
            if (page > 1 && e.code == 404) break else throw e
        }
        all += batch
        if (batch.size < MAX_PAGE_SIZE) break
        page++
    }
    return all
}
