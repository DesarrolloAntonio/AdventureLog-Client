package com.desarrollodroide.adventurelog.core.network.model

import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.network.ktor.defaultJson
import com.desarrollodroide.adventurelog.core.network.model.response.LocationDTO
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A GPX attachment comes back with its track already parsed: `geojson` is a JSON object, not a
 * string (issue #64 - every collection holding one failed to open). The shape below is what a
 * 0.14 server answered for a three-point track. Nothing shows the track, and a place travels as
 * JSON inside navigation routes, so a long track must not ride along with it.
 */
class AttachmentGeojsonTest {

    private fun location(attachment: String) = """
        {
          "id": "l1", "name": "Hallstatt",
          "created_at": "2026-12-08T00:00:00Z", "updated_at": "2026-12-08T00:00:00Z",
          "user": {"uuid": "u1", "username": "jdoe"},
          "attachments": [$attachment]
        }
    """.trimIndent()

    @Test
    fun `a place with a GPX attachment decodes and leaves its track behind`() {
        val dto = defaultJson.decodeFromString<LocationDTO>(
            location(
                """
                {
                  "id": "a1", "file": "https://example.org/media/attachments/a1.gpx",
                  "extension": "gpx", "name": "Walk", "user": "u1",
                  "geojson": {"type": "FeatureCollection", "features": [{"type": "Feature",
                    "geometry": {"type": "LineString", "coordinates": [[13.6493, 47.5622, 511.0], [13.651, 47.563, 515.0]]},
                    "properties": {"name": "Walk"}}]}
                }
                """.trimIndent()
            )
        )

        val place = dto.toDomainModel()

        assertEquals("gpx", place.attachments.single().extension)
        val asRouted = defaultJson.encodeToString(Location.serializer(), place)
        assertFalse(asRouted.contains("LineString"), asRouted)
    }

    @Test
    fun `an attachment that is not a track decodes`() {
        val dto = defaultJson.decodeFromString<LocationDTO>(
            location(
                """
                {
                  "id": "a2", "file": "https://example.org/media/attachments/a2.pdf",
                  "extension": "pdf", "name": "Tickets", "user": "u1", "geojson": null
                }
                """.trimIndent()
            )
        )

        assertEquals("pdf", dto.toDomainModel().attachments.single().extension)
    }
}
