package com.carled.app.presentation.screens.marquee

import com.carled.app.core.common.ledError
import com.carled.app.core.common.userMessage
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.domain.model.LedMode
import com.carled.app.domain.model.MarqueeLayout
import com.carled.app.domain.model.ServerTextProfilePlanProvider
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.TextProfilePlan
import com.carled.app.domain.model.TextProfileRepository
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.usecase.ble.BleUseCases
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class TextProfilesState(
    val entries: List<TextProfile> = emptyList(),
    val plan: TextProfilePlan = TextProfilePlan.BASIC,
    val selectedId: String? = null,
    val busy: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null
)

class MarqueeViewModel(
    private val bleUseCases: BleUseCases,
    private val profileStore: TextProfileRepository? = null,
    private val planProvider: ServerTextProfilePlanProvider? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MarqueeUiState())
    val uiState: StateFlow<MarqueeUiState> = _uiState.asStateFlow()
    val connection = bleUseCases.getConnectionState()

    val hasProfiles = profileStore != null
    private val _profiles = MutableStateFlow(TextProfilesState())
    val profiles = _profiles.asStateFlow()

    /** Kích thước canvas của LED đang kết nối, tự nhận diện qua telemetry (panel_w/panel_h). */
    val canvasSize: StateFlow<CanvasSizeOption> = bleUseCases.getTelemetryStatus()
        .map { status -> CanvasSizeOption(status.panelWidth, status.panelHeight, "${status.panelWidth}×${status.panelHeight}") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CanvasSizeOption(64, 32, "64×32"))

    init {
        reloadProfiles()
        refreshPlan()
    }
    fun createGenericProfile(name: String, onCreated: (String) -> Unit = {}) {
        val store = profileStore ?: return
        val ps = _profiles.value
        if (ps.busy || !ps.loaded || _uiState.value.isSending) return
        val defaults = MarqueeUiState()
        val id = UUID.randomUUID().toString()
        val profile = TextProfile(
            id = id,
            name = name.trim(),
            text = MarqueeLayout.clean(defaults.text),
            size = defaults.size.coerceIn(1, 2),
            speed = defaults.speed,
            mode = defaults.scrollMode,
            r = defaults.r,
            g = defaults.g,
            b = defaults.b,
            rainbow = defaults.rainbow,
            blinkSpeed = defaults.blinkSpeed
        )
        try {
            profile.validate()
        } catch (e: Exception) {
            _profiles.update { it.copy(error = e.userMessage("Nội dung chưa hợp lệ. Vui lòng kiểm tra lại.")) }
            return
        }
        _profiles.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val (entries, plan) = withContext(Dispatchers.IO) {
                    store.save(profile)
                    store.list() to store.plan()
                }
                _profiles.update { it.copy(entries = entries, plan = plan, selectedId = id, error = null) }
                _uiState.update {
                    it.copy(
                        text = profile.text,
                        size = profile.size.coerceIn(1, 2),
                        speed = profile.speed,
                        scrollMode = profile.mode,
                        r = profile.r,
                        g = profile.g,
                        b = profile.b,
                        rainbow = profile.rainbow,
                        blinkSpeed = profile.blinkSpeed,
                        feedbackMessage = null
                    )
                }
                onCreated(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update { it.copy(error = e.userMessage("Không tạo được mẫu chữ mới.")) }
            } finally {
                _profiles.update { it.copy(busy = false) }
            }
        }
    }

    fun refreshPlan() {
        val provider = planProvider ?: return
        viewModelScope.launch {
            try {
                provider.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MarqueeVM", "Subscription plan refresh failed; keeping last known plan", e)
            }
            _profiles.update { it.copy(plan = provider.currentPlan()) }
        }
    }

    fun syncPlanFromProvider() {
        val provider = planProvider ?: return
        _profiles.update { it.copy(plan = provider.currentPlan()) }
    }

    fun clearProfileError() {
        _profiles.update { it.copy(error = null) }
    }

    fun clearSelectedProfile() {
        _profiles.update { it.copy(selectedId = null, error = null) }
    }

    fun resetUiState() {
        val current = _uiState.value
        if (current.isSending || current.quickProfileId != null) return
        _uiState.value = MarqueeUiState(
            quickSeconds = current.quickSeconds,
            quickForever = current.quickForever
        )
    }

    fun prepareNewProfile() {
        val current = _uiState.value
        if (current.isSending || _profiles.value.busy) return
        if (current.quickProfileId == null) {
            _uiState.value = MarqueeUiState(
                quickSeconds = current.quickSeconds,
                quickForever = current.quickForever
            )
        }
        _profiles.update { it.copy(selectedId = null, error = null) }
    }
    fun reloadProfiles() = loadProfiles(refreshPlanFirst = false)

    /** Nút làm mới ở màn chính: cập nhật gói (giới hạn số mẫu) từ máy chủ rồi đọc lại danh sách mẫu chữ. */
    fun refreshProfiles() = loadProfiles(refreshPlanFirst = true)

    private fun loadProfiles(refreshPlanFirst: Boolean) {
        val store = profileStore ?: return
        if (_profiles.value.busy) return
        _profiles.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                if (refreshPlanFirst) {
                    try {
                        planProvider?.refresh()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Mất mạng vẫn đọc được mẫu chữ lưu trên máy; giữ gói đã biết.
                        Log.w("MarqueeVM", "Subscription plan refresh failed; keeping last known plan", e)
                    }
                }
                val (entries, plan) = withContext(Dispatchers.IO) { store.list() to store.plan() }
                _profiles.update { it.copy(entries = entries, plan = plan, loaded = true, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update {
                    it.copy(error = "Không đọc được mẫu chữ đã lưu. Hãy thử lại.", loaded = false)
                }
            } finally {
                _profiles.update { it.copy(busy = false) }
            }
        }
    }

    fun selectProfile(id: String) {
        if (_uiState.value.isSending || _profiles.value.busy) return
        val p = _profiles.value.entries.firstOrNull { it.id == id } ?: return
        _uiState.update {
            it.copy(
                text = p.text,
                size = p.size.coerceIn(1, 2),
                speed = p.speed,
                scrollMode = p.mode,
                r = p.r,
                g = p.g,
                b = p.b,
                rainbow = p.rainbow,
                blinkSpeed = p.blinkSpeed,
                feedbackMessage = "Đã nạp mẫu chữ \"${p.name}\". Chọn Hiển thị trên LED để phát."
            )
        }
        _profiles.update { it.copy(selectedId = id, error = null) }
    }

    fun saveProfile(name: String, update: Boolean, onSaved: () -> Unit = {}) {
        val store = profileStore ?: return
        val ps = _profiles.value
        if (ps.busy || !ps.loaded || _uiState.value.isSending) return
        val id = if (update) ps.selectedId ?: return else UUID.randomUUID().toString()
        val s = _uiState.value
        val p = TextProfile(
            id,
            name.trim(),
            MarqueeLayout.clean(s.text),
            s.size.coerceIn(1, 2),
            s.speed,
            s.scrollMode,
            s.r,
            s.g,
            s.b,
            s.rainbow,
            s.blinkSpeed
        )
        try {
            p.validate()
        } catch (e: Exception) {
            _profiles.update { it.copy(error = e.userMessage("Nội dung chưa hợp lệ. Vui lòng kiểm tra lại.")) }
            return
        }
        _profiles.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val (entries, plan) = withContext(Dispatchers.IO) { store.save(p); store.list() to store.plan() }
                _profiles.update { it.copy(entries = entries, plan = plan, selectedId = id) }
                _uiState.update { it.copy(feedbackMessage = "Đã lưu thay đổi mẫu chữ \"${p.name}\".") }
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update { it.copy(error = e.userMessage("Không lưu được mẫu chữ.")) }
            } finally {
                _profiles.update { it.copy(busy = false) }
            }
        }
    }

    fun deleteProfile(id: String, onDeleted: () -> Unit = {}) {
        val store = profileStore ?: return
        if (_profiles.value.busy || !_profiles.value.loaded || _uiState.value.isSending) return
        _profiles.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val entries = withContext(Dispatchers.IO) { store.delete(id); store.list() }
                _profiles.update {
                    it.copy(entries = entries, selectedId = it.selectedId.takeUnless { value -> value == id })
                }
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update { it.copy(error = e.userMessage("Không xóa được mẫu chữ.")) }
            } finally {
                _profiles.update { it.copy(busy = false) }
            }
        }
    }

    fun updateText(text: String) {
        _uiState.update { it.copy(text = text) }
    }

    fun updateSpeed(speed: Int) {
        _uiState.update { it.copy(speed = speed.coerceIn(1, 100)) }
    }

    fun updateSize(size: Int) {
        _uiState.update {
            it.copy(size = size.coerceIn(1, 2))
        }
    }

    fun updateBlinkSpeed(speed: Int) {
        _uiState.update { it.copy(blinkSpeed = speed.coerceIn(1, 100)) }
    }

    fun toggleRainbow() {
        _uiState.update { it.copy(rainbow = !it.rainbow) }
    }

    fun updateScrollMode(mode: String) {
        _uiState.update { it.copy(scrollMode = mode) }
    }

    fun updateColor(r: Int, g: Int, b: Int) {
        _uiState.update { it.copy(r = r, g = g, b = b) }
    }

    fun applyPreset(text: String) {
        _uiState.update { it.copy(text = text) }
    }

    // ──────── Chiếu nhanh từ màn hình chính (có hẹn giờ) ────────

    private data class RestoreTarget(val mode: LedMode, val speed: Int)

    private var quickTimer: Job? = null
    /** Hiệu ứng cần bật lại khi lần chiếu nhanh hiện tại kết thúc. */
    private var quickRestore: RestoreTarget? = null

    /** Ghi nhớ lựa chọn thời gian; null = vĩnh viễn. */
    fun setQuickDuration(seconds: Int?) {
        _uiState.update {
            it.copy(
                quickForever = seconds == null,
                quickSeconds = seconds?.let(QuickProjection::clampSeconds) ?: it.quickSeconds
            )
        }
    }

    /**
     * Chiếu ngay mẫu chữ [id] lên LED.
     * @param durationSeconds số giây chiếu (1–60); null = chiếu vĩnh viễn.
     * Hết giờ thì LED trở lại hiệu ứng đang chạy trước khi chiếu (xem [QuickProjection]).
     */
    fun projectProfile(id: String, durationSeconds: Int?) {
        if (_uiState.value.isSending || _profiles.value.busy) return
        val profile = _profiles.value.entries.firstOrNull { it.id == id } ?: return
        if (bleUseCases.getConnectionState().value !is ConnectionState.Connected) {
            _uiState.update {
                it.copy(feedbackMessage = "Chưa kết nối LED. Kết nối thiết bị rồi chọn lại mẫu \"${profile.name}\".")
            }
            return
        }
        val seconds = durationSeconds?.let(QuickProjection::clampSeconds)
        setQuickDuration(seconds)

        // Nếu đang chiếu nhanh mẫu khác thì giữ nguyên hiệu ứng gốc cần trả về.
        val led = bleUseCases.getLedState().value
        val restore = quickRestore?.takeIf { _uiState.value.quickProfileId != null }
            ?.let { RestoreTarget(QuickProjection.restoreModeFor(it.mode, profile.mode), it.speed) }
            ?: RestoreTarget(QuickProjection.restoreModeFor(led.currentMode, profile.mode), led.speed)

        selectProfile(id)
        sendMarquee {
            quickRestore = restore
            _uiState.update {
                it.copy(
                    quickProfileId = id,
                    quickRemainingSeconds = seconds,
                    feedbackMessage = if (seconds == null) {
                        "Đang chiếu \"${profile.name}\" trên LED (vĩnh viễn)."
                    } else {
                        "Đang chiếu \"${profile.name}\" trong $seconds giây."
                    }
                )
            }
            if (seconds != null) {
                val modeAtShow = bleUseCases.getLedState().value.currentMode
                quickTimer = viewModelScope.launch {
                    for (left in seconds downTo 1) {
                        _uiState.update { it.copy(quickRemainingSeconds = left) }
                        delay(1_000)
                    }
                    finishQuickProjection(profile.name, restore, modeAtShow, timedOut = true)
                }
            }
        }
    }

    /** Nút "Dừng" khi đang chiếu nhanh: dừng ngay và trả LED về hiệu ứng trước đó. */
    fun stopQuickProjection() {
        val id = _uiState.value.quickProfileId ?: return
        val restore = quickRestore ?: RestoreTarget(LedMode.STATIC_COLOR, 50)
        val name = _profiles.value.entries.firstOrNull { it.id == id }?.name ?: "mẫu chữ"
        quickTimer?.cancel()
        quickTimer = null
        viewModelScope.launch {
            finishQuickProjection(name, restore, modeAtShow = null, timedOut = false)
        }
    }

    private fun clearQuickProjection() {
        quickTimer?.cancel()
        quickTimer = null
        quickRestore = null
        _uiState.update { it.copy(quickProfileId = null, quickRemainingSeconds = null) }
    }

    private suspend fun finishQuickProjection(
        name: String,
        restore: RestoreTarget,
        modeAtShow: LedMode?,
        timedOut: Boolean
    ) {
        quickTimer = null
        quickRestore = null
        _uiState.update { it.copy(quickProfileId = null, quickRemainingSeconds = null) }
        val current = bleUseCases.getLedState().value.currentMode
        if (modeAtShow != null && !QuickProjection.shouldRestore(modeAtShow, current)) {
            // Người dùng đã tự đổi hiệu ứng trong lúc đếm giờ: giữ nguyên lựa chọn đó.
            return
        }
        if (bleUseCases.getConnectionState().value !is ConnectionState.Connected) {
            _uiState.update {
                it.copy(feedbackMessage = "Đã hết giờ chiếu \"$name\" nhưng LED đang mất kết nối.")
            }
            return
        }
        if (_uiState.value.isSending) return
        _uiState.update { it.copy(isSending = true) }
        try {
            bleUseCases.sendModeCommand(restore.mode, restore.speed)
            _uiState.update {
                it.copy(
                    lastEventText = null,
                    feedbackMessage = (if (timedOut) "Đã hết giờ chiếu \"$name\"." else "Đã dừng chiếu \"$name\".") +
                            " LED trở lại: ${restore.mode.displayName}."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(feedbackMessage = "Không đưa LED về hiệu ứng trước được: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}")
            }
        } finally {
            _uiState.update { it.copy(isSending = false) }
        }
    }

    fun stopMarquee() {
        if (_uiState.value.isSending) return
        clearQuickProjection()
        if (bleUseCases.getConnectionState().value !is ConnectionState.Connected) {
            _uiState.update { it.copy(feedbackMessage = "Kết nối LED trước khi dừng chạy chữ.") }
            return
        }
        _uiState.update { it.copy(isSending = true, feedbackMessage = null) }
        viewModelScope.launch {
            try {
                bleUseCases.sendModeCommand(LedMode.STATIC_COLOR, 50)
                _uiState.update {
                    it.copy(
                        lastEventText = null,
                        feedbackMessage = "Đã dừng chạy chữ (chuyển về Màu tĩnh)"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(feedbackMessage = "Không dừng được chạy chữ: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}")
                }
            } finally {
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    /**
     * @param onShown chạy khi LED xác nhận đã hiện chữ (dùng cho chiếu nhanh có hẹn giờ).
     */
    fun sendMarquee(targetWidth: Int = 64, targetHeight: Int = 32, onShown: (() -> Unit)? = null) {
        val state = _uiState.value
        val activeSize = state.size.coerceIn(1, 2)
        if (state.text.isBlank()) {
            _uiState.update { it.copy(feedbackMessage = "Vui lòng nhập nội dung chữ") }
            return
        }
        if (state.isSending) return
        if (bleUseCases.getConnectionState().value !is ConnectionState.Connected) {
            _uiState.update { it.copy(feedbackMessage = "Kết nối LED trước khi gửi.") }
            return
        }
        if (!state.text.all { it.code in 32..126 }) {
            _uiState.update { it.copy(feedbackMessage = "Vui lòng dùng ký tự tiếng Anh không dấu (ASCII).") }
            return
        }
        val cleanText = MarqueeLayout.clean(state.text)
        val layout = MarqueeLayout.fit(cleanText, activeSize)
        if (state.scrollMode != "scroll_left" && !layout.fits) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "Chữ vượt khung ${targetWidth}×${targetHeight} ở cỡ ${layout.glyphLabel}. Rút ngắn nội dung, giảm cỡ chữ hoặc chọn Cuộn trái."
                )
            }
            return
        }
        // Gửi nội dung mới thay thế lần chiếu nhanh đang đếm giờ (nếu có).
        clearQuickProjection()
        _uiState.update { it.copy(isSending = true, feedbackMessage = null) }
        viewModelScope.launch {
            try {
                coroutineScope {
                    val static = state.scrollMode != "scroll_left"
                    val blink = state.scrollMode == "blink"
                    val ack = async(start = CoroutineStart.UNDISPATCHED) {
                        withTimeout(if (static) 30000L else 10000L) {
                            bleUseCases.getTelemetryEvent().first {
                                if (static) it is TelemetryEvent.UploadComplete || it is TelemetryEvent.UploadError
                                else it is TelemetryEvent.MarqueeActive && it.text == cleanText
                            }
                        }
                    }
                    if (static) {
                        val color = (0xff shl 24) or (state.r shl 16) or (state.g shl 8) or state.b
                        if (blink) {
                            bleUseCases.uploadProjection(
                                rgb565Data = layout.projection(true, color),
                                width = targetWidth,
                                height = targetHeight,
                                frameCount = 2,
                                frameDelayMs = blinkDelayMs(state.blinkSpeed)
                            )
                        } else {
                            bleUseCases.uploadProjection(
                                rgb565Data = layout.projection(false, color),
                                width = targetWidth,
                                height = targetHeight
                            )
                        }
                    } else {
                        bleUseCases.sendMarquee(
                            text = cleanText,
                            r = state.r,
                            g = state.g,
                            b = state.b,
                            speed = state.speed,
                            size = activeSize,
                            rainbow = state.rainbow,
                            scrollMode = state.scrollMode
                        )
                    }
                    val event = ack.await()
                    if (event is TelemetryEvent.UploadError) error(ledError(event.error))
                    _uiState.update {
                        it.copy(
                            lastEventText = cleanText,
                            feedbackMessage = if (static) {
                                "LED đã xác nhận ${if (blink) "chữ nhấp nháy" else "chữ tĩnh"} · ${layout.glyphLabel} · ${layout.lines.size} dòng."
                            } else {
                                "Thiết bị đã xác nhận hiển thị chữ."
                            }
                        )
                    }
                    onShown?.invoke()
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update { it.copy(feedbackMessage = "Chưa nhận xác nhận từ LED. Kiểm tra kết nối.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(feedbackMessage = "Không gửi được: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}") }
            } finally {
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    companion object {
        fun blinkDelayMs(speed: Int): Int = (1050 - speed.coerceIn(1, 100) * 9).coerceIn(150, 1000)

        fun removeVietnameseTones(str: String): String {
            var s = str
            s = s.replace("[àáạảãâầấậẩẫăằắặẳẵ]".toRegex(), "a")
            s = s.replace("[èéẹẻẽêềếệểễ]".toRegex(), "e")
            s = s.replace("[ìíịỉĩ]".toRegex(), "i")
            s = s.replace("[òóọỏõôồốộổỗơờớợởỡ]".toRegex(), "o")
            s = s.replace("[ùúụủũưừứựửữ]".toRegex(), "u")
            s = s.replace("[ỳýỵỷỹ]".toRegex(), "y")
            s = s.replace("đ", "d")
            s = s.replace("[ÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴ]".toRegex(), "A")
            s = s.replace("[ÈÉẸẺẼÊỀẾỆỂỄ]".toRegex(), "E")
            s = s.replace("[ÌÍỊỈĨ]".toRegex(), "I")
            s = s.replace("[ÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠ]".toRegex(), "O")
            s = s.replace("[ÙÚỤỦŨƯỪỨỰỬỮ]".toRegex(), "U")
            s = s.replace("[ỲÝỴỶỸ]".toRegex(), "Y")
            s = s.replace("Đ", "D")
            return s
        }
    }
}