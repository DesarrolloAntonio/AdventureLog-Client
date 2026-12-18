package com.desarrollodroide.adventurelog.feature.world.ui.screen

import com.desarrollodroide.adventurelog.feature.world.Camera
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.desarrollodroide.adventurelog.core.model.Country

internal data class GlobeColors(val background: Color, val visited: Color, val other: Color)

private fun focus(c: Country?, scale: Float) = Camera(
    c?.longitude?.toFloat() ?: 10f, c?.latitude?.toFloat() ?: 30f, scale
)

@Composable
internal fun TravelGlobe(
    countries: List<Country>,
    close: () -> Unit,
    onCountryClick: (String) -> Unit,
    onUnavailable: () -> Unit
) {
    val visited = countries.filter { it.numVisits > 0 }
    val codes = visited.map { it.countryCode.uppercase() }.toSet()
    var camera by remember { mutableStateOf(focus(visited.firstOrNull(), 1f)) }

    val surface = MaterialTheme.colorScheme.surface
    val colors = if (surface.luminance() < 0.5f) {
        GlobeColors(surface, Color(0xFF53F5BB), Color(0xFFBCC8D6))
    } else {
        GlobeColors(surface, Color(0xFF008559), Color(0xFF717D89))
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("My globe", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close) { Text("Done") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("●", color = colors.visited)
                    Text("${visited.size} visited")
                    Text("●", color = colors.other)
                    Text("${countries.size - visited.size} unvisited")
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    key(codes, colors) {
                        var view by remember { mutableStateOf<GlobeView?>(null) }
                        Box(Modifier.aspectRatio(1f)) {
                            AndroidView(
                                factory = { GlobeView(it, codes, colors, onUnavailable).also { v -> view = v } },
                                update = { it.render(camera) },
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(Modifier.fillMaxSize().pointerInput(countries) {
                                detectTapGestures { point ->
                                    val code = view?.pick(point.x / size.width, point.y / size.height, camera)
                                    countries.firstOrNull { it.countryCode.equals(code, true) }
                                        ?.let { onCountryClick(it.countryCode) }
                                }
                            }.pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val degrees = 125f / (size.width * camera.scale)
                                    camera = Camera(
                                        (camera.lon - pan.x * degrees) % 360f,
                                        (camera.lat + pan.y * degrees).coerceIn(-90f, 90f),
                                        (camera.scale * zoom).coerceIn(1f, 16f)
                                    )
                                }
                            })
                        }
                    }
                }
                Text("Drag to rotate, pinch to zoom or tap a country.")
                TextButton(onClick = { camera = focus(visited.firstOrNull(), 1f) }) { Text("Reset") }
                Text("Boundaries from Natural Earth · 1:50m", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
