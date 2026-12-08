package com.carled.app.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import com.carled.app.domain.model.DevicePhoto
import com.carled.app.domain.repository.DeviceGalleryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DeviceGalleryRepositoryImpl(
    private val context: Context
) : DeviceGalleryRepository {

    override suspend fun queryPhotos(requestedPage: Int, pageSize: Int): DeviceGalleryRepository.Page =
        withContext(Dispatchers.IO) {
            val safePageSize = pageSize.coerceAtLeast(1)
            val safePage = requestedPage.coerceAtLeast(0)
            val appContext = context.applicationContext
            val resolver = appContext.contentResolver
            val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val sortArgs = Bundle().apply {
                putStringArray(
                    ContentResolver.QUERY_ARG_SORT_COLUMNS,
                    arrayOf(MediaStore.Images.Media.DATE_ADDED)
                )
                putInt(
                    ContentResolver.QUERY_ARG_SORT_DIRECTION,
                    ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                )
            }

            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT
            )

            val allIdsAndMeta = mutableListOf<DevicePhoto>()
            resolver.query(collection, projection, sortArgs, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    allIdsAndMeta += DevicePhoto(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        name = cursor.getString(nameCol) ?: "Ảnh $id",
                        mimeType = cursor.getString(mimeCol) ?: "image/*",
                        width = cursor.getInt(widthCol).coerceAtLeast(0),
                        height = cursor.getInt(heightCol).coerceAtLeast(0)
                    )
                }
            }

            val total = allIdsAndMeta.size
            val maxPage = ((total + safePageSize - 1) / safePageSize - 1).coerceAtLeast(0)
            val activePage = safePage.coerceAtMost(maxPage)
            val fromIndex = (activePage * safePageSize).coerceAtMost(total)
            val toIndex = (fromIndex + safePageSize).coerceAtMost(total)

            DeviceGalleryRepository.Page(
                page = activePage,
                total = total,
                photos = allIdsAndMeta.subList(fromIndex, toIndex)
            )
        }
}