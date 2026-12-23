package com.desarrollodroide.adventurelog

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.adventurelog.feature.ui.di.ProvideImageDependencies
import com.desarrollodroide.adventurelog.feature.ui.di.SessionTokenManager
import com.desarrollodroide.adventurelog.navigation.AdventureLogNavGraph
import io.ktor.client.HttpClient
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

@Composable
@Preview
fun App() {
    // Inject dependencies once at top level
    val sessionTokenManager = koinInject<SessionTokenManager>()
    val imageClient = koinInject<HttpClient>(named("imageClient"))

    ProvideImageDependencies(
        sessionTokenManager = sessionTokenManager,
        imageClient = imageClient,
    ) {
        AdventureLogNavGraph(snackbarHostState = remember { SnackbarHostState() })
    }
}