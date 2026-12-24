package com.carled.app.presentation.screens.control

import com.carled.app.core.common.userMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.domain.model.*
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.usecase.ble.BleUseCases
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class ControlViewModel(private val bleUseCases: BleUseCases) : ViewModel() {
    private val _uiState = MutableStateFlow(ControlUiState())
    val uiState = _uiState.asStateFlow()

    val connectionState: StateFlow<ConnectionState> = _uiState
        .map { it.connectionState }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.connectionState)
    val ledState: StateFlow<LedControlState> = _uiState
        .map { it.ledState }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.ledState)
    val feedbackMessage: StateFlow<String?> = _uiState
        .map { it.feedbackMessage }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.feedbackMessage)

    private val pending = LatestControls<String, suspend () -> Unit>()
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private var desiredEffectMode: LedMode? = null
    private var lastColorAppliedAtMs: Long = 0L

    init {
        // Settle repository updates after the send queue, preserving immediate local drag feedback.
        // This also reflects mode changes sent from the marquee/content screens.
        viewModelScope.launch {
            bleUseCases.getLedState().collectLatest { value ->
                delay(300)
                _uiState.update { current ->
                    val recentlyChangedColor = (System.currentTimeMillis() - lastColorAppliedAtMs) < 1200L
                    val activeEffect = desiredEffectMode
                    val resolvedMode = if (
                        recentlyChangedColor &&
                        activeEffect != null &&
                        activeEffect != LedMode.STATIC_COLOR &&
                        value.currentMode == LedMode.STATIC_COLOR
                    ) {
                        activeEffect
                    } else {
                        if (value.currentMode == LedMode.STATIC_COLOR) {
                            desiredEffectMode = null
                        } else if (value.currentMode in setOf(LedMode.BREATHING, LedMode.CHASE_FLOW)) {
                            desiredEffectMode = value.currentMode
                        }
                        value.currentMode
                    }
                    current.copy(ledState = value.copy(currentMode = resolvedMode))
                }
            }
        }
        viewModelScope.launch {
            bleUseCases.getConnectionState().collect { value ->
                if (value !is ConnectionState.Connected) {
                    pending.clear()
                    desiredEffectMode = null
                }
                _uiState.update { it.copy(connectionState = value) }
            }
        }
        viewModelScope.launch {
            bleUseCases.getTelemetryStatus().collect { value ->
                _uiState.update { it.copy(telemetryStatus = value) }
            }
        }
        viewModelScope.launch {
            bleUseCases.getTelemetryEvent().collect { value ->
                _uiState.update { it.copy(lastEvent = value) }
            }
        }
        viewModelScope.launch {
            for (ignored in signal) {
                while (true) {
                    val action = pending.poll() ?: break
                    execute(action)
                    delay(45)
                }
            }
        }
    }

    private suspend fun execute(action: suspend () -> Unit) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        try {
            action()
            _uiState.update { it.copy(feedbackMessage = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(feedbackMessage = "Không gửi được lệnh: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}") }
        }
    }

    private fun continuous(key: String, action: suspend () -> Unit) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        pending.offer(key, action)
        signal.trySend(Unit)
    }

    private fun command(action: suspend () -> Unit) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) {
            _uiState.update { it.copy(feedbackMessage = "Kết nối LED trước khi điều khiển.") }
            return
        }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(feedbackMessage = "Đã gửi yêu cầu tới thiết bị.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(feedbackMessage = "Không gửi được lệnh: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}") }
            }
        }
    }

    suspend fun renameDevice(name: String) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) {
            throw IllegalStateException("Thiết bị chưa được kết nối.")
        }
        bleUseCases.renameDevice(name)
    }

    fun togglePower() {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        val on = !_uiState.value.ledState.isPowerOn
        _uiState.update { it.copy(ledState = it.ledState.copy(isPowerOn = on)) }
        continuous("power") { bleUseCases.sendPowerCommand(on) }
    }

    fun setBrightness(brightness: Int) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        val level = brightness.coerceIn(0, 255)
        _uiState.update { it.copy(ledState = it.ledState.copy(brightness = level)) }
        continuous("brightness") { bleUseCases.sendBrightnessCommand(level) }
    }

    fun setMode(mode: LedMode) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        desiredEffectMode = if (mode == LedMode.STATIC_COLOR) null else mode
        _uiState.update { it.copy(ledState = it.ledState.copy(currentMode = mode)) }
        continuous("mode") { bleUseCases.sendModeCommand(mode, _uiState.value.ledState.speed) }
    }

    fun setColor(color: RgbColor, throttled: Boolean = true) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        lastColorAppliedAtMs = System.currentTimeMillis()
        val currentMode = _uiState.value.ledState.currentMode
        val effectToKeep = desiredEffectMode?.takeIf { it != LedMode.STATIC_COLOR }
            ?: currentMode.takeIf { it != LedMode.STATIC_COLOR && it != LedMode.RAINBOW_WAVE }
        if (effectToKeep != null) {
            desiredEffectMode = effectToKeep
        }
        val targetMode = effectToKeep ?: currentMode
        val speed = _uiState.value.ledState.speed

        _uiState.update {
            it.copy(
                ledState = it.ledState.copy(
                    currentColor = color,
                    currentMode = targetMode
                )
            )
        }
        continuous("color") {
            bleUseCases.sendColorCommand(color, throttled)
            if (effectToKeep != null) {
                bleUseCases.sendModeCommand(effectToKeep, speed)
            }
        }
    }

    fun setSpeed(speed: Int) {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        val level = speed.coerceIn(1, 100)
        _uiState.update { it.copy(ledState = it.ledState.copy(speed = level)) }
        continuous("mode") { bleUseCases.sendModeCommand(_uiState.value.ledState.currentMode, level) }
    }

    fun sendWifiConfig(ssid: String, pass: String) = command {
        bleUseCases.sendWifiConfig(ssid, pass)
    }
}