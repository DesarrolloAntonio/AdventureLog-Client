package com.desarrollodroide.adventurelog.core.network.model

import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.TrackPoint
import com.desarrollodroide.adventurelog.core.model.tracks
import com.desarrollodroide.adventurelog.core.network.ktor.defaultJson
import com.desarrollodroide.adventurelog.core.network.model.response.LocationDTO
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A GPX attachment comes back with its track already parsed: `geojson` is a JSON object, not a
 * string (issue #64 - every collection holding one failed to open, and then the track was never
 * drawn). A 0.14 server sends a FeatureCollection with one LineString per track segment, points as
 * [longitude, latitude, elevation], and drops the waypoints. A place also travels as JSON inside
 * navigation routes, so the track must not ride along there.
 */
class AttachmentGeojsonTest {

    private fun place(geojson: String, extension: String = "gpx"): Location =
        defaultJson.decodeFromString<LocationDTO>(
            """
            {
              "id": "l1", "name": "Vinicunca",
              "created_at": "2026-12-08T00:00:00Z", "updated_at": "2026-12-08T00:00:00Z",
              "user": {"uuid": "u1", "username": "jdoe"},
              "attachments": [{
                "id": "a1", "file": "https://example.org/media/attachments/a1.$extension",
                "extension": "$extension", "name": "Walk", "user": "u1", "geojson": $geojson
              }]
            }
            """.trimIndent()
        ).toDomainModel()

    /** What a 0.14 server answered for a GPX of two tracks, the first in two segments. */
    private val serverTrack = """
        {"type": "FeatureCollection", "features": [
          {"type": "Feature", "properties": {"name": "Ascent"},
           "geometry": {"type": "LineString", "coordinates": [[-71.326, -13.842, 4300.0], [-71.3201, -13.8477, 4480.5]]}},
          {"type": "Feature", "properties": {"name": "Ascent"},
           "geometry": {"type": "LineString", "coordinates": [[-71.312, -13.858, 4300.0], [-71.303, -13.8697, 5200.0]]}},
          {"type": "Feature", "properties": {"name": "Red Valley"},
           "geometry": {"type": "LineString", "coordinates": [[-71.303, -13.8697], [-71.29, -13.864]]}}
        ]}
    """.trimIndent()

    @Test
    fun `a GPX track is read as one line per segment with latitude first`() {
        val lines = place(serverTrack).tracks

        assertEquals(3, lines.size)
        assertEquals(
            listOf(TrackPoint(latitude = -13.842, longitude = -71.326), TrackPoint(-13.8477, -71.3201)),
            lines[0].points,
        )
        assertEquals(TrackPoint(-13.864, -71.29), lines[2].points.last())
    }

    @Test
    fun `a place routed as JSON leaves its track behind`() {
        val place = place(serverTrack)
        assertTrue(place.tracks.isNotEmpty())

        val asRouted = defaultJson.encodeToString(Location.serializer(), place)

        assertFalse(asRouted.contains("-71.3201"), asRouted)
        assertFalse(asRouted.contains("\"track\""), asRouted)
        assertEquals("gpx", defaultJson.decodeFromString(Location.serializer(), asRouted).attachments.single().extension)
    }

    @Test
    fun `other GeoJSON shapes of a line are read too`() {
        val multi = """{"type": "MultiLineString", "coordinates": [[[1.0, 2.0], [3.0, 4.0]], [[5.0, 6.0], [7.0, 8.0]]]}"""
        val feature = """{"type": "Feature", "geometry": {"type": "LineString", "coordinates": [[1.0, 2.0], [3.0, 4.0]]}}"""

        assertEquals(listOf(TrackPoint(6.0, 5.0), TrackPoint(8.0, 7.0)), place(multi).tracks[1].points)
        assertEquals(listOf(TrackPoint(2.0, 1.0), TrackPoint(4.0, 3.0)), place(feature).tracks.single().points)
    }

    @Test
    fun `anything that is not a drawable line gives no track and the place still opens`() {
        val unreadable = listOf(
            "null",
            "\"a string\"",
            "[]",
            """{"type": "Point", "coordinates": [1.0, 2.0]}""",
            """{"type": "LineString", "coordinates": [[1.0, 2.0]]}""",
            """{"type": "LineString", "coordinates": [["x", 2.0], [3.0]]}""",
            """{"type": "LineString", "coordinates": [[1.0, 95.0], [3.0, 4.0]]}""",
            """{"type": "FeatureCollection", "features": [{"type": "Feature", "geometry": null}]}""",
        )
        for (geojson in unreadable) {
            val place = place(geojson)
            assertEquals(1, place.attachments.size, geojson)
            assertTrue(place.tracks.isEmpty(), geojson)
        }
    }

    @Test
    fun `an attachment that is not a track decodes`() {
        val place = place("null", extension = "pdf")

        assertEquals("pdf", place.attachments.single().extension)
        assertTrue(place.tracks.isEmpty())
    }
}
