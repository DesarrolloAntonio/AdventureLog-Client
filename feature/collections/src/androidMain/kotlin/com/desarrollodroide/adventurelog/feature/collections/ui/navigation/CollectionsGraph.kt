package com.desarrollodroide.adventurelog.feature.collections.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import com.desarrollodroide.adventurelog.core.common.navigation.NavigationRoutes
import com.desarrollodroide.adventurelog.core.model.Location
import kotlinx.serialization.json.Json

/**
 * A collection's page and every form it opens, on [navController]'s graph.
 *
 * Two graphs hold them: the shell's, for the Collections tab, and the root one, where a place's
 * page lives and a collection opened from it lands. The root one had the page without its forms,
 * so Edit, Add note and the rest sent the user to Home.
 */
fun NavGraphBuilder.collectionsGraph(
    navController: NavController,
    onAdventureClick: (Location) -> Unit,
    /** See [collectionsScreen]. */
    standalone: Boolean = false
) {
    val navigator = ControllerNavigator(navController, onAdventureClick)
    // Nothing on the root graph keeps a form off the status and gesture bars.
    val formModifier = if (standalone) Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding() else Modifier
    collectionsScreen(navigator, registerListRoute = false, standalone = standalone, formModifier = formModifier)
    lodgingScreen(navigator, formModifier)
    checklistsScreen(navigator, formModifier)
    notesScreen(navigator, formModifier)
    transportationsScreen(navigator, formModifier)
}

private class ControllerNavigator(
    private val navController: NavController,
    private val onAdventureClick: (Location) -> Unit
) : CollectionsNavigator, LodgingNavigator, ChecklistsNavigator, NotesNavigator, TransportationsNavigator {

    private val json = Json { encodeDefaults = true }

    override fun navigateToCollectionDetail(collectionId: String, collectionName: String) =
        navController.navigate(NavigationRoutes.Collections.createDetailRoute(collectionId, collectionName))

    override fun navigateToAddCollection() = navController.navigate(NavigationRoutes.Collections.add)

    override fun navigateToEditCollection(collectionId: String) =
        navController.navigate(NavigationRoutes.Collections.createEditRoute(collectionId))

    override fun navigateToAdventure(location: Location) = onAdventureClick(location)

    override fun navigateToEditAdventure(adventure: Location, openImages: Boolean) =
        navController.navigate(
            NavigationRoutes.Locations.createEditRoute(
                adventureId = adventure.id,
                adventureJson = json.encodeToString(Location.serializer(), adventure),
                openImages = openImages
            )
        )

    override fun navigateToAddPlace(collectionId: String) =
        navController.navigate(NavigationRoutes.Locations.createAddRoute(collectionId)) { launchSingleTop = true }

    override fun navigateToAddTransportation(collectionId: String) =
        navController.navigate(NavigationRoutes.Collections.Transportations.createAddRoute(collectionId))

    override fun navigateToEditTransportation(transportationId: String, transportationJson: String) =
        navController.navigate(
            NavigationRoutes.Collections.Transportations.createEditRoute(transportationId, transportationJson)
        )

    override fun navigateToAddNote(collectionId: String) =
        navController.navigate(NavigationRoutes.Collections.Notes.createAddRoute(collectionId))

    override fun navigateToEditNote(collectionId: String, noteId: String, noteJson: String) =
        navController.navigate(NavigationRoutes.Collections.Notes.createEditRoute(collectionId, noteId, noteJson))

    override fun navigateToAddChecklist(collectionId: String) =
        navController.navigate(NavigationRoutes.Collections.Checklists.createAddRoute(collectionId))

    override fun navigateToEditChecklist(collectionId: String, checklistId: String, checklistJson: String) =
        navController.navigate(
            NavigationRoutes.Collections.Checklists.createEditRoute(collectionId, checklistId, checklistJson)
        )

    override fun navigateToAddLodging(collectionId: String) =
        navController.navigate(NavigationRoutes.Collections.Lodgings.createAddRoute(collectionId))

    override fun navigateToEditLodging(collectionId: String, lodgingId: String, lodgingJson: String) =
        navController.navigate(
            NavigationRoutes.Collections.Lodgings.createEditRoute(collectionId, lodgingId, lodgingJson)
        )

    override fun navigateBack() {
        navController.navigateUp()
    }
}
