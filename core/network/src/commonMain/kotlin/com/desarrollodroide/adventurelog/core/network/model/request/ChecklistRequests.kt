package com.desarrollodroide.adventurelog.core.network.model.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** One line of a checklist as the server wants it: a name and whether it is ticked. */
@Serializable
data class ChecklistItemRequest(
    @SerialName("name")
    val name: String,
    @SerialName("is_checked")
    val isChecked: Boolean = false
)

@Serializable
data class ChecklistRequest(
    @SerialName("name")
    val name: String,
    // No default: an empty list equal to it was left out, and 0.14 then keeps the old lines on an
    // edit and refuses a new checklist (measured).
    @SerialName("items")
    val items: List<ChecklistItemRequest>,
    @SerialName("date")
    val date: JsonElement? = null,
    // No default - see NoteRequest: `false` equal to the default was left out of the body.
    @SerialName("is_public")
    val isPublic: Boolean,
    @SerialName("collection")
    val collection: String? = null
)
