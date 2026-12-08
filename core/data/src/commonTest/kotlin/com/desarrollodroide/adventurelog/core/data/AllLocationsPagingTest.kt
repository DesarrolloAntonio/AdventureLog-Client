package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.LocationDTO
import com.desarrollodroide.adventurelog.core.network.model.response.UserDetailsDTO
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The map asks for every place, and a server serves at most 1000 a page (issue #65: an account
 * with more saw only the first 1000). Past the last page it answers 404 "Invalid page.", which
 * is how the NAS answered page 2 of 23 places.
 */
class AllLocationsPagingTest {

    private class Server(private val total: Int) : AdventureLogNetworkStub() {
        val pagesAsked = mutableListOf<Int>()

        override suspend fun getAdventures(page: Int, pageSize: Int): List<LocationDTO> {
            pagesAsked += page
            val size = minOf(pageSize, 1000)
            val from = (page - 1) * size
            if (page > 1 && from >= total) throw HttpException(404, "Invalid page.")
            return (from until minOf(from + size, total)).map(::place)
        }

        private fun place(i: Int) = LocationDTO(
            id = "p$i", name = "Place $i", createdAt = "2026-12-08T00:00:00Z",
            updatedAt = "2026-12-08T00:00:00Z", user = UserDetailsDTO(uuid = "u1", username = "jdoe"),
        )
    }

    private fun ids(result: Any) = assertIs<Either.Right<List<*>>>(result).value.size

    @Test
    fun everyPlaceComesBackWhenThereAreMoreThanAPage() = runTest {
        val repository = AdventuresRepositoryImpl(Server(total = 2345))

        assertEquals(2345, ids(repository.getAllLocations()))
    }

    @Test
    fun aLastPageThatIsExactlyFullIsNotAnError() = runTest {
        val server = Server(total = 2000)

        val result = AdventuresRepositoryImpl(server).getAllLocations()

        assertEquals(2000, ids(result))
        assertEquals(listOf(1, 2, 3), server.pagesAsked)
    }

    @Test
    fun aShortFirstPageIsTheOnlyRequest() = runTest {
        val server = Server(total = 23)

        assertEquals(23, ids(AdventuresRepositoryImpl(server).getAllLocations()))
        assertEquals(listOf(1), server.pagesAsked)
    }
}
