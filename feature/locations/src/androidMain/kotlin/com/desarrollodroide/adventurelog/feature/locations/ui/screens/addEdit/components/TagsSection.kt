package com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.desarrollodroide.adventurelog.core.model.userTags
import com.desarrollodroide.adventurelog.feature.locations.ui.screens.addEdit.data.LocationFormData
import com.desarrollodroide.adventurelog.feature.ui.components.SectionCard
import com.desarrollodroide.adventurelog.feature.ui.components.StyledTextField
import com.desarrollodroide.adventurelog.feature.ui.components.ChipTone
import com.desarrollodroide.adventurelog.feature.ui.components.MetaChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsSection(
    formData: LocationFormData,
    onFormDataChange: (LocationFormData) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var tagInput by remember { mutableStateOf("") }
    // The machine tags another app leaves ("tb:<uuid>") are not shown, as on the place page,
    // but stay in formData.tags and are saved with the place.
    val shown = formData.tags.userTags()

    SectionCard(
        title = "Tags (${shown.size})",
        icon = Icons.Outlined.Tag,
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Input field for new tags
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    StyledTextField(
                        value = tagInput,
                        onValueChange = { tagInput = it },
                        label = "Add tag",
                        icon = Icons.Outlined.Tag,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Done
                        )
                    )
                }

                IconButton(
                    onClick = {
                        if (tagInput.isNotBlank()) {
                            onFormDataChange(
                                formData.copy(
                                    tags = formData.tags + tagInput.trim()
                                )
                            )
                            tagInput = ""
                        }
                    },
                    enabled = tagInput.isNotBlank(),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (tagInput.isNotBlank())
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add tag",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Display existing tags
            if (shown.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shown.forEach { tag ->
                        MetaChip(
                            text = tag,
                            onRemove = {
                                onFormDataChange(
                                    formData.copy(
                                        tags = formData.tags.filter { it != tag }
                                    )
                                )
                            }
                        )
                    }
                }
            } else {
                Text(
                    text = "No tags added",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}
