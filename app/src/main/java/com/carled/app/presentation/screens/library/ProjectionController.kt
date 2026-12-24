package com.carled.app.presentation.screens.library

import com.carled.app.core.common.httpError
import com.carled.app.core.common.ledError
import com.carled.app.core.common.userMessage
import android.graphics.BitmapFactory
import com.carled.app.data.media.GifFrameDecoder
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.upload.FitMode
import com.carled.app.presentation.screens.upload.PanelSize
import com.carled.app.presentation.screens.upload.PhotoFit
import com.carled.app.presentation.screens.upload.PhotoRasterizer
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.screens.upload.scrollFrames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.abs

internal class ProjectionController(
    private val scope: CoroutineScope,
    private val ble: BleUseCases,
    private val httpClient: OkHttpClient
) {
    private val _state = MutableStateFlow(LibraryProjectionEditorState())
    val state: StateFlow<LibraryProjectionEditorState> = _state.asStateFlow()

    private var sourceFrames: List<GifFrameDecoder.DecodedFrame> = emptyList()
    private var preparedDocuments: List<PixelDocument> = emptyList()
    private var activeDelayMs = 200

    private var prepareJob: Job? = null
    private var rasterizeJob: Job? = null
    private var animationJob: Job? = null
    private var projectionJob: Job? = null
    private var panThrottleJob: Job? = null
    private var lastPanProcessAtMs = 0L

    init {
        // Auto-detect the connected LED's panel resolution from its telemetry
        // (panel_w/panel_h) instead of letting the user pick it manually. No
        // distinctUntilChanged here: applyDetectedPanelSize() already no-ops when
        // unchanged, and we still want every tick re-checked against current state
        // (e.g. right after reset() put the state back to the default size).
        scope.launch {
            ble.getTelemetryStatus()
                .map { status -> panelSizeFor(status.panelWidth, status.panelHeight) }
                .collect { detected -> applyDetectedPanelSize(detected) }
        }
    }

    private fun applyDetectedPanelSize(size: PanelSize) {
        if (_state.value.panelSize == size) return
        _state.update {
            it.copy(
                panelSize = size,
                panOffsetX = 0.5f,
                panOffsetY = 0.5f,
                canPan = computeCanPan(it.fitMode, size),
                status = if (it.status is QuickProjectionStatus.Success) QuickProjectionStatus.Idle else it.status
            )
        }
        rasterizeCurrentFrames()
    }

    fun reset() {
        prepareJob?.cancel()
        rasterizeJob?.cancel()
        animationJob?.cancel()
        projectionJob?.cancel()
        panThrottleJob?.cancel()
        sourceFrames = emptyList()
        preparedDocuments = emptyList()
        val status = ble.getTelemetryStatus().value
        _state.value = LibraryProjectionEditorState(panelSize = panelSizeFor(status.panelWidth, status.panelHeight))
    }

    fun prepareCharacter(character: CustomerOwnedCharacterResponse) {
        beginPreparing(
            frameDelayMs = character.frameDelayMs.coerceIn(1, 65535),
            status = QuickProjectionStatus.Downloading
        )
        prepareJob = scope.launch {
            try {
                val bytes = downloadBytes(character.previewGifUrl)
                _state.update { it.copy(status = QuickProjectionStatus.Decoding) }
                val decoded = withContext(Dispatchers.Default) { decodeGifOrStill(bytes, activeDelayMs) }
                ensureActive()
                finishPreparing(decoded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failPreparing(e.userMessage("Không tải được ảnh Character."))
            }
        }
    }

    fun prepareDraft(draft: PixelDraft) {
        beginPreparing(frameDelayMs = 200, status = QuickProjectionStatus.Decoding)
        prepareJob = scope.launch {
            try {
                val scrollDocs = withContext(Dispatchers.Default) { draft.document.scrollFrames() }
                ensureActive()
                activeDelayMs = if (scrollDocs.size > 1) 80 else 200
                val frames = scrollDocs.map { doc ->
                    ensureActive()
                    GifFrameDecoder.DecodedFrame(doc.pixels.toIntArray(), doc.width, doc.height)
                }
                finishPreparing(frames)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failPreparing(e.userMessage("Không đọc được bản nháp."))
            }
        }
    }

    private fun beginPreparing(frameDelayMs: Int, status: QuickProjectionStatus) {
        prepareJob?.cancel()
        rasterizeJob?.cancel()
        animationJob?.cancel()
        projectionJob?.cancel()
        panThrottleJob?.cancel()
        sourceFrames = emptyList()
        preparedDocuments = emptyList()
        activeDelayMs = frameDelayMs
        _state.update {
            it.copy(
                isPreparing = true,
                fitMode = FitMode.CONTAIN,
                panOffsetX = 0.5f,
                panOffsetY = 0.5f,
                canPan = false,
                frameCount = 0,
                frameDelayMs = activeDelayMs,
                previewDocument = null,
                status = status
            )
        }
    }

    private fun finishPreparing(decoded: List<GifFrameDecoder.DecodedFrame>) {
        sourceFrames = decoded
        _state.update {
            it.copy(
                isPreparing = false,
                frameCount = decoded.size,
                frameDelayMs = activeDelayMs,
                canPan = computeCanPan(it.fitMode, it.panelSize),
                status = QuickProjectionStatus.Idle
            )
        }
        rasterizeCurrentFrames()
    }

    private fun failPreparing(message: String) {
        preparedDocuments = emptyList()
        _state.update {
            it.copy(
                isPreparing = false,
                status = QuickProjectionStatus.Error(message)
            )
        }
    }

    fun setFitMode(mode: FitMode) {
        if (_state.value.status.isBusy) return
        _state.update {
            it.copy(
                fitMode = mode,
                panOffsetX = 0.5f,
                panOffsetY = 0.5f,
                canPan = computeCanPan(mode, it.panelSize),
                status = if (it.status is QuickProjectionStatus.Success) QuickProjectionStatus.Idle else it.status
            )
        }
        rasterizeCurrentFrames()
    }

    fun setContrast(percent: Int) {
        if (_state.value.status.isBusy) return
        _state.update {
            it.copy(
                contrastPercent = percent.coerceIn(40, 220),
                status = if (it.status is QuickProjectionStatus.Success) QuickProjectionStatus.Idle else it.status
            )
        }
        rasterizeCurrentFrames()
    }

    fun pan(dx: Float, dy: Float) {
        val current = _state.value
        if (current.status.isBusy || !current.canPan) return
        val newX = (current.panOffsetX - dx).coerceIn(0f, 1f)
        val newY = (current.panOffsetY - dy).coerceIn(0f, 1f)
        if (newX == current.panOffsetX && newY == current.panOffsetY) return
        _state.update {
            it.copy(
                panOffsetX = newX,
                panOffsetY = newY,
                status = if (it.status is QuickProjectionStatus.Success) QuickProjectionStatus.Idle else it.status
            )
        }

        val now = System.currentTimeMillis()
        panThrottleJob?.cancel()
        if (now - lastPanProcessAtMs >= 50) {
            lastPanProcessAtMs = now
            rasterizeCurrentFrames()
        } else {
            panThrottleJob = scope.launch {
                delay(50)
                lastPanProcessAtMs = System.currentTimeMillis()
                rasterizeCurrentFrames()
            }
        }
    }

    private fun computeCanPan(fitMode: FitMode, panelSize: PanelSize): Boolean {
        val first = sourceFrames.firstOrNull() ?: return false
        if (fitMode != FitMode.COVER) return false
        if (first.height <= 0 || panelSize.height <= 0) return false
        val sourceAspect = first.width.toFloat() / first.height.toFloat()
        val targetAspect = panelSize.width.toFloat() / panelSize.height.toFloat()
        return abs(sourceAspect - targetAspect) > 0.001f
    }

    private fun rasterizeCurrentFrames() {
        val frames = sourceFrames.takeIf { it.isNotEmpty() } ?: return
        rasterizeJob?.cancel()
        animationJob?.cancel()
        preparedDocuments = emptyList()
        val options = _state.value

        rasterizeJob = scope.launch {
            try {
                val fit = when (options.fitMode) {
                    FitMode.STRETCH -> PhotoFit.STRETCH
                    FitMode.COVER -> PhotoFit.COVER
                    FitMode.CONTAIN -> PhotoFit.CONTAIN
                }

                val firstDoc = withContext(Dispatchers.Default) {
                    ensureActive()
                    rasterizeSingleFrame(frames.first(), fit, options)
                }
                ensureActive()
                _state.update {
                    it.copy(
                        previewDocument = firstDoc,
                        frameCount = frames.size
                    )
                }

                val docs = if (frames.size == 1) {
                    listOf(firstDoc)
                } else {
                    withContext(Dispatchers.Default) {
                        buildList(frames.size) {
                            add(firstDoc)
                            for (i in 1 until frames.size) {
                                ensureActive()
                                add(rasterizeSingleFrame(frames[i], fit, options))
                            }
                        }
                    }
                }
                ensureActive()
                preparedDocuments = docs
                _state.update { it.copy(frameCount = docs.size) }

                if (docs.size > 1) {
                    animationJob = scope.launch {
                        var index = 0
                        while (isActive) {
                            delay(activeDelayMs.toLong())
                            index = (index + 1) % docs.size
                            _state.update { it.copy(previewDocument = docs[index]) }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                preparedDocuments = emptyList()
                _state.update {
                    it.copy(status = QuickProjectionStatus.Error("Không xử lý được khung hình: ${e.userMessage("Hãy thử ảnh khác.")}"))
                }
            }
        }
    }

    private fun rasterizeSingleFrame(
        frame: GifFrameDecoder.DecodedFrame,
        fit: PhotoFit,
        options: LibraryProjectionEditorState
    ): PixelDocument = PhotoRasterizer.process(
        source = frame.pixels,
        sourceWidth = frame.width,
        sourceHeight = frame.height,
        fit = fit,
        contrast = options.contrastPercent,
        targetWidth = options.panelSize.width,
        targetHeight = options.panelSize.height,
        horizontalBias = options.panOffsetX,
        verticalBias = options.panOffsetY
    )

    /**
     * Chiếu nhanh (từ màn hình chính): dùng kích thước màn của LED đang kết nối (tự nhận diện
     * qua telemetry), giữ nguyên tỉ lệ ảnh ("Vừa khung") và gửi luôn, không qua màn chỉnh. Ảnh
     * được LED lưu lại nên ở trên màn cho tới khi chọn nội dung khác.
     */
    fun quickProjectDraft(draft: PixelDraft) {
        // Kiểm tra trước khi chuẩn bị ảnh: nếu không, bước chuẩn bị xong sẽ ghi đè thông báo lỗi.
        if (ble.getConnectionState().value !is ConnectionState.Connected) {
            _state.update { it.copy(status = QuickProjectionStatus.Error("Kết nối thiết bị LED trước khi chiếu.")) }
            return
        }
        prepareDraft(draft)
        startProjection()
    }

    fun project() {
        if (_state.value.status.isBusy) return
        startProjection()
    }

    /** Gửi các khung hình lên LED; tự chờ bước chuẩn bị ảnh đang chạy (nếu có) xong trước. */
    private fun startProjection() {
        projectionJob?.cancel()
        projectionJob = scope.launch {
            _state.update { it.copy(status = QuickProjectionStatus.Connecting) }
            if (ble.getConnectionState().value !is ConnectionState.Connected) {
                _state.update { it.copy(status = QuickProjectionStatus.Error("Kết nối thiết bị LED trước khi chiếu.")) }
                return@launch
            }
            try {
                coroutineScope {
                    val watcher = launch {
                        ble.getConnectionState().first { it !is ConnectionState.Connected }
                        this@coroutineScope.cancel(CancellationException("LED bị ngắt kết nối"))
                    }
                    try {
                        prepareJob?.join()
                        rasterizeJob?.join()
                        if (_state.value.status is QuickProjectionStatus.Error) return@coroutineScope
                        val docs = preparedDocuments.takeIf { it.isNotEmpty() }
                            ?: error("Chưa có khung hình sẵn sàng để chiếu.")
                        sendToLed(docs)
                    } finally {
                        watcher.cancel()
                    }
                }
            } catch (e: TimeoutCancellationException) {
                _state.update {
                    it.copy(status = QuickProjectionStatus.Error("Chưa nhận xác nhận từ LED. Kiểm tra kết nối trước khi thử lại."))
                }
            } catch (e: CancellationException) {
                if (ble.getConnectionState().value !is ConnectionState.Connected) {
                    _state.update {
                        it.copy(status = QuickProjectionStatus.Error("Mất kết nối LED trong khi chiếu. Kết nối lại và thử lại."))
                    }
                } else {
                    throw e
                }
            } catch (e: Exception) {
                _state.update { it.copy(status = QuickProjectionStatus.Error(e.userMessage("Không thể chiếu lên LED."))) }
            }
        }
    }

    private suspend fun sendToLed(docs: List<PixelDocument>) {
        _state.update { it.copy(status = QuickProjectionStatus.Sending) }
        val width = docs.first().width
        val height = docs.first().height
        coroutineScope {
            val ack = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(30_000L + docs.size * 2_000L) {
                    ble.getTelemetryEvent().first { it is TelemetryEvent.UploadComplete || it is TelemetryEvent.UploadError }
                }
            }
            val combined = withContext(Dispatchers.Default) {
                val frameBuffers = docs.map { doc ->
                    ensureActive()
                    doc.rgb565()
                }
                val totalSize = frameBuffers.sumOf { it.size }
                val out = ByteArrayOutputStream(totalSize)
                for (buf in frameBuffers) {
                    ensureActive()
                    out.write(buf)
                }
                out.toByteArray()
            }
            ble.uploadProjection(
                combined,
                width = width,
                height = height,
                frameCount = docs.size,
                frameDelayMs = activeDelayMs
            )
            _state.update { it.copy(status = QuickProjectionStatus.WaitingAck) }
            when (val event = ack.await()) {
                is TelemetryEvent.UploadComplete -> _state.update { it.copy(status = QuickProjectionStatus.Success) }
                is TelemetryEvent.UploadError -> _state.update {
                    it.copy(status = QuickProjectionStatus.Error(ledError(event.error)))
                }
                else -> Unit
            }
        }
    }

    private fun decodeGifOrStill(bytes: ByteArray, delayMs: Int): List<GifFrameDecoder.DecodedFrame> {
        val gifFrames = runCatching { GifFrameDecoder.decodeFrames(bytes, delayMs) }.getOrNull()
        if (!gifFrames.isNullOrEmpty()) return gifFrames
        val bmp = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
            "Không đọc được định dạng ảnh."
        }
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return listOf(GifFrameDecoder.DecodedFrame(pixels, bmp.width, bmp.height))
    }

    private suspend fun downloadBytes(url: String): ByteArray = withTimeout(20_000) {
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error(httpError("Không tải được ảnh.", response.code))
                    response.body?.bytes() ?: error("Phản hồi ảnh trống.")
                }
            } catch (e: IOException) {
                error("Không kết nối được tới máy chủ để tải ảnh. Kiểm tra mạng và thử lại.")
            }
        }
    }
}