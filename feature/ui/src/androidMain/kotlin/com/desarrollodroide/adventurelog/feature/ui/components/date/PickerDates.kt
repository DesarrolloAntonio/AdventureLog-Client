package com.desarrollodroide.adventurelog.feature.ui.components.date

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/**
 * The day a Material date picker's millis stand for.
 *
 * The picker gives that day at 00:00 UTC, so it is read in UTC: read in the phone's zone, anyone
 * west of Greenwich got the day before the one they tapped.
 */
fun pickedDay(millis: Long): LocalDate =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date

/** [day] (`yyyy-MM-dd`, with or without a time) as a date picker takes it, or null for no date. */
fun pickerMillis(day: String?): Long? = day?.takeIf { it.isNotBlank() }?.let {
    runCatching { LocalDate.parse(it.take(10)).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }.getOrNull()
}
