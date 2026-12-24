package com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation

import com.desarrollodroide.adventurelog.feature.ui.components.formSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.desarrollodroide.adventurelog.feature.ui.components.LoadFailed
import com.desarrollodroide.adventurelog.feature.ui.components.FormActionBar
import com.desarrollodroide.adventurelog.feature.ui.components.HideShellChrome
import com.desarrollodroide.adventurelog.feature.ui.components.FormHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.desarrollodroide.adventurelog.feature.ui.components.rememberDiscardGuard
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.adventurelog.core.model.GeocodeSearchResult
import com.desarrollodroide.adventurelog.core.model.Transportation
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.components.BasicInfoTransportationSection
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.components.DateTransportationSection
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.components.LocationTransportationSection
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEditTransportation.data.TransportationFormData
import com.desarrollodroide.adventurelog.feature.collections.viewmodel.AddEditTransportationViewModel
import com.desarrollodroide.adventurelog.feature.ui.components.PrimaryButton
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import com.desarrollodroide.adventurelog.feature.ui.components.ContentColumn
import com.desarrollodroide.adventurelog.feature.ui.components.snackbarPlace

@Composable
fun AddEditTransportationScreen(
    transportationId: String?,
    transportation: Transportation?,
    collectionId: String? = null,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel = koinViewModel<AddEditTransportationViewModel> {
        parametersOf(transportationId, transportation, collectionId)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            onNavigateBack()
            viewModel.clearSavedState()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AddEditTransportationContent(
            isEditMode = transportationId != null,
            existingTransportation = uiState.existingTransportation,
            transportationTypes = uiState.transportationTypes,
            isSaving = uiState.isSaving,
            onNavigateBack = onNavigateBack,
            onSave = { formData ->
                viewModel.saveTransportation(formData)
            },
            onGenerateDescription = { name, onDescriptionGenerated ->
                viewModel.generateDescription(name, onDescriptionGenerated)
            },
            isGeneratingDescription = uiState.isGeneratingDescription,
            locationSearchResults = uiState.locationSearchResults,
            isSearchingLocation = uiState.isSearchingLocation,
            locationSearchError = uiState.locationSearchError,
            loadError = uiState.loadError,
            onRetryLoad = viewModel::retryLoad,
            onSearchLocation = { query ->
                viewModel.searchLocations(query)
            },
            onClearLocationSearch = {
                viewModel.clearLocationSearch()
            },
            collectionStart = uiState.collectionStart,
            collectionEnd = uiState.collectionEnd
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).snackbarPlace()
        )
    }
}

@Composable
fun AddEditTransportationContent(
    isEditMode: Boolean = false,
    existingTransportation: Transportation? = null,
    transportationTypes: List<String>,
    isSaving: Boolean = false,
    onNavigateBack: () -> Unit,
    onSave: (TransportationFormData) -> Unit,
    onGenerateDescription: (name: String, onDescriptionGenerated: (String) -> Unit) -> Unit,
    isGeneratingDescription: Boolean,
    locationSearchResults: List<GeocodeSearchResult> = emptyList(),
    isSearchingLocation: Boolean = false,
    locationSearchError: String? = null,
    loadError: String? = null,
    onRetryLoad: () -> Unit = {},
    onSearchLocation: (String) -> Unit = {},
    onClearLocationSearch: () -> Unit = {},
    collectionStart: String? = null,
    collectionEnd: String? = null,
    modifier: Modifier = Modifier
) {
    // Full screen on a phone, as the canvas draws its forms: Close at the top, no app bars.
    HideShellChrome()

    if (isEditMode && existingTransportation == null) {
        // Editing needs the record from the server; without it there is no form to save.
        if (loadError != null) {
            LoadFailed(message = loadError, onRetry = onRetryLoad, onGoBack = onNavigateBack, modifier = modifier)
            return
        }
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val initialFormData = remember(existingTransportation) {
        if (existingTransportation != null) {
            TransportationFormData.fromTransportation(existingTransportation)
        } else {
            TransportationFormData()
        }
    }
    // Saveable, as the place form's: what was typed comes back after the system closes the app. Below
    // the wait above, or the form's first drawing, with no transport yet, would use it up.
    var formData by rememberSaveable(existingTransportation?.id, stateSaver = formSaver(TransportationFormData.serializer())) {
        mutableStateOf(initialFormData)
    }
    val leave = rememberDiscardGuard(
        hasChanges = formData != initialFormData,
        thing = "transport",
        isEditing = isEditMode,
        onLeave = onNavigateBack
    )

    // A form is the clearest case for the content column: a text field drawn 1200dp wide is a
    // box the length of the screen holding a place name, and the eye loses the line it is on.
    ContentColumn(modifier) {
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // Every other item form says what it is making; this one opened straight on its first
            // section.
            FormHeader(
                title = if (isEditMode) "Edit transport" else "New transport",
                onClose = leave,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            BasicInfoTransportationSection(
                formData = formData,
                transportationTypes = transportationTypes,
                onFormDataChange = { formData = it },
                onGenerateDescription = {
                    onGenerateDescription(formData.name) { generatedDescription ->
                        formData = formData.copy(description = generatedDescription)
                    }
                },
                isGeneratingDescription = isGeneratingDescription
            )

            DateTransportationSection(
                formData = formData,
                onFormDataChange = { formData = it },
                collectionStart = collectionStart,
                collectionEnd = collectionEnd
            )

            LocationTransportationSection(
                formData = formData,
                onFormDataChange = { formData = it },
                locationSearchResults = locationSearchResults,
                isSearchingLocation = isSearchingLocation,
                locationSearchError = locationSearchError,
                onSearchLocation = onSearchLocation,
                onClearLocationSearch = onClearLocationSearch
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
        // Save and Cancel pinned under the form, as the canvas draws it.
        FormActionBar(
            onClick = { onSave(formData) },
            text = when {
                isSaving -> "Saving…"
                isEditMode -> "Update Transportation"
                else -> "Create Transportation"
            },
            // Nothing on the screen said it was being saved, so it was tapped again and the trip
            // got the same transport twice.
            enabled = !isSaving,
            onCancel = leave
        )
    }
    }
}
