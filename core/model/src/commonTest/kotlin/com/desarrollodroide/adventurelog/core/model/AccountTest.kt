package com.desarrollodroide.adventurelog.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class AccountTest {

    @Test
    fun `keeps the user and the server it was given`() {
        val account = Account(id = 123, userName = "testuser", serverUrl = "https://api.test.com")

        assertEquals(123, account.id)
        assertEquals("testuser", account.userName)
        assertEquals("https://api.test.com", account.serverUrl)
    }

    @Test
    fun `has no id until one is given`() {
        assertEquals(-1, Account(userName = "testuser", serverUrl = "https://api.test.com").id)
    }
}
