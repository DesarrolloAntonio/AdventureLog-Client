package com.desarrollodroide.adventurelog.feature.collections.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.CreateCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionDetailUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.UpdateCollectionUseCase
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.data.CollectionFormData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AddEditCollectionUiState(
    /** Reading the collection being edited: there is no form to show yet. */
    val isLoading: Boolean = false,
    /**
     * Sending it. Kept apart from [isLoading] because the screen swapped the form for a spinner on
     * either, and the form came back rebuilt - so a save that failed offline threw away everything
     * typed.
     */
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null,
    val initialData: CollectionFormData? = null,
    /** Editing: the collection could not be read, so there is no form to show. */
    val loadError: String? = null
)

class AddEditCollectionViewModel(
    private val collectionId: String?,
    private val createCollectionUseCase: CreateCollectionUseCase,
    private val getCollectionDetailUseCase: GetCollectionDetailUseCase,
    private val updateCollectionUseCase: UpdateCollectionUseCase
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(AddEditCollectionUiState())
    val uiState: StateFlow<AddEditCollectionUiState> = _uiState.asStateFlow()
    
    init {
        if (collectionId != null) {
            loadCollection()
        }
    }
    
    fun retryLoad() {
        if (collectionId != null && !_uiState.value.isLoading) loadCollection()
    }

    private fun loadCollection() {
        // Set before the coroutine starts, so the screen never shows an empty form in between.
        _uiState.value = _uiState.value.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            when (val result = getCollectionDetailUseCase(collectionId!!)) {
                is Either.Left -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        loadError = result.value
                    )
                }
                is Either.Right -> {
                    val collection = result.value
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        initialData = CollectionFormData(
                            name = collection.name,
                            description = collection.description,
                            isPublic = collection.isPublic,
                            startDate = collection.startDate ?: "",
                            endDate = collection.endDate ?: "",
                            link = collection.link ?: ""
                        )
                    )
                }
            }
        }
    }
    
    fun saveCollection(formData: CollectionFormData) {
        // Not read yet, so the form can only be an empty one: saved, it renamed the trip, dropped
        // its description and made it private.
        val loaded = _uiState.value.initialData
        if (collectionId != null && loaded == null) return
        // The server keeps both dates of a trip or neither, and refuses one alone.
        val hadDates = loaded != null && loaded.startDate.isNotBlank() && loaded.endDate.isNotBlank()
        if (hadDates && formData.startDate.isBlank() != formData.endDate.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Keep both dates, or clear both.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
            try {
                val result = if (collectionId != null) {
                    // Update existing collection
                    updateCollectionUseCase(
                        collectionId = collectionId,
                        name = formData.name,
                        description = formData.description,
                        isPublic = formData.isPublic,
                        startDate = formData.startDate.ifEmpty { null },
                        endDate = formData.endDate.ifEmpty { null },
                        link = formData.link.ifEmpty { null }
                    )
                } else {
                    // Create new collection
                    createCollectionUseCase(
                        name = formData.name,
                        description = formData.description,
                        isPublic = formData.isPublic,
                        startDate = formData.startDate.ifEmpty { null },
                        endDate = formData.endDate.ifEmpty { null },
                        link = formData.link.ifEmpty { null }
                    )
                }
                
                when (result) {
                    is Either.Left -> {
                        _uiState.value = _uiState.value.copy(
                            isSaving = false,
                            errorMessage = result.value
                        )
                    }
                    is Either.Right -> {
                        _uiState.value = _uiState.value.copy(
                            isSaving = false,
                            isSaved = true
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = e.message ?: "Failed to save collection"
                )
            }
        }
    }
    
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun clearSavedState() {
        _uiState.value = _uiState.value.copy(isSaved = false)
    }
}