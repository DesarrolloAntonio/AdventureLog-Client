package com.desarrollodroide.adventurelog.core.domain.usecase

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.VisitsRepository
import com.desarrollodroide.adventurelog.core.model.Visit
import com.desarrollodroide.adventurelog.core.model.VisitFormData

/**
 * Brings a location's visits in line with what the form holds.
 *
 * A location cannot be saved with its visits inline - the server rejects that, because a visit
 * needs the id of a location that does not exist yet while it is being created. So the location
 * is saved first and its visits reconciled here, exactly as the web client does.
 *
 * Existing visits are matched by id and updated in place rather than deleted and recreated:
 * activities are attached to a visit, and replacing the visit would take them with it.
 */
class SyncLocationVisitsUseCase(
    private val visitsRepository: VisitsRepository
) {

    /**
     * @param existing what the server currently holds for this location, empty when creating.
     * @param original the form's visits as they were loaded; one left as it was is not sent.
     *   Sending every visit on every save rewrote ones nobody touched - their seconds dropped, a
     *   missing timezone filled in (measured).
     * @param onCreated each visit the server took, as the form holds it and as the server returned
     *   it, and [onDeleted] each id it let go. Told as they happen, so a caller that has to save
     *   again after a failure knows what was already done.
     * @return the first failure, or Unit when every change went through.
     */
    suspend operator fun invoke(
        locationId: String,
        existing: List<Visit>,
        edited: List<VisitFormData>,
        original: List<VisitFormData> = emptyList(),
        onCreated: (VisitFormData, Visit) -> Unit = { _, _ -> },
        onDeleted: (String) -> Unit = {}
    ): Either<String, Unit> {
        val keptIds = edited.mapNotNull { it.id }.toSet()

        for (visit in existing) {
            if (visit.id !in keptIds) {
                visitsRepository.deleteVisit(visit.id).onFailure { return failure("removed", it) }
                onDeleted(visit.id)
            }
        }

        for (visit in edited) {
            if (visit.startDate.isBlank()) continue

            val visitId = visit.id
            if (visitId != null && original.any { it.id == visitId && it == visit }) continue
            val result = if (visitId == null) {
                visitsRepository.createVisit(locationId, visit).also {
                    if (it is Either.Right) onCreated(visit, it.value)
                }
            } else {
                visitsRepository.updateVisit(visitId, locationId, visit)
            }
            result.onFailure {
                return failure(if (visitId == null) "added" else "updated", it)
            }
        }

        return Either.Right(Unit)
    }

    private fun failure(action: String, reason: Any) =
        Either.Left("The location was saved, but a visit could not be $action ($reason).")

    private inline fun <L, R> Either<L, R>.onFailure(block: (L) -> Unit) {
        if (this is Either.Left) block(value)
    }
}
