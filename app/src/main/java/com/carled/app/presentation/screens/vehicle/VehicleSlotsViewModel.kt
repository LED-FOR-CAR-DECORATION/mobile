package com.carled.app.presentation.screens.vehicle

import com.carled.app.core.common.ledError
import com.carled.app.core.common.httpError
import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userText
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.local.VehicleSlotPreferencesStore
import com.carled.app.data.media.GifFrameDecoder
import com.carled.app.data.media.GifFrameReader
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.GifTimeline
import com.carled.app.domain.model.MarqueeLayout
import com.carled.app.domain.model.SavedVehicleSlotConfig
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.VehicleSignalSlot
import com.carled.app.domain.model.VehicleSlotMediaSampler
import com.carled.app.domain.model.VehicleSlotSourceType
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.repository.CharacterRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.marquee.MarqueeViewModel
import com.carled.app.presentation.screens.upload.PhotoFit
import com.carled.app.presentation.screens.upload.PhotoRasterizer
import com.carled.app.presentation.screens.upload.PixelDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File

data class VehicleSlotDraft(
    val slot: VehicleSignalSlot,
    val sourceType: VehicleSlotSourceType,
    val displayName: String,
    val fit: PhotoFit,
    val originalFrameCount: Int,
    val frameCount: Int,
    val frameDelayMs: Int,
    val previewBitmap: Bitmap?,
    val isProcessing: Boolean = false,
    val isUploading: Boolean = false
)

data class VehicleSlotRowState(
    val slot: VehicleSignalSlot,
    val hasCustomOnLed: Boolean?,
    val savedConfig: SavedVehicleSlotConfig?,
    val previewBitmap: Bitmap?
) {
    val isCustomConfigured: Boolean
        get() = hasCustomOnLed ?: (savedConfig != null)
}

data class VehicleSlotsUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val slots: List<VehicleSlotRowState> = VehicleSignalSlot.entries.map {
        VehicleSlotRowState(it, null, null, null)
    },
    val isSyncingFromLed: Boolean = false,
    val busySlot: VehicleSignalSlot? = null,
    val isResettingAll: Boolean = false,
    val galleryPickerSlot: VehicleSignalSlot? = null,
    val isLoadingGallery: Boolean = false,
    val ownedCharacters: List<CustomerOwnedCharacterResponse> = emptyList(),
    val galleryError: String? = null,
    val draft: VehicleSlotDraft? = null,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false
)

class VehicleSlotsViewModel(
    private val bleUseCases: BleUseCases,
    private val characterRepository: CharacterRepository,
    private val slotStore: VehicleSlotPreferencesStore,
    private val httpClient: OkHttpClient = ServiceLocator.plainHttpClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(VehicleSlotsUiState())
    val uiState: StateFlow<VehicleSlotsUiState> = _uiState.asStateFlow()

    private var currentMac: String? = null
    private var ledCustomMap: Map<String, Boolean> = emptyMap()
    private var rawDraftFrames: List<Bitmap> = emptyList()
    private var rawDraftDelayMs: Int = 200
    private var rawDraftOriginalCount: Int = 1
    private var preparedDocuments: List<PixelDocument> = emptyList()
    private var previewAnimJob: Job? = null
    private var decodeJob: Job? = null

    init {
        viewModelScope.launch {
            bleUseCases.getConnectionState().collect { conn ->
                _uiState.update { it.copy(connectionState = conn) }
                if (conn is ConnectionState.Connected) {
                    val macChanged = !conn.deviceAddress.equals(currentMac, ignoreCase = true)
                    currentMac = conn.deviceAddress
                    if (macChanged) {
                        ledCustomMap = emptyMap()
                    }
                    loadLocalConfigs(currentMac)
                    syncFromLed()
                } else {
                    loadLocalConfigs(currentMac)
                }
            }
        }
        loadLocalConfigs(null)
    }

    private fun loadLocalConfigs(mac: String?) {
        viewModelScope.launch {
            val savedMap = withContext(Dispatchers.IO) { slotStore.loadAll(mac) }
            val bitmaps = withContext(Dispatchers.IO) {
                savedMap.mapValues { (_, cfg) ->
                    cfg.previewFilePath?.takeIf { File(it).exists() }?.let { path ->
                        runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                    }
                }
            }
            rebuildSlotRows(savedMap, bitmaps)
        }
    }

    private fun rebuildSlotRows(
        savedMap: Map<VehicleSignalSlot, SavedVehicleSlotConfig>,
        bitmaps: Map<VehicleSignalSlot, Bitmap?>
    ) {
        val rows = VehicleSignalSlot.entries.map { slot ->
            val onLed = ledCustomMap[slot.wireName]
            val saved = savedMap[slot]
            val bmp = bitmaps[slot]
            VehicleSlotRowState(
                slot = slot,
                hasCustomOnLed = onLed,
                savedConfig = if (onLed == false) null else saved,
                previewBitmap = if (onLed == false) null else bmp
            )
        }
        _uiState.update { it.copy(slots = rows) }
    }

    fun syncFromLed() {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingFromLed = true) }
            try {
                val remoteMap = bleUseCases.fetchVehicleSlotCatalog()
                ledCustomMap = remoteMap
                // Clean stale local entries when LED reports the slot is back to default.
                withContext(Dispatchers.IO) {
                    VehicleSignalSlot.entries.forEach { slot ->
                        if (remoteMap[slot.wireName] == false) {
                            slotStore.clear(currentMac, slot)
                        }
                    }
                }
                loadLocalConfigs(currentMac)
            } catch (_: Exception) {
                // Firmware without custom slot catalog or temporary BLE hiccup — keep local preview.
            } finally {
                _uiState.update { it.copy(isSyncingFromLed = false) }
            }
        }
    }

    fun openGalleryPicker(slot: VehicleSignalSlot) {
        _uiState.update {
            it.copy(
                galleryPickerSlot = slot,
                galleryError = null
            )
        }
        if (_uiState.value.ownedCharacters.isEmpty()) {
            refreshOwnedCharacters()
        }
    }

    fun refreshOwnedCharacters() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingGallery = true, galleryError = null) }
            when (val res = characterRepository.getOwnedCharacters()) {
                is Resource.Success -> _uiState.update {
                    it.copy(isLoadingGallery = false, ownedCharacters = res.data, galleryError = null)
                }
                is Resource.Error -> _uiState.update {
                    it.copy(isLoadingGallery = false, galleryError = res.message)
                }
                Resource.Loading -> Unit
            }
        }
    }

    fun dismissGalleryPicker() {
        _uiState.update { it.copy(galleryPickerSlot = null, galleryError = null) }
    }

    fun onGalleryCharacterSelected(slot: VehicleSignalSlot, character: CustomerOwnedCharacterResponse) {
        _uiState.update { it.copy(galleryPickerSlot = null, bannerMessage = null) }
        val label = character.characterName.ifBlank { character.productName ?: "Ảnh Kho ảnh" }
        decodeJob?.cancel()
        previewAnimJob?.cancel()
        rawDraftFrames = emptyList()
        preparedDocuments = emptyList()

        _uiState.update {
            it.copy(
                draft = VehicleSlotDraft(
                    slot = slot,
                    sourceType = VehicleSlotSourceType.GALLERY,
                    displayName = label,
                    fit = PhotoFit.CONTAIN,
                    originalFrameCount = character.frameCount.coerceAtLeast(1),
                    frameCount = character.frameCount.coerceIn(1, VehicleSignalSlot.MAX_FRAMES),
                    frameDelayMs = character.frameDelayMs.coerceIn(40, 2000),
                    previewBitmap = null,
                    isProcessing = true
                )
            )
        }

        decodeJob = viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val req = Request.Builder().url(character.previewGifUrl).build()
                    httpClient.newCall(req).execute().use { resp ->
                        require(resp.isSuccessful) { httpError("Không tải được ảnh.", resp.code) }
                        requireNotNull(resp.body?.bytes()) { "Phản hồi ảnh trống." }
                    }
                }
                val (bitmaps, delayMs, originalCount) = decodeBytesToBitmaps(bytes, character.frameDelayMs)
                rawDraftFrames = bitmaps
                rawDraftDelayMs = delayMs
                rawDraftOriginalCount = originalCount
                rasterizeDraft(PhotoFit.CONTAIN)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        draft = null,
                        bannerMessage = "Không tải được ảnh \"$label\": ${e.userMessage("Kiểm tra mạng và thử lại.")}",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun onPhoneImageSelected(context: Context, slot: VehicleSignalSlot, uri: Uri) {
        decodeJob?.cancel()
        previewAnimJob?.cancel()
        rawDraftFrames = emptyList()
        preparedDocuments = emptyList()

        _uiState.update {
            it.copy(
                bannerMessage = null,
                draft = VehicleSlotDraft(
                    slot = slot,
                    sourceType = VehicleSlotSourceType.PHONE,
                    displayName = "Ảnh điện thoại",
                    fit = PhotoFit.CONTAIN,
                    originalFrameCount = 1,
                    frameCount = 1,
                    frameDelayMs = 200,
                    previewBitmap = null,
                    isProcessing = true
                )
            )
        }

        decodeJob = viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri).use { input ->
                        val src = requireNotNull(input) { "Không mở được tệp ảnh." }
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = src.read(buf)
                            if (n < 0) break
                            require(out.size() + n <= 8 * 1024 * 1024) { "Tệp ảnh tối đa 8 MB." }
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                }
                val (bitmaps, delayMs, originalCount) = decodeBytesToBitmaps(bytes, fallbackDelayMs = 200)
                rawDraftFrames = bitmaps
                rawDraftDelayMs = delayMs
                rawDraftOriginalCount = originalCount
                rasterizeDraft(PhotoFit.CONTAIN)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        draft = null,
                        bannerMessage = "Không đọc được ảnh: ${e.userMessage("Hãy chọn JPG, PNG hoặc GIF.")}",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun onDraftSelected(slot: VehicleSignalSlot, diyDraft: PixelDraft) {
        decodeJob?.cancel()
        previewAnimJob?.cancel()
        rawDraftFrames = emptyList()
        preparedDocuments = emptyList()

        val doc = diyDraft.document
        val bmp = Bitmap.createBitmap(
            doc.composite().toIntArray(),
            doc.width.coerceAtLeast(1),
            doc.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        rawDraftFrames = listOf(bmp)
        rawDraftDelayMs = 200
        rawDraftOriginalCount = 1

        _uiState.update {
            it.copy(
                galleryPickerSlot = null,
                bannerMessage = null,
                draft = VehicleSlotDraft(
                    slot = slot,
                    sourceType = VehicleSlotSourceType.DIY,
                    displayName = diyDraft.name,
                    fit = PhotoFit.CONTAIN,
                    originalFrameCount = 1,
                    frameCount = 1,
                    frameDelayMs = 200,
                    previewBitmap = null,
                    isProcessing = true
                )
            )
        }
        viewModelScope.launch { rasterizeDraft(PhotoFit.CONTAIN) }
    }

    fun onTextProfileSelected(slot: VehicleSignalSlot, profile: TextProfile) {
        decodeJob?.cancel()
        previewAnimJob?.cancel()
        rawDraftFrames = emptyList()
        preparedDocuments = emptyList()

        val activeSize = profile.size.coerceIn(1, 2)
        val layout = MarqueeLayout.fit(
            profile.text,
            activeSize,
            width = VehicleSignalSlot.PANEL_WIDTH,
            height = VehicleSignalSlot.PANEL_HEIGHT
        )
        val colorInt = if (profile.rainbow) {
            android.graphics.Color.HSVToColor(floatArrayOf(120f, 1f, 1f))
        } else {
            android.graphics.Color.rgb(profile.r, profile.g, profile.b)
        }

        val (docs, delayMs) = when {
            profile.mode == "blink" && layout.fits -> {
                val lit = layout.render(colorInt)
                val blank = PixelDocument(VehicleSignalSlot.PANEL_WIDTH, VehicleSignalSlot.PANEL_HEIGHT)
                listOf(lit, blank) to MarqueeViewModel.blinkDelayMs(profile.blinkSpeed)
            }
            profile.mode == "scroll_left" || !layout.fits -> {
                val stepCols = (6 * activeSize).coerceAtLeast(4)
                val frames = List(VehicleSignalSlot.MAX_FRAMES) { idx ->
                    MarqueeLayout.scrollingPreview(
                        text = profile.text,
                        size = activeSize,
                        color = colorInt,
                        offsetColumns = idx * stepCols,
                        width = VehicleSignalSlot.PANEL_WIDTH,
                        height = VehicleSignalSlot.PANEL_HEIGHT
                    )
                }
                frames to (260 - profile.speed.coerceIn(1, 100) * 2).coerceIn(80, 320)
            }
            else -> listOf(layout.render(colorInt)) to 200
        }

        val bitmaps = docs.map { doc ->
            Bitmap.createBitmap(
                doc.pixels.toIntArray(),
                VehicleSignalSlot.PANEL_WIDTH,
                VehicleSignalSlot.PANEL_HEIGHT,
                Bitmap.Config.ARGB_8888
            )
        }
        rawDraftFrames = bitmaps
        rawDraftDelayMs = delayMs
        rawDraftOriginalCount = docs.size

        _uiState.update {
            it.copy(
                galleryPickerSlot = null,
                bannerMessage = null,
                draft = VehicleSlotDraft(
                    slot = slot,
                    sourceType = VehicleSlotSourceType.TEXT_PROFILE,
                    displayName = profile.name,
                    fit = PhotoFit.CONTAIN,
                    originalFrameCount = docs.size,
                    frameCount = docs.size,
                    frameDelayMs = delayMs,
                    previewBitmap = null,
                    isProcessing = true
                )
            )
        }
        viewModelScope.launch { rasterizeDraft(PhotoFit.CONTAIN) }
    }

    private suspend fun decodeBytesToBitmaps(
        bytes: ByteArray,
        fallbackDelayMs: Int
    ): Triple<List<Bitmap>, Int, Int> = withContext(Dispatchers.Default) {
        val safeFallback = fallbackDelayMs.coerceIn(40, 2000)
        if (GifTimeline.isGif(bytes)) {
            val movieResult = runCatching { GifFrameReader.read(bytes) }.getOrNull()
            if (movieResult != null && movieResult.first.isNotEmpty()) {
                val (rawFrames, delayMs) = movieResult
                val (sampled, finalDelay) = VehicleSlotMediaSampler.downsampleFrames(
                    rawFrames,
                    delayMs,
                    VehicleSignalSlot.MAX_FRAMES
                )
                return@withContext Triple(sampled, finalDelay, rawFrames.size)
            }
            val decodedFrames = runCatching { GifFrameDecoder.decodeFrames(bytes, safeFallback) }.getOrNull()
            if (!decodedFrames.isNullOrEmpty()) {
                val (sampled, finalDelay) = VehicleSlotMediaSampler.downsampleFrames(
                    decodedFrames,
                    safeFallback,
                    VehicleSignalSlot.MAX_FRAMES
                )
                val bitmaps = sampled.map { frame ->
                    Bitmap.createBitmap(frame.pixels, frame.width, frame.height, Bitmap.Config.ARGB_8888)
                }
                return@withContext Triple(bitmaps, finalDelay, decodedFrames.size)
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Định dạng ảnh chưa được hỗ trợ." }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
        val bmp = requireNotNull(
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ) { "Không giải mã được ảnh." }
        Triple(listOf(bmp), safeFallback, 1)
    }

    fun setDraftFit(fit: PhotoFit) {
        val current = _uiState.value.draft ?: return
        if (current.isUploading || current.fit == fit) return
        viewModelScope.launch {
            rasterizeDraft(fit)
        }
    }

    private suspend fun rasterizeDraft(fit: PhotoFit) {
        val frames = rawDraftFrames
        if (frames.isEmpty()) return
        previewAnimJob?.cancel()

        _uiState.update { state ->
            state.copy(draft = state.draft?.copy(fit = fit, isProcessing = true))
        }

        val docs = withContext(Dispatchers.Default) {
            frames.map { frame ->
                val pixels = IntArray(frame.width * frame.height)
                frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
                PhotoRasterizer.process(
                    source = pixels,
                    sourceWidth = frame.width,
                    sourceHeight = frame.height,
                    fit = fit,
                    brightness = 100,
                    contrast = 100,
                    targetWidth = VehicleSignalSlot.PANEL_WIDTH,
                    targetHeight = VehicleSignalSlot.PANEL_HEIGHT
                )
            }
        }
        preparedDocuments = docs

        val bitmaps = docs.map { doc ->
            Bitmap.createBitmap(
                doc.pixels.toIntArray(),
                VehicleSignalSlot.PANEL_WIDTH,
                VehicleSignalSlot.PANEL_HEIGHT,
                Bitmap.Config.ARGB_8888
            )
        }

        _uiState.update { state ->
            state.copy(
                draft = state.draft?.copy(
                    fit = fit,
                    originalFrameCount = rawDraftOriginalCount,
                    frameCount = docs.size,
                    frameDelayMs = rawDraftDelayMs,
                    previewBitmap = bitmaps.firstOrNull(),
                    isProcessing = false
                )
            )
        }

        if (bitmaps.size > 1) {
            previewAnimJob = viewModelScope.launch {
                var idx = 0
                while (isActive) {
                    delay(rawDraftDelayMs.toLong())
                    idx = (idx + 1) % bitmaps.size
                    _uiState.update { state ->
                        state.copy(draft = state.draft?.copy(previewBitmap = bitmaps[idx]))
                    }
                }
            }
        }
    }

    fun cancelDraft() {
        if (_uiState.value.draft?.isUploading == true) return
        decodeJob?.cancel()
        previewAnimJob?.cancel()
        rawDraftFrames = emptyList()
        preparedDocuments = emptyList()
        _uiState.update { it.copy(draft = null) }
    }

    fun uploadDraftToLed() {
        val draft = _uiState.value.draft ?: return
        if (draft.isProcessing || draft.isUploading) return
        val docs = preparedDocuments.takeIf { it.isNotEmpty() } ?: return

        val conn = _uiState.value.connectionState as? ConnectionState.Connected
        if (conn == null) {
            _uiState.update {
                it.copy(
                    bannerMessage = userText(
                        "Hãy kết nối Bluetooth với bảng LED trước khi lưu ảnh.",
                        "Hãy kết nối Bluetooth với bảng LED trước khi lưu ảnh cho tín hiệu CAN."
                    ),
                    bannerIsError = true
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                draft = draft.copy(isUploading = true),
                busySlot = draft.slot,
                bannerMessage = null
            )
        }

        viewModelScope.launch {
            try {
                val frameBytes = VehicleSignalSlot.PANEL_WIDTH * VehicleSignalSlot.PANEL_HEIGHT * 2
                val payload = withContext(Dispatchers.Default) {
                    ByteArray(docs.size * frameBytes).also { out ->
                        docs.forEachIndexed { idx, doc ->
                            doc.rgb565().copyInto(out, idx * frameBytes)
                        }
                    }
                }

                coroutineScope {
                    val ack = async(start = CoroutineStart.UNDISPATCHED) {
                        withTimeout(30_000L + docs.size * 2_000L) {
                            bleUseCases.getTelemetryEvent().first { ev ->
                                (ev is TelemetryEvent.SlotUploadComplete && ev.slot.equals(draft.slot.wireName, ignoreCase = true)) ||
                                    (ev is TelemetryEvent.SlotUploadError && ev.slot.equals(draft.slot.wireName, ignoreCase = true))
                            }
                        }
                    }

                    bleUseCases.uploadVehicleSlot(
                        slotId = draft.slot.slotId,
                        rgb565Data = payload,
                        frameCount = docs.size,
                        frameDelayMs = draft.frameDelayMs,
                        width = VehicleSignalSlot.PANEL_WIDTH,
                        height = VehicleSignalSlot.PANEL_HEIGHT
                    )

                    when (val res = ack.await()) {
                        is TelemetryEvent.SlotUploadComplete -> {
                            val firstBmp = Bitmap.createBitmap(
                                docs.first().pixels.toIntArray(),
                                VehicleSignalSlot.PANEL_WIDTH,
                                VehicleSignalSlot.PANEL_HEIGHT,
                                Bitmap.Config.ARGB_8888
                            )
                            withContext(Dispatchers.IO) {
                                slotStore.save(
                                    macAddress = conn.deviceAddress,
                                    slot = draft.slot,
                                    sourceType = draft.sourceType,
                                    displayName = draft.displayName,
                                    frameCount = docs.size,
                                    frameDelayMs = draft.frameDelayMs,
                                    previewBitmap = firstBmp
                                )
                            }
                            ledCustomMap = ledCustomMap + (draft.slot.wireName to true)
                            previewAnimJob?.cancel()
                            rawDraftFrames = emptyList()
                            preparedDocuments = emptyList()
                            loadLocalConfigs(conn.deviceAddress)
                            _uiState.update {
                                it.copy(
                                    draft = null,
                                    busySlot = null,
                                    bannerMessage = "Đã lưu \"${draft.displayName}\" (${docs.size} khung hình) cho ${draft.slot.label} trên bảng LED!",
                                    bannerIsError = false
                                )
                            }
                        }
                        is TelemetryEvent.SlotUploadError -> {
                            val msg = ledError(
                                res.error,
                                technical = when (res.error) {
                                    "max_4_frames" -> "Mỗi tín hiệu CAN chỉ hỗ trợ tối đa 4 khung hình GIF."
                                    "flash_write_fail" -> "Không ghi được vào bộ nhớ của LED. Hãy thử ảnh ít khung hình hơn."
                                    else -> "LED báo lỗi: ${res.error}"
                                }
                            )
                            _uiState.update {
                                it.copy(
                                    draft = it.draft?.copy(isUploading = false),
                                    busySlot = null,
                                    bannerMessage = msg,
                                    bannerIsError = true
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            } catch (_: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(
                        draft = it.draft?.copy(isUploading = false),
                        busySlot = null,
                        bannerMessage = userText(
                            "Chưa nhận xác nhận từ LED. Kiểm tra kết nối hoặc cập nhật firmware LED.",
                            "Chưa nhận xác nhận từ LED. Hãy chắc chắn LED đã nạp firmware hỗ trợ ảnh CAN tùy chỉnh."
                        ),
                        bannerIsError = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        draft = it.draft?.copy(isUploading = false),
                        busySlot = null,
                        bannerMessage = "Không gửi được ảnh: ${e.userMessage("Kiểm tra kết nối LED.")}",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun resetSlotToDefault(slot: VehicleSignalSlot) {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected
        if (conn == null) {
            _uiState.update {
                it.copy(
                    bannerMessage = "Kết nối Bluetooth với bảng LED trước khi khôi phục mặc định.",
                    bannerIsError = true
                )
            }
            return
        }
        if (_uiState.value.busySlot != null || _uiState.value.isResettingAll) return

        viewModelScope.launch {
            _uiState.update { it.copy(busySlot = slot, bannerMessage = null) }
            try {
                val updated = bleUseCases.clearVehicleSlot(slot.wireName)
                ledCustomMap = if (updated.isNotEmpty()) updated else ledCustomMap + (slot.wireName to false)
                withContext(Dispatchers.IO) { slotStore.clear(conn.deviceAddress, slot) }
                loadLocalConfigs(conn.deviceAddress)
                _uiState.update {
                    it.copy(
                        busySlot = null,
                        bannerMessage = "Đã khôi phục ${slot.label} về mũi tên mặc định của LED.",
                        bannerIsError = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        busySlot = null,
                        bannerMessage = "Không khôi phục được mặc định: ${e.userMessage("Kiểm tra kết nối LED.")}",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun resetAllSlotsToDefault() {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected
        if (conn == null) {
            _uiState.update {
                it.copy(
                    bannerMessage = "Kết nối Bluetooth với bảng LED trước khi khôi phục mặc định.",
                    bannerIsError = true
                )
            }
            return
        }
        if (_uiState.value.busySlot != null || _uiState.value.isResettingAll) return

        viewModelScope.launch {
            _uiState.update { it.copy(isResettingAll = true, bannerMessage = null) }
            try {
                val updated = bleUseCases.clearVehicleSlot("all")
                ledCustomMap = if (updated.isNotEmpty()) updated else VehicleSignalSlot.entries.associate { it.wireName to false }
                withContext(Dispatchers.IO) { slotStore.clearAll(conn.deviceAddress) }
                loadLocalConfigs(conn.deviceAddress)
                _uiState.update {
                    it.copy(
                        isResettingAll = false,
                        bannerMessage = userText(
                            "Đã khôi phục cả 4 tín hiệu về mũi tên mặc định của LED.",
                            "Đã khôi phục tất cả 4 tín hiệu CAN về mũi tên mặc định của LED."
                        ),
                        bannerIsError = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isResettingAll = false,
                        bannerMessage = "Không khôi phục được: ${e.userMessage("Kiểm tra kết nối LED.")}",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null, bannerIsError = false) }
    }

    override fun onCleared() {
        decodeJob?.cancel()
        previewAnimJob?.cancel()
        super.onCleared()
    }
}
