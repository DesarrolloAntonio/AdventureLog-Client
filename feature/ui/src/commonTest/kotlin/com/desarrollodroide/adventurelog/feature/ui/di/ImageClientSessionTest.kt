package com.desarrollodroide.adventurelog.feature.ui.di

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Photos, attachments and the backup: the session goes to the user's server and stays there. */
class ImageClientSessionTest {

    /** The last request sent for a photo that the server answers with a redirect to [target]. */
    private fun followed(target: String): HttpRequestData {
        val requests = mutableListOf<HttpRequestData>()
        val client = HttpClient(MockEngine { request ->
            requests += request
            if (request.url.toString() == target) respond("photo")
            else respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, target))
        }) { attachSessionToOwnServer { OwnServerSession("https://qa.test:3447", "session-token") } }
        runBlocking { client.get("https://qa.test:3447/media/images/a.webp") }
        return requests.last()
    }

    @Test
    fun `a redirect to another host leaves without the session`() {
        val request = followed("https://cdn.test/a.webp")

        assertEquals("cdn.test", request.url.host)
        assertNull(request.headers["X-Session-Token"])
        assertNull(request.headers[HttpHeaders.Cookie])
    }

    @Test
    fun `a redirect inside the server keeps the session`() {
        val request = followed("https://qa.test:3445/media/images/a.webp")

        assertEquals("session-token", request.headers["X-Session-Token"])
        assertEquals("sessionid=session-token", request.headers[HttpHeaders.Cookie])
    }
}
