package com.carled.app.domain.model

import android.net.Uri

data class DevicePhoto(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val width: Int,
    val height: Int
) {
    val isGif: Boolean get() = mimeType.equals("image/gif", ignoreCase = true)
}