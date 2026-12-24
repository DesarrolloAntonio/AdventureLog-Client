package com.desarrollodroide.adventurelog.feature.ui.components

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

private val formJson = Json { ignoreUnknownKeys = true }

/**
 * Keeps a form across a process death as one JSON string: a half-filled form came back empty after
 * the system killed the app in the background (measured).
 */
fun <T : Any> formSaver(serializer: KSerializer<T>): Saver<T, String> = Saver(
    save = { formJson.encodeToString(serializer, it) },
    restore = { runCatching { formJson.decodeFromString(serializer, it) }.getOrNull() }
)
