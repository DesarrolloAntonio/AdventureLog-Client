package com.desarrollodroide.adventurelog.feature.locations.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.CreateLocationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.UpdateLocationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetLocationUseCase
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.visitFormOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.desarrollodroide.adventurelog.core.model.ContentImage
import com.desarrollodroide.adventurelog.core.model.Category
import com.desarrollodroide.adventurelog.core.domain.repository.UserRepository
import com.desarrollodroide.adventurelog.core.model.Currencies
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.Trail
import com.desarrollodroide.adventurelog.core.model.TrailFormData
import com.desarrollodroide.adventurelog.core.model.Visit
import com.desarrollodroide.adventurelog.core.model.VisitFormData
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCategoriesUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GenerateDescriptionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SearchLocationsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.ReverseGeocodeUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SearchWikipediaImageUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.WikipediaImageResult
import com.desarrollodroide.adventurelog.core.domain.usecase.CreateCategoryUseCase
import com.desarrollodroide.adventurelog.core.model.GeocodeSearchResult
import com.desarrollodroide.adventurelog.core.model.ReverseGeocodeResult
import com.desarrollodroide.adventurelog.core.domain.usecase.SyncLocationTrailsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SyncLocationVisitsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SyncLocationImagesUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.UploadImageUseCase
import com.desarrollodroide.adventurelog.feature.ui.util.ImageBytesProvider
import com.desarrollodroide.adventurelog.feature.ui.data.ImageFormData
import com.desarrollodroide.adventurelog.feature.ui.data.ImageType

data class AddEditAdventureUiState(
    val isLoading: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null,
    val categories: List<Category> = emptyList(),
    val existingLocation: Location? = null,
    val isGeneratingDescription: Boolean = false,
    val locationSearchResults: List<GeocodeSearchResult> = emptyList(),
    val isSearchingLocation: Boolean = false,
    val reverseGeocodeResult: ReverseGeocodeResult? = null,
    val wikipediaImageState: WikipediaImageResult = WikipediaImageResult.Idle,
    val uploadingImagesCount: Int = 0,
    val totalImagesToUpload: Int = 0,
    val isSavingLocation: Boolean = false,
    /** Editing: the place could not be loaded from the server, so there is no form to show. */
    val loadError: String? = null
)

class AddEditAdventureViewModel(
    private val createLocationUseCase: CreateLocationUseCase,
    private val updateLocationUseCase: UpdateLocationUseCase,
    private val getLocationUseCase: GetLocationUseCase,
    private val getCategoriesUseCase: GetCategoriesUseCase,
    private val generateDescriptionUseCase: GenerateDescriptionUseCase,
    private val searchLocationsUseCase: SearchLocationsUseCase,
    private val reverseGeocodeUseCase: ReverseGeocodeUseCase,
    private val searchWikipediaImageUseCase: SearchWikipediaImageUseCase,
    private val createCategoryUseCase: CreateCategoryUseCase,
    private val uploadImageUseCase: UploadImageUseCase,
    private val syncLocationVisitsUseCase: SyncLocationVisitsUseCase,
    private val syncLocationTrailsUseCase: SyncLocationTrailsUseCase,
    private val syncLocationImagesUseCase: SyncLocationImagesUseCase,
    private val imageBytesProvider: ImageBytesProvider,
    private val userRepository: UserRepository,
    private val adventureId: String? = null,
    private val existingLocation: Location? = null
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(AddEditAdventureUiState())
    val uiState: StateFlow<AddEditAdventureUiState> = _uiState.asStateFlow()

    /**
     * The account's preferred currency, which the web uses to pre-fill the money field on a new
     * item. Falls back to the shared default before the session has loaded.
     */
    val defaultCurrency: String
        get() = userRepository.activeSession?.defaultCurrency ?: Currencies.DEFAULT
    
    init {
        loadCategories()
        if (adventureId != null) {
            // The form is filled from the server, not from the copy the list handed over: saving
            // that copy put back every field as the list had loaded it, over a description changed
            // on the web in the meantime (measured).
            loadAdventure(adventureId)
        } else if (existingLocation != null) {
            _uiState.value = _uiState.value.copy(existingLocation = existingLocation)
        }
    }

    fun retryLoad() {
        adventureId?.let(::loadAdventure)
    }
    
    private fun loadAdventure(adventureId: String) {
        // Set before the coroutine starts, so the screen never shows an empty form in between.
        _uiState.value = _uiState.value.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            when (val result = getLocationUseCase(adventureId, fromServer = true)) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        loadError = result.value
                    )
                }
                is Either.Right -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        existingLocation = result.value
                    )
                }
            }
        }
    }
    
    private fun loadCategories() {
        viewModelScope.launch {
            when (val result = getCategoriesUseCase()) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = result.value
                    )
                }
                is Either.Right -> {
                    _uiState.value = _uiState.value.copy(
                        categories = result.value
                    )
                }
            }
        }
    }
    
    /**
     * The place a Create in this form has already made. Set, a later Save updates it: a photo that
     * failed to upload left the form open, and Create again would have posted a second place.
     */
    private var createdLocationId: String? = null
    /** The photos added in this form that are up, by the uri the form knows them by. */
    private val uploadedImages = mutableMapOf<String, ContentImage?>()
    /** The one of them the server was already asked to make the primary photo. */
    private var primaryUri: String? = null

    /**
     * What an earlier Save of this form already did, for the Save after a photo failed. The form
     * still holds the visits and trails it added without an id, so each Save created them again,
     * and it asked for the deleted ones to be deleted twice.
     */
    private val createdVisits = mutableListOf<Pair<VisitFormData, Visit>>()
    private val createdTrails = mutableListOf<Pair<TrailFormData, Trail>>()
    private val deletedIds = mutableSetOf<String>()

    /**
     * [intoCollectionId]: the trip a new place was started from. The trip card's "Add a place"
     * opened a blank form and the place landed in no trip at all.
     */
    fun saveLocation(formData: LocationFormData, intoCollectionId: String? = null) {
        // One save at a time: a double tap on Create made two places (measured).
        if (_uiState.value.isSavingLocation) return
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            isSavingLocation = true,
            errorMessage = null
        )
        viewModelScope.launch {
            try {
                save(formData, intoCollectionId)
            } finally {
                _uiState.value = _uiState.value.copy(isSavingLocation = false)
            }
        }
    }

    private suspend fun save(formData: LocationFormData, intoCollectionId: String?) {
            val targetId = adventureId ?: createdLocationId
            val result = if (targetId != null) {
                updateLocationUseCase(
                    locationId = targetId,
                    name = formData.name,
                    description = formData.description,
                    category = formData.category,
                    rating = formData.rating.toDouble(),
                    link = formData.link,
                    location = formData.location,
                    latitude = formData.latitude,
                    longitude = formData.longitude,
                    isPublic = formData.isPublic,
                    tags = formData.tags,
                    price = formData.price.toDoubleOrNull(),
                    priceCurrency = formData.priceCurrency
                )
            } else {
                val category = formData.category
                if (category == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = "Please select a category"
                    )
                    return
                }
                
                createLocationUseCase(
                    name = formData.name,
                    description = formData.description,
                    category = category,
                    rating = formData.rating.toDouble(),
                    link = formData.link,
                    location = formData.location,
                    latitude = formData.latitude,
                    longitude = formData.longitude,
                    isPublic = formData.isPublic,
                    tags = formData.tags,
                    visits = formData.visits,
                    price = formData.price.toDoubleOrNull(),
                    priceCurrency = formData.priceCurrency,
                    collectionIds = listOfNotNull(intoCollectionId?.takeIf { it.isNotBlank() })
                )
            }
            
            when (result) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = result.value
                    )
                }
                is Either.Right -> {
                    val createdLocation = result.value
                    // The place is saved from here on. What does not get through after it keeps
                    // the form open with the reason: it used to close as if all was well, and the
                    // visit typed in it was gone. A second Save sends only what is missing.
                    var warning: String? = null
                    if (adventureId == null) createdLocationId = createdLocation.id

                    // Visits cannot ride along with the location: each one needs the id of a
                    // location that does not exist yet while it is being created. They are
                    // reconciled here, once there is an id, exactly as the web client does.
                    val loadedVisits = _uiState.value.existingLocation?.visits.orEmpty()
                    val savedVisits = createdVisits.map { (typed, saved) -> typed.copy(id = saved.id) }
                    val visitsResult = syncLocationVisitsUseCase(
                        locationId = createdLocation.id,
                        existing = loadedVisits.filter { it.id !in deletedIds } + createdVisits.map { it.second },
                        edited = formData.visits.withSavedIds(savedVisits, { it.id }, { visit, id -> visit.copy(id = id) }),
                        original = loadedVisits.map(::visitFormOf) + savedVisits,
                        onCreated = { typed, saved -> createdVisits += typed to saved },
                        onDeleted = { id ->
                            deletedIds += id
                            createdVisits.removeAll { it.second.id == id }
                        }
                    )
                    if (visitsResult is Either.Left) warning = visitsResult.value

                    // Trails carry a location id too, so they follow the same after-the-fact path.
                    val loadedTrails = _uiState.value.existingLocation?.trails.orEmpty()
                    val savedTrails = createdTrails.map { (typed, saved) -> typed.copy(id = saved.id) }
                    val trailsResult = syncLocationTrailsUseCase(
                        locationId = createdLocation.id,
                        existing = loadedTrails.filter { it.id !in deletedIds } + createdTrails.map { it.second },
                        edited = formData.trails.withSavedIds(savedTrails, { it.id }, { trail, id -> trail.copy(id = id) }),
                        onCreated = { typed, saved -> createdTrails += typed to saved },
                        onDeleted = { id ->
                            deletedIds += id
                            createdTrails.removeAll { it.second.id == id }
                        }
                    )
                    if (trailsResult is Either.Left) warning = warning ?: trailsResult.value

                    if (adventureId != null) {
                        val imagesResult = syncLocationImagesUseCase(
                            existing = _uiState.value.existingLocation?.images.orEmpty().filter { it.id !in deletedIds },
                            keptIds = formData.images.mapNotNull { it.serverId },
                            primaryId = formData.images.firstOrNull { it.isPrimary }?.serverId,
                            onDeleted = { deletedIds += it }
                        )
                        if (imagesResult is Either.Left) warning = warning ?: imagesResult.value
                    }

                    // Only photos added in this form are uploaded. Uploading the ones already on
                    // the server again doubled every photo of a public place on each save, and on
                    // a private one the download was refused, holding the form open with "Failed to
                    // read image file" after the place had already saved (measured).
                    val newImages = formData.images.filter { it.serverId == null && it.uri !in uploadedImages }
                    if (newImages.isNotEmpty()) {
                        _uiState.value = _uiState.value.copy(
                            totalImagesToUpload = newImages.size,
                            uploadingImagesCount = 0
                        )
                        
                        if (!uploadImages(locationId = createdLocation.id, images = newImages)) return
                    }
                    warning = warning ?: makePrimary(formData.images)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isSaved = warning == null,
                        errorMessage = warning,
                        uploadingImagesCount = 0,
                        totalImagesToUpload = 0
                    )
                }
            }
    }
    
    /** Whether all of them are up. When one fails the form is left open with the reason. */
    private suspend fun uploadImages(
        locationId: String,
        images: List<ImageFormData>
    ): Boolean {
        var uploadedCount = 0
        
        for (image in images) {
            val imageBytes = when (image.type) {
                ImageType.LOCAL_FILE -> {
                    imageBytesProvider.getImageBytes(image.uri)
                }
                ImageType.URL, ImageType.WIKIPEDIA -> {
                    imageBytesProvider.downloadImageFromUrl(image.uri)
                }
            }
            
            if (imageBytes == null) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "Failed to read image file"
                )
                return false
            }
            
            val fileName = when (image.type) {
                ImageType.LOCAL_FILE -> imageBytesProvider.getFileName(image.uri)
                ImageType.URL, ImageType.WIKIPEDIA -> webPhotoFileName(image.uri)
            }
            
            when (val upload = uploadImageUseCase(
                contentType = "location",
                objectId = locationId,
                imageBytes = imageBytes,
                fileName = fileName
            )) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = "Failed to upload image: $fileName"
                    )
                    return false
                }
                is Either.Right -> {
                    uploadedImages[image.uri] = upload.value
                    uploadedCount++
                    _uiState.value = _uiState.value.copy(
                        uploadingImagesCount = uploadedCount
                    )
                }
            }
        }
        
        return true
    }
    
    /**
     * The server saves every new photo as an ordinary one, so the one badged "Primary" is asked for.
     * Returns the reason when it could not be done.
     */
    private suspend fun makePrimary(images: List<ImageFormData>): String? {
        val uri = images.firstOrNull { it.isPrimary && it.serverId == null }?.uri ?: return null
        if (uri == primaryUri || uri !in uploadedImages) return null
        val saved = uploadedImages[uri]
        if (saved == null) {
            // Its id is not known, so there is nothing to ask for: told once, not on every Save.
            primaryUri = uri
            return "The place was saved, but the primary photo could not be changed."
        }
        val result = syncLocationImagesUseCase(existing = listOf(saved), keptIds = listOf(saved.id), primaryId = saved.id)
        if (result is Either.Left) return result.value
        primaryUri = uri
        return null
    }

    fun clearSavedState() {
        _uiState.value = _uiState.value.copy(isSaved = false)
    }
    
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
    
    fun generateDescription(name: String, onDescriptionGenerated: (String) -> Unit) {
        if (name.isBlank()) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Please enter a location name first"
            )
            return
        }
        
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isGeneratingDescription = true,
                errorMessage = null
            )
            
            when (val result = generateDescriptionUseCase(name)) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isGeneratingDescription = false,
                        errorMessage = "Failed to generate description: ${result.value}"
                    )
                }
                is Either.Right -> {
                    _uiState.value = _uiState.value.copy(
                        isGeneratingDescription = false
                    )
                    onDescriptionGenerated(result.value)
                }
            }
        }
    }
    
    /**
     * Called on every keystroke. Each call used to start its own request and whichever answered last
     * won, so "Valencia" showed the results for "Valen". Only the latest query is kept:
     * the previous one is cancelled, and nothing is sent until typing pauses.
     */
    private var searchJob: Job? = null

    fun searchLocations(query: String) {
        searchJob?.cancel()
        if (query.isBlank() || query.length <= 2) {
            _uiState.value = _uiState.value.copy(
                locationSearchResults = emptyList(),
                isSearchingLocation = false
            )
            return
        }
        
        // Searching from the first keystroke: during the pause the modal would otherwise say
        // "No results found" for a query that was never sent.
        _uiState.value = _uiState.value.copy(
            isSearchingLocation = true,
            errorMessage = null
        )
        searchJob = viewModelScope.launch {
            delay(LOCATION_SEARCH_DEBOUNCE_MS)
            
            try {
                when (val result = searchLocationsUseCase(query)) {
                    is Either.Left -> {
                        _uiState.value = _uiState.value.copy(
                            isSearchingLocation = false,
                            locationSearchResults = emptyList(),
                            errorMessage = result.value
                        )
                    }
                    is Either.Right -> {
                        _uiState.value = _uiState.value.copy(
                            isSearchingLocation = false,
                            locationSearchResults = result.value
                        )
                    }
                }
            } catch (e: CancellationException) {
                // A newer query took over and owns the state now; clearing it here would wipe
                // what the newer search shows.
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSearchingLocation = false,
                    locationSearchResults = emptyList(),
                    errorMessage = e.message ?: "Search failed"
                )
            }
        }
    }
    
    fun clearLocationSearch() {
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            locationSearchResults = emptyList(),
            isSearchingLocation = false
        )
    }
    
    private var reverseGeocodeJob: Job? = null

    /** The address of the last spot asked for: one asked before it no longer matters. */
    fun reverseGeocode(latitude: Double, longitude: Double) {
        reverseGeocodeJob?.cancel()
        // Emptied, so the same address twice in a row is still news to the form.
        _uiState.value = _uiState.value.copy(reverseGeocodeResult = null)
        reverseGeocodeJob = viewModelScope.launch {
            when (val result = reverseGeocodeUseCase(latitude, longitude)) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = result.value
                    )
                }
                is Either.Right -> {
                    _uiState.value = _uiState.value.copy(
                        reverseGeocodeResult = result.value
                    )
                    // If we got a display name from reverse geocoding, we can update the location
                    // This would need to be handled in the UI layer
                }
            }
        }
    }
    
    fun searchWikipediaImage(query: String) {
        viewModelScope.launch {
            searchWikipediaImageUseCase(query).collectLatest { result ->
                _uiState.value = _uiState.value.copy(
                    wikipediaImageState = result
                )
            }
        }
    }
    
    fun resetWikipediaImageState() {
        _uiState.value = _uiState.value.copy(
            wikipediaImageState = WikipediaImageResult.Idle
        )
    }
    
    fun createCategory(name: String, icon: String) {
        viewModelScope.launch {
            when (val result = createCategoryUseCase(
                name = name.lowercase().replace(" ", "_"),
                displayName = name,
                icon = icon
            )) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = "Failed to create category: ${result.value}"
                    )
                }
                is Either.Right -> {
                    loadCategories()
                }
            }
        }
    }
}

internal const val LOCATION_SEARCH_DEBOUNCE_MS = 300L

/**
 * The form's rows, the ones an earlier save created now with the id they got. A row is recognised
 * by its content, and each saved one is given out once: two equal rows are two records. One edited
 * since is not recognised, so it is created and the version saved before it is deleted.
 */
private fun <T> List<T>.withSavedIds(saved: List<T>, idOf: (T) -> String?, withId: (T, String?) -> T): List<T> {
    val left = saved.toMutableList()
    return map { row ->
        val match = left.firstOrNull { idOf(row) == null && withId(it, null) == row } ?: return@map row
        left.remove(match)
        match
    }
}

/**
 * The name a photo from a link is uploaded under: the link's last segment without its query or
 * fragment, which Wikipedia's thumbnails always carry ("…jpg?utm_source=…") and the server refused
 * as a file it could not read a type from. A segment with no extension is taken to be a JPEG.
 */
internal fun webPhotoFileName(url: String): String {
    val lastSegment = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
    return if (lastSegment.contains('.')) lastSegment else "image.jpg"
}
