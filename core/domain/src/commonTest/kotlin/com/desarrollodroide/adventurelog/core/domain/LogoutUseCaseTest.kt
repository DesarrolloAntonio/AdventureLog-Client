package com.desarrollodroide.adventurelog.core.domain

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.AccountDataCache
import com.desarrollodroide.adventurelog.core.domain.repository.LocalAccountCopies
import com.desarrollodroide.adventurelog.core.domain.repository.UserRepository
import com.desarrollodroide.adventurelog.core.domain.usecase.LogoutUseCase
import com.desarrollodroide.adventurelog.core.model.Account
import com.desarrollodroide.adventurelog.core.model.UserDetails
import com.desarrollodroide.adventurelog.core.model.UserStats
import com.desarrollodroide.adventurelog.core.testing.FakeServerSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LogoutUseCaseTest {

    private open class FakeUserRepository : UserRepository {
        var clearUserSessionCalled = false

        override suspend fun clearUserSession() {
            clearUserSessionCalled = true
        }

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

        override fun setActiveSession(userDetails: UserDetails) {
            throw NotImplementedError()
        }

        override fun getUserSession(): Flow<UserDetails?> {
            throw NotImplementedError()
        }

        override val activeSession: UserDetails?
            get() = null

        override suspend fun getUserSessionOnce(): UserDetails? {
            throw NotImplementedError()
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

    private val fakeUserRepository = FakeUserRepository()
    private val server = FakeServerSession()
    private val useCase = LogoutUseCase(fakeUserRepository, server)

    @Test
    fun `signing out ends the session on the server before forgetting it`() = runTest {
        useCase()

        // Before forget: after it, this side no longer holds the token to send.
        assertTrue(server.endedOnServerBeforeForgetting)
    }

    @Test
    fun `signing out deletes the account files on the device`() = runTest {
        var deleted = false
        val useCase = LogoutUseCase(fakeUserRepository, server, LocalAccountCopies { deleted = true })

        useCase()

        assertTrue(deleted)
    }

    @Test
    fun `signing out empties every account cache in memory`() = runTest {
        val emptied = mutableListOf<String>()
        val caches = listOf("countries", "collections").map { name ->
            object : AccountDataCache {
                override fun clearAccountData() { emptied += name }
            }
        }

        LogoutUseCase(fakeUserRepository, server, LocalAccountCopies.None, caches)()

        assertEquals(listOf("countries", "collections"), emptied)
    }

    @Test
    fun `a cache that fails to empty does not stop the others or the sign-out`() = runTest {
        var secondEmptied = false
        val caches = listOf(
            object : AccountDataCache { override fun clearAccountData() = throw IllegalStateException("boom") },
            object : AccountDataCache { override fun clearAccountData() { secondEmptied = true } }
        )

        runCatching { LogoutUseCase(fakeUserRepository, server, LocalAccountCopies.None, caches)() }

        assertTrue(secondEmptied)
        assertTrue(fakeUserRepository.clearUserSessionCalled)
    }

    @Test
    fun `a server that cannot be asked and files that cannot be deleted still sign out`() = runTest {
        val unreachable = object : FakeServerSession() {
            override fun endOnServer() = throw RuntimeException("no route to host")
        }
        val useCase = LogoutUseCase(fakeUserRepository, unreachable, LocalAccountCopies { throw RuntimeException("disk") })

        runCatching { useCase() }

        assertTrue(fakeUserRepository.clearUserSessionCalled)
        assertTrue(unreachable.forgotten)
    }

    @Test
    fun `invoke clears the user session and the server session`() = runTest {
        useCase()

        assertTrue(fakeUserRepository.clearUserSessionCalled)
        assertTrue(server.forgotten)
    }

    @Test
    fun `invoke continues even if user repository throws exception`() = runTest {
        val exceptionRepository = object : FakeUserRepository() {
            override suspend fun clearUserSession() {
                throw RuntimeException("Repository error")
            }
        }
        val freshServer = FakeServerSession()
        val useCase = LogoutUseCase(exceptionRepository, freshServer)

        useCase()

        assertTrue(freshServer.forgotten)
    }

    @Test
    fun `invoke continues even if the server session throws`() = runTest {
        val failingServer = object : FakeServerSession() {
            override fun forget() {
                throw RuntimeException("Network error")
            }
        }
        val useCase = LogoutUseCase(fakeUserRepository, failingServer)

        useCase()

        assertTrue(fakeUserRepository.clearUserSessionCalled)
    }

    @Test
    fun `invoke handles both repositories throwing exceptions`() = runTest {
        val exceptionRepository = object : FakeUserRepository() {
            override suspend fun clearUserSession() {
                throw RuntimeException("Repository error")
            }
        }
        val failingServer = object : FakeServerSession() {
            override fun forget() {
                throw RuntimeException("Network error")
            }
        }
        val useCase = LogoutUseCase(exceptionRepository, failingServer)

        useCase()

        // Test passes if no exception is thrown
    }
}
