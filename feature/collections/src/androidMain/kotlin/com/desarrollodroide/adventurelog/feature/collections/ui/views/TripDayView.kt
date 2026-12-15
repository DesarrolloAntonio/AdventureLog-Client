package com.desarrollodroide.adventurelog.feature.collections.ui.views

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.rememberAsyncImagePainter
import com.desarrollodroide.adventurelog.core.model.Checklist
import com.desarrollodroide.adventurelog.core.model.Collection
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.Lodging
import com.desarrollodroide.adventurelog.core.model.MarkdownBlock
import com.desarrollodroide.adventurelog.core.model.Note
import com.desarrollodroide.adventurelog.core.model.Transportation
import com.desarrollodroide.adventurelog.core.model.Visit
import com.desarrollodroide.adventurelog.core.model.parseMarkdown
import com.desarrollodroide.adventurelog.feature.collections.ui.state.DayRow
import com.desarrollodroide.adventurelog.feature.collections.ui.state.ItineraryDay
import com.desarrollodroide.adventurelog.feature.collections.ui.state.StayPill
import com.desarrollodroide.adventurelog.feature.collections.ui.state.clock
import com.desarrollodroide.adventurelog.feature.collections.ui.state.dayRows
import com.desarrollodroide.adventurelog.feature.collections.ui.state.toZone
import com.desarrollodroide.adventurelog.feature.ui.components.LocationPlaceholder
import com.desarrollodroide.adventurelog.feature.ui.components.MarkdownText
import com.desarrollodroide.adventurelog.feature.ui.components.bleedHorizontally
import com.desarrollodroide.adventurelog.feature.ui.di.LocalImageLoader
import com.desarrollodroide.adventurelog.feature.ui.theme.AdventureType
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** What the rows of a day open and do. */
class TripDayActions(
    val onOpenPlace: (Location) -> Unit,
    val onEditStay: (Lodging) -> Unit,
    val onEditJourney: (Transportation) -> Unit,
    val onEditNote: (Note) -> Unit,
    val onEditList: (Checklist) -> Unit,
    val onRemoveEntry: (String) -> Unit,
    val onAdd: () -> Unit,
    val onFindNearby: () -> Unit,
)

/** Text at 150 % and up: the day bar keeps only numbers and a stop stacks its photo. */
@Composable
private fun largeText(): Boolean = LocalDensity.current.fontScale >= 1.5f

/**
 * The days of a trip as a connected group: Trip first (what belongs to no one day), then one
 * button per day. The day picked rounds off and fills in primary, with a check. It scrolls on a
 * long trip, which is why it is not the equal-width [ConnectedChoice].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TripDayBar(
    days: List<ItineraryDay>,
    selection: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val large = largeText()
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (selection - 1).coerceAtLeast(0))
    LaunchedEffect(selection) { state.animateScrollToItem((selection - 1).coerceAtLeast(0)) }
    // Trip, then the days: the index in the bar is the day's number.
    val count = days.size + 1
    LazyRow(
        state = state,
        modifier = modifier.fillMaxWidth().bleedHorizontally(16.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        itemsIndexed(listOf<ItineraryDay?>(null) + days, key = { index, _ -> index }) { index, day ->
            val on = index == selection
            ToggleButton(
                checked = on,
                onCheckedChange = { if (it) onSelect(index) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                    checkedContainerColor = colors.primary,
                    checkedContentColor = colors.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = if (day == null) 12.dp else 14.dp),
                modifier = Modifier.heightIn(min = if (large) 56.dp else 44.dp).semantics {
                    if (day == null) contentDescription = "Whole trip"
                },
            ) {
                if (day == null) {
                    Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, modifier = Modifier.size(20.dp))
                } else {
                    if (on) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = if (large) day.date.dayOfMonth.toString() else "${TripDates.weekday(day.date, short = true)} ${day.date.dayOfMonth}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * One day of a trip, as Claude Design's 3a draws it: the stay opens and closes the day, the places
 * are numbered stops with their photo and the time of the visit, between two of them how far
 * apart they are, journeys and notes are cards read whole.
 */
@Composable
fun TripDay(day: ItineraryDay, collection: Collection, actions: TripDayActions, modifier: Modifier = Modifier) {
    val rows = remember(day, collection) { dayRows(day, collection) }
    Column(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = day.name.ifBlank { "${TripDates.weekday(day.date, short = false)} ${day.date.dayOfMonth} ${TripDates.month(day.date, short = false)}" },
                style = AdventureType.display(26.sp),
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = if (day.name.isBlank()) "Day ${day.dayNumber}" else
                    "Day ${day.dayNumber} · ${TripDates.weekday(day.date, short = false)} ${day.date.dayOfMonth} ${TripDates.month(day.date, short = true)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The line ends on the last mark: an empty day's card hangs under the stay, off the line.
        val lastOnLine = rows.indexOfLast { it !is DayRow.Empty }
        rows.forEachIndexed { index, row ->
            DayRowView(row, first = index == 0, last = index >= lastOnLine, actions = actions)
        }
    }
}

// MARK: Rows

private val NodeSlot = 36.dp
private val NodeSize = 30.dp

@Composable
private fun DayRowView(row: DayRow, first: Boolean, last: Boolean, actions: TripDayActions) {
    val large = largeText()
    when (row) {
        is DayRow.Stay -> Railed(lineTop = !first, lineBottom = !last, nodeTop = 8.dp, node = { StayNode() }) {
            Pressable(row, actions, onClick = { actions.onEditStay(row.stay) }, shape = RoundedCornerShape(18.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                StayStrip(row.stay, row.kicker.text, row.pill)
            }
        }

        is DayRow.Leg -> Railed(lineTop = true, lineBottom = true, nodeTop = 0.dp, node = null) { LegPill(row.meters) }

        is DayRow.Stop -> Railed(lineTop = !first, lineBottom = !last, nodeTop = if (large) 8.dp else 14.dp, node = { StopNode(row.number) }) {
            Pressable(row, actions, onClick = { actions.onOpenPlace(row.place) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                StopCard(row.place, row.visit)
            }
        }

        is DayRow.Journey -> Railed(lineTop = !first, lineBottom = !last, nodeTop = 9.dp, node = {
            RoundNode(TripDates.icon(row.journey.type), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
        }) {
            Pressable(row, actions, onClick = { actions.onEditJourney(row.journey) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                JourneyCard(row.journey)
            }
        }

        is DayRow.NoteCard -> {
            val (fill, ink) = noteTone(row.tone)
            Railed(lineTop = !first, lineBottom = !last, nodeTop = 9.dp, node = { RoundNode(Icons.AutoMirrored.Filled.Notes, fill, ink) }) {
                Pressable(row, actions, onClick = { actions.onEditNote(row.note) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                    NoteCard(row.note, fill, ink)
                }
            }
        }

        is DayRow.ListCard -> Railed(lineTop = !first, lineBottom = !last, nodeTop = 9.dp, node = {
            RoundNode(Icons.Default.Checklist, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
        }) {
            Pressable(row, actions, onClick = { actions.onEditList(row.list) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                ListCard(row.list)
            }
        }

        DayRow.Empty -> Railed(lineTop = false, lineBottom = false, nodeTop = 0.dp, node = null) {
            Box(Modifier.padding(top = 4.dp, bottom = 14.dp)) { EmptyDayCard(actions) }
        }
    }
}

/**
 * A row hung on the day's line: the line down the left, the row's mark on it, then the row. The
 * line is drawn behind the whole row, so it runs its full height without measuring anything twice.
 */
@Composable
private fun Railed(
    lineTop: Boolean,
    lineBottom: Boolean,
    nodeTop: Dp,
    node: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier.fillMaxWidth().drawBehind {
            val x = NodeSlot.toPx() / 2
            val middle = (nodeTop + NodeSlot / 2).toPx()
            val width = 3.dp.toPx()
            if (lineTop) drawLine(line, Offset(x, 0f), Offset(x, middle), width, StrokeCap.Butt)
            if (lineBottom) drawLine(line, Offset(x, middle), Offset(x, size.height), width, StrokeCap.Butt)
        },
    ) {
        Box(Modifier.width(NodeSlot).padding(top = nodeTop), contentAlignment = Alignment.TopCenter) {
            node?.invoke()
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

/**
 * Tap opens what the row shows; a long press offers taking it off the plan, which leaves the
 * thing itself on the trip. Screen readers get the same as an action.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pressable(
    row: DayRow,
    actions: TripDayActions,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val entryId = row.entryId
    Box(modifier) {
        Box(
            Modifier
                .clip(shape)
                .combinedClickable(onClick = onClick, onLongClick = if (entryId != null) ({ menu = true }) else null)
                .semantics {
                    if (entryId != null) {
                        customActions = listOf(CustomAccessibilityAction("Remove from the plan") { actions.onRemoveEntry(entryId); true })
                    }
                },
        ) { content() }
        if (entryId != null) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Remove from the plan") },
                    onClick = { menu = false; actions.onRemoveEntry(entryId) },
                )
            }
        }
    }
}

// MARK: Marks on the line

/** The page behind the line, as a ring round each mark so the line seems to pass under it. */
@Composable
private fun Ringed(shape: Shape, fill: Color, content: @Composable () -> Unit) {
    Box(
        Modifier.size(NodeSlot).clip(shape).background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(NodeSize).clip(shape).background(fill), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun StayNode() {
    Ringed(RoundedCornerShape(12.dp), MaterialTheme.colorScheme.primary) {
        Icon(Icons.Default.Hotel, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StopNode(number: Int) {
    Ringed(MaterialShapes.Cookie9Sided.toShape(), MaterialTheme.colorScheme.secondaryContainer) {
        // In dp, not sp: the mark is a picture of its size, and at 200 % the number outgrew it.
        Text(
            text = "$number",
            fontSize = with(LocalDensity.current) { 13.dp.toSp() },
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun RoundNode(icon: ImageVector, fill: Color, ink: Color) {
    Ringed(CircleShape, fill) { Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(15.dp)) }
}

// MARK: Cards

@Composable
private fun StayStrip(stay: Lodging, kicker: String, pill: StayPill?) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(colors.surfaceContainerLow)
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(kicker, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = colors.onSurfaceVariant)
            Text(stay.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        pill?.let {
            Text(
                text = it.text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                // Leaving is a deadline: the error container, as the design marks it.
                color = if (it.leaving) colors.onErrorContainer else colors.onPrimaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (it.leaving) colors.errorContainer else colors.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun LegPill(meters: Double) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.height(40.dp), contentAlignment = Alignment.CenterStart) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceContainerHigh)
                .heightIn(min = 28.dp)
                .padding(horizontal = 10.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Straighten, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(TripDates.distance(meters), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.onSurface)
            // The phone has no router to ask: this is the distance, never a drive.
            Text("in a straight line", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)
        }
    }
}

/** A place on the day: its photo, name, category and what it is, then the time of the visit and its note. */
@Composable
private fun StopCard(place: Location, visit: Visit?) {
    val large = largeText()
    val colors = MaterialTheme.colorScheme
    val photo: @Composable (Modifier) -> Unit = { frame ->
        val url = place.images.firstOrNull { it.isPrimary }?.image?.takeIf { it.isNotBlank() }
            ?: place.images.firstOrNull()?.image?.takeIf { it.isNotBlank() }
        Box(frame) {
            if (url != null) {
                Image(
                    painter = rememberAsyncImagePainter(model = url, imageLoader = LocalImageLoader.current),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LocationPlaceholder(icon = place.category?.icon, modifier = Modifier.fillMaxSize())
            }
        }
    }
    val text: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(place.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            place.category?.let {
                Text("${it.icon} ${it.displayName}".trim(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)
            }
            place.description?.let(::plainText)?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = if (large) 3 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            val time = visit?.let { clock(it.startDate, it.timezone.toZone(TimeZone.currentSystemDefault())) }
            val note = visit?.notes?.takeIf { it.isNotBlank() }
            if (time != null || note != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 5.dp)) {
                    time?.let { TimeChip(it, colors.primaryContainer, colors.onPrimaryContainer) }
                    note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) }
                }
            }
        }
    }
    if (large) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            photo(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp)))
            text()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            photo(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
            Box(Modifier.weight(1f)) { text() }
        }
    }
}

/** A journey: how and how long, then when it leaves from where and when it gets in where. */
@Composable
private fun JourneyCard(journey: Transportation) {
    val colors = MaterialTheme.colorScheme
    val zone = TimeZone.currentSystemDefault()
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.surfaceContainerLow).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(TripDates.journeyHeader(journey), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
        JourneyEnd(clock(journey.date, journey.startTimezone.toZone(zone)), journey.fromLocation)
        JourneyEnd(clock(journey.endDate, journey.endTimezone.toZone(zone)), journey.toLocation)
    }
}

@Composable
private fun JourneyEnd(time: String?, place: String?) {
    if (time == null && place.isNullOrBlank()) return
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = time.orEmpty(),
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.widthIn(min = 46.dp),
        )
        Text(place.orEmpty(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** A note read whole on its colour, with its time when it has one. */
@Composable
private fun NoteCard(note: Note, fill: Color, ink: Color) {
    Column(
        modifier = Modifier.fillMaxWidth().background(fill).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            clock(note.date, TimeZone.currentSystemDefault())?.let { TimeChip(it, Color.White.copy(alpha = if (fill.luminance() > 0.5f) 0.6f else 0.12f), ink) }
            Text(note.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = ink)
        }
        note.content?.takeIf { it.isNotBlank() }?.let {
            MarkdownText(markdown = it, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.9f))
        }
    }
}

/** A list on the day: its name and how far along it is. */
@Composable
private fun ListCard(list: Checklist) {
    val colors = MaterialTheme.colorScheme
    val done = list.items.count { it.isChecked }
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.surfaceContainerLow).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(list.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        Text(
            text = if (list.items.isEmpty()) "Nothing on it yet" else "$done of ${list.items.size} done",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyDayCard(actions: TripDayActions) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerLow)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Nothing planned yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("A free day, or add places, notes or a list to it.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            FilledTonalButton(onClick = actions.onAdd, shapes = ButtonDefaults.shapes()) { Text("Add") }
            OutlinedButton(onClick = actions.onFindNearby, shapes = ButtonDefaults.shapes()) { Text("Find nearby") }
        }
    }
}

@Composable
private fun TimeChip(text: String, fill: Color, ink: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Bold,
        color = ink,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(fill).padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

/**
 * The colours notes take in turn down a day, as on the design: sand, sea, mint. Sea and mint are
 * the scheme's tertiary and secondary containers; sand has no role, so it carries its own pair
 * for each theme.
 */
@Composable
private fun noteTone(tone: Int): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    return when (tone) {
        0 -> if (dark) Color(0xFF6B3B12) to Color(0xFFFFDCC2) else Color(0xFFFFDCC2) to Color(0xFF2E1500)
        1 -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
}

/** A description as one line of plain text: what its Markdown says, without the marks. */
private fun plainText(markdown: String): String =
    parseMarkdown(markdown).mapNotNull { block ->
        when (block) {
            is MarkdownBlock.Paragraph -> block.spans.joinToString("") { it.text }
            is MarkdownBlock.ListItem -> block.spans.joinToString("") { it.text }
            MarkdownBlock.Rule -> null
        }
    }.joinToString(" ")

/** Names and numbers for the day: "Friday", "Fri", "January", "21.2 km". */
internal object TripDates {
    fun weekday(date: LocalDate, short: Boolean): String {
        val name = when (date.dayOfWeek.ordinal) {
            0 -> "Monday"; 1 -> "Tuesday"; 2 -> "Wednesday"; 3 -> "Thursday"
            4 -> "Friday"; 5 -> "Saturday"; else -> "Sunday"
        }
        return if (short) name.take(3) else name
    }

    fun month(date: LocalDate, short: Boolean): String {
        val name = when (date.month.ordinal) {
            0 -> "January"; 1 -> "February"; 2 -> "March"; 3 -> "April"; 4 -> "May"; 5 -> "June"
            6 -> "July"; 7 -> "August"; 8 -> "September"; 9 -> "October"; 10 -> "November"; else -> "December"
        }
        return if (short) name.take(3) else name
    }

    /** "650 m", "1.7 km", "22 km". */
    fun distance(meters: Double): String = when {
        meters < 1_000 -> "${(meters / 10).roundToInt() * 10} m"
        meters < 10_000 -> "${(meters / 100).roundToInt() / 10.0} km"
        else -> "${(meters / 1_000).roundToInt()} km"
    }

    /** "21 min", "4 h 11 min". */
    fun duration(minutes: Long): String {
        if (minutes < 60) return "${minutes.coerceAtLeast(1)} min"
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0L) "$h h" else "$h h $m min"
    }

    /** "Car · 4 h 11 min · 471 km": the kind, how long, how far, where each is known. */
    @OptIn(ExperimentalTime::class)
    fun journeyHeader(journey: Transportation): String {
        val parts = mutableListOf(journey.type.replaceFirstChar { it.uppercase() })
        val from = journey.date?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val to = journey.endDate?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (from != null && to != null && to > from) parts += duration((to - from).inWholeMinutes)
        journey.distance?.toDoubleOrNull()?.takeIf { it > 0 }?.let { parts += distance(it * 1_000) }
        return parts.joinToString(" · ")
    }

    /** The journey's kind as an icon: a plane, a train, a boat; a car for the rest. */
    fun icon(type: String): ImageVector = when (type.lowercase()) {
        "plane", "flight" -> Icons.Default.Flight
        "train" -> Icons.Default.Train
        "bus" -> Icons.Default.DirectionsBus
        "boat", "ferry" -> Icons.Default.DirectionsBoat
        "bike", "bicycle" -> Icons.AutoMirrored.Filled.DirectionsBike
        "walking", "walk" -> Icons.AutoMirrored.Filled.DirectionsWalk
        else -> Icons.Default.DirectionsCar
    }
}

/** What the add sheet calls the day it adds to: "Friday 15", or the whole trip under Trip. */
internal fun addLabel(day: ItineraryDay?): String =
    day?.let { "${TripDates.weekday(it.date, short = false)} ${it.date.dayOfMonth}" } ?: "the whole trip"
