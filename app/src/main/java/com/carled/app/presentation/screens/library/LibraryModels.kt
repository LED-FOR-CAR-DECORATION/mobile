package com.carled.app.presentation.screens.library

import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.DevicePhoto
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.upload.FitMode
import com.carled.app.presentation.screens.upload.PanelSize
import com.carled.app.presentation.screens.upload.PixelDocument

internal const val DEVICE_GALLERY_PAGE_SIZE = 8

internal fun calculateTotalPages(totalItems: Int, pageSize: Int): Int {
    if (totalItems <= 0 || pageSize <= 0) return 1
    return (totalItems + pageSize - 1) / pageSize
}

internal enum class PictureFilter(val label: String) {
    CREATE_DESIGN("Tự thiết kế"),
    OWNED_CHARACTERS("Kho ảnh web"),
    DEVICE_GALLERY("Kho ảnh của bạn")
}

internal sealed interface PictureDetailItem {
    data class OwnedCharacter(val character: CustomerOwnedCharacterResponse) : PictureDetailItem
    data class LocalDraft(val draft: PixelDraft) : PictureDetailItem
    data class DeviceImage(val photo: DevicePhoto) : PictureDetailItem

    val title: String
        get() = when (this) {
            is OwnedCharacter -> character.characterName
            is LocalDraft -> draft.name
            is DeviceImage -> photo.name
        }
}

internal data class DeviceGalleryState(
    val isLoading: Boolean = false,
    val page: Int = 0,
    val totalCount: Int = 0,
    val photos: List<DevicePhoto> = emptyList(),
    val error: String? = null
) {
    val totalPages: Int
        get() = calculateTotalPages(totalCount, DEVICE_GALLERY_PAGE_SIZE)
}

internal sealed class QuickProjectionStatus {
    object Idle : QuickProjectionStatus()
    object Connecting : QuickProjectionStatus()
    object Downloading : QuickProjectionStatus()
    object Decoding : QuickProjectionStatus()
    object Sending : QuickProjectionStatus()
    object WaitingAck : QuickProjectionStatus()
    object Success : QuickProjectionStatus()
    data class Error(val message: String) : QuickProjectionStatus()

    val isBusy: Boolean
        get() = this is Connecting || this is Downloading || this is Decoding || this is Sending || this is WaitingAck
}

internal data class LibraryProjectionEditorState(
    val isPreparing: Boolean = false,
    val fitMode: FitMode = FitMode.CONTAIN,
    val panelSize: PanelSize = PanelSize.S64x32,
    val brightnessPercent: Int = 100,
    val contrastPercent: Int = 100,
    val panOffsetX: Float = 0.5f,
    val panOffsetY: Float = 0.5f,
    val canPan: Boolean = false,
    val frameCount: Int = 0,
    val frameDelayMs: Int = 200,
    val previewDocument: PixelDocument? = null,
    val status: QuickProjectionStatus = QuickProjectionStatus.Idle
)