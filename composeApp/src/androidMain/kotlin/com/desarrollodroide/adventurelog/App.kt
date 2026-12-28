package com.desarrollodroide.adventurelog

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.adventurelog.feature.ui.di.ProvideImageDependencies
import com.desarrollodroide.adventurelog.navigation.AdventureLogNavGraph
import io.ktor.client.HttpClient
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

@Composable
@Preview
fun App() {
    // Inject dependencies once at top level
    val imageClient = koinInject<HttpClient>(named("imageClient"))

    ProvideImageDependencies(
        imageClient = imageClient,
    ) {
        AdventureLogNavGraph()
    }
}