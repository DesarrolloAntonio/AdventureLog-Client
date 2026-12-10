package com.desarrollodroide.adventurelog.feature.ui.map

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.desarrollodroide.adventurelog.core.model.TrackLine

/**
 * GPX tracks as lines on a map (issue #64: the server sent them, and nothing drew them). The
 * app's colour, wide enough to follow over a busy basemap.
 */
@Composable
fun rememberTrackPolylines(tracks: List<TrackLine>): List<MapPolyline> {
    val color = MaterialTheme.colorScheme.primary
    return remember(tracks, color) {
        tracks.map { line -> MapPolyline(points = line.geoPoints(), color = color, width = 4.dp) }
    }
}

/** Every point of the tracks, for framing the camera around them. */
fun List<TrackLine>.geoPoints(): List<GeoPoint> = flatMap { it.geoPoints() }

private fun TrackLine.geoPoints(): List<GeoPoint> = points.map { GeoPoint(it.latitude, it.longitude) }
