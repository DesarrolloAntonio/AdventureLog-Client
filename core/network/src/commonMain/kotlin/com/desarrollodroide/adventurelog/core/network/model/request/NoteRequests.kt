package com.desarrollodroide.adventurelog.core.network.model.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * The body /api/notes/ expects.
 *
 * The server rejects an empty string for `date`, the same way it rejected "UTC" as a timezone on
 * transportations: an emptied one goes out as [orCleared] leaves it.
 */
@Serializable
data class NoteRequest(
    @SerialName("name")
    val name: String,
    @SerialName("content")
    val content: String,
    @SerialName("date")
    val date: JsonElement? = null,
    // No default: the client leaves out any field equal to its default, so `false` never went out
    // and a note could not be made private again (measured).
    @SerialName("is_public")
    val isPublic: Boolean,
    @SerialName("collection")
    val collection: String? = null
)
