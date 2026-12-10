package com.desarrollodroide.adventurelog.core.network.model.response

import com.desarrollodroide.adventurelog.core.model.Attachment
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * A GPX file also comes with `geojson`, its track parsed into a GeoJSON object. It is kept as raw
 * JSON and read by [toTrackLines], which turns any shape it does not expect into no track: read
 * as a string, it once made every collection holding a GPX fail to open (issue #64).
 */
@Serializable
data class AttachmentDTO(
    @SerialName("id")
    val id: String,

    @SerialName("file")
    val file: String,

    @SerialName("extension")
    val extension: String,

    @SerialName("name")
    val name: String? = null,

    @SerialName("user")
    val user: String,  // UUID String

    @SerialName("geojson")
    val geojson: JsonElement? = null,
)

fun AttachmentDTO.toDomainModel(): Attachment = Attachment(
    id = id,
    file = file,
    extension = extension,
    name = name,
    user = user,
    track = geojson.toTrackLines(),
)
