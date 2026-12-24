package com.desarrollodroide.adventurelog.feature.detail.ui.screen

import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import com.desarrollodroide.adventurelog.feature.ui.components.LoadFailed
import com.desarrollodroide.adventurelog.core.model.tracks
import com.desarrollodroide.adventurelog.feature.ui.components.HideShellChrome
import androidx.compose.foundation.layout.navigationBarsPadding
import com.desarrollodroide.adventurelog.feature.detail.ui.components.placeFacts
import com.desarrollodroide.adventurelog.feature.detail.ui.components.longDate
import com.desarrollodroide.adventurelog.feature.detail.ui.components.PlacePhotoHero
import com.desarrollodroide.adventurelog.feature.detail.ui.components.PlaceHeadline
import com.desarrollodroide.adventurelog.feature.detail.ui.components.PlaceFactsStrip
import com.desarrollodroide.adventurelog.feature.detail.ui.components.PlaceActionsToolbar
import com.desarrollodroide.adventurelog.feature.ui.components.snackbarPlace
import com.desarrollodroide.adventurelog.feature.ui.util.CANNOT_OPEN_LINK
import com.desarrollodroide.adventurelog.feature.ui.util.tryOpenWebLink
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import com.desarrollodroide.adventurelog.feature.detail.ui.components.AttachmentsSection
import com.desarrollodroide.adventurelog.feature.detail.ui.components.TrailsSection
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.ContentImage
import com.desarrollodroide.adventurelog.core.model.Category
import com.desarrollodroide.adventurelog.core.model.City
import com.desarrollodroide.adventurelog.core.model.Country
import com.desarrollodroide.adventurelog.core.model.Region
import com.desarrollodroide.adventurelog.core.model.UserDetails
import com.desarrollodroide.adventurelog.core.model.Visit
import com.desarrollodroide.adventurelog.core.model.UltraSlimCollection
import com.desarrollodroide.adventurelog.core.model.preview.PreviewData
import com.desarrollodroide.adventurelog.feature.detail.ui.components.*
import com.desarrollodroide.adventurelog.feature.detail.viewmodel.AdventureDetailViewModel
import com.desarrollodroide.adventurelog.feature.detail.viewmodel.LocationState
import org.koin.compose.viewmodel.koinViewModel
import com.desarrollodroide.adventurelog.core.model.userTags
import com.desarrollodroide.adventurelog.core.model.Currencies
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.desarrollodroide.adventurelog.feature.ui.components.OpenInMapsSheet

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AdventureDetailScreenRoute(
    locationId: String,
    onBackClick: () -> Unit,
    onCollectionClick: (UltraSlimCollection) -> Unit = {},
    showBack: Boolean = true,
    /** Opens the edit form for the place; null hides Edit. */
    onEditClick: ((Location) -> Unit)? = null,
    /** Opens the edit form on its images. Null falls back to [onEditClick]. */
    onAddPhotoClick: ((Location) -> Unit)? = null,
    /** Opens the edit form on its dates, for the toolbar's "Visit". Null hides it. */
    onAddVisitClick: ((Location) -> Unit)? = null
) {
    val viewModel = koinViewModel<AdventureDetailViewModel>()
    // The page has its own photo and toolbar, as the canvas draws it: inside the shell on a phone,
    // the shell's bars step aside.
    if (showBack) HideShellChrome()
    
    LaunchedEffect(locationId) {
        viewModel.loadLocation(locationId)
    }
    
    val locationState by viewModel.locationState.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val openingAttachmentId by viewModel.openingAttachmentId.collectAsStateWithLifecycle()
    val attachmentMessage by viewModel.attachmentMessage.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val cannotOpen: () -> Unit = { scope.launch { snackbarHostState.showSnackbar(CANNOT_OPEN_LINK) } }

    // Which place's coordinates the maps sheet is showing, or null when it is closed.
    var mapsFor by remember { mutableStateOf<Location?>(null) }

    LaunchedEffect(attachmentMessage) {
        attachmentMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearAttachmentMessage()
        }
    }

    // What is on screen came from a list, or from before: it can lack a track, a visit, a new name.
    val staleMessage by viewModel.staleMessage.collectAsStateWithLifecycle()
    LaunchedEffect(staleMessage) {
        val reason = staleMessage ?: return@LaunchedEffect
        val answer = snackbarHostState.showSnackbar(
            message = "This place may be missing something. $reason",
            actionLabel = "Try again",
            duration = SnackbarDuration.Long
        )
        viewModel.clearStaleMessage()
        if (answer == SnackbarResult.ActionPerformed) viewModel.loadLocation(locationId)
    }

    when (val state = locationState) {
        is LocationState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                LoadingIndicator()
            }
        }
        is LocationState.Success -> {
            Box(modifier = Modifier.fillMaxSize()) {
                AdventureDetailScreen(
                    location = state.location,
                    collections = collections,
                    onBackClick = onBackClick,
                    onEditClick = onEditClick?.let { edit -> { edit(state.location) } },
                    onAddPhotoClick = (onAddPhotoClick ?: onEditClick)?.let { add -> { add(state.location) } },
                    onAddVisitClick = onAddVisitClick?.let { add -> { add(state.location) } },
                    // The old callback reached a view model method that only wrote a log line,
                    // so the row had never opened anything.
                    onOpenMap = { _: String, _: String -> mapsFor = state.location },
                    // The link is the server's (a website, a trail): a web page only. It used to be
                    // routed to a view model method that only printed it.
                    onOpenLink = { url: String -> if (!uriHandler.tryOpenWebLink(url)) cannotOpen() },
                    openingAttachmentId = openingAttachmentId,
                    onOpenAttachment = viewModel::openAttachment,
                    onShareLocation = { viewModel.shareLocation(state.location) },
                    onCollectionClick = onCollectionClick,
                    showBack = showBack
                )
                mapsFor?.let { place ->
                    OpenInMapsSheet(
                        latitude = place.latitude.orEmpty(),
                        longitude = place.longitude.orEmpty(),
                        placeName = place.name,
                        shareUrl = place.link?.takeIf { it.isNotBlank() },
                        onDismiss = { mapsFor = null },
                        onCannotOpen = cannotOpen
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter).snackbarPlace().padding(16.dp)
                )
            }
        }
        is LocationState.Error -> LoadFailed(
            message = "Could not load this place. ${state.message}",
            onRetry = { viewModel.loadLocation(locationId) },
            onGoBack = onBackClick.takeIf { showBack }
        )
    }
}

@Composable
fun AdventureDetailScreen(
    location: Location,
    collections: List<UltraSlimCollection> = emptyList(),
    onBackClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    onAddPhotoClick: (() -> Unit)? = onEditClick,
    onAddVisitClick: (() -> Unit)? = null,
    onOpenMap: (String, String) -> Unit,
    onOpenLink: (String) -> Unit,
    openingAttachmentId: String? = null,
    onOpenAttachment: (com.desarrollodroide.adventurelog.core.model.Attachment) -> Unit = {},
    onShareLocation: () -> Unit = {},
    onCollectionClick: (UltraSlimCollection) -> Unit = {},
    showBack: Boolean = true,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val cover = location.images.firstOrNull()?.image?.takeIf { it.isNotBlank() }
    val lat = location.latitude
    val lon = location.longitude
    val hasCoordinates = !lat.isNullOrBlank() && !lon.isNullOrBlank()
    val link = location.link?.takeIf { it.isNotBlank() }

    // The page paints its own surface, so it says what colour text on it is. Opened from Home it
    // sits outside the tab shell, where nothing else does, and every title without a colour of its
    // own came out black on the dark theme.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // No photograph, no hero: a bar that stays put, and the page starts right under it.
                // Edit lives in the toolbar below now, so the bar carries Back and Share.
                if (cover == null) {
                    CompactPlaceBar(
                        onBackClick = onBackClick,
                        onShareClick = onShareLocation,
                        onEditClick = null,
                        showBack = showBack
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                ) {
                    if (cover != null) {
                        PlacePhotoHero(
                            images = location.images,
                            onBackClick = onBackClick,
                            onShareClick = onShareLocation,
                            showBack = showBack,
                            scrollOffset = { scrollState.value }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            // Room at the end for the floating toolbar over it.
                            .padding(top = 16.dp, bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            PlaceHeadline(location)
                            PlaceFactsStrip(
                                facts = placeFacts(location, collections),
                                onCollectionClick = onCollectionClick
                            )
                        }

                        if (cover == null && onAddPhotoClick != null) {
                            NoPhotoCard(categoryIcon = location.category?.icon, onAddPhoto = onAddPhotoClick)
                        }

                        location.description?.takeIf { it.isNotBlank() }?.let { description ->
                            DetailSection(title = "About") {
                                AboutBody(description = description)
                            }
                        }

                        // The hero already shows one photograph; the strip is for browsing several and
                        // opening them full screen.
                        if (location.images.size > 1) {
                            DetailSection(title = "Photos (${location.images.size})") {
                                AdventurePhotosCarousel(images = location.images)
                            }
                        }

                        // A place with a GPX track has a map even without coordinates of its own.
                        val tracks = remember(location) { location.tracks }
                        if (hasCoordinates || tracks.isNotEmpty()) {
                            DetailSection(title = "Where") {
                                MapBody(
                                    latitude = lat,
                                    longitude = lon,
                                    emoji = location.category?.icon,
                                    visited = location.isVisited,
                                    tracks = tracks
                                )
                            }
                        }

                        if (location.visits.isNotEmpty()) {
                            DetailSection(title = if (location.visits.size == 1) "Visit" else "Visits") {
                                VisitsSection(visits = location.visits)
                            }
                        }

                        // One trip is the TRIP stub above; several are listed here.
                        if (collections.size > 1) {
                            DetailSection(title = "Collections") {
                                CollectionsSection(
                                    collections = collections,
                                    onCollectionClick = onCollectionClick
                                )
                            }
                        }

                        if (location.attachments.isNotEmpty()) {
                            DetailSection(
                                title = if (location.attachments.size == 1) "Attachment" else "Attachments"
                            ) {
                                AttachmentsSection(
                                    attachments = location.attachments,
                                    openingAttachmentId = openingAttachmentId,
                                    onOpenAttachment = onOpenAttachment
                                )
                            }
                        }

                        if (location.trails.isNotEmpty()) {
                            DetailSection(title = if (location.trails.size == 1) "Trail" else "Trails") {
                                TrailsSection(trails = location.trails, onOpenTrail = onOpenLink)
                            }
                        }

                        // The short facts that never deserved a heading each: a price, and two dates.
                        DetailSection(title = "Details") {
                            location.price?.let { price ->
                                val code = location.priceCurrency?.takeIf { it.isNotBlank() }
                                    ?: Currencies.DEFAULT
                                FactRow(
                                    label = "Price",
                                    value = "${Currencies.formatAmount(price)} $code"
                                )
                            }
                            // Dates as the rest of the page writes them ("9 Nov 2025"), not ISO.
                            FactRow(label = "Added", value = longDate(location.createdAt))
                            FactRow(label = "Last updated", value = longDate(location.updatedAt))
                        }
                    }
                }
            }

            // The page runs edge to edge under the status bar. With a photo there is no bar of
            // its own, so the title scrolled up into the clock and the icons; this keeps that
            // strip the page's colour, as the space above the photo already is.
            if (cover != null) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(MaterialTheme.colorScheme.surface)
                )
            }

            PlaceActionsToolbar(
                onOpenMaps = if (hasCoordinates) ({ onOpenMap(lat!!, lon!!) }) else null,
                onOpenWebsite = link?.let { url -> { onOpenLink(url) } },
                onEdit = onEditClick,
                onAddVisit = onAddVisitClick,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            )
        }
    }
}

// Previews

private val mockUser = UserDetails(
    uuid = "user123",
    username = "previewUser",
    dateJoined = "2025-01-01T00:00:00Z"
)

private val mockCountry = Country(
    id = 1,
    name = "Spain",
    countryCode = "ES",
    flagUrl = "",
    numRegions = 1,
    numVisits = 1,
    subregion = "Southern Europe",
    capital = "Madrid",
    longitude = -3.703790,
    latitude = 40.416775
)

private val mockRegion = Region(
    id = "region-madrid",
    name = "Community of Madrid",
    countryName = "Spain",
    numCities = 1,
    longitude = -3.703790,
    latitude = 40.416775,
    countryId = 1
)

private val mockCity = City(
    id = "city-madrid",
    name = "Madrid",
    regionName = "Community of Madrid",
    countryName = "Spain",
    longitude = -3.703790,
    latitude = 40.416775,
    regionId = "region-madrid"
)

/**
 * Creates an adventure with multiple images for testing the carousel
 */
private fun createAdventureWithMultipleImages(): Location {
    val images = listOf(
        ContentImage(
            id = "img1",
            image = "https://images.unsplash.com/photo-1571896349842-33c89424de2d",
            isPrimary = true,
            user = "user123"
        ),
        ContentImage(
            id = "img2",
            image = "https://images.unsplash.com/photo-1566073771259-6a8506099945",
            isPrimary = false,
            user = "user123"
        )
    )

    return Location(
        id = "adv1",
        user = mockUser,
        name = "Mountain Adventure",
        description = "An amazing mountain adventure with breathtaking views and challenging trails.",
        rating = 4.5,
        tags = listOf("Hiking", "Nature", "Photography"),
        location = "Rocky Mountains, Colorado",
        isPublic = true,
        collections = emptyList(),
        createdAt = "2025-01-15T10:00:00.000Z",
        updatedAt = "2025-01-20T14:30:00.000Z",
        images = images,
        link = "https://example.com/mountain-adventure",
        longitude = "-105.643240",
        latitude = "39.739236",
        visits = listOf(
            Visit(
                id = "visit1",
                location = "adv1",
                startDate = "2025-08-13T00:00:00Z",
                endDate = "2025-08-13T00:00:00Z",
                notes = "",
                timezone = "Europe/Madrid",
                createdAt = "2025-08-13T00:00:00Z",
                updatedAt = "2025-08-13T00:00:00Z"
            )
        ),
        isVisited = true,
        category = Category(
            id = "cat1",
            name = "hiking",
            displayName = "Hiking",
            icon = "🥾",
            numAdventures = "10"
        ),
        attachments = emptyList(),
        city = mockCity,
        country = mockCountry,
        region = mockRegion
    )
}

@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun AdventureDetailScreenLightPreview() {
    val mockCollections = PreviewData.sampleUltraSlimCollections.take(2)
    
    MaterialTheme(colorScheme = lightColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            AdventureDetailScreen(
                location = createAdventureWithMultipleImages(),
                collections = mockCollections,
                onBackClick = {},
                onEditClick = {},
                onOpenMap = { _, _ -> },
                onOpenLink = {}
            )
        }
    }
}

@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun AdventureDetailScreenDarkPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            AdventureDetailScreen(
                location = createAdventureWithMultipleImages().copy(
                    name = "Night Sky Photography Tour",
                    description = "Experience the wonders of astrophotography.",
                    tags = listOf("Photography", "Astronomy", "Night Tour"),
                    isPublic = false
                ),
                collections = emptyList(),
                onBackClick = {},
                onEditClick = {},
                onOpenMap = { _, _ -> },
                onOpenLink = {}
            )
        }
    }
}

@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun HotelBalnearioDetailPreview() {
    val hotelBalneario = Location(
        id = "c9cfb44c-536a-492c-87ff-8c3bb5d3eec5",
        user = mockUser,
        name = "Gran Hotel Balneario De Puente Viesgo",
        description = "Spa termal en Cantabria con aguas termales y tratamientos de bienestar",
        rating = 3.4,
        tags = listOf("Spa", "Relax", "Turismo"),
        location = "Puente Viesgo, Cantabria",
        isPublic = false,
        collections = emptyList(),
        createdAt = "2025-03-01T10:00:00.000Z",
        updatedAt = "2025-03-15T14:30:00.000Z",
        images = listOf(
            ContentImage(
                id = "img1",
                image = "https://images.unsplash.com/photo-1571896349842-33c89424de2d",
                isPrimary = true,
                user = "user123"
            )
        ),
        link = "https://www.booking.com/hotel/es/gran-balneario-de-puente-viesgo.es.html",
        longitude = "-3.965588",
        latitude = "43.299242",
        visits = emptyList(),
        isVisited = false,
        category = Category(
            id = "cat-hotel",
            name = "hotel",
            displayName = "Hotel",
            icon = "🏨",
            numAdventures = "5"
        ),
        attachments = emptyList(),
        city = mockCity,
        country = mockCountry,
        region = mockRegion
    )

    MaterialTheme(colorScheme = lightColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            AdventureDetailScreen(
                location = hotelBalneario,
                collections = emptyList(),
                onBackClick = {},
                onEditClick = {},
                onOpenMap = { _, _ -> },
                onOpenLink = {}
            )
        }
    }
}

@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun NavalagamellaDetailPreview() {
    val navalagamella = Location(
        id = "2ac911dd-8742-45e6-b105-5c04779e8bea",
        user = mockUser,
        name = "Navalagamella",
        description = "Ruta de los molinos con paisajes naturales y arroyos",
        rating = 2.2,
        tags = listOf("Senderismo", "Naturaleza"),
        location = "Navalagamella, Madrid",
        isPublic = false,
        collections = emptyList(),
        createdAt = "2025-02-20T09:15:00.000Z",
        updatedAt = "2025-03-10T11:45:00.000Z",
        images = listOf(
            ContentImage(
                id = "img2",
                image = "https://images.unsplash.com/photo-1551632811-561732d1e306",
                isPrimary = true,
                user = "user123"
            )
        ),
        link = "https://sendasdeviaje.com/navalagamella-ruta-molinos/",
        longitude = "-4.122708",
        latitude = "40.469059",
        visits = emptyList(),
        isVisited = false,
        category = Category(
            id = "cat-ruta",
            name = "ruta",
            displayName = "Ruta",
            icon = "🏞️",
            numAdventures = "3"
        ),
        attachments = emptyList(),
        city = mockCity,
        country = mockCountry,
        region = mockRegion
    )

    MaterialTheme(colorScheme = lightColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            AdventureDetailScreen(
                location = navalagamella,
                collections = emptyList(),
                onBackClick = {},
                onEditClick = {},
                onOpenMap = { _, _ -> },
                onOpenLink = {}
            )
        }
    }
}

@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun AdventureDetailScreenNoImagePreview() {
    val adventureNoImage = Location(
        id = "test1B",
        user = mockUser,
        name = "test1B",
        description = "Una aventura sin imagen para probar el diseño vacío",
        rating = 5.0,
        tags = listOf("test2", "test3"),
        location = "Albarracín, Spain",
        isPublic = false,
        collections = emptyList(),
        createdAt = "2025-01-20T10:00:00.000Z",
        updatedAt = "2025-01-20T14:30:00.000Z",
        images = emptyList(), // Sin imágenes
        link = null,
        longitude = null,
        latitude = null,
        visits = emptyList(),
        isVisited = false,
        category = null,
        attachments = emptyList(),
        city = mockCity,
        country = mockCountry,
        region = mockRegion
    )

    MaterialTheme(colorScheme = lightColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            AdventureDetailScreen(
                location = adventureNoImage,
                collections = emptyList(),
                onBackClick = {},
                onEditClick = {},
                onOpenMap = { _, _ -> },
                onOpenLink = {}
            )
        }
    }
}
