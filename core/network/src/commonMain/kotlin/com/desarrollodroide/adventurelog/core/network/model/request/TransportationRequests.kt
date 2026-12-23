package com.desarrollodroide.adventurelog.core.network.model.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Body for POST/PATCH /api/transportations/.
 *
 * Optional fields are nullable and omitted when null - the server rejects empty strings for
 * `date`, `end_date` and the timezone choices, and treats a missing key as "leave as it is", so
 * an emptied date or place goes out as [orCleared] leaves it.
 */
@Serializable
data class TransportationRequest(
    @SerialName("type")
    val type: String,

    @SerialName("name")
    val name: String,

    @SerialName("description")
    val description: String? = null,

    @SerialName("rating")
    val rating: Double? = null,

    @SerialName("link")
    val link: String? = null,

    @SerialName("date")
    val date: JsonElement? = null,

    @SerialName("end_date")
    val endDate: JsonElement? = null,

    @SerialName("start_timezone")
    val startTimezone: String? = null,

    @SerialName("end_timezone")
    val endTimezone: String? = null,

    @SerialName("flight_number")
    val flightNumber: String? = null,

    @SerialName("from_location")
    val fromLocation: String? = null,

    @SerialName("to_location")
    val toLocation: String? = null,

    @SerialName("origin_latitude")
    val originLatitude: JsonElement? = null,

    @SerialName("origin_longitude")
    val originLongitude: JsonElement? = null,

    @SerialName("destination_latitude")
    val destinationLatitude: JsonElement? = null,

    @SerialName("destination_longitude")
    val destinationLongitude: JsonElement? = null,

    // No default - see NoteRequest.
    @SerialName("is_public")
    val isPublic: Boolean,

    @SerialName("collection")
    val collection: String? = null
)
