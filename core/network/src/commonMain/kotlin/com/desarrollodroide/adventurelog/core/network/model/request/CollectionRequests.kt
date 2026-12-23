package com.desarrollodroide.adventurelog.core.network.model.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class CreateCollectionRequest(
    val name: String,
    val description: String,
    @SerialName("is_public")
    val isPublic: Boolean,
    @SerialName("start_date")
    val startDate: String? = null,
    @SerialName("end_date")
    val endDate: String? = null,
    // A link typed while creating a collection had nowhere to go and was dropped.
    @SerialName("link")
    val link: String? = null
)

@Serializable
data class UpdateCollectionRequest(
    val name: String? = null,
    val description: String? = null,
    @SerialName("is_public")
    val isPublic: Boolean? = null,
    @SerialName("start_date")
    val startDate: JsonElement? = null,
    @SerialName("end_date")
    val endDate: JsonElement? = null,
    val link: JsonElement? = null,
    /** How many days the trip has. Only for a server that asked for it - see KtorCollectionApi. */
    @SerialName("day_count")
    val dayCount: Int? = null
)
