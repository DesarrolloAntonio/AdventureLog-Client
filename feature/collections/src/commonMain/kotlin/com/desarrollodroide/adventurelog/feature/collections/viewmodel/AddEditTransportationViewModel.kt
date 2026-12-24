package com.desarrollodroide.adventurelog.feature.collections.viewmodel

import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.data.TransportDates
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionDetailUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.CreateTransportationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.UpdateTransportationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetTransportationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GenerateDescriptionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.SearchLocationsUseCase
import com.desarrollodroide.adventurelog.core.model.GeocodeSearchResult
import com.desarrollodroide.adventurelog.core.model.Transportation
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.data.TransportationFormData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class AddEditTransportationUiState(
    val isLoading: Boolean = false,
    /** Sending it. [isLoading] is up as well, which is what the iOS form reads. */
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null,
    /** The transport being edited could not be read. There is no form until it is. */
    val loadError: String? = null,
    val existingTransportation: Transportation? = null,
    val transportationTypes: List<String> = TransportationFormData.getDefaultTransportationTypes(),
    val isGeneratingDescription: Boolean = false,
    val locationSearchResults: List<GeocodeSearchResult> = emptyList(),
    val isSearchingLocation: Boolean = false,
    /** Why the last search brought nothing, when it was not that there is nothing. */
    val locationSearchError: String? = null,
    /** The collection's own dates, for "Constrain to collection dates"; null when it has none. */
    val collectionStart: String? = null,
    val collectionEnd: String? = null
)

class AddEditTransportationViewModel(
    private val createTransportationUseCase: CreateTransportationUseCase,
    private val updateTransportationUseCase: UpdateTransportationUseCase,
    private val getTransportationUseCase: GetTransportationUseCase,
    private val generateDescriptionUseCase: GenerateDescriptionUseCase,
    private val searchLocationsUseCase: SearchLocationsUseCase,
    private val getCollectionDetailUseCase: GetCollectionDetailUseCase,
    private val transportationId: String? = null,
    private val existingTransportation: Transportation? = null,
    // Transportations belong to a collection; created without one they are orphaned and never
    // appear in the collection detail screen.
    private val collectionId: String? = null
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(AddEditTransportationUiState())
    val uiState: StateFlow<AddEditTransportationUiState> = _uiState.asStateFlow()
    
    init {
        if (transportationId != null) {
            // Always from the server, never the copy carried in the route: saving that copy put
            // back every field as it was when the collection was opened (measured).
            loadTransportation(transportationId)
        } else if (existingTransportation != null) {
            _uiState.value = _uiState.value.copy(existingTransportation = existingTransportation)
        }
        collectionId?.takeIf { it.isNotBlank() }?.let(::loadCollectionDates)
    }

    /**
     * "Constrain to collection dates" was a switch that nothing read. The web limits the
     * pickers to the collection's dates, so the form needs them.
     */
    private fun loadCollectionDates(id: String) {
        viewModelScope.launch {
            val collection = (getCollectionDetailUseCase(id) as? Either.Right)?.value ?: return@launch
            _uiState.value = _uiState.value.copy(
                collectionStart = collection.startDate?.takeIf { it.isNotBlank() },
                collectionEnd = collection.endDate?.takeIf { it.isNotBlank() }
            )
        }
    }

    fun retryLoad() {
        transportationId?.let(::loadTransportation)
    }
    
    private fun loadTransportation(transportationId: String) {
        _uiState.value = _uiState.value.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            when (val result = getTransportationUseCase(transportationId)) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        loadError = result.value
                    )
                }
                is Either.Right -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        existingTransportation = result.value
                    )
                    result.value.collection?.takeIf { it.isNotBlank() }?.let(::loadCollectionDates)
                }
            }
        }
    }
    
    fun saveTransportation(formData: TransportationFormData) {
        // One save at a time, and none once it is saved and the form is on its way out.
        if (_uiState.value.isSaving || _uiState.value.isSaved) return
        // The form let an arrival before the departure through, and the server kept it.
        if (TransportDates.arrivesBeforeDeparting(formData.departureDate, formData.arrivalDate)) {
            _uiState.value = _uiState.value.copy(errorMessage = "The arrival can't be before the departure.")
            return
        }
        _uiState.value = _uiState.value.copy(isLoading = true, isSaving = true, errorMessage = null)
        viewModelScope.launch {
            val result = if (transportationId != null) {
                updateTransportationUseCase(
                    transportationId = transportationId,
                    name = formData.name,
                    type = formData.type,
                    description = formData.description,
                    rating = formData.rating.toDouble(),
                    link = formData.link,
                    fromLocation = formData.fromLocation,
                    toLocation = formData.toLocation,
                    departureDate = formData.departureDate,
                    arrivalDate = formData.arrivalDate,
                    departureTimezone = formData.departureTimezone,
                    arrivalTimezone = formData.arrivalTimezone,
                    flightNumber = formData.flightNumber,
                    distance = formData.distance,
                    originLatitude = formData.originLatitude,
                    originLongitude = formData.originLongitude,
                    destinationLatitude = formData.destinationLatitude,
                    destinationLongitude = formData.destinationLongitude,
                    isPublic = formData.isPublic,
                    images = emptyList(),
                    attachments = formData.attachments
                )
            } else {
                createTransportationUseCase(
                    name = formData.name,
                    type = formData.type,
                    description = formData.description,
                    rating = formData.rating.toDouble(),
                    link = formData.link,
                    fromLocation = formData.fromLocation,
                    toLocation = formData.toLocation,
                    departureDate = formData.departureDate,
                    arrivalDate = formData.arrivalDate,
                    departureTimezone = formData.departureTimezone,
                    arrivalTimezone = formData.arrivalTimezone,
                    flightNumber = formData.flightNumber,
                    distance = formData.distance,
                    originLatitude = formData.originLatitude,
                    originLongitude = formData.originLongitude,
                    destinationLatitude = formData.destinationLatitude,
                    destinationLongitude = formData.destinationLongitude,
                    isPublic = formData.isPublic,
                    images = emptyList(),
                    attachments = formData.attachments,
                    collectionId = collectionId
                )
            }
            
            when (result) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isSaving = false,
                        errorMessage = result.value
                    )
                }
                is Either.Right -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isSaving = false,
                        isSaved = true
                    )
                }
            }
        }
    }
    
    fun generateDescription(name: String, onDescriptionGenerated: (String) -> Unit) {
        if (name.isBlank()) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Please enter a transportation name first"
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
     * The search field calls this on every keystroke. Each call used to start its own request and
     * whichever answered last won, so "Valencia" showed the results for "Valen" and "Madrid Atocha"
     * said "No results found" because "Madrid A" took five seconds. Only the latest
     * query is kept: the previous one is cancelled, and nothing is sent until typing pauses.
     */
    private var searchJob: Job? = null

    fun searchLocations(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.value = _uiState.value.copy(
                locationSearchResults = emptyList(),
                isSearchingLocation = false,
                locationSearchError = null
            )
            return
        }
        
        // Searching from the first keystroke: during the pause the modal would otherwise say
        // "No results found" for a query that was never sent.
        _uiState.value = _uiState.value.copy(
            isSearchingLocation = true,
            locationSearchError = null
        )
        searchJob = viewModelScope.launch {
            delay(LOCATION_SEARCH_DEBOUNCE_MS)
            
            when (val result = searchLocationsUseCase(query)) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isSearchingLocation = false,
                        locationSearchResults = emptyList(),
                        locationSearchError = result.value
                    )
                }
                is Either.Right -> {
                    _uiState.value = _uiState.value.copy(
                        isSearchingLocation = false,
                        locationSearchResults = result.value
                    )
                }
            }
        }
    }
    
    fun clearLocationSearch() {
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            locationSearchResults = emptyList(),
            isSearchingLocation = false,
            locationSearchError = null
        )
    }
    
    fun clearSavedState() {
        _uiState.value = _uiState.value.copy(isSaved = false)
    }
    
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}

internal const val LOCATION_SEARCH_DEBOUNCE_MS = 300L
