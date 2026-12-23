package com.desarrollodroide.adventurelog.core.network.ktor

import com.desarrollodroide.adventurelog.core.network.di.apiJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * What a save of a collection's note, stay or transport puts on the wire.
 *
 * The client leaves out any field equal to its default, so a `false` or an emptied text used to
 * vanish from the body and the server kept what it had (measured).
 */
class CollectionItemBodyTest {

    private var sent = ""

    private fun network(answer: String) = KtorAdventureLogNetwork(
        HttpClient(MockEngine { request ->
            sent = request.body.toByteArray().decodeToString()
            respond(content = answer, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(apiJson) } }
    ).apply { initializeFromSession(serverUrl = "https://qa.test", sessionToken = "session-token") }

    private fun body(): JsonObject = apiJson.parseToJsonElement(sent) as JsonObject

    private val noteAnswer = """{"id":"n1","user":"u1","name":"QA_Note","created_at":"","updated_at":""}"""
    private val lodgingAnswer = """{"id":"l1","user":"u1","name":"QA_Lodging","created_at":"","updated_at":""}"""
    private val transportAnswer = """{"id":"t1","user":"u1","type":"plane","name":"QA_Transport","created_at":"","updated_at":""}"""

    private val checklistAnswer = """{"id":"c1","user":"u1","name":"QA_List","items":[],"created_at":"","updated_at":""}"""
    private val tripAnswer = """{"id":"c1","user":"u1","name":"QA_Trip","created_at":"","updated_at":""}"""

    @Test
    fun `a note turned private says so in the body`() = runTest {
        network(noteAnswer).updateNote(noteId = "n1", name = "QA_Note", content = "", date = null, isPublic = false)

        assertEquals(false, body()["is_public"]?.jsonPrimitive?.boolean, "is_public was left out: ${body().keys}")
    }

    @Test
    fun `a stay sends its emptied text and the currency of its price`() = runTest {
        network(lodgingAnswer).updateLodging(
            lodgingId = "l1", name = "QA_Lodging", type = "hotel", description = "", checkIn = null,
            checkOut = null, timezone = null, reservationNumber = "", price = "80.00", priceCurrency = "EUR",
            link = "", location = "", isPublic = false
        )

        val b = body()
        assertEquals("", b["link"]?.jsonPrimitive?.content, "link was left out: ${b.keys}")
        assertEquals("", b["reservation_number"]?.jsonPrimitive?.content)
        assertEquals("", b["description"]?.jsonPrimitive?.content)
        assertEquals("EUR", b["price_currency"]?.jsonPrimitive?.content)
        assertEquals(false, b["is_public"]?.jsonPrimitive?.boolean)
    }

    @Test
    fun `a transport sends its emptied text and its public flag`() = runTest {
        network(transportAnswer).updateTransportation(
            transportationId = "t1", name = "QA_Transport", type = "plane", description = "", rating = 0.0,
            link = "", fromLocation = "", toLocation = "", departureDate = "", arrivalDate = "",
            departureTimezone = "", arrivalTimezone = "", flightNumber = "", distance = "",
            originLatitude = null, originLongitude = null, destinationLatitude = null,
            destinationLongitude = null, isPublic = false, images = emptyList(), attachments = emptyList()
        )

        val b = body()
        assertEquals("", b["description"]?.jsonPrimitive?.content, "description was left out: ${b.keys}")
        assertEquals("", b["link"]?.jsonPrimitive?.content)
        assertEquals("", b["flight_number"]?.jsonPrimitive?.content)
        assertEquals(false, b["is_public"]?.jsonPrimitive?.boolean)
    }

    // A field emptied in the form was left out of the body, so the server kept it and the old
    // value was back on the next open. JSON null is what clears it (0.14.0 takes it, measured).

    private fun assertCleared(vararg fields: String) =
        fields.forEach { assertEquals(JsonNull, body()[it], "$it was not cleared: ${body()}") }

    @Test
    fun `a note's emptied day is cleared`() = runTest {
        network(noteAnswer).updateNote(noteId = "n1", name = "QA_Note", content = "", date = "", isPublic = false)

        assertCleared("date")
    }

    @Test
    fun `a stay's emptied dates and price are cleared`() = runTest {
        network(lodgingAnswer).updateLodging(
            lodgingId = "l1", name = "QA_Lodging", type = "hotel", description = "", checkIn = null,
            checkOut = "", timezone = null, reservationNumber = "", price = null, priceCurrency = "EUR",
            link = "", location = "", isPublic = false
        )

        assertCleared("check_in", "check_out", "price", "price_currency")
        assertFalse("timezone" in body())
    }

    @Test
    fun `a transport's emptied dates and places are cleared`() = runTest {
        network(transportAnswer).updateTransportation(
            transportationId = "t1", name = "QA_Transport", type = "plane", description = "", rating = 0.0,
            link = "", fromLocation = "", toLocation = "", departureDate = "2026-10-05T00:00:00Z", arrivalDate = "",
            departureTimezone = "", arrivalTimezone = "", flightNumber = "", distance = "",
            originLatitude = null, originLongitude = null, destinationLatitude = "41.4",
            destinationLongitude = "2.1", isPublic = false, images = emptyList(), attachments = emptyList()
        )

        assertCleared("end_date", "origin_latitude", "origin_longitude")
        assertEquals("2026-10-05T00:00:00Z", body()["date"]?.jsonPrimitive?.content)
        assertEquals(41.4, body()["destination_latitude"]?.jsonPrimitive?.double)
        assertFalse("start_timezone" in body())
    }

    @Test
    fun `a checklist's emptied day and lines are cleared`() = runTest {
        network(checklistAnswer).updateChecklist(checklistId = "c1", name = "QA_List", items = emptyList(), date = null, isPublic = false)

        assertCleared("date")
        assertEquals(JsonArray(emptyList()), body()["items"])
    }

    @Test
    fun `a trip's emptied dates and link are cleared`() = runTest {
        network(tripAnswer).updateCollection(
            collectionId = "c1", name = "QA_Trip", description = "", isPublic = false, startDate = null, endDate = null, link = null
        )

        assertCleared("start_date", "end_date", "link")
    }

    @Test
    fun `a new item leaves out what was never filled in`() = runTest {
        network(noteAnswer).createNote(name = "QA_Note", content = "", date = null, isPublic = false, collectionId = "c1")
        assertFalse("date" in body())

        network(lodgingAnswer).createLodging(
            name = "QA_Lodging", type = "hotel", description = "", checkIn = null, checkOut = null, timezone = null,
            reservationNumber = "", price = null, priceCurrency = null, link = "", location = "", isPublic = false, collectionId = "c1"
        )
        assertEquals(emptySet(), body().keys intersect setOf("check_in", "check_out", "price", "price_currency"))
    }
}
