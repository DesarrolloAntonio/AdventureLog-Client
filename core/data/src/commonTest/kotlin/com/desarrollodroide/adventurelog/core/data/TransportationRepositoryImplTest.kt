package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class TransportationRepositoryImplTest {

    /** The screens show this text, and it was the network library's, with the server's address in it. */
    @Test
    fun `no connection is said in the app's own words`() = runTest {
        val repository = TransportationRepositoryImpl(object : AdventureLogNetworkStub() {
            override suspend fun getTransportation(transportationId: String) = throw IOException("Unable to resolve host \"qa.test\"")
            override suspend fun deleteTransportation(transportationId: String) = throw IOException("Unable to resolve host \"qa.test\"")
        })

        val expected = Either.Left("Can't reach the server. Check your connection.")
        assertEquals<Either<String, *>>(expected, repository.getTransportation("t1"))
        assertEquals<Either<String, *>>(expected, repository.deleteTransportation("t1"))
    }
}
