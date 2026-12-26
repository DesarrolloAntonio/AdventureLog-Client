package com.desarrollodroide.adventurelog.core.domain

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.LoginCodeError
import com.desarrollodroide.adventurelog.core.domain.repository.LoginError
import com.desarrollodroide.adventurelog.core.domain.repository.LoginRepository
import com.desarrollodroide.adventurelog.core.domain.repository.ProviderSignInError
import com.desarrollodroide.adventurelog.core.model.ProviderSignInOptions
import com.desarrollodroide.adventurelog.core.domain.usecase.LoginUseCase
import com.desarrollodroide.adventurelog.core.model.LoginResult
import com.desarrollodroide.adventurelog.core.model.UserDetails
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LoginUseCaseTest {

    private class FakeLoginRepository : LoginRepository {
        var sendLoginResult: Either<LoginError, LoginResult> = Either.Right(LoginResult.SignedIn(createFakeUserDetails()))
        var lastUrl: String? = null
        var lastUsername: String? = null
        var lastPassword: String? = null

        override suspend fun sendLogin(url: String, username: String, password: String): Either<LoginError, LoginResult> {
            lastUrl = url
            lastUsername = username
            lastPassword = password
            return sendLoginResult
        }

        override suspend fun sendLoginCode(url: String, code: String): Either<LoginCodeError, UserDetails> =
            error("not part of the password step")

        override fun cancelPendingLogin() = error("not part of the password step")

        override suspend fun getSignInProviders(url: String): ProviderSignInOptions? = error("not part of this step")

        override suspend fun redeemProviderSignIn(
            url: String,
            code: String,
            codeVerifier: String,
            redirectUri: String,
        ): Either<ProviderSignInError, UserDetails> = error("not part of this step")
    }

    private val fakeRepository = FakeLoginRepository()
    private val useCase = LoginUseCase(fakeRepository)

    @Test
    fun `invoke returns success when repository returns user details`() = runTest {
        val expectedUserDetails = createFakeUserDetails()
        fakeRepository.sendLoginResult = Either.Right(LoginResult.SignedIn(expectedUserDetails))

        val result = useCase("https://test.com", "testuser", "testpass")

        assertTrue(result is Either.Right)
        assertEquals(LoginResult.SignedIn(expectedUserDetails), result.value)
        assertEquals("https://test.com", fakeRepository.lastUrl)
        assertEquals("testuser", fakeRepository.lastUsername)
        assertEquals("testpass", fakeRepository.lastPassword)
    }

    @Test
    fun `an unreachable server is reported as the server and not as the network`() = runTest {
        fakeRepository.sendLoginResult = Either.Left(LoginError.CannotReachServer)

        val result = useCase("https://test.com", "testuser", "testpass")

        assertTrue(result is Either.Left)
        assertEquals("Can't reach the server. Check the address and your connection.", result.value)
    }

    @Test
    fun `a certificate the phone does not trust is named and not blamed on the address`() = runTest {
        fakeRepository.sendLoginResult = Either.Left(LoginError.UntrustedCertificate)

        val result = useCase("https://nas.lan", "testuser", "testpass")

        assertEquals(Either.Left(LoginUseCase.UNTRUSTED_CERTIFICATE), result)
        assertTrue("certificate" in LoginUseCase.UNTRUSTED_CERTIFICATE)
    }

    @Test
    fun `invoke returns http error message when repository returns HttpError`() = runTest {
        fakeRepository.sendLoginResult = Either.Left(LoginError.Failed)

        val result = useCase("https://test.com", "testuser", "testpass")

        assertTrue(result is Either.Left)
        assertEquals("Error getting user credentials, try again later", result.value)
    }

    @Test
    fun `invoke returns invalid credentials message when repository returns InvalidCredentials`() = runTest {
        fakeRepository.sendLoginResult = Either.Left(LoginError.InvalidCredentials)

        val result = useCase("https://test.com", "testuser", "testpass")

        assertTrue(result is Either.Left)
        assertEquals("Invalid username or password", result.value)
    }

    @Test
    fun `a login that carries no session is a failure rather than a success`() = runTest {
        // What the web app's proxy produces: 200, the right username, and no set-cookie.
        fakeRepository.sendLoginResult = Either.Right(LoginResult.SignedIn(createFakeUserDetails().copy(sessionToken = null)))

        val result = useCase("https://test.com", "testuser", "testpass")

        assertTrue(result is Either.Left)
        assertTrue(result.value.contains("no session"))
    }

    @Test
    fun `a blank session token counts as no session`() = runTest {
        // The DTO maps a missing cookie to "" rather than null, so both shapes reach here.
        fakeRepository.sendLoginResult = Either.Right(LoginResult.SignedIn(createFakeUserDetails().copy(sessionToken = "")))

        val result = useCase("https://test.com", "testuser", "testpass")

        assertTrue(result is Either.Left)
    }

    @Test
    fun `invoke passes correct parameters to repository`() = runTest {
        val url = "https://example.com"
        val username = "john.doe"
        val password = "securePassword123"

        useCase(url, username, password)

        assertEquals(url, fakeRepository.lastUrl)
        assertEquals(username, fakeRepository.lastUsername)
        assertEquals(password, fakeRepository.lastPassword)
    }

    @Test
    fun `an account with two-step verification asks for its code`() = runTest {
        fakeRepository.sendLoginResult = Either.Right(LoginResult.CodeRequired)

        val result = useCase("https://test.com", "testuser", "testpass")

        assertEquals(Either.Right(LoginResult.CodeRequired), result)
    }

    companion object {
        private fun createFakeUserDetails() = UserDetails(
            profilePic = null,
            uuid = "test-uuid",
            publicProfile = true,
            username = "testuser",
            email = "test@example.com",
            firstName = "Test",
            lastName = "User",
            dateJoined = "2024-01-01",
            isStaff = false,
            hasPassword = true,
            sessionToken = "test-session-token",
            serverUrl = "https://test.com"
        )
    }
}
