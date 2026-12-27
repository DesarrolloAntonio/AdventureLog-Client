package com.desarrollodroide.adventurelog.feature.locations.ui.navigation

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.desarrollodroide.adventurelog.core.common.navigation.NavigationRoutes
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.AddEditLocationScreen
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.locationsList.LocationListScreen

/**
 * Navigator interface for Locations feature
 * Defines external navigation actions that the Locations feature can trigger
 */
interface LocationsNavigator {
    fun navigateToLocationDetail(location: Location)
    fun navigateToAddLocation()
    /** [openImages] opens the form on its images, for "Add photo". */
    fun navigateToEditLocation(locationId: String, openImages: Boolean = false)
    fun navigateBack()
}

/**
 * Extension function to add location screens to a navigation graph
 */
fun NavGraphBuilder.locationsScreen(
    navigator: LocationsNavigator,
    // The list is registered by the caller when it wants to wrap it in something of its own -
    // the two-pane places screen does, and needs to own that route rather than duplicate it.
    registerListRoute: Boolean = true,
    // Outside the shell - the root graph, where a place's page opened from Home or search lives -
    // nothing keeps the form off the status and gesture bars, so the form keeps itself inside them.
    standalone: Boolean = false
) {
    val formModifier = if (standalone) Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding() else Modifier

    // Locations List Screen
    if (registerListRoute) composable(route = NavigationRoutes.Locations.route) {
        LocationListScreen(
            onAdventureClick = { adventure ->
                navigator.navigateToLocationDetail(adventure)
            },
            onAddAdventureClick = {
                navigator.navigateToAddLocation()
            },
            onEditAdventure = { adventure ->
                navigator.navigateToEditLocation(adventure.id)
            },
            onAddPhoto = { adventure ->
                navigator.navigateToEditLocation(adventure.id, openImages = true)
            }
        )
    }
    
    // Add Adventure Screen
    composable(
        route = NavigationRoutes.Locations.addRoute,
        arguments = listOf(
            navArgument("collectionId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        )
    ) { backStackEntry ->
        Box(formModifier) {
            AddEditLocationScreen(
                locationId = null,
                intoCollectionId = backStackEntry.savedStateHandle.get<String>("collectionId"),
                onNavigateBack = {
                    navigator.navigateBack()
                }
            )
        }
    }
    
    // Edit Adventure Screen
    composable(
        route = NavigationRoutes.Locations.editRoute,
        arguments = listOf(
            navArgument("adventureId") { 
                type = NavType.StringType 
            },
            navArgument("openImages") {
                type = NavType.BoolType
                defaultValue = false
            },
            navArgument("openVisits") {
                type = NavType.BoolType
                defaultValue = false
            }
        )
    ) { backStackEntry ->
        val adventureId = backStackEntry.savedStateHandle.get<String>("adventureId") ?: ""
        val openImages = backStackEntry.savedStateHandle.get<Boolean>("openImages") ?: false
        val openVisits = backStackEntry.savedStateHandle.get<Boolean>("openVisits") ?: false
        
        Box(formModifier) {
            AddEditLocationScreen(
                locationId = adventureId,
                openImages = openImages,
                openVisits = openVisits,
                onNavigateBack = {
                    navigator.navigateBack()
                }
            )
        }
    }
}