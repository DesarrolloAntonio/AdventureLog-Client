package com.desarrollodroide.adventurelog.core.network.model.request

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * An optional field of a request, for when the form holds nothing in it.
 *
 * The client leaves Kotlin nulls out of the body and the server refuses "" for a date or a number,
 * so an emptied field was not sent at all and the server kept the old value. [clearing] (an edit)
 * sends JSON null, which empties it; a new item has nothing to empty and leaves the field out.
 */
internal fun String?.orCleared(clearing: Boolean): JsonElement? =
    if (isNullOrBlank()) JsonNull.takeIf { clearing } else JsonPrimitive(this)

internal fun Double?.orCleared(clearing: Boolean): JsonElement? =
    if (this == null) JsonNull.takeIf { clearing } else JsonPrimitive(this)
