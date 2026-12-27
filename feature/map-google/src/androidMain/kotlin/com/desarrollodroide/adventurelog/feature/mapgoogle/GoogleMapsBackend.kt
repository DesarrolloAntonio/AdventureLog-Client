package com.desarrollodroide.adventurelog.feature.mapgoogle

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.desarrollodroide.adventurelog.feature.ui.map.AppMapSpec
import com.desarrollodroide.adventurelog.feature.ui.map.GoogleMapBackend
import com.desarrollodroide.adventurelog.feature.ui.map.GoogleMapsStatus
import com.google.android.gms.maps.MapsInitializer

/** Google Maps for AppMap. Registered in Koin by the play flavor only. */
class GoogleMapsBackend : GoogleMapBackend {

    override fun status(context: Context): GoogleMapsStatus = googleMapsStatus(context.mapsKey()) {
        ProcessAvailability.isAvailable { MapsInitializer.initialize(context.applicationContext) }
    }

    @Composable
    override fun Map(spec: AppMapSpec, modifier: Modifier) = GoogleMapContent(spec, modifier)

    private companion object {
        /** One answer per process: Play Services do not come and go while the app runs. */
        val ProcessAvailability = GoogleMapsAvailability()
    }
}

/** The key is read first: a clone compiled without one drew an empty map on a phone that has Play Services. */
internal fun googleMapsStatus(key: String?, canStart: () -> Boolean): GoogleMapsStatus = when {
    key.isNullOrBlank() -> GoogleMapsStatus.NO_KEY
    canStart() -> GoogleMapsStatus.AVAILABLE
    else -> GoogleMapsStatus.UNAVAILABLE
}

/** The key the build put in the manifest (MAPS_API_KEY in local.properties). */
private fun Context.mapsKey(): String? =
    packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        .metaData?.getString("com.google.android.geo.API_KEY")
