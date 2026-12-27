package com.desarrollodroide.adventurelog.di

import com.desarrollodroide.adventurelog.feature.ui.map.MapEngineStore
import org.koin.dsl.module

/** Bindings only the Android Compose UI uses (the map engine setting). Started next to [appModule]. */
val androidUiModule = module {
    single { MapEngineStore(get()) }
}
