package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.model.Account
import com.desarrollodroide.adventurelog.core.model.UserDetails
import com.desarrollodroide.adventurelog.core.network.model.response.UserDetailsDTO
import com.desarrollodroide.adventurelog.core.testing.AdventureLogNetworkStub
import com.desarrollodroide.adventurelog.core.testing.FakeUserRepository
import com.desarrollodroide.adventurelog.core.testing.testUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sign-in fills in the username it was told to remember, which is the one to type next time. */
class AccountRepositoryImplTest {

    private class Users(private val remembered: Account?) : FakeUserRepository(session = testUser.copy(username = "ana", serverUrl = "https://qa.test")) {
        var saved: Pair<String, String>? = null
        override fun getRememberMeCredentials(): Flow<Account?> = flowOf(remembered)
        override suspend fun saveRememberMeCredentials(url: String, username: String) { saved = url to username }
    }

    private object Server : AdventureLogNetworkStub() {
        override suspend fun updateUserProfile(
            username: String?, firstName: String?, lastName: String?, publicProfile: Boolean?,
            measurementSystem: String?, defaultCurrency: String?, mapStyle: String?
        ) = UserDetailsDTO(uuid = "u", username = username ?: "ana", dateJoined = "2024-01-01")

        override suspend fun changePassword(currentPassword: String, newPassword: String) = Unit
    }

    private suspend fun rename(users: Users, to: String?) = AccountRepositoryImpl(Server, users, kotlinx.coroutines.Dispatchers.Unconfined)
        .updateProfile(username = to, firstName = "Ana", lastName = null, publicProfile = null, measurementSystem = null, defaultCurrency = null, mapStyle = null)

    private fun remembered(name: String, server: String = "https://qa.test") = Account(id = 1, userName = name, serverUrl = server)

    @Test
    fun `a new username is the one sign-in remembers`() = runTest {
        val users = Users(remembered("ana"))

        assertTrue(rename(users, to = "ana.viajera") is Either.Right)

        assertEquals("https://qa.test" to "ana.viajera", users.saved)
    }

    @Test
    fun `nothing is remembered for someone who did not ask`() = runTest {
        val users = Users(remembered = null)
        rename(users, to = "ana.viajera")
        assertNull(users.saved)
    }

    @Test
    fun `another account's sign-in is left alone`() = runTest {
        for (other in listOf(remembered("luis"), remembered("ana", server = "https://other.test"))) {
            val users = Users(other)
            rename(users, to = "ana.viajera")
            assertNull(users.saved)
        }
    }

    @Test
    fun `an account from a provider has a password once it sets one`() = runTest {
        var published: UserDetails? = null
        val users = object : FakeUserRepository(session = testUser.copy(hasPassword = false)) {
            override fun setActiveSession(userDetails: UserDetails) { published = userDetails }
        }

        AccountRepositoryImpl(Server, users, kotlinx.coroutines.Dispatchers.Unconfined).changePassword("", "a-new-one")

        assertEquals(testUser.copy(hasPassword = true), published)
    }

    @Test
    fun `changing anything else writes nothing`() = runTest {
        val users = Users(remembered("ana"))
        rename(users, to = null)
        assertNull(users.saved)
    }
}
