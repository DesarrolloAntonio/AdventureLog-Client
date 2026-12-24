package com.desarrollodroide.adventurelog.core.network.ktor

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A server that answers with a redirect to somewhere else - a sign-in portal in front of it, a
 * changed proxy - used to be followed with the session on the request: Ktor copies every header
 * and only drops Authorization.
 */
class SessionStaysOnItsServerTest {

    /** The request that reaches [target], where the user's server sends the first one. */
    private fun followed(target: String, api014: Boolean): HttpRequestData {
        val requests = mutableListOf<HttpRequestData>()
        val client = HttpClient(MockEngine { request ->
            requests += request
            val path = request.url.encodedPath
            when {
                "server-info" in path && api014 ->
                    respond("""{"capabilities":[]}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                "server-info" in path || "csrf" in path -> respond("{}", HttpStatusCode.NotFound)
                request.url.toString().startsWith(target) -> respond("[]")
                else -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, target))
            }
        })
        KtorAdventureLogNetwork(client).initializeFromSession(serverUrl = "https://qa.test", sessionToken = "session-token")
        runBlocking { client.get("https://qa.test/api/collections/") { headers { commonHeaders("session-token") } } }
        return requests.last()
    }

    private fun assertNoSession(request: HttpRequestData) {
        assertEquals("other.test", request.url.host)
        assertNull(request.headers[SESSION_TOKEN_HEADER])
        assertNull(request.headers[HttpHeaders.Cookie])
        assertNull(request.headers[CSRF_HEADER])
    }

    @Test
    fun `a redirect to another host leaves without the session on 0_13`() =
        assertNoSession(followed("https://other.test/login", api014 = false))

    @Test
    fun `a redirect to another host leaves without the session on 0_14`() =
        assertNoSession(followed("https://other.test/login", api014 = true))

    @Test
    fun `a redirect inside the server keeps the session`() {
        val request = followed("https://qa.test:3447/api/moved", api014 = true)

        assertEquals("session-token", request.headers[SESSION_TOKEN_HEADER])
    }
}
