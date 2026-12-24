package com.desarrollodroide.adventurelog.feature.detail.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.GetAllCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetLocationUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetShareImageUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.ObserveCollectionsUseCase
import com.desarrollodroide.adventurelog.core.model.Attachment
import com.desarrollodroide.adventurelog.core.model.Location
import com.desarrollodroide.adventurelog.core.model.toSafeFileName
import com.desarrollodroide.adventurelog.core.model.UltraSlimCollection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import co.touchlab.kermit.Logger
import com.desarrollodroide.adventurelog.feature.detail.domain.FileHandoff
import com.desarrollodroide.adventurelog.feature.detail.domain.Handoff

private val logger = Logger.withTag("AdventureDetailViewModel")

sealed class LocationState {
    data object Loading : LocationState()
    data class Success(val location: Location) : LocationState()
    data class Error(val message: String) : LocationState()
}

class AdventureDetailViewModel(
    private val getLocationUseCase: GetLocationUseCase,
    private val fileHandoff: FileHandoff,
    private val getShareImageUseCase: GetShareImageUseCase,
    private val observeCollectionsUseCase: ObserveCollectionsUseCase,
    private val getAllCollectionsUseCase: GetAllCollectionsUseCase
) : ViewModel() {

    private val _attachmentMessage = MutableStateFlow<String?>(null)
    val attachmentMessage: StateFlow<String?> = _attachmentMessage.asStateFlow()

    private val _openingAttachmentId = MutableStateFlow<String?>(null)
    val openingAttachmentId: StateFlow<String?> = _openingAttachmentId.asStateFlow()

    /** The page is an older or shorter copy: the server could not be read. Null when it is up to date. */
    private val _staleMessage = MutableStateFlow<String?>(null)
    val staleMessage: StateFlow<String?> = _staleMessage.asStateFlow()

    fun clearStaleMessage() { _staleMessage.value = null }

    private val _locationState = MutableStateFlow<LocationState>(LocationState.Loading)
    val locationState: StateFlow<LocationState> = _locationState.asStateFlow()

    private val allCollections: StateFlow<List<UltraSlimCollection>> = observeCollectionsUseCase()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // combine, not map + allCollections.value: the location can finish loading before
    // observeCollectionsUseCase()'s first emission lands, and a one-shot read of .value at that
    // instant would freeze this on an empty list forever, since _locationState never emits again
    // once it reaches Success.
    val collections: StateFlow<List<UltraSlimCollection>> = combine(
        _locationState,
        allCollections
    ) { state, all ->
        when (state) {
            is LocationState.Success -> {
                all.filter { collection ->
                    state.location.collections.contains(collection.id)
                }
            }
            else -> emptyList()
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    /**
     * Shows the list's copy of the place at once, when it was opened from a list, then reads the
     * place itself from the server. The list's copy is not the whole place: on a 0.14 server it has
     * no attachments, so a GPX track never reached the map (#64).
     */
    fun loadLocation(locationId: String) {
        viewModelScope.launch {
            val listCopy = getLocationUseCase.listCopy(locationId)
            getLocationUseCase.clearSelectedLocation()
            // Read again, the page keeps showing the place it has while the server answers.
            val onScreen = (_locationState.value as? LocationState.Success)?.location?.takeIf { it.id == locationId }
            val copy = listCopy ?: onScreen
            _locationState.value = copy?.let { LocationState.Success(it) } ?: LocationState.Loading
            _staleMessage.value = null

            when (val result = getLocationUseCase(locationId, fromServer = true)) {
                is Either.Right -> {
                    _locationState.value = LocationState.Success(result.value)
                    readMissingCollections(result.value)
                }
                is Either.Left -> {
                    logger.e { "Could not read location $locationId: ${result.value}" }
                    // With a copy on screen, a failed read leaves it there and says it is one.
                    if (copy == null) _locationState.value = LocationState.Error(result.value)
                    else _staleMessage.value = result.value
                }
            }
        }
    }

    /**
     * The page names its collections from the app's list of them, which only the Places and
     * Collections tabs read. Opened from Home before either, a place seemed to be in none.
     */
    private suspend fun readMissingCollections(location: Location) {
        val known = observeCollectionsUseCase().value.map { it.id }
        if (!known.containsAll(location.collections)) getAllCollectionsUseCase(forceRefresh = true)
    }

    /**
     * Attachments are served behind the same auth check as photos, so the file is fetched with
     * the signed-in client and handed to a viewer as a local copy. Opening the URL directly - in
     * a browser or a document app - would come back 403.
     */
    fun openAttachment(attachment: Attachment) {
        if (_openingAttachmentId.value != null) return

        viewModelScope.launch {
            _openingAttachmentId.value = attachment.id

            _attachmentMessage.value = when (
                fileHandoff.open(attachment.file, attachment.displayFileName())
            ) {
                Handoff.COULD_NOT_FETCH -> "Could not download this attachment."
                Handoff.NOTHING_TAKES_IT ->
                    "Nothing on this device can open a .${attachment.extension} file."
                Handoff.DONE -> null
            }
            _openingAttachmentId.value = null
        }
    }

    /**
     * Shares the card the server renders, not a link: this server sits on a private network, so a
     * URL would be useless to whoever receives it.
     */
    fun shareLocation(location: Location) {
        viewModelScope.launch {
            _attachmentMessage.value = when (val result = getShareImageUseCase(location.id)) {
                is Either.Left -> result.value
                is Either.Right -> {
                    val fileName = location.name.toSafeFileName(extension = "png")
                    when (fileHandoff.share(result.value, fileName)) {
                        Handoff.DONE -> null
                        else -> "Nothing on this device can share an image."
                    }
                }
            }
        }
    }

    fun clearAttachmentMessage() {
        _attachmentMessage.value = null
    }

    private fun Attachment.displayFileName(): String {
        val fromUrl = file.substringAfterLast('/').substringBefore('?')
        val base = name?.takeIf { it.isNotBlank() } ?: fromUrl.substringBeforeLast('.')
        return if (extension.isBlank()) base else "$base.${extension.trimStart('.')}"
    }
}