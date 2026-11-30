package com.carled.app.presentation.screens.upload

import android.graphics.Bitmap

enum class FitMode(val displayName: String) {
    STRETCH("Stretch (Kéo dãn toàn khung)"),
    COVER("Cover (Cắt vừa tỉ lệ 2:1)"),
    CONTAIN("Contain (Giữ nguyên tỉ lệ)")
}

enum class PanelSize(val width: Int, val height: Int, val label: String) {
    S32x32(32, 32, "32×32"),
    S32x64(32, 64, "32×64 (dọc)"),
    S64x32(64, 32, "64×32"),
    S64x64(64, 64, "64×64")
}

data class UploadUiState(
    val isProcessing: Boolean = false,
    val isLoadingImage: Boolean = false,
    val imageNote: String? = null,
    val previewDocument: PixelDocument? = null,
    val isUploading: Boolean = false,
    val uploadProgress: Float = 0f, // 0.0 → 1.0
    val selectedImageUri: String? = null,
    val previewBitmap: Bitmap? = null,
    val fitMode: FitMode = FitMode.STRETCH,
    val brightnessPercent: Int = 100, // 40..220%
    val contrastPercent: Int = 100, // 40..220%
    val panelSize: PanelSize = PanelSize.S64x32,
    val panOffsetX: Float = 0.5f, // 0f..1f horizontal crop bias for FitMode.COVER
    val panOffsetY: Float = 0.5f, // 0f..1f vertical crop bias for FitMode.COVER
    val canPan: Boolean = false, // true when COVER is actually cropping the image on some axis

    // Telemetry events
    val uploadExpectedBytes: Int = 0,
    val uploadStatus: UploadStatus = UploadStatus.Idle,
    val feedbackMessage: String? = null
)

enum class UploadStatus {
    Idle,
    Starting, // upload_started received
    Uploading, // chunks being sent
    Complete, // upload_complete received
    Error // upload_error received
}