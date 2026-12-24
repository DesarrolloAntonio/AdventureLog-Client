package com.desarrollodroide.adventurelog.core.network.ktor

import com.desarrollodroide.adventurelog.core.network.di.apiJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Every refusal said "Check your current password", whichever of the two was wrong. */
class PasswordRefusalTest {

    private fun network(status: HttpStatusCode, answer: String) = KtorAdventureLogNetwork(
        HttpClient(MockEngine {
            respond(content = answer, status = status, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(apiJson) } }
    ).apply { initializeFromSession(serverUrl = "https://qa.test", sessionToken = "session-token") }

    private suspend fun refusal(answer: String) = assertFailsWith<HttpException> {
        network(HttpStatusCode.BadRequest, answer).changePassword("old", "short")
    }.message

    @Test
    fun `the server's reason is the one given`() = runTest {
        assertEquals(
            "This password is too common.",
            refusal("""{"status":400,"errors":[{"message":"This password is too common.","code":"password_too_common","param":"new_password"}]}""")
        )
    }

    @Test
    fun `a refusal with no reason blames neither password`() = runTest {
        assertEquals("The server did not accept the change.", refusal("<html></html>"))
    }

    @Test
    fun `an accepted change says nothing`() = runTest {
        network(HttpStatusCode.OK, """{"status":200}""").changePassword("old", "a-long-enough-one")
    }
}
