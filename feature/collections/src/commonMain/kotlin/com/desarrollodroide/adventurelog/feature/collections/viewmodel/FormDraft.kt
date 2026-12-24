package com.desarrollodroide.adventurelog.feature.collections.viewmodel

import androidx.lifecycle.SavedStateHandle
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * What was typed in a form, kept where Android gives it back when it closes the app in the
 * background to free memory. The forms came back empty.
 *
 * Only what was typed: a form just opened keeps nothing, so it comes back as the server has it.
 */
internal class FormDraft<T : Any>(private val handle: SavedStateHandle, private val serializer: KSerializer<T>) {

    fun keep(typed: T) {
        handle[KEY] = json.encodeToString(serializer, typed)
    }

    fun restore(): T? =
        handle.get<String>(KEY)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    private companion object {
        /** The handle also holds the route's arguments, under their own names. */
        const val KEY = "form_draft"
        val json = Json { ignoreUnknownKeys = true }
    }
}
