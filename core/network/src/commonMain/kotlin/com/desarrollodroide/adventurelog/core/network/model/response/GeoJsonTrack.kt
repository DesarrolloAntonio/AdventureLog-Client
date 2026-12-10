package com.desarrollodroide.adventurelog.core.network.model.response

import com.desarrollodroide.adventurelog.core.model.TrackLine
import com.desarrollodroide.adventurelog.core.model.TrackPoint
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * The lines of a GPX attachment's `geojson`.
 *
 * A 0.14 server sends a FeatureCollection with one LineString per track segment, points as
 * [longitude, latitude, elevation]. A Feature, a bare geometry, a GeometryCollection and a
 * MultiLineString are read as well; points, polygons and anything malformed are skipped, and a
 * line left with fewer than two points is dropped. Never throws: a track that cannot be read must
 * not keep its place from opening (issue #64).
 */
internal fun JsonElement?.toTrackLines(): List<TrackLine> {
    val lines = mutableListOf<TrackLine>()
    collectLines(this, lines, depth = 0)
    return lines
}

/** How deep collections may nest: far past any real file, short of a stack overflow. */
private const val MAX_DEPTH = 8

private fun collectLines(element: JsonElement?, into: MutableList<TrackLine>, depth: Int) {
    val obj = element as? JsonObject ?: return
    if (depth > MAX_DEPTH) return
    when ((obj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content) {
        "FeatureCollection" -> (obj["features"] as? JsonArray)?.forEach { collectLines(it, into, depth + 1) }
        "Feature" -> collectLines(obj["geometry"], into, depth + 1)
        "GeometryCollection" -> (obj["geometries"] as? JsonArray)?.forEach { collectLines(it, into, depth + 1) }
        "LineString" -> line(obj["coordinates"])?.let(into::add)
        "MultiLineString" -> (obj["coordinates"] as? JsonArray)?.forEach { part -> line(part)?.let(into::add) }
    }
}

private fun line(coordinates: JsonElement?): TrackLine? {
    val points = (coordinates as? JsonArray)?.mapNotNull(::point) ?: return null
    return if (points.size >= 2) TrackLine(points) else null
}

private fun point(position: JsonElement): TrackPoint? {
    val values = position as? JsonArray ?: return null
    if (values.size < 2) return null
    val longitude = (values[0] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull ?: return null
    val latitude = (values[1] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull ?: return null
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return TrackPoint(latitude = latitude, longitude = longitude)
}
