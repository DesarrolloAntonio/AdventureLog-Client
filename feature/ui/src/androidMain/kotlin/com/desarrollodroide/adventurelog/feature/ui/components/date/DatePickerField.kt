package com.desarrollodroide.adventurelog.feature.ui.components.date

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.adventurelog.core.common.utils.formatDateForDisplay
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/**
 * A date chosen from a calendar, with its label always in view.
 *
 * The note, checklist and stay forms asked for dates typed as "YYYY-MM-DD" into a text field whose
 * label was its placeholder - so once a date was in, nothing said which date it was ("2026-10-10",
 * "2026-10-13" side by side on the stay form), and a typo went to the server as it was.
 *
 * [value] and what [onValueChange] receives are `yyyy-MM-dd`, or "" for no date. With [withTime]
 * a time can be set too, and they are `yyyy-MM-ddTHH:mm` once it is: a stay's check-in from 15:00.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalTime::class)
@Composable
fun DatePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** The first day that can be picked, `yyyy-MM-dd`: a check-out not before its check-in. */
    earliest: String? = null,
    /** Offers a time beside the date. */
    withTime: Boolean = false
) {
    var picking by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    val day = value.take(10)
    val time = value.substringAfter('T', "").take(5)

    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, bottom = 4.dp)
        )
        // Outlined like the form's text fields, so a date reads as one more field of the form.
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = androidx.compose.ui.graphics.Color.Transparent,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(55.dp)
                .clickable(role = Role.Button, onClickLabel = "Choose $label") { picking = true }
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (day.isBlank()) "Not set" else formatDateForDisplay(day),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (day.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (withTime && day.isNotBlank()) {
                    TextButton(onClick = { pickingTime = true }, shapes = ButtonDefaults.shapes()) {
                        Text(time.ifBlank { "Add time" })
                    }
                }
                if (day.isNotBlank()) {
                    IconButton(onClick = { onValueChange("") }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Default.Close, contentDescription = "Clear $label", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    if (picking) {
        fun millis(d: String?) = d?.takeIf { it.isNotBlank() }?.let {
            runCatching { LocalDate.parse(it.take(10)).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }.getOrNull()
        }
        val from = millis(earliest)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = millis(day),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = from == null || utcTimeMillis >= from
            }
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                Button(shapes = ButtonDefaults.shapes(), onClick = {
                    picking = false
                    // The picker's millis are that day at 00:00 UTC; read in UTC, never the device zone.
                    state.selectedDateMillis?.let {
                        val picked = Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date.toString()
                        // A new day keeps the time already set.
                        onValueChange(if (withTime && time.isNotBlank()) "${picked}T$time" else picked)
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }, shapes = ButtonDefaults.shapes()) { Text("Cancel") } }
        ) {
            DatePicker(state = state)
        }
    }

    if (pickingTime) {
        TimePickerDialog(
            onDismiss = { pickingTime = false },
            onConfirm = { hour, minute ->
                pickingTime = false
                onValueChange("${day}T${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}")
            },
            initialHour = time.take(2).toIntOrNull() ?: 12,
            initialMinute = time.drop(3).take(2).toIntOrNull() ?: 0
        )
    }
}
