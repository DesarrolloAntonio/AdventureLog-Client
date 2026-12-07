package com.desarrollodroide.adventurelog.core.domain

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.UserRepository
import com.desarrollodroide.adventurelog.core.domain.usecase.InitializeSessionUseCase
import com.desarrollodroide.adventurelog.core.model.Account
import com.desarrollodroide.adventurelog.core.model.UserDetails
import com.desarrollodroide.adventurelog.core.model.UserStats
import com.desarrollodroide.adventurelog.core.testing.FakeServerSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InitializeSessionUseCaseTest {

    private open class FakeUserRepository : UserRepository {
        var getUserSessionOnceResult: UserDetails? = null

        override suspend fun saveRememberMeCredentials(url: String, username: String) {
            throw NotImplementedError()
        }

        override fun getRememberMeCredentials(): Flow<Account?> {
            throw NotImplementedError()
        }

        override suspend fun clearRememberMeCredentials() {
            throw NotImplementedError()
        }

        override suspend fun saveUserSession(userDetails: UserDetails) {
            throw NotImplementedError()
        }

        var activeSessionSet: UserDetails? = null

        override fun setActiveSession(userDetails: UserDetails) {
            activeSessionSet = userDetails
        }

        override fun getUserSession(): Flow<UserDetails?> {
            throw NotImplementedError()
        }

        override val activeSession: UserDetails?
            get() = null

        override suspend fun getUserSessionOnce(): UserDetails? {
            return getUserSessionOnceResult
        }

        var sessionCleared = false

        override suspend fun clearUserSession() {
            sessionCleared = true
        }

        override fun isLoggedIn(): Flow<Boolean> {
            throw NotImplementedError()
        }

        override suspend fun clearAllUserData() {
            throw NotImplementedError()
        }

        override suspend fun getUserStats(username: String): Either<ApiResponse, UserStats> {
            return Either.Right(UserStats())
        }

        override fun getUserStatsFlow(): Flow<UserStats?> {
            throw NotImplementedError()
        }
    }

    /** The profile the server answers with, which these tests check is preferred to the stored copy. */
    private fun serverProfile(serverUrl: String) = createFakeUserDetails().copy(
        email = "test@example.com",
        serverUrl = serverUrl,
        sessionToken = null
    )

    private val fakeRepository = FakeUserRepository()
    private val server = FakeServerSession(currentUserAnswer = { url -> Either.Right(serverProfile(url)) })
    private val useCase = InitializeSessionUseCase(fakeRepository, server)

    @Test
    fun `invoke resumes the stored session with the server`() = runTest {
        val userDetails = createFakeUserDetails()
        fakeRepository.getUserSessionOnceResult = userDetails

        val result = useCase()

        assertNotNull(result)
        assertEquals(true, server.resumed)
        assertEquals(userDetails.serverUrl, server.resumedServerUrl)
        assertEquals(userDetails.sessionToken, server.resumedSessionToken)
    }

    @Test
    fun `invoke returns the freshly fetched profile rather than the stored copy`() = runTest {
        // The stored session is written from the login response, which carries no name, so the
        // profile fetched here is the only place the display name can come from.
        fakeRepository.getUserSessionOnceResult = createFakeUserDetails().copy(
            firstName = "",
            lastName = "",
            email = ""
        )

        val result = useCase()

        assertEquals("Test", result?.firstName)
        assertEquals("User", result?.lastName)
        assertEquals("test@example.com", result?.email)
        // Returning it is not enough - the greeting and drawer read the session from the
        // repository, so the refreshed profile has to be published there too.
        assertEquals("Test", fakeRepository.activeSessionSet?.firstName)
    }

    @Test
    fun `invoke keeps the session token and server url from the stored session`() = runTest {
        // Neither is part of the profile response, so both have to survive the merge.
        fakeRepository.getUserSessionOnceResult = createFakeUserDetails()

        val result = useCase()

        assertEquals("test-session-token", result?.sessionToken)
        assertEquals("https://test.com", result?.serverUrl)
    }

    @Test
    fun `invoke returns null when no session exists`() = runTest {
        fakeRepository.getUserSessionOnceResult = null

        val result = useCase()

        assertNull(result)
        assertEquals(false, server.resumed)
    }

    @Test
    fun `invoke returns null when repository throws exception`() = runTest {
        val exceptionRepository = object : FakeUserRepository() {
            override suspend fun getUserSessionOnce(): UserDetails? {
                throw RuntimeException("Repository error")
            }
        }
        val useCase = InitializeSessionUseCase(exceptionRepository, server)

        val result = useCase()

        assertNull(result)
        assertEquals(false, server.resumed)
    }

    @Test
    fun `invoke returns null when resuming the session throws`() = runTest {
        val userDetails = createFakeUserDetails()
        fakeRepository.getUserSessionOnceResult = userDetails

        val failingServer = object : FakeServerSession() {
            override fun resume(serverUrl: String, sessionToken: String?) {
                throw RuntimeException("Network initialization error")
            }
        }
        val useCase = InitializeSessionUseCase(fakeRepository, failingServer)

        val result = useCase()

        assertNull(result)
    }

    @Test
    fun `a session the server turns away is cleared`() = runTest {
        for (refusal in listOf(ApiResponse.InvalidCredentials, ApiResponse.Forbidden)) {
            val repository = FakeUserRepository().apply { getUserSessionOnceResult = createFakeUserDetails() }
            val useCase = InitializeSessionUseCase(repository, FakeServerSession(currentUserAnswer = { Either.Left(refusal) }))

            val result = useCase()

            assertNull(result, "$refusal")
            assertTrue(repository.sessionCleared, "$refusal")
        }
    }

    @Test
    fun `a server that cannot be asked keeps the stored session`() = runTest {
        for (failure in listOf(ApiResponse.IOException, ApiResponse.HttpError)) {
            val stored = createFakeUserDetails()
            val repository = FakeUserRepository().apply { getUserSessionOnceResult = stored }
            val useCase = InitializeSessionUseCase(repository, FakeServerSession(currentUserAnswer = { Either.Left(failure) }))

            val result = useCase()

            assertEquals(stored, result, "$failure")
            assertFalse(repository.sessionCleared, "$failure")
        }
    }

    private fun createFakeUserDetails() = UserDetails(
        uuid = "user123",
        username = "testuser",
        firstName = "Test",
        lastName = "User",
        profilePic = "",
        publicProfile = true,
        measurementSystem = "metric",
        dateJoined = "2024-01-01T00:00:00Z",
        isStaff = false,
        disablePassword = false,
        hasPassword = true,
        serverUrl = "https://test.com",
        sessionToken = "test-session-token"
    )
}
