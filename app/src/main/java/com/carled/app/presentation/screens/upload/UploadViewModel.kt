package com.carled.app.presentation.screens.upload

import com.carled.app.core.common.ledError
import com.carled.app.core.common.httpError
import com.carled.app.core.common.userMessage
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.core.di.ServiceLocator
import com.carled.app.domain.model.*
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.usecase.ble.BleUseCases
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.abs

class UploadViewModel(
    private val bleUseCases: BleUseCases,
    private val httpClient: OkHttpClient = ServiceLocator.plainHttpClient
) : ViewModel() {
    private val _uiState = MutableStateFlow(UploadUiState())
    val uiState = _uiState.asStateFlow()
    val connection = bleUseCases.getConnectionState()
    private var original: Bitmap? = null
    private var animation: List<Bitmap> = emptyList()
    private var frameDelayMs = 200
    private var preparedFrames: List<PixelDocument> = emptyList()
    private var previewJob: Job? = null
    private var loadJob: Job? = null
    private var processJob: Job? = null
    private var panThrottleJob: Job? = null
    private var lastPanProcessAtMs = 0L

    init {
        // Auto-detect the connected LED's panel resolution from its periodic telemetry
        // (panel_w/panel_h) instead of letting the user pick it manually. Falls back to
        // the default 64×32 when nothing is connected yet or the device hasn't reported.
        viewModelScope.launch {
            bleUseCases.getTelemetryStatus()
                .map { status ->
                    PanelSize.entries.firstOrNull { it.width == status.panelWidth && it.height == status.panelHeight }
                        ?: PanelSize.S64x32
                }
                .distinctUntilChanged()
                .collect { detected -> applyDetectedPanelSize(detected) }
        }
    }

    private fun applyDetectedPanelSize(size: PanelSize) {
        if (_uiState.value.panelSize == size) return
        _uiState.update {
            it.copy(panelSize = size, panOffsetX = 0.5f, panOffsetY = 0.5f, canPan = computeCanPan(it.fitMode, size))
        }
        if (!_uiState.value.isUploading) process()
    }

    fun onImageSelected(context: Context, uri: Uri) {
        if (_uiState.value.isUploading) return
        loadJob?.cancel(); processJob?.cancel(); previewJob?.cancel(); panThrottleJob?.cancel()
        original = null; animation = emptyList(); preparedFrames = emptyList()
        _uiState.update { it.copy(isLoadingImage = true, previewBitmap = null, previewDocument = null, feedbackMessage = null, uploadStatus = UploadStatus.Idle) }
        loadJob = viewModelScope.launch {
            try {
                val decoded = withContext(Dispatchers.IO) {
                    val signature = context.contentResolver.openInputStream(uri).use { input ->
                        val header = ByteArray(6)
                        var offset = 0
                        val source = requireNotNull(input)
                        while (offset < header.size) {
                            val count = source.read(header, offset, header.size - offset)
                            if (count < 0) break
                            offset += count
                        }
                        header.copyOf(offset)
                    }
                    if (GifTimeline.isGif(signature)) {
                        val bytes = context.contentResolver.openInputStream(uri).use { input ->
                            val source = requireNotNull(input)
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = source.read(buffer); if (count < 0) break
                                require(output.size() + count <= 8 * 1024 * 1024) { "GIF tối đa 8 MB" }
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                        return@withContext com.carled.app.data.media.GifFrameReader.read(bytes)
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Định dạng ảnh chưa được hỗ trợ" }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
                    val bitmap = context.contentResolver.openInputStream(uri).use { requireNotNull(BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })) }
                    listOf(bitmap) to 200
                }
                ensureActive(); animation = decoded.first; original = animation.first(); frameDelayMs = decoded.second
                _uiState.update {
                    it.copy(
                        selectedImageUri = uri.toString(),
                        isLoadingImage = false,
                        imageNote = if (animation.size > 1) "GIF động · ${animation.size} khung hình · ${frameDelayMs} ms/khung. Tối đa 16 khung được lấy mẫu cho bộ nhớ LED." else null,
                        panOffsetX = 0.5f,
                        panOffsetY = 0.5f,
                        canPan = computeCanPan(it.fitMode, it.panelSize)
                    )
                }
                process()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { original = null; animation = emptyList(); _uiState.update { it.copy(isLoadingImage = false, isProcessing = false, feedbackMessage = "Không đọc được ảnh: ${e.userMessage("Hãy chọn lại JPG, PNG hoặc GIF.")}") } }
        }
    }

    /**
     * Loads a local DIY draft ([com.carled.app.presentation.screens.main.PixelDraft]) into the projection editor.
     */
    fun onDraftSelected(draft: com.carled.app.presentation.screens.main.PixelDraft) {
        if (_uiState.value.isUploading) return
        loadJob?.cancel(); processJob?.cancel(); previewJob?.cancel(); panThrottleJob?.cancel()
        val doc = draft.document
        val bmp = Bitmap.createBitmap(
            doc.composite().toIntArray(),
            doc.width,
            doc.height,
            Bitmap.Config.ARGB_8888
        )
        original = bmp
        animation = listOf(bmp)
        frameDelayMs = 200
        _uiState.update {
            it.copy(
                selectedImageUri = "draft:${draft.id}",
                isLoadingImage = false,
                fitMode = FitMode.CONTAIN,
                imageNote = "DIY · ${draft.name} (${doc.width}×${doc.height})",
                panOffsetX = 0.5f,
                panOffsetY = 0.5f,
                canPan = computeCanPan(FitMode.CONTAIN, it.panelSize),
                feedbackMessage = null,
                uploadStatus = UploadStatus.Idle
            )
        }
        process()
    }

    /**
     * Renders a saved [TextProfile] into a pixel bitmap so it can be previewed and projected
     * through the photo projection screen.
     */
    fun onTextProfileSelected(profile: TextProfile) {
        if (_uiState.value.isUploading) return
        loadJob?.cancel(); processJob?.cancel(); previewJob?.cancel(); panThrottleJob?.cancel()
        val panel = _uiState.value.panelSize
        val size = profile.size.coerceIn(1, 2)
        val colorInt = if (profile.rainbow) {
            android.graphics.Color.HSVToColor(floatArrayOf(120f, 1f, 1f))
        } else {
            android.graphics.Color.rgb(profile.r, profile.g, profile.b)
        }
        val layout = MarqueeLayout.fit(profile.text, size, panel.width, panel.height)
        val doc = if (layout.fits) {
            layout.render(colorInt)
        } else {
            MarqueeLayout.movingPreview(profile.text, size, colorInt, panel.width, panel.height)
        }
        val bmp = Bitmap.createBitmap(
            doc.composite().toIntArray(),
            doc.width,
            doc.height,
            Bitmap.Config.ARGB_8888
        )
        original = bmp
        animation = listOf(bmp)
        frameDelayMs = 200
        _uiState.update {
            it.copy(
                selectedImageUri = "text_profile:${profile.id}",
                isLoadingImage = false,
                fitMode = FitMode.CONTAIN,
                imageNote = "Mẫu chữ · ${profile.name}",
                panOffsetX = 0.5f,
                panOffsetY = 0.5f,
                canPan = computeCanPan(FitMode.CONTAIN, panel),
                feedbackMessage = null,
                uploadStatus = UploadStatus.Idle
            )
        }
        process()
    }

    /**
     * Loads a saved [com.carled.app.data.local.ImageReel] as a multi-frame looping animation
     * so it can be previewed and projected directly from the photo projection screen.
     */
    fun onImageReelSelected(reel: com.carled.app.data.local.ImageReel) {
        if (_uiState.value.isUploading) return
        val slides = reel.slides.take(com.carled.app.data.local.ImageReelStore.MAX_SLIDES_PER_REEL)
        if (slides.isEmpty()) return
        loadJob?.cancel(); processJob?.cancel(); previewJob?.cancel(); panThrottleJob?.cancel()
        val bitmaps = slides.map { slide ->
            val doc = slide.document
            Bitmap.createBitmap(
                doc.composite().toIntArray(),
                doc.width,
                doc.height,
                Bitmap.Config.ARGB_8888
            )
        }
        original = bitmaps.first()
        animation = bitmaps
        frameDelayMs = (reel.intervalSeconds.coerceIn(
            com.carled.app.data.local.ImageReelStore.MIN_INTERVAL_SECONDS,
            com.carled.app.data.local.ImageReelStore.MAX_INTERVAL_SECONDS
        ) * 1000).coerceIn(1, 65535)
        _uiState.update {
            it.copy(
                selectedImageUri = "image_reel:${reel.id}",
                isLoadingImage = false,
                fitMode = FitMode.CONTAIN,
                imageNote = "Cuộn ảnh · ${reel.name} (${slides.size} ảnh · ${reel.intervalSeconds}s/ảnh)",
                panOffsetX = 0.5f,
                panOffsetY = 0.5f,
                canPan = computeCanPan(FitMode.CONTAIN, it.panelSize),
                feedbackMessage = null,
                uploadStatus = UploadStatus.Idle
            )
        }
        process()
    }

    /**
     * Loads an owned character's preview GIF/image from the backend (CustomerOwnedCharacterResponse.previewGifUrl).
     */
    fun loadRemoteCharacter(
        context: Context,
        imageUrl: String,
        forceReload: Boolean = false,
        label: String? = null
    ) {
        if (!forceReload && original != null) return
        if (_uiState.value.isUploading) return
        loadJob?.cancel(); processJob?.cancel(); previewJob?.cancel(); panThrottleJob?.cancel()
        original = null; animation = emptyList(); preparedFrames = emptyList()
        _uiState.update {
            it.copy(
                isLoadingImage = true,
                previewBitmap = null,
                previewDocument = null,
                fitMode = FitMode.CONTAIN,
                feedbackMessage = null,
                uploadStatus = UploadStatus.Idle
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val request = Request.Builder().url(imageUrl).build()
                    httpClient.newCall(request).execute().use { response ->
                        require(response.isSuccessful) { httpError("Không tải được ảnh.", response.code) }
                        requireNotNull(response.body?.bytes()) { "Phản hồi ảnh trống." }
                    }
                }
                ensureActive()
                val decoded = withContext(Dispatchers.Default) {
                    if (GifTimeline.isGif(bytes)) {
                        com.carled.app.data.media.GifFrameReader.read(bytes)
                    } else {
                        val bmp = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
                            "Định dạng ảnh chưa được hỗ trợ"
                        }
                        listOf(bmp) to 200
                    }
                }
                ensureActive()
                animation = decoded.first
                original = animation.first()
                frameDelayMs = decoded.second
                _uiState.update {
                    it.copy(
                        selectedImageUri = imageUrl,
                        isLoadingImage = false,
                        imageNote = if (animation.size > 1) {
                            "${label?.let { n -> "$n · " } ?: ""}GIF động · ${animation.size} khung hình"
                        } else {
                            label
                        },
                        panOffsetX = 0.5f,
                        panOffsetY = 0.5f,
                        canPan = computeCanPan(FitMode.CONTAIN, it.panelSize)
                    )
                }
                process()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                original = null; animation = emptyList()
                _uiState.update {
                    it.copy(
                        isLoadingImage = false,
                        isProcessing = false,
                        feedbackMessage = "Không tải được ảnh: ${e.userMessage("Kiểm tra mạng và thử lại.")}"
                    )
                }
            }
        }
    }

    fun setFitMode(mode: FitMode) {
        if (_uiState.value.isUploading) return
        _uiState.update { it.copy(fitMode = mode, panOffsetX = 0.5f, panOffsetY = 0.5f, canPan = computeCanPan(mode, it.panelSize)) }
        process()
    }
    fun setContrast(percent: Int) { if (!_uiState.value.isUploading) { _uiState.update { it.copy(contrastPercent = percent.coerceIn(40, 220)) }; process() } }

    fun pan(dx: Float, dy: Float) {
        val state = _uiState.value
        if (state.isUploading || !state.canPan) return
        val newX = (state.panOffsetX - dx).coerceIn(0f, 1f)
        val newY = (state.panOffsetY - dy).coerceIn(0f, 1f)
        if (newX == state.panOffsetX && newY == state.panOffsetY) return
        _uiState.update { it.copy(panOffsetX = newX, panOffsetY = newY) }

        val now = System.currentTimeMillis()
        panThrottleJob?.cancel()
        if (now - lastPanProcessAtMs >= 50) {
            lastPanProcessAtMs = now
            process(showProgressIndicator = false)
        } else {
            panThrottleJob = viewModelScope.launch {
                delay(50)
                lastPanProcessAtMs = System.currentTimeMillis()
                process(showProgressIndicator = false)
            }
        }
    }

    private fun computeCanPan(fitMode: FitMode, panelSize: PanelSize): Boolean {
        val bmp = original ?: return false
        if (fitMode != FitMode.COVER) return false
        val sourceAspect = bmp.width.toFloat() / bmp.height.toFloat()
        val targetAspect = panelSize.width.toFloat() / panelSize.height.toFloat()
        return abs(sourceAspect - targetAspect) > 0.001f
    }

    private fun process(showProgressIndicator: Boolean = true) {
        val input = original ?: return
        processJob?.cancel()
        previewJob?.cancel(); preparedFrames = emptyList()
        val options = _uiState.value
        _uiState.update {
            it.copy(
                isProcessing = if (showProgressIndicator) true else it.isProcessing,
                uploadStatus = UploadStatus.Idle,
                feedbackMessage = null
            )
        }
        processJob = viewModelScope.launch {
            try {
                val documents = withContext(Dispatchers.Default) {
                    (animation.ifEmpty { listOf(input) }).map { frame ->
                        ensureActive()
                        val pixels = IntArray(frame.width * frame.height)
                        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
                        PhotoRasterizer.process(
                            pixels, frame.width, frame.height,
                            fit = when (options.fitMode) {
                                FitMode.STRETCH -> PhotoFit.STRETCH; FitMode.COVER -> PhotoFit.COVER; FitMode.CONTAIN -> PhotoFit.CONTAIN
                            },
                            contrast = options.contrastPercent,
                            targetWidth = options.panelSize.width, targetHeight = options.panelSize.height,
                            horizontalBias = options.panOffsetX, verticalBias = options.panOffsetY
                        )
                    }
                }
                ensureActive()
                preparedFrames = documents
                val document = documents.first()
                val preview = Bitmap.createBitmap(document.pixels.toIntArray(), options.panelSize.width, options.panelSize.height, Bitmap.Config.ARGB_8888)
                _uiState.update { it.copy(previewBitmap = preview, previewDocument = document, isProcessing = false) }
                if (documents.size > 1) previewJob = viewModelScope.launch {
                    var index = 0
                    while (isActive) {
                        delay(frameDelayMs.toLong()); index = (index + 1) % documents.size
                        _uiState.update { it.copy(previewDocument = documents[index]) }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        previewDocument = null,
                        previewBitmap = null,
                        feedbackMessage = "Không xử lý được ảnh. Hãy chọn lại."
                    )
                }
            }
        }
    }

    fun startUpload() {
        val state = _uiState.value
        if (state.isUploading || state.isProcessing || state.isLoadingImage) return
        val frames = preparedFrames.takeIf { it.isNotEmpty() } ?: return
        if (connection.value !is ConnectionState.Connected) { _uiState.update { it.copy(feedbackMessage = "Kết nối LED trước khi chiếu ảnh.") }; return }
        val panelWidth = state.panelSize.width
        val panelHeight = state.panelSize.height
        _uiState.update { it.copy(isUploading = true, uploadProgress = 0f, uploadStatus = UploadStatus.Uploading, feedbackMessage = "Đang gửi ảnh ${panelWidth}×${panelHeight}…") }
        viewModelScope.launch {
            try {
                coroutineScope {
                    val ack = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(30_000L + frames.size * 2_000L) {
                        bleUseCases.getTelemetryEvent().first { it is TelemetryEvent.UploadComplete || it is TelemetryEvent.UploadError }
                    } }
                    val data = ByteArray(frames.size * panelWidth * panelHeight * 2)
                    frames.forEachIndexed { index, frame -> frame.rgb565().copyInto(data, index * panelWidth * panelHeight * 2) }
                    bleUseCases.uploadProjection(data, width = panelWidth, height = panelHeight, frameCount = frames.size, frameDelayMs = frameDelayMs)
                    _uiState.update { it.copy(feedbackMessage = "Đã gửi dữ liệu; chờ LED xác nhận…") }
                    when (val result = ack.await()) {
                        is TelemetryEvent.UploadComplete -> _uiState.update { it.copy(uploadStatus = UploadStatus.Complete, uploadProgress = 1f, feedbackMessage = "LED đã xác nhận nhận ảnh.") }
                        is TelemetryEvent.UploadError -> _uiState.update { it.copy(uploadStatus = UploadStatus.Error, feedbackMessage = ledError(result.error)) }
                        else -> Unit
                    }
                }
            } catch (e: TimeoutCancellationException) { _uiState.update { it.copy(uploadStatus = UploadStatus.Error, feedbackMessage = "Chưa nhận xác nhận từ LED. Kiểm tra kết nối trước khi thử lại.") } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _uiState.update { it.copy(uploadStatus = UploadStatus.Error, feedbackMessage = "Không gửi được ảnh: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}") } }
            finally { _uiState.update { it.copy(isUploading = false) } }
        }
    }
    fun reloadProjection() { viewModelScope.launch { try { bleUseCases.reloadProjection() } catch (e: Exception) { _uiState.update { it.copy(feedbackMessage = "Không tải lại được ảnh: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}") } } } }
    fun clearFeedback() { _uiState.update { it.copy(feedbackMessage = null) } }
}