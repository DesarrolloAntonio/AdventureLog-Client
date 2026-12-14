package com.desarrollodroide.adventurelog.feature.collections.ui.state

import com.desarrollodroide.adventurelog.core.model.Collection
import com.desarrollodroide.adventurelog.core.model.ItineraryItemKind
import com.desarrollodroide.adventurelog.core.model.Visit
import com.desarrollodroide.adventurelog.core.testing.testCollection
import com.desarrollodroide.adventurelog.core.testing.testItineraryEntry
import com.desarrollodroide.adventurelog.core.testing.testLocation
import com.desarrollodroide.adventurelog.core.testing.testLodging
import com.desarrollodroide.adventurelog.core.testing.testNote
import com.desarrollodroide.adventurelog.core.testing.testTransportation
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A day of the trip as rows, on a four-day stay like the design's Cantabria one. */
class TripDayRowsTest {

    private val madrid = TimeZone.of("Europe/Madrid")

    private val hotel = testLodging(
        name = "Castilla Termal Solares",
        checkIn = "2027-01-14T14:00:00Z",
        checkOut = "2027-01-17T11:00:00Z",
    ).copy(timezone = "Europe/Madrid", latitude = "43.3876", longitude = "-3.7346")

    private val magdalena = testLocation("Palacio de la Magdalena", latitude = "43.4693", longitude = "-3.7656").copy(
        visits = listOf(
            Visit(
                id = "v-magdalena", location = "Palacio de la Magdalena", startDate = "2027-01-15T10:00:00Z",
                timezone = "Europe/Madrid", notes = "Visita guiada", createdAt = "", updatedAt = "",
            )
        )
    )
    private val camello = testLocation("Playa del Camello", latitude = "43.4719", longitude = "-3.7787")
    private val drive = testTransportation("Leganés → Solares", date = "2027-01-14T07:30:00Z", endDate = "2027-01-14T12:40:00Z")
    private val arrival = testNote("Llegada y tarde termal")
    private val east = testNote("Santander este")
    private val leavingNote = testNote("Check-out y regreso")

    private fun trip(vararg entries: Pair<String, Pair<ItineraryItemKind, String>>, extra: (Collection) -> Collection = { it }) =
        extra(
            testCollection(
                startDate = "2027-01-14",
                endDate = "2027-01-17",
                locations = listOf(magdalena, camello),
                transportations = listOf(drive),
                lodging = listOf(hotel),
                notes = listOf(arrival, east, leavingNote),
                itinerary = entries.mapIndexed { order, (date, item) ->
                    testItineraryEntry(itemId = item.second, date = date, kind = item.first, order = order)
                },
            )
        )

    private val cantabria = trip(
        "2027-01-14" to (ItineraryItemKind.TRANSPORTATION to drive.id),
        "2027-01-14" to (ItineraryItemKind.LODGING to hotel.id),
        "2027-01-14" to (ItineraryItemKind.NOTE to arrival.id),
        "2027-01-15" to (ItineraryItemKind.NOTE to east.id),
        "2027-01-15" to (ItineraryItemKind.LOCATION to magdalena.id),
        "2027-01-15" to (ItineraryItemKind.LOCATION to camello.id),
        "2027-01-17" to (ItineraryItemKind.NOTE to leavingNote.id),
    )

    private fun rows(collection: Collection, day: Int) =
        dayRows(collection.itinerary().days[day - 1], collection, zone = madrid)

    private fun DayRow.describe(): String = when (this) {
        is DayRow.Stay -> "${kicker.name} ${stay.name}" + (pill?.let { " [${it.text}]" } ?: "")
        is DayRow.Leg -> "leg"
        is DayRow.Stop -> "$number ${place.name}"
        is DayRow.Journey -> "journey ${journey.name}"
        is DayRow.NoteCard -> "note ${note.name}"
        is DayRow.ListCard -> "list ${list.name}"
        DayRow.Empty -> "empty"
    }

    @Test
    fun `the first day checks in at the hotel's own time, where the plan puts it`() {
        assertEquals(
            listOf(
                "journey Leganés → Solares",
                "CHECK_IN Castilla Termal Solares [from 15:00]",
                "note Llegada y tarde termal",
            ),
            rows(cantabria, 1).map { it.describe() },
        )
    }

    @Test
    fun `a full day starts and ends at the stay, with the distance before each place`() {
        assertEquals(
            listOf(
                "START Castilla Termal Solares",
                "note Santander este",
                "leg",
                "1 Palacio de la Magdalena",
                "leg",
                "2 Playa del Camello",
                "leg",
                "BACK_TO Castilla Termal Solares",
            ),
            rows(cantabria, 2).map { it.describe() },
        )
    }

    @Test
    fun `a stop carries its visit on that day`() {
        val stop = rows(cantabria, 2).filterIsInstance<DayRow.Stop>().first()
        assertEquals("v-magdalena", stop.visit?.id)
        assertEquals("11:00", clock(stop.visit?.startDate, madrid))
    }

    @Test
    fun `an empty day is spent all day at the stay`() {
        assertEquals(listOf("ALL_DAY Castilla Termal Solares", "empty"), rows(cantabria, 3).map { it.describe() })
    }

    @Test
    fun `the last day checks out by the hotel's time`() {
        assertEquals(
            listOf("CHECK_OUT Castilla Termal Solares [by 12:00]", "note Check-out y regreso"),
            rows(cantabria, 4).map { it.describe() },
        )
    }

    @Test
    fun `notes take the three colours in turn`() {
        val trip = trip(
            "2027-01-15" to (ItineraryItemKind.NOTE to arrival.id),
            "2027-01-15" to (ItineraryItemKind.NOTE to east.id),
            "2027-01-15" to (ItineraryItemKind.NOTE to leavingNote.id),
            extra = { it.copy(notes = it.notes + testNote("Fourth")) },
        ).let { it.copy(itinerary = it.itinerary + testItineraryEntry("Fourth", "2027-01-15", ItineraryItemKind.NOTE, order = 9)) }
        assertEquals(listOf(0, 1, 2, 0), rows(trip, 2).filterIsInstance<DayRow.NoteCard>().map { it.tone })
    }

    @Test
    fun `a place without coordinates breaks the chain of distances`() {
        val nowhere = testLocation("Somewhere")
        val trip = trip(
            "2027-01-15" to (ItineraryItemKind.LOCATION to magdalena.id),
            "2027-01-15" to (ItineraryItemKind.LOCATION to nowhere.id),
            "2027-01-15" to (ItineraryItemKind.LOCATION to camello.id),
            extra = { it.copy(locations = it.locations + nowhere) },
        )
        assertEquals(
            listOf(
                "START Castilla Termal Solares",
                "leg",
                "1 Palacio de la Magdalena",
                "2 Somewhere",
                "3 Playa del Camello",
                "leg",
                "BACK_TO Castilla Termal Solares",
            ),
            rows(trip, 2).map { it.describe() },
        )
    }

    @Test
    fun `two places next door have no distance between them`() {
        val nextDoor = testLocation("Next door", latitude = "43.4700", longitude = "-3.7656")
        val trip = trip(
            "2027-01-15" to (ItineraryItemKind.LOCATION to magdalena.id),
            "2027-01-15" to (ItineraryItemKind.LOCATION to nextDoor.id),
            extra = { it.copy(locations = it.locations + nextDoor) },
        )
        assertEquals(
            listOf("START Castilla Termal Solares", "leg", "1 Palacio de la Magdalena", "2 Next door", "leg", "BACK_TO Castilla Termal Solares"),
            rows(trip, 2).map { it.describe() },
        )
    }

    @Test
    fun `a stay saved without a time zone is read in the phone's`() {
        // 23:30 UTC is already the next day in Madrid.
        val late = hotel.copy(timezone = null, checkIn = "2027-01-14T23:30:00Z")
        val trip = trip(extra = { it.copy(lodging = listOf(late)) })
        assertEquals("CHECK_IN Castilla Termal Solares [from 00:30]", rows(trip, 2).first().describe())
    }

    @Test
    fun `the distance is as the crow flies`() {
        val meters = metersBetween(LatLon(43.4693, -3.7656), LatLon(43.4719, -3.7787))
        assertTrue(meters in 1_000.0..1_200.0, "was $meters")
    }

    @Test
    fun `the itinerary opens on today during the trip, otherwise on the first day`() {
        val plan = cantabria.itinerary()
        assertEquals(3, plan.firstDay(kotlinx.datetime.LocalDate(2027, 1, 16)))
        assertEquals(1, plan.firstDay(kotlinx.datetime.LocalDate(2026, 12, 14)))
        assertEquals(0, testCollection().itinerary().firstDay(kotlinx.datetime.LocalDate(2026, 12, 14)))
    }
}
