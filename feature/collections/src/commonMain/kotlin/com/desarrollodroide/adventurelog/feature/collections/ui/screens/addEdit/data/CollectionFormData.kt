package com.desarrollodroide.adventurelog.feature.collections.ui.screens.addEdit.data

import kotlinx.serialization.Serializable

@Serializable
data class CollectionFormData(
    val name: String = "",
    val description: String = "",
    val isPublic: Boolean = false,
    val startDate: String = "",
    val endDate: String = "",
    val link: String = ""
)