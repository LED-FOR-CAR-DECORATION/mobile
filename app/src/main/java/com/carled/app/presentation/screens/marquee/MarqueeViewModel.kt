package com.carled.app.presentation.screens.marquee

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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

    init {
        reloadProfiles()
        refreshPlan()
    }
    fun createGenericProfile(name: String, onCreated: () -> Unit = {}) {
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
            _profiles.update { it.copy(error = e.message) }
            return
        }
        _profiles.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val (entries, plan) = withContext(Dispatchers.IO) {
                    store.save(profile)
                    store.list() to store.plan()
                }
                _profiles.update { it.copy(entries = entries, plan = plan, selectedId = id) }
                onCreated()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update { it.copy(error = e.message ?: "Không tạo được profile mặc định.") }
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

    fun clearProfileError() {
        _profiles.update { it.copy(error = null) }
    }

    fun clearSelectedProfile() {
        _profiles.update { it.copy(selectedId = null, error = null) }
    }

    /** Mở trình soạn mẫu chữ mới: bỏ chọn profile và đưa nội dung/màu/hiệu ứng về mặc định. */
    fun startNewProfile() {
        if (_uiState.value.isSending) return
        val defaults = MarqueeUiState()
        _uiState.update {
            defaults.copy(
                text = "",
                lastEventText = it.lastEventText,
                liveProfileId = it.liveProfileId
            )
        }
        _profiles.update { it.copy(selectedId = null, error = null) }
    }

    /**
     * Chạm nhanh trên màn hình chính: nạp profile và chiếu ngay lên LED.
     * Trả về false nếu không thể gửi (đang bận, chưa kết nối…), kèm lời nhắn trong feedbackMessage.
     */
    fun playProfile(id: String): Boolean {
        if (_uiState.value.isSending || _profiles.value.busy) return false
        val profile = _profiles.value.entries.firstOrNull { it.id == id } ?: return false
        if (bleUseCases.getConnectionState().value !is ConnectionState.Connected) {
            _uiState.update {
                it.copy(feedbackMessage = "Chưa kết nối LED. Kết nối thiết bị rồi chạm lại vào \"${profile.name}\".")
            }
            return false
        }
        selectProfile(id)
        sendMarquee(profileId = id)
        return true
    }

    fun reloadProfiles() {
        val store = profileStore ?: return
        if (_profiles.value.busy) return
        _profiles.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val (entries, plan) = withContext(Dispatchers.IO) { store.list() to store.plan() }
                _profiles.update { it.copy(entries = entries, plan = plan, loaded = true, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update {
                    it.copy(error = "Không đọc được profile đã lưu. Hãy thử lại.", loaded = false)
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
                feedbackMessage = null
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
            _profiles.update { it.copy(error = e.message) }
            return
        }
        _profiles.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val (entries, plan) = withContext(Dispatchers.IO) { store.save(p); store.list() to store.plan() }
                _profiles.update { it.copy(entries = entries, plan = plan, selectedId = id) }
                _uiState.update { it.copy(feedbackMessage = "Đã lưu mẫu chữ \"${p.name}\". Chạm vào mẫu ở màn hình chính để chiếu lên LED.") }
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update { it.copy(error = e.message ?: "Không lưu được profile.") }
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
                _uiState.update { it.copy(liveProfileId = it.liveProfileId.takeUnless { value -> value == id }) }
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _profiles.update { it.copy(error = e.message ?: "Không xóa được profile.") }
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

    fun stopMarquee() {
        if (_uiState.value.isSending) return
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
                        liveProfileId = null,
                        feedbackMessage = "Đã dừng chiếu chữ (LED chuyển về Màu tĩnh)."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(feedbackMessage = "Không dừng được chạy chữ: ${e.message}")
                }
            } finally {
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    /**
     * @param profileId profile đang được chiếu (từ màn hình chính) — dùng để đánh dấu "Đang chiếu".
     * Gửi từ trình soạn (nội dung có thể khác bản đã lưu) thì để null.
     */
    fun sendMarquee(targetWidth: Int = 64, targetHeight: Int = 32, profileId: String? = null) {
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
                    feedbackMessage = "Chữ vượt khung ${targetWidth}×${targetHeight} ở cỡ ${layout.glyphLabel}. Rút ngắn nội dung, chọn cỡ Nhỏ hoặc chọn kiểu Chữ chạy."
                )
            }
            return
        }
        val profileName = profileId?.let { pid -> _profiles.value.entries.firstOrNull { it.id == pid }?.name }
        _uiState.update { it.copy(isSending = true, playingProfileId = profileId, feedbackMessage = null) }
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
                    if (event is TelemetryEvent.UploadError) error("LED báo lỗi: ${event.error}")
                    _uiState.update {
                        it.copy(
                            lastEventText = cleanText,
                            liveProfileId = profileId,
                            feedbackMessage = if (profileName != null) {
                                "Đang chiếu \"$profileName\" trên LED."
                            } else if (static) {
                                "LED đã xác nhận ${if (blink) "chữ nhấp nháy" else "chữ tĩnh"} · ${layout.glyphLabel} · ${layout.lines.size} dòng."
                            } else {
                                "Thiết bị đã xác nhận hiển thị chữ."
                            }
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update { it.copy(feedbackMessage = "Chưa nhận xác nhận từ LED. Kiểm tra kết nối.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(feedbackMessage = "Không gửi được: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isSending = false, playingProfileId = null) }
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