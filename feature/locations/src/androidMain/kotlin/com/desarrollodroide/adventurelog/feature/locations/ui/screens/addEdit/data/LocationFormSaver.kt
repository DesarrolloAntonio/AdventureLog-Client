package com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data

import androidx.compose.runtime.saveable.Saver
import com.desarrollodroide.adventurelog.feature.ui.components.formSaver

/** Keeps the place form across a process death. */
val LocationFormSaver: Saver<LocationFormData, String> = formSaver(LocationFormData.serializer())
