package com.desarrollodroide.adventurelog.feature.collections.ui.views

import com.desarrollodroide.adventurelog.feature.ui.components.CookieBadge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.adventurelog.core.model.Collection
import com.desarrollodroide.adventurelog.core.model.ItineraryItemKind
import com.desarrollodroide.adventurelog.feature.collections.ui.state.CollectionItinerary
import com.desarrollodroide.adventurelog.feature.collections.ui.state.ItineraryDay
import com.desarrollodroide.adventurelog.feature.collections.ui.state.ItineraryItem
import com.desarrollodroide.adventurelog.feature.ui.theme.AdventureType

/**
 * The trip laid out a day at a time, as Claude Design's 3a draws it: a bar of days with Trip
 * first, then the day picked. Trip holds what belongs to no one day - the trip-wide notes and
 * lists, 0.14's Ideas, and what the trip holds that no day has yet - and the offer to build the
 * plan from the dates the records already have.
 *
 * Every day of the window has its button, the empty ones included: an empty Thursday in the
 * middle of a fortnight is information, and the day says so.
 */
@Composable
fun CollectionItineraryView(
    collection: Collection,
    itinerary: CollectionItinerary,
    /** 0 for Trip, otherwise the day's number. */
    selection: Int,
    onSelect: (Int) -> Unit,
    isWorking: Boolean,
    onAutoGenerate: () -> Unit,
    onAddToDay: (date: String?, label: String) -> Unit,
    onAddToPlan: (kind: ItineraryItemKind, itemId: String, date: String?) -> Unit,
    actions: TripDayActions,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (itinerary.days.isEmpty()) {
            NoDatesCard()
            return@Column
        }

        TripDayBar(days = itinerary.days, selection = selection, onSelect = onSelect, modifier = Modifier.padding(bottom = 6.dp))

        val day = itinerary.days.firstOrNull { it.dayNumber == selection }
        if (day != null) {
            TripDay(day = day, collection = collection, actions = actions)
            return@Column
        }

        if (itinerary.isEmpty && itinerary.canAutoGenerate) {
            AutoGenerateCard(isWorking = isWorking, onAutoGenerate = onAutoGenerate)
        }

        TripWideCard(
            items = itinerary.tripContext,
            onAdd = { onAddToDay(null, "the whole trip") },
            onRemove = actions.onRemoveEntry
        )

        if (itinerary.ideas.isNotEmpty()) {
            IdeasCard(items = itinerary.ideas, onRemove = actions.onRemoveEntry)
        }

        NotInPlanCard(collection = collection, itinerary = itinerary, onAddToPlan = onAddToPlan, actions = actions)
    }
}

/**
 * Places, journeys and stays the trip holds that no day has yet - added after the plan was laid
 * out, or before there was one. Without this they were nowhere on the itinerary. Each goes on a
 * day from its own button.
 */
@Composable
private fun NotInPlanCard(
    collection: Collection,
    itinerary: CollectionItinerary,
    onAddToPlan: (ItineraryItemKind, String, String?) -> Unit,
    actions: TripDayActions,
) {
    val planned = collection.itinerary.map { it.itemId }.toSet()
    data class Unplanned(val kind: ItineraryItemKind, val id: String, val title: String, val subtitle: String?, val open: () -> Unit)
    val unplanned =
        collection.locations.filter { place -> place.id !in planned && place.visits.none { it.id in planned } }
            .map { Unplanned(ItineraryItemKind.LOCATION, it.id, it.name, it.location?.takeIf(String::isNotBlank)) { actions.onOpenPlace(it) } } +
            collection.transportations.filter { it.id !in planned }.map { leg ->
                val route = listOfNotNull(leg.fromLocation, leg.toLocation).filter { it.isNotBlank() }.takeIf { it.size == 2 }?.joinToString(" → ")
                Unplanned(ItineraryItemKind.TRANSPORTATION, leg.id, leg.name, route) { actions.onEditJourney(leg) }
            } +
            collection.lodging.filter { it.id !in planned }
                .map { Unplanned(ItineraryItemKind.LODGING, it.id, it.name, it.location?.takeIf(String::isNotBlank)) { actions.onEditStay(it) } }
    if (unplanned.isEmpty()) return

    ItineraryCard {
        Text(
            text = "Not in the plan",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "On the trip, on no day yet",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        unplanned.forEach { item ->
            var menu by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = item.open),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KindIcon(item.kind)
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    item.subtitle?.let {
                        Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(
                            imageVector = Icons.Default.EventAvailable,
                            contentDescription = "Put ${item.title} on a day",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        // Server 0.14 takes only notes and lists for the whole trip; these are places, journeys and stays.
                        if (!itinerary.plannedByDays) {
                            DropdownMenuItem(text = { Text("The whole trip") }, onClick = { menu = false; onAddToPlan(item.kind, item.id, null) })
                        }
                        itinerary.days.forEach { day ->
                            DropdownMenuItem(
                                text = { Text(dayLabel(day)) },
                                onClick = { menu = false; onAddToPlan(item.kind, item.id, day.date.toString()) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Fri 15 Jan · Day 2", or the day's own name where it has one. */
internal fun dayLabel(day: ItineraryDay): String {
    val date = "${TripDates.weekday(day.date, short = true)} ${day.date.dayOfMonth} ${TripDates.month(day.date, short = true)}"
    return if (day.name.isBlank()) "$date · Day ${day.dayNumber}" else "$date · ${day.name}"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutoGenerateCard(isWorking: Boolean, onAutoGenerate: () -> Unit) {
    ItineraryCard {
        Text(
            text = "Build it from the dates you already have",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "This collection has dated records but nothing on the itinerary yet. " +
                "They can be laid out across the days of the trip in one go.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onAutoGenerate, enabled = !isWorking, shapes = ButtonDefaults.shapes()) {
            if (isWorking) {
                LoadingIndicator(modifier = Modifier.size(24.dp), color = LocalContentColor.current)
            } else {
                Text("Build the itinerary")
            }
        }
    }
}

/**
 * What belongs to the whole trip rather than one day of it, the web's "Trip-wide". Empty, it is a
 * single line to add something, as the web shows the section only when it has something in it.
 */
@Composable
private fun TripWideCard(
    items: List<ItineraryItem>,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit
) {
    if (items.isEmpty()) {
        TextButton(onClick = onAdd) {
            Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add something for the whole trip")
        }
        return
    }
    ItineraryCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Trip-wide",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "For the whole trip, not one day of it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AddButton(onAdd)
        }
        items.forEach { ItemRow(it, onRemove) }
    }
}

/** 0.14's Ideas: on the trip, on no day yet. Shown only when there are some. */
@Composable
private fun IdeasCard(items: List<ItineraryItem>, onRemove: (String) -> Unit) {
    ItineraryCard {
        Text(
            text = "Ideas",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "On the trip, not on a day yet",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        items.forEach { ItemRow(it, onRemove) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ItemRow(item: ItineraryItem, onRemove: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        KindIcon(item.kind)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            item.subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = { onRemove(item.entryId) }, shapes = IconButtonDefaults.shapes()) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Take ${item.title} off this day",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** The kind in a tonal rounded square, as the sheets' rows carry their icons. */
@Composable
private fun KindIcon(kind: ItineraryItemKind) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = when (kind) {
                ItineraryItemKind.LOCATION, ItineraryItemKind.VISIT -> Icons.Default.Place
                ItineraryItemKind.TRANSPORTATION -> Icons.Default.Flight
                ItineraryItemKind.LODGING -> Icons.Default.Hotel
                ItineraryItemKind.NOTE -> Icons.AutoMirrored.Filled.Notes
                ItineraryItemKind.CHECKLIST -> Icons.Default.Checklist
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddButton(onAdd: () -> Unit) {
    FilledTonalIconButton(onClick = onAdd, shapes = IconButtonDefaults.shapes()) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Add something here",
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NoDatesCard() {
    ItineraryCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CookieBadge(icon = Icons.Default.Timeline, container = MaterialTheme.colorScheme.secondaryContainer, content = MaterialTheme.colorScheme.onSecondaryContainer, size = 72.dp)
            Text(
                text = "This trip has no dates",
                style = AdventureType.display(28.sp),
                textAlign = TextAlign.Center
            )
            Text(
                text = "An itinerary is a set of days. Give the collection a start and an end " +
                    "date and they appear here.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ItineraryCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        // Lowest, as the collection page's own cards are; 24dp, as its ticket nearly is.
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}
