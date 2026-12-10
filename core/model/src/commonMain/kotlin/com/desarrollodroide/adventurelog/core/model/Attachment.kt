package com.desarrollodroide.adventurelog.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class Attachment(
    val id: String,
    val file: String,
    val extension: String,
    val name: String? = null,
    val user: String,  // UUID String
    /**
     * A GPX file's track as the server read it, one line per segment; empty for any other file.
     *
     * Never serialized: a place travels as JSON inside navigation routes, where a long track would
     * not fit (issue #64). Only a place that came from the server carries it.
     */
    @Transient
    val track: List<TrackLine> = emptyList(),
)

/** One unbroken line of a GPX track. */
data class TrackLine(val points: List<TrackPoint>)

/** A point of a track, in degrees. */
data class TrackPoint(val latitude: Double, val longitude: Double)

/** The lines of every GPX file attached to the place. */
val Location.tracks: List<TrackLine>
    get() = attachments.flatMap { it.track }
