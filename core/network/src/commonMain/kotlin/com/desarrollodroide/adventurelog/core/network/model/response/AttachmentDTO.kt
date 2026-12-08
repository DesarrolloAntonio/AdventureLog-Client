package com.desarrollodroide.adventurelog.core.network.model.response

import com.desarrollodroide.adventurelog.core.model.Attachment
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A GPX file also comes with `geojson`, its track parsed into a GeoJSON object. It is left out on
 * purpose: nothing draws it, and a place travels as JSON inside navigation routes, where a long
 * track would not fit (issue #64 - it was read as a string, so every collection holding a GPX
 * failed to open).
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
)

fun AttachmentDTO.toDomainModel(): Attachment = Attachment(
    id = id,
    file = file,
    extension = extension,
    name = name,
    user = user,
)
