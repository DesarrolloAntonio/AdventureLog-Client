package com.desarrollodroide.adventurelog.core.network.ktor

import com.desarrollodroide.adventurelog.core.network.di.apiJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * Changing how long a trip is. Server 0.14.0 keeps a trip as so many days from its start: it
 * refuses an end date that does not match them and wants the number of days (answers measured).
 */
class TripLengthTest {

    private val derived = """{"detail":"end_date: end_date is derived from the start date and the day count. Send day_count instead.","code":"validation_error","fields":{"end_date":["end_date is derived from the start date and the day count. Send day_count instead."]}}"""
    private val planned = """{"detail":"day_count: The days being removed have stops. Choose where they go.","code":"validation_error","fields":{"day_count":["The days being removed have stops. Choose where they go."],"code":["destination_required"],"day_indexes":["5"]}}"""
    private val saved = """{"id":"c1","user":"u1","name":"QA_Trip","created_at":"","updated_at":""}"""

    private val sent = mutableListOf<JsonObject>()

    /** Answers the trip's PATCHes in turn. */
    private fun network(vararg answers: Pair<HttpStatusCode, String>) = KtorAdventureLogNetwork(
        HttpClient(MockEngine { request ->
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            if (request.method != HttpMethod.Patch) respond("""{"capabilities":[]}""", HttpStatusCode.OK, json)
            else {
                sent += apiJson.parseToJsonElement(request.body.toByteArray().decodeToString()) as JsonObject
                val (status, body) = answers[sent.size - 1]
                respond(body, status, json)
            }
        }) { install(ContentNegotiation) { json(apiJson) } }
    ).apply { initializeFromSession(serverUrl = "https://qa.test", sessionToken = "session-token") }

    private suspend fun KtorAdventureLogNetwork.save(start: String?, end: String?) = updateCollection(
        collectionId = "c1", name = "QA_Trip", description = "", isPublic = false, startDate = start, endDate = end, link = null
    )

    @Test
    fun `a trip whose end the server derives is saved with its number of days`() = runTest {
        network(HttpStatusCode.BadRequest to derived, HttpStatusCode.OK to saved).save("2027-05-01", "2027-05-05")

        assertEquals(2, sent.size)
        assertEquals(5, sent.last()["day_count"]?.jsonPrimitive?.int)
        assertEquals("2027-05-05", sent.last()["end_date"]?.jsonPrimitive?.content)
    }

    @Test
    fun `the number of days is only sent when the server asks for it`() = runTest {
        // Sent to a trip that has no numbered days yet, 0.14 builds empty ones instead of
        // turning its dated plan into them.
        network(HttpStatusCode.OK to saved).save("2027-05-01", "2027-05-05")

        assertFalse("day_count" in sent.single())
    }

    @Test
    fun `days with plans on them are not cut`() = runTest {
        val network = network(HttpStatusCode.BadRequest to derived, HttpStatusCode.BadRequest to planned)

        assertFailsWith<PlannedDaysException> { network.save("2027-05-01", "2027-05-03") }
    }

    @Test
    fun `an end before the start is not sent as a number of days`() = runTest {
        val network = network(HttpStatusCode.BadRequest to derived)

        assertEquals(400, assertFailsWith<HttpException> { network.save("2027-05-05", "2027-05-01") }.code)
    }
}
