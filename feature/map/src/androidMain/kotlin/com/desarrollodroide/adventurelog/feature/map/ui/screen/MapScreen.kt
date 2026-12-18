package com.desarrollodroide.adventurelog.feature.map.ui.screen

import com.desarrollodroide.adventurelog.feature.map.ui.components.MapInViewSheet
import com.desarrollodroide.adventurelog.feature.ui.map.GeoBounds
import com.desarrollodroide.adventurelog.feature.ui.map.GeoPoint
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalDensity
import com.desarrollodroide.adventurelog.feature.ui.components.LocalShellTopOverlay
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import com.desarrollodroide.adventurelog.feature.ui.components.OpenInMapsSheet
import com.desarrollodroide.adventurelog.feature.map.ui.components.togglesFor
import com.desarrollodroide.adventurelog.feature.map.ui.components.mapVisibilityOf
import com.desarrollodroide.adventurelog.feature.map.ui.components.MapVisibilityGroup
import com.desarrollodroide.adventurelog.feature.map.ui.components.MapPlaceCard
import com.desarrollodroide.adventurelog.core.model.Location
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.adventurelog.feature.map.ui.components.MapContent
import com.desarrollodroide.adventurelog.feature.map.ui.state.mapMarkers
import com.desarrollodroide.adventurelog.feature.map.ui.components.MapFilterSheet
import com.desarrollodroide.adventurelog.feature.map.viewmodel.MapViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun MapScreen(
    onAdventureClick: (adventureId: String) -> Unit,
    onAddAdventureClick: () -> Unit,
    /** Opened from World: show the visited regions, once, and say so with [onRegionsShown]. */
    showRegions: Boolean = false,
    onRegionsShown: () -> Unit = { }
) {
    val viewModel: MapViewModel = koinViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(showRegions) {
        if (showRegions) {
            viewModel.showVisitedRegions()
            onRegionsShown()
        }
    }
    var showFilterSheet by remember { mutableStateOf(false) }
    
    val filteredAdventures = remember(uiState.locations, uiState.filters) {
        uiState.locations.mapMarkers(uiState.filters)
    }

    // Coming back to a map that failed to load tries again; without it the error stayed for the
    // rest of the session (measured). A map that loaded is left alone - it is the heaviest read
    // in the app.
    LifecycleStartEffect(uiState.error) {
        if (uiState.error != null) viewModel.refresh()
        onStopOrDispose { }
    }

    // The pin last tapped: its card floats at the bottom of the map until closed or opened.
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var directionsFor by remember { mutableStateOf<Location?>(null) }
    val selected = uiState.locations.firstOrNull { it.id == selectedId }

    // The map fills the tab, as the canvas draws it, and its controls float over it: what to show
    // with the counts, and the layers. (The stats used to stand in a card above the map, which
    // the canvas folds into the counts on these buttons.)
    // Edge to edge under the shell's floating search: the controls start below it and the map
    // keeps its logo and its framing clear of everything floating over it.
    val topOverlay = LocalShellTopOverlay.current
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    // A wide window lists the places on screen beside the map (the tablet canvas's "In view").
    var visibleBounds by remember { mutableStateOf<GeoBounds?>(null) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sideSheet = maxWidth >= 840.dp
        val sheetTop = statusTop + topOverlay + 120.dp
        MapContent(
            locations = filteredAdventures,
            visitedRegions = uiState.visitedRegions,
            showRegions = uiState.filters.showRegions,
            visitedCities = uiState.visitedCities,
            showCities = uiState.filters.showCities,
            isLoading = uiState.isLoading,
            error = uiState.error,
            onRetry = viewModel::refresh,
            onAdventureClick = { selectedId = it },
            modifier = Modifier.fillMaxSize(),
            selectedId = selectedId,
            contentPadding = PaddingValues(
                top = statusTop + topOverlay + 72.dp,
                bottom = navBottom + 96.dp,
                // The map frames its places clear of the sheet over its left side.
                start = if (sideSheet) SideSheetWidth + 32.dp else 0.dp,
            ),
            onVisibleBoundsChanged = if (sideSheet) ({ visibleBounds = it }) else null,
        )

        if (sideSheet && !uiState.isLoading && uiState.error == null) {
            val inView = remember(filteredAdventures, visibleBounds) {
                val bounds = visibleBounds
                filteredAdventures.filter { place ->
                    val lat = place.latitude?.toDoubleOrNull()
                    val lng = place.longitude?.toDoubleOrNull()
                    lat != null && lng != null && (bounds == null || bounds.contains(GeoPoint(lat, lng)))
                }
            }
            MapInViewSheet(
                places = inView,
                total = filteredAdventures.size,
                onOpen = { onAdventureClick(it.id) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = sheetTop, bottom = 16.dp)
                    .navigationBarsPadding()
                    .width(SideSheetWidth)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topOverlay)
                .statusBarsPadding()
                // As wide as the search pill above, not the whole of a tablet.
                .widthIn(max = 592.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MapVisibilityGroup(
                    visitedCount = uiState.filters.visitedCount.takeUnless { uiState.isLoading || uiState.error != null },
                    plannedCount = uiState.filters.plannedCount.takeUnless { uiState.isLoading || uiState.error != null },
                    selected = mapVisibilityOf(uiState.filters.showVisited, uiState.filters.showPlanned),
                    onSelect = { target ->
                        val (flipVisited, flipPlanned) =
                            togglesFor(uiState.filters.showVisited, uiState.filters.showPlanned, target)
                        if (flipVisited) viewModel.toggleVisitedFilter()
                        if (flipPlanned) viewModel.togglePlannedFilter()
                    },
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(
                    onClick = { showFilterSheet = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Layers, contentDescription = "Map layers")
                }
            }
            // The regions figure the stats card carried, and why the map may have fewer pins than
            // the counts: places without coordinates.
            val regions = uiState.filters.regionCount
            Text(
                text = listOfNotNull(
                    if (uiState.regionsLoaded) "$regions ${if (regions == 1) "region" else "regions"} visited" else null,
                    "only places with coordinates are shown"
                ).joinToString(" \u00b7 ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }

        selected?.let { place ->
            val hasCoordinates = !place.latitude.isNullOrBlank() && !place.longitude.isNullOrBlank()
            MapPlaceCard(
                location = place,
                onOpen = { selectedId = null; onAdventureClick(place.id) },
                onDirections = if (hasCoordinates) ({ directionsFor = place }) else null,
                onDismiss = { selectedId = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // Above the floating toolbar and the gesture bar.
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 104.dp)
            )
        }
    }

    directionsFor?.let { place ->
        OpenInMapsSheet(
            latitude = place.latitude.orEmpty(),
            longitude = place.longitude.orEmpty(),
            placeName = place.name,
            shareUrl = place.link?.takeIf { it.isNotBlank() },
            onDismiss = { directionsFor = null }
        )
    }
    
    if (showFilterSheet) {
        MapFilterSheet(
            filters = uiState.filters,
            categoryCounts = uiState.categoryCounts,
            onToggleCategory = viewModel::toggleCategory,
            onToggleVisited = viewModel::toggleVisitedFilter,
            onTogglePlanned = viewModel::togglePlannedFilter,
            onToggleShowRegions = viewModel::toggleShowRegions,
            onToggleShowCities = viewModel::toggleShowCities,
            onDismiss = { showFilterSheet = false }
        )
    }
}

/** The width of the "In view" list beside the map on a wide window. */
private val SideSheetWidth = 360.dp
