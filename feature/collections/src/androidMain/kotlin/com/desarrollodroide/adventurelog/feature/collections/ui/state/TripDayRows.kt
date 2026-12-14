package com.desarrollodroide.adventurelog.feature.collections.ui.state

import com.desarrollodroide.adventurelog.core.model.Checklist
import com.desarrollodroide.adventurelog.core.model.Collection
import com.desarrollodroide.adventurelog.core.model.ItineraryItemKind
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.Lodging
import com.desarrollodroide.adventurelog.core.model.Note
import com.desarrollodroide.adventurelog.core.model.Transportation
import com.desarrollodroide.adventurelog.core.model.Visit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** A point on the map, for the distance between two places on a day. */
data class LatLon(val latitude: Double, val longitude: Double)

/**
 * One row of a day of the trip, as Claude Design's 3a draws it: the stay opens and closes the day,
 * the places are numbered stops, between two of them the distance, journeys and notes are cards.
 */
sealed interface DayRow {
    /** Stable across recompositions: the entry's id, or what the row is drawn around. */
    val key: String

    /** The plan's entry behind the row, for its actions; a stay drawn around the day has none. */
    val entryId: String?

    data class Stay(
        val stay: Lodging,
        val kicker: StayKicker,
        /** "from 15:00" arriving, "by 12:00" leaving; nothing when the stay has no time. */
        val pill: StayPill?,
        override val key: String,
        override val entryId: String? = null,
    ) : DayRow

    /** How far apart two places are, in a straight line: the phone has no router to ask. */
    data class Leg(val from: LatLon, val to: LatLon, override val key: String) : DayRow {
        override val entryId: String? get() = null
        val meters: Double get() = metersBetween(from, to)
    }

    data class Stop(
        val number: Int,
        val place: Location,
        val visit: Visit?,
        override val key: String,
        override val entryId: String,
    ) : DayRow

    data class Journey(val journey: Transportation, override val key: String, override val entryId: String) : DayRow

    /** [tone] picks the note's colour, in turn down the day. */
    data class NoteCard(val note: Note, val tone: Int, override val key: String, override val entryId: String) : DayRow

    data class ListCard(val list: Checklist, override val key: String, override val entryId: String) : DayRow

    data object Empty : DayRow {
        override val key: String get() = "empty"
        override val entryId: String? get() = null
    }
}

enum class StayKicker(val text: String) {
    CHECK_IN("Check-in"),
    CHECK_OUT("Check-out"),
    START("Start"),
    ALL_DAY("All day at"),
    BACK_TO("Back to"),
    STAY("Stay"),
}

data class StayPill(val text: String, val leaving: Boolean)

/** Below this two places are next door: no distance between them. */
private const val NEXT_DOOR_METERS = 300.0

/**
 * What [day] shows, in order: where the night is spent around the things placed on the day, and
 * between two places how far apart they are. The same rules as the iOS day (`DayRows.build`).
 *
 * [zone] stands in for a stay or visit saved without a time zone of its own.
 */
fun dayRows(day: ItineraryDay, collection: Collection, zone: TimeZone = TimeZone.currentSystemDefault()): List<DayRow> {
    val key = day.date.toString()
    val entries = collection.itinerary.associateBy { it.id }
    fun Lodging.zoneOr() = timezone.toZone(zone)

    // Where the night is spent: arriving today, leaving today, or staying on through it.
    val arriving = collection.lodging.firstOrNull { dayKey(it.checkIn, it.zoneOr()) == key }
    val leaving = collection.lodging.firstOrNull { dayKey(it.checkOut, it.zoneOr()) == key }
    val staying = collection.lodging.firstOrNull { stay ->
        val a = dayKey(stay.checkIn, stay.zoneOr()) ?: return@firstOrNull false
        val b = dayKey(stay.checkOut, stay.zoneOr()) ?: return@firstOrNull false
        a < key && key < b
    }

    val rows = mutableListOf<DayRow>()
    val shownStays = mutableSetOf<String>()
    var stops = 0
    var notes = 0

    if (leaving != null && leaving.id != arriving?.id) {
        val pill = clock(leaving.checkOut, leaving.zoneOr())?.let { StayPill("by $it", leaving = true) }
        rows += DayRow.Stay(leaving, StayKicker.CHECK_OUT, pill, key = "out-${leaving.id}")
        shownStays += leaving.id
    } else if (staying != null) {
        val kicker = if (day.items.isEmpty()) StayKicker.ALL_DAY else StayKicker.START
        rows += DayRow.Stay(staying, kicker, pill = null, key = "start-${staying.id}")
        shownStays += staying.id
    }

    for (item in day.items) {
        val entry = entries[item.entryId] ?: continue
        when (item.kind) {
            ItineraryItemKind.LOCATION, ItineraryItemKind.VISIT -> {
                val place = collection.locations.firstOrNull { place ->
                    place.id == entry.itemId || place.visits.any { it.id == entry.itemId }
                } ?: continue
                val visit = place.visits.firstOrNull { it.id == entry.itemId }
                    ?: place.visits.firstOrNull { dayKey(it.startDate, it.timezone.toZone(zone)) == key }
                stops += 1
                rows += DayRow.Stop(stops, place, visit, key = item.entryId, entryId = item.entryId)
            }

            ItineraryItemKind.TRANSPORTATION -> {
                val journey = collection.transportations.firstOrNull { it.id == entry.itemId } ?: continue
                rows += DayRow.Journey(journey, key = item.entryId, entryId = item.entryId)
            }

            ItineraryItemKind.LODGING -> {
                val stay = collection.lodging.firstOrNull { it.id == entry.itemId } ?: continue
                if (stay.id in shownStays) continue
                val checkingIn = stay.id == arriving?.id
                val pill = if (checkingIn) clock(stay.checkIn, stay.zoneOr())?.let { StayPill("from $it", leaving = false) } else null
                val kicker = if (checkingIn) StayKicker.CHECK_IN else StayKicker.STAY
                rows += DayRow.Stay(stay, kicker, pill, key = item.entryId, entryId = item.entryId)
                shownStays += stay.id
            }

            ItineraryItemKind.NOTE -> {
                val note = collection.notes.firstOrNull { it.id == entry.itemId } ?: continue
                rows += DayRow.NoteCard(note, tone = notes % NOTE_TONES, key = item.entryId, entryId = item.entryId)
                notes += 1
            }

            ItineraryItemKind.CHECKLIST -> {
                val list = collection.checklists.firstOrNull { it.id == entry.itemId } ?: continue
                rows += DayRow.ListCard(list, key = item.entryId, entryId = item.entryId)
            }
        }
    }

    if (arriving != null && arriving.id !in shownStays) {
        val pill = clock(arriving.checkIn, arriving.zoneOr())?.let { StayPill("from $it", leaving = false) }
        rows += DayRow.Stay(arriving, StayKicker.CHECK_IN, pill, key = "in-${arriving.id}")
    } else if (staying != null && stops > 0) {
        rows += DayRow.Stay(staying, StayKicker.BACK_TO, pill = null, key = "back-${staying.id}")
    }
    if (day.items.isEmpty()) rows += DayRow.Empty
    return withDistances(rows)
}

/** The colours notes take in turn: sand, sea, mint. */
const val NOTE_TONES = 3

/** A distance before each place or stay reached from the last one; a journey covers its own way. */
private fun withDistances(rows: List<DayRow>): List<DayRow> {
    val out = mutableListOf<DayRow>()
    var last: LatLon? = null
    for (row in rows) {
        when (row) {
            is DayRow.Stop, is DayRow.Stay -> {
                val here = when (row) {
                    is DayRow.Stop -> coordinate(row.place.latitude, row.place.longitude)
                    is DayRow.Stay -> coordinate(row.stay.latitude, row.stay.longitude)
                    else -> null
                }
                val from = last
                if (from != null && here != null && metersBetween(from, here) > NEXT_DOOR_METERS) {
                    out += DayRow.Leg(from, here, key = "leg-${row.key}")
                }
                // Somewhere with no coordinates breaks the chain: a distance from the stop before
                // it would be wrong.
                last = here
            }

            is DayRow.Journey -> last = coordinate(row.journey.destinationLatitude, row.journey.destinationLongitude)
            else -> Unit
        }
        out += row
    }
    return out
}

/** "2027-01-14" for a date or a date and time, in the time zone it was set in. */
@OptIn(ExperimentalTime::class)
fun dayKey(iso: String?, zone: TimeZone): String? {
    if (iso.isNullOrBlank()) return null
    if (iso.length <= 10) return iso.take(10)
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return iso.take(10)
    return instant.toLocalDateTime(zone).date.toString()
}

/** "15:00" when the value has a time, in the time zone it was set in; null for a bare date or midnight. */
@OptIn(ExperimentalTime::class)
fun clock(iso: String?, zone: TimeZone): String? {
    if (iso == null || iso.length <= 10) return null
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return null
    val time = instant.toLocalDateTime(zone).time
    if (time.hour == 0 && time.minute == 0) return null
    return "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
}

/** The zone a stay or visit was saved in, or [fallback] when it has none (or one this phone doesn't know). */
fun String?.toZone(fallback: TimeZone): TimeZone =
    this?.takeIf { it.isNotBlank() }?.let { runCatching { TimeZone.of(it) }.getOrNull() } ?: fallback

fun coordinate(latitude: String?, longitude: String?): LatLon? {
    val lat = latitude?.toDoubleOrNull() ?: return null
    val lon = longitude?.toDoubleOrNull() ?: return null
    if (lat == 0.0 && lon == 0.0) return null
    return LatLon(lat, lon)
}

/** As the crow flies, on a round Earth. */
fun metersBetween(a: LatLon, b: LatLon): Double {
    val r = 6_371_000.0
    fun rad(d: Double) = d * Math.PI / 180
    val dLat = rad(b.latitude - a.latitude)
    val dLon = rad(b.longitude - a.longitude)
    val h = sin(dLat / 2).pow(2) + cos(rad(a.latitude)) * cos(rad(b.latitude)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}

/** The day the itinerary opens on: today on a trip under way, otherwise the first; 0 (Trip) without days. */
fun CollectionItinerary.firstDay(today: kotlinx.datetime.LocalDate): Int =
    (days.firstOrNull { it.date == today } ?: days.firstOrNull())?.dayNumber ?: 0
