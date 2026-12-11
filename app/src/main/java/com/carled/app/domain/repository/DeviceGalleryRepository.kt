package com.carled.app.domain.repository

import com.carled.app.domain.model.DevicePhoto

interface DeviceGalleryRepository {
    data class Page(
        val page: Int,
        val total: Int,
        val photos: List<DevicePhoto>
    )

    suspend fun queryPhotos(requestedPage: Int, pageSize: Int): Page
}