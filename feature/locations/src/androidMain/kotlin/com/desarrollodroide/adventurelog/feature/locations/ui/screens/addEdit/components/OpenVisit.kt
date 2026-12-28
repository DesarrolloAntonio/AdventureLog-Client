package com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components

import androidx.compose.runtime.saveable.Saver
import com.desarrollodroide.adventurelog.core.model.VisitFormData
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData
import com.desarrollodroide.adventurelog.feature.ui.components.formSaver
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable

/**
 * The visit in the date fields of the place form, until Add or Update puts it in the list. The form
 * holds it, and not the section, so saving the place can take it along: it was dropped without a word.
 */
@Serializable
data class OpenVisit(
    val visit: VisitFormData = VisitFormData(timezone = TimeZone.currentSystemDefault().id),
    /** The position of the visit being changed, or null for a new one. */
    val editingIndex: Int? = null
)

/** Keeps the open visit across a process death, as the rest of the form. */
val OpenVisitSaver: Saver<OpenVisit, String> = formSaver(OpenVisit.serializer())

/** Whether there is anything in it to lose. The time zone and "All day" alone are not a visit. */
internal fun OpenVisit.isTouched(visits: List<VisitFormData>): Boolean {
    val original = editingIndex?.let(visits::getOrNull)
    if (original != null) return visit != original
    return visit.startDate.isNotEmpty() || !visit.endDate.isNullOrEmpty() ||
        !visit.startTime.isNullOrEmpty() || !visit.endTime.isNullOrEmpty() || visit.notes.isNotBlank()
}

/** What the visit still needs before it can be saved, said to the user; null when nothing. */
internal fun OpenVisit.missing(): String? = when {
    visit.startDate.isEmpty() -> "Pick the start date of the visit, or clear it"
    !visit.isAllDay && (visit.startTime.isNullOrEmpty() || visit.endTime.isNullOrEmpty()) ->
        "Set the start and end time of the visit, or turn on All day"
    else -> null
}

/** The form after Add or Update. */
internal fun LocationFormData.withOpenVisit(open: OpenVisit): LocationFormData =
    copy(visits = visits.withVisitSaved(open.editingIndex, open.visit))
