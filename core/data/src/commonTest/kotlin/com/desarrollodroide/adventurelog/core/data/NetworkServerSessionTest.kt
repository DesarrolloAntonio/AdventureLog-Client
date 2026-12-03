package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.UserDetailsDTO
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The one place a session's HTTP answers become the domain's: what each one turns into. */
class NetworkServerSessionTest {

    private class Network(var answer: () -> UserDetailsDTO) : AdventureLogNetworkStub() {
        var resumed: Pair<String, String?>? = null
        var cleared = false
        var ended = false
        val rejectionEvents = MutableSharedFlow<Unit>()

        override fun initializeFromSession(serverUrl: String, sessionToken: String?) {
            resumed = serverUrl to sessionToken
        }
        override suspend fun getUserDetails(): UserDetailsDTO = answer()
        override fun clearSession() { cleared = true }
        override fun endServerSession() { ended = true }
        override val sessionRejections: Flow<Unit> get() = rejectionEvents
    }

    private val profile = UserDetailsDTO(
        id = 1,
        username = "jdoe",
        firstName = "John",
        lastName = "Doe",
        email = "john@example.com",
        profilePic = null,
        isStaff = false,
        dateJoined = "2024-01-01T00:00:00Z",
        uuid = "user123",
        publicProfile = true,
        measurementSystem = "metric",
        disablePassword = false,
        hasPassword = true
    )

    private fun failingWith(error: Exception) = NetworkServerSession(Network { throw error })

    @Test
    fun `the profile comes back with the server it was asked of`() = runTest {
        val answer = NetworkServerSession(Network { profile }).currentUser("https://qa.test")

        assertIs<Either.Right<*>>(answer)
        val user = (answer as Either.Right).value
        assertEquals("John", user.firstName)
        assertEquals("https://qa.test", user.serverUrl)
    }

    @Test
    fun `a 401 or a 403 is the server turning the session away`() = runTest {
        assertEquals(Either.Left(ApiResponse.InvalidCredentials), failingWith(HttpException(401, "")).currentUser(""))
        assertEquals(Either.Left(ApiResponse.Forbidden), failingWith(HttpException(403, "")).currentUser(""))
    }

    @Test
    fun `any other failure is a server that could not be asked`() = runTest {
        assertEquals(Either.Left(ApiResponse.HttpError), failingWith(HttpException(500, "")).currentUser(""))
        assertEquals(Either.Left(ApiResponse.IOException), failingWith(IOException("offline")).currentUser(""))
    }

    @Test
    fun `resuming and ending reach the network client`() = runTest {
        val network = Network { profile }
        val session = NetworkServerSession(network)

        session.resume("https://qa.test", "token")
        session.endOnServer()
        session.forget()

        assertEquals("https://qa.test" to "token", network.resumed)
        assertTrue(network.ended)
        assertTrue(network.cleared)
    }

    @Test
    fun `the network's rejections are the session's`() = runTest {
        val network = Network { profile }
        val received = launch { NetworkServerSession(network).rejections.first() }
        testScheduler.runCurrent()

        network.rejectionEvents.emit(Unit)
        testScheduler.runCurrent()

        assertTrue(received.isCompleted)
    }
}
