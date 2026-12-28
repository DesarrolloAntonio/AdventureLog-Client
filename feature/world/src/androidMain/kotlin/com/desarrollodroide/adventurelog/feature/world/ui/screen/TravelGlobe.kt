package com.desarrollodroide.adventurelog.feature.world.ui.screen

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.adventurelog.core.model.Country
import com.desarrollodroide.adventurelog.feature.ui.components.FormHeader
import com.desarrollodroide.adventurelog.feature.ui.theme.AdventureType
import com.desarrollodroide.adventurelog.feature.world.Camera
import com.desarrollodroide.adventurelog.feature.world.viewmodel.WorldViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

internal data class GlobeColors(
    val background: Color,
    val visited: Color,
    val other: Color,
    val ocean: Color,
    val border: Color,
    val rim: Color,
)

private val CameraSaver = listSaver<Camera, Float>(
    save = { listOf(it.lon, it.lat, it.scale) },
    restore = { Camera(it[0], it[1], it[2]) },
)

private fun focus(c: Country?, scale: Float) = Camera(
    c?.longitude?.toFloat() ?: 10f, c?.latitude?.toFloat() ?: 30f, scale
)

private fun panCamera(current: Camera, pan: Offset, minSide: Int): Camera {
    if (minSide <= 0) return current
    val degrees = 125f / (minSide * current.scale)
    return Camera(
        lon = (current.lon - pan.x * degrees) % 360f,
        lat = (current.lat + pan.y * degrees).coerceIn(-90f, 90f),
        scale = current.scale,
    )
}

/**
 * Hosts the globe dialog. Call unconditionally even when [visible] is false so the saved camera
 * stays composed and survives navigating to a country and back.
 */
@Composable
fun WorldGlobeDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onCountryClick: (String) -> Unit,
    onUnavailable: () -> Unit,
    viewModel: WorldViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val countries = uiState.countries
    if (countries.isEmpty()) return

    val visited = remember(countries) { countries.filter { it.numVisits > 0 } }
    val home = focus(visited.firstOrNull(), 1f)
    val camera = rememberSaveable(stateSaver = CameraSaver) { mutableStateOf(home) }

    if (visible) {
        TravelGlobe(
            countries = countries,
            visited = visited,
            camera = camera,
            homeCamera = home,
            close = onDismiss,
            onCountryClick = onCountryClick,
            onUnavailable = onUnavailable,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TravelGlobe(
    countries: List<Country>,
    visited: List<Country>,
    camera: MutableState<Camera>,
    homeCamera: Camera,
    close: () -> Unit,
    onCountryClick: (String) -> Unit,
    onUnavailable: () -> Unit,
) {
    val codes = remember(visited) { visited.map { it.countryCode.uppercase() }.toSet() }
    val scheme = MaterialTheme.colorScheme
    val colors = GlobeColors(
        background = scheme.surface,
        visited = scheme.primary,
        other = scheme.surfaceContainerLowest,
        ocean = scheme.secondaryContainer,
        border = scheme.outline,
        rim = scheme.secondary,
    )

    val scope = rememberCoroutineScope()
    var motionJob by remember { mutableStateOf<Job?>(null) }
    val currentHome by rememberUpdatedState(homeCamera)
    var searching by rememberSaveable { mutableStateOf(false) }
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    fun cancelMotion() {
        motionJob?.cancel()
        motionJob = null
    }

    val reset: () -> Unit = {
        cancelMotion()
        val start = camera.value
        val target = currentHome
        motionJob = scope.launch {
            animate(0f, 1f, animationSpec = spatialSpec) { value, _ ->
                camera.value = start.lerpTo(target, value)
            }
        }
    }

    val fling: (Offset, Int) -> Unit = { velocity, minSide ->
        cancelMotion()
        motionJob = scope.launch {
            var previous = Offset.Zero
            AnimationState(
                typeConverter = Offset.VectorConverter,
                initialValue = Offset.Zero,
                initialVelocity = velocity,
            ).animateDecay(exponentialDecay()) {
                val delta = value - previous
                previous = value
                camera.value = panCamera(camera.value, delta, minSide)
            }
        }
    }

    val map: @Composable (Modifier) -> Unit = { mapModifier ->
        GlobeMap(
            countries = countries,
            visitedCount = visited.size,
            codes = codes,
            colors = colors,
            camera = camera,
            onCountryClick = onCountryClick,
            onUnavailable = onUnavailable,
            onTouchDown = ::cancelMotion,
            onFling = fling,
            modifier = mapModifier,
        )
    }

    val footer: @Composable (Alignment.Horizontal, Modifier) -> Unit = { alignment, footerModifier ->
        Column(
            modifier = footerModifier,
            horizontalAlignment = alignment,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Drag to rotate, pinch to zoom or tap a country.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            // Large text needs the second line.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = reset) { Text("Reset") }
                FilledTonalButton(onClick = { cancelMotion(); searching = true }) { Text("Find a country") }
            }
            Text(
                text = "Boundaries from Natural Earth · 1:50m",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }

    Dialog(
        onDismissRequest = { if (searching) searching = false else close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val lightPage = scheme.surface.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = lightPage
                    isAppearanceLightNavigationBars = lightPage
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.surface,
        ) {
            if (searching) {
                GlobeCountrySearch(
                    countries = countries,
                    onBack = { searching = false },
                    onSelect = { country ->
                        if (country.latitude != null && country.longitude != null) camera.value = focus(country, 5f)
                        searching = false
                        onCountryClick(country.countryCode)
                    },
                )
                return@Surface
            }
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                if (maxWidth > maxHeight) {
                    Row(Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .width(320.dp)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FormHeader(title = "My globe", onClose = close)
                            GlobeCountCard(visitedCount = visited.size, totalCount = countries.size)
                            footer(Alignment.Start, Modifier.fillMaxWidth())
                        }
                        map(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FormHeader(title = "My globe", onClose = close)
                            GlobeCountCard(visitedCount = visited.size, totalCount = countries.size)
                        }
                        map(Modifier.weight(1f).fillMaxWidth())
                        footer(
                            Alignment.CenterHorizontally,
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobeCountCard(visitedCount: Int, totalCount: Int) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.inverseSurface,
        contentColor = scheme.inverseOnSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = visitedCount.toString(),
                style = AdventureType.display(56.sp),
                color = scheme.inversePrimary,
            )
            Column(Modifier.padding(bottom = 4.dp)) {
                Text("countries visited", style = AdventureType.display(22.sp))
                Text(
                    text = "of $totalCount",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.inverseOnSurface.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@Composable
private fun GlobeMap(
    countries: List<Country>,
    visitedCount: Int,
    codes: Set<String>,
    colors: GlobeColors,
    camera: MutableState<Camera>,
    onCountryClick: (String) -> Unit,
    onUnavailable: () -> Unit,
    onTouchDown: () -> Unit,
    onFling: (Offset, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCountries by rememberUpdatedState(countries)
    val currentOnCountryClick by rememberUpdatedState(onCountryClick)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    val currentOnTouchDown by rememberUpdatedState(onTouchDown)
    val currentOnFling by rememberUpdatedState(onFling)

    Box(modifier, contentAlignment = Alignment.Center) {
        key(codes, colors) {
            var globeView by remember { mutableStateOf<GlobeView?>(null) }
            val currentView by rememberUpdatedState(globeView)
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx ->
                        GlobeView(ctx, codes, colors) { currentOnUnavailable() }.also { globeView = it }
                    },
                    update = { it.render(camera.value) },
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .semantics {
                            contentDescription =
                                "Globe, $visitedCount of ${countries.size} countries visited. To choose a country, use Find a country."
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val velocityTracker = VelocityTracker()
                                val down = awaitFirstDown(requireUnconsumed = false)
                                currentOnTouchDown()
                                velocityTracker.addPosition(down.uptimeMillis, down.position)
                                var maxPointers = 1
                                var moved = false
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val active = event.changes.filter { it.pressed }
                                    if (active.size > maxPointers) maxPointers = active.size
                                    if (active.size == 1 && maxPointers == 1) {
                                        val change = active.first()
                                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                            moved = true
                                        }
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    }
                                } while (active.isNotEmpty())
                                if (maxPointers == 1 && moved) {
                                    val velocity = velocityTracker.calculateVelocity()
                                    currentOnFling(
                                        Offset(velocity.x, velocity.y),
                                        minOf(size.width, size.height),
                                    )
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { point ->
                                val code = currentView?.pick(
                                    point.x / size.width,
                                    point.y / size.height,
                                    size.width.toFloat(),
                                    size.height.toFloat(),
                                    camera.value,
                                )
                                currentCountries.firstOrNull { it.countryCode.equals(code, true) }
                                    ?.let { currentOnCountryClick(it.countryCode) }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val current = camera.value
                                val zoomed = current.copy(scale = (current.scale * zoom).coerceIn(1f, 16f))
                                camera.value = panCamera(zoomed, pan, minOf(size.width, size.height))
                            }
                        },
                )
            }
        }
    }
}
