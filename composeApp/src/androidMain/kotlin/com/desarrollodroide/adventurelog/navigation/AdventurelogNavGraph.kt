package com.desarrollodroide.adventurelog.navigation

import com.desarrollodroide.adventurelog.feature.locations.ui.navigation.locationsScreen
import com.desarrollodroide.adventurelog.feature.locations.ui.navigation.LocationsNavigator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.desarrollodroide.adventurelog.feature.home.ui.navigation.homeNavGraph
import com.desarrollodroide.adventurelog.feature.login.ui.navigation.LoginNavigator
import com.desarrollodroide.adventurelog.feature.login.ui.navigation.loginNavGraph
import com.desarrollodroide.adventurelog.core.common.navigation.NavigationRoutes
import com.desarrollodroide.adventurelog.feature.collections.ui.navigation.collectionsGraph
import com.desarrollodroide.adventurelog.feature.detail.ui.navigation.DetailNavigator
import com.desarrollodroide.adventurelog.feature.detail.ui.navigation.detailNavGraph
import com.desarrollodroide.adventurelog.feature.home.ui.navigation.HomeNavigator
import com.desarrollodroide.adventurelog.feature.ui.navigation.AnimatedNavHost
import com.desarrollodroide.adventurelog.core.model.Location
import kotlinx.serialization.json.Json

@Composable
fun AdventureLogNavGraph(
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState,
    navController: NavHostController = rememberNavController()
) {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }
    
    val loginNavigator = object : LoginNavigator {
        override fun goToHome() {
            navController.navigate(NavigationRoutes.Home.graph) {
                popUpTo(NavigationRoutes.Login.graph) { inclusive = true }
            }
        }
    }
    
    val homeNavigator = object : HomeNavigator {
        override fun goToDetail(location: Location) {
            navController.navigate("detail/${location.id}")
        }
        
        override fun goToDetailById(locationId: String) {
            navController.navigate("detail/$locationId")
        }

        override fun goToLogin() {
            navController.navigate(NavigationRoutes.Login.graph) {
                popUpTo(0) { inclusive = true }
            }
        }
    }
    
    val detailNavigator = object : DetailNavigator {
        override fun navigateUp() {
            navController.navigateUp()
        }

        override fun navigateToCollection(collectionId: String, collectionName: String) {
            navController.navigate(
                NavigationRoutes.Collections.createDetailRoute(collectionId, collectionName)
            )
        }

        override fun navigateToEditLocation(location: Location, openImages: Boolean, openVisits: Boolean) {
            navController.navigate(
                NavigationRoutes.Locations.createEditRoute(location.id, json.encodeToString(location), openImages, openVisits)
            ) { launchSingleTop = true }
        }
    }

    // The place form, registered here too so a place's page on this controller can open it. The
    // form loads the place from the server by id, so this copy and the shell's show the same thing.
    val locationsFromDetailNavigator = object : LocationsNavigator {
        override fun navigateToLocationDetail(location: Location) {
            navController.navigate("detail/${location.id}")
        }
        override fun navigateToAddLocation() {
            navController.navigate(NavigationRoutes.Locations.add) { launchSingleTop = true }
        }
        override fun navigateToEditLocation(locationId: String, locationJson: String, openImages: Boolean) {
            navController.navigate(NavigationRoutes.Locations.createEditRoute(locationId, locationJson, openImages)) {
                launchSingleTop = true
            }
        }
        override fun navigateBack() {
            navController.popBackStack()
        }
    }

    // The theme's own background under every screen. A trip opened from a place's page draws none, so
    // in the dark theme its text stood on the window's light one.
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        AnimatedNavHost(
            startDestination = NavigationRoutes.Login.graph,
            navController = navController
        ) {
            loginNavGraph(navigator = loginNavigator)
            homeNavGraph(navigator = homeNavigator)
            detailNavGraph(navigator = detailNavigator)
            // A place's page names its collections and opens them here, on this controller. The
            // Collections tab keeps its own copy of the same screens on the shell's.
            collectionsGraph(
                navController = navController,
                onAdventureClick = { navController.navigate("detail/${it.id}") },
                standalone = true
            )
            locationsScreen(navigator = locationsFromDetailNavigator, registerListRoute = false, standalone = true)
        }
    }
}
