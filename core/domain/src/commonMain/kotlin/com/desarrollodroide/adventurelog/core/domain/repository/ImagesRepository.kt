package com.desarrollodroide.adventurelog.core.domain.repository

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.model.ContentImage

interface ImagesRepository {
    
    /** The image as saved; null when it was saved but the answer could not be read. */
    suspend fun uploadImage(
        contentType: String,
        objectId: String,
        imageBytes: ByteArray,
        fileName: String
    ): Either<ApiResponse, ContentImage?>

    suspend fun deleteImage(imageId: String): Either<ApiResponse, Unit>

    suspend fun setPrimaryImage(imageId: String): Either<ApiResponse, Unit>
}
