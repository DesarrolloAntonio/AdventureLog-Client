package com.desarrollodroide.adventurelog.feature.collections.ui.screens

import com.desarrollodroide.adventurelog.feature.ui.components.formSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.desarrollodroide.adventurelog.feature.ui.components.FormActionBar
import com.desarrollodroide.adventurelog.feature.ui.components.HideShellChrome
import com.desarrollodroide.adventurelog.feature.ui.components.FormHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.desarrollodroide.adventurelog.feature.ui.components.rememberDiscardGuard
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.components.BasicInfoSection
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.components.DateSection
import com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.data.CollectionFormData
import com.desarrollodroide.adventurelog.feature.ui.components.PrimaryButton
import com.desarrollodroide.adventurelog.feature.ui.components.ContentColumn

@Composable
fun AddEditCollectionScreen(
    onNavigateBack: () -> Unit,
    onSave: (CollectionFormData) -> Unit,
    modifier: Modifier = Modifier,
    initialData: CollectionFormData? = null,
    /** The form stays while saving, so a refusal leaves what was typed where it was. */
    isSaving: Boolean = false
) {
    val initialFormData = remember { initialData ?: CollectionFormData() }
    // Saveable, as the place form's: what was typed comes back after the system closes the app.
    var formData by rememberSaveable(stateSaver = formSaver(CollectionFormData.serializer())) { mutableStateOf(initialFormData) }
    // Full screen on a phone, as the canvas draws its forms: Close at the top, no app bars.
    HideShellChrome()
    val leave = rememberDiscardGuard(
        hasChanges = formData != initialFormData,
        thing = "collection",
        isEditing = initialData != null,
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

            FormHeader(
                title = if (initialData != null) "Edit collection" else "New collection",
                onClose = leave,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            BasicInfoSection(
                formData = formData,
                onFormDataChange = { formData = it }
            )

            DateSection(
                formData = formData,
                onFormDataChange = { formData = it }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
        // Save and Cancel pinned under the form, as the canvas draws it.
        FormActionBar(
            onClick = { onSave(formData) },
            text = when {
                isSaving -> "Saving…"
                initialData != null -> "Update Collection"
                else -> "Create collection"
            },
            enabled = formData.name.isNotBlank() && !isSaving,
            onCancel = leave
        )
    }
    }
}