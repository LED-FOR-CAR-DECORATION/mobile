package com.carled.app.data.repository

import com.carled.app.core.common.ledError
import com.carled.app.core.common.userError
import android.util.Log
import com.carled.app.data.ble.BleProtocolHelper
import com.carled.app.data.ble.CarLedBleManager
import com.carled.app.data.ble.ConfirmedCanvasSender
import com.carled.app.data.ble.LiveFrameSender
import com.carled.app.data.ble.TouchPoint
import com.carled.app.domain.model.ble.BleDeviceModel
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.model.DeviceTelemetryStatus
import com.carled.app.domain.model.LedControlState
import com.carled.app.domain.model.LedMode
import com.carled.app.domain.model.RgbColor
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.repository.BleDeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import java.util.UUID

class BleDeviceRepositoryImpl(
    private val bleManager: CarLedBleManager,
    /** Composed from DeviceRepository::isMacOwned at the DI root (ServiceLocator)
     *  to avoid this repository depending on DeviceRepository's type directly. */
    private val isMacOwned: suspend (String) -> Boolean,
    private val onOwnedDeviceConnected: (String) -> Unit = {}
) : BleDeviceRepository {

    companion object {
        private const val TAG = "BleDeviceRepository"
        const val DEMO_DEVICE_ID = "-999"
        const val DEMO_DEVICE_ID_LONG = -999L
        const val DEMO_DEVICE_NAME = "Lumintra LED Demo"
        const val DEMO_MAC_ADDRESS = "DE:MO:00:00:00:01"

        fun isDemoMac(mac: String?): Boolean =
            mac.equals(DEMO_MAC_ADDRESS, ignoreCase = true)
    }

    // Owned internally now (not a passthrough) so a rejected connection can be
    // overridden with an Error state instead of surfacing bleManager's raw Connected.
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    override val scannedDevices: StateFlow<List<BleDeviceModel>> = bleManager.scannedDevices

    private val _telemetryStatus = MutableStateFlow(bleManager.telemetryStatus.value)
    override val telemetryStatus: StateFlow<DeviceTelemetryStatus> = _telemetryStatus.asStateFlow()

    private val _telemetryEvent = MutableSharedFlow<TelemetryEvent>(extraBufferCapacity = 32)
    override val telemetryEvent: SharedFlow<TelemetryEvent> = _telemetryEvent.asSharedFlow()

    private val _ledState = MutableStateFlow(LedControlState())
    override val ledState: StateFlow<LedControlState> = _ledState.asStateFlow()

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var demoConnected = false
    private var demoDeviceName = DEMO_DEVICE_NAME
    private val demoCustomSlots = mutableMapOf(
        "left" to false,
        "right" to false,
        "hazard" to false,
        "reverse" to false
    )

    // Set right after we force-disconnect an unowned device, so the Disconnected
    // event that bleManager emits a moment later doesn't clobber the Error message
    // we just surfaced. Cleared on the next Disconnected we see.
    private var suppressNextDisconnected = false

    private var activeEffectMode: LedMode? = null
    private var lastColorCommandAtMs: Long = 0L

    init {
        repositoryScope.launch {
            bleManager.telemetryEvent.collect { event ->
                if (!demoConnected) _telemetryEvent.tryEmit(event)
            }
        }
        repositoryScope.launch {
            bleManager.connectionState.collect { state ->
                if (demoConnected) {
                    if (state is ConnectionState.Connected) {
                        demoConnected = false
                    } else {
                        return@collect
                    }
                }
                when {
                    state is ConnectionState.Connected -> {
                        val owned = try {
                            isMacOwned(state.deviceAddress)
                        } catch (e: Exception) {
                            Log.w(TAG, "Không kiểm tra được quyền sở hữu thiết bị: ${e.message}")
                            false
                        }
                        if (owned) {
                            _connectionState.value = state
                            onOwnedDeviceConnected(state.deviceAddress)
                        } else {
                            Log.w(TAG, "Từ chối kết nối: MAC ${state.deviceAddress} không thuộc tài khoản hiện tại.")
                            suppressNextDisconnected = true
                            _connectionState.value = ConnectionState.Error(
                                userError(
                                    "LED này chưa có trong tài khoản của bạn. Hãy quét mã QR để thêm.",
                                    "Thiết bị BLE này không thuộc tài khoản của bạn. Vui lòng quét mã QR để thêm thiết bị trước."
                                )
                            )
                            bleManager.disconnect()
                        }
                    }
                    state is ConnectionState.Disconnected && suppressNextDisconnected -> {
                        suppressNextDisconnected = false
                        // Giữ nguyên thông báo lỗi vừa phát ra, không bị Disconnected ghi đè.
                    }
                    else -> {
                        if (state !is ConnectionState.Connected) {
                            activeEffectMode = null
                        }
                        _connectionState.value = state
                    }
                }
            }
        }
        repositoryScope.launch {
            bleManager.telemetryStatus.collect { status ->
                if (demoConnected) return@collect
                _telemetryStatus.value = status
                val reportedMode = LedMode.fromCode(status.mode)
                val recentlySentColor = (System.currentTimeMillis() - lastColorCommandAtMs) < 1500L
                val preservedEffect = activeEffectMode?.takeIf {
                    it == LedMode.BREATHING || it == LedMode.CHASE_FLOW
                }
                val resolvedMode = if (
                    recentlySentColor &&
                    preservedEffect != null &&
                    reportedMode == LedMode.STATIC_COLOR
                ) {
                    preservedEffect
                } else {
                    if (reportedMode == LedMode.STATIC_COLOR) {
                        activeEffectMode = null
                    } else if (reportedMode == LedMode.BREATHING || reportedMode == LedMode.CHASE_FLOW) {
                        activeEffectMode = reportedMode
                    }
                    reportedMode
                }

                _ledState.update { current ->
                    current.copy(
                        isPowerOn = status.power,
                        brightness = status.brightness,
                        currentMode = resolvedMode,
                        speed = status.speed,
                        currentColor = RgbColor(status.r, status.g, status.b),
                        freeHeap = status.freeHeap
                    )
                }
            }
        }
    }

    override suspend fun renameDevice(name: String) {
        if (demoConnected) {
            demoDeviceName = name.trim().ifBlank { DEMO_DEVICE_NAME }
            _connectionState.value = ConnectionState.Connected(demoDeviceName, DEMO_MAC_ADDRESS)
            return
        }
        bleManager.renameDevice(name)
    }

    override fun startScan() { bleManager.startScan() }
    override fun stopScan() { bleManager.stopScan() }
    override fun connect(macAddress: String) {
        if (isDemoMac(macAddress)) {
            demoConnected = true
            val currentLed = _ledState.value.let {
                it.copy(
                    isPowerOn = true,
                    brightness = if (it.brightness == 0) 200 else it.brightness
                )
            }
            _ledState.value = currentLed
            _telemetryStatus.value = DeviceTelemetryStatus(
                power = currentLed.isPowerOn,
                brightness = currentLed.brightness,
                mode = currentLed.currentMode.code,
                speed = currentLed.speed,
                r = currentLed.currentColor.red,
                g = currentLed.currentColor.green,
                b = currentLed.currentColor.blue,
                panelWidth = 64,
                panelHeight = 32,
                liveFrame = true
            )
            _connectionState.value = ConnectionState.Connected(demoDeviceName, DEMO_MAC_ADDRESS)
            return
        }
        demoConnected = false
        bleManager.connect(macAddress)
    }
    override fun disconnect() {
        if (demoConnected) {
            demoConnected = false
            activeEffectMode = null
            _connectionState.value = ConnectionState.Disconnected
            return
        }
        bleManager.disconnect()
    }

    override suspend fun setPower(on: Boolean) {
        if (!demoConnected) {
            bleManager.sendCommand(BleProtocolHelper.buildPowerFrame(on), throttled = false)
        }
        _ledState.update { it.copy(isPowerOn = on) }
    }

    override suspend fun setBrightness(level: Int) {
        if (!demoConnected) {
            bleManager.sendCommand(BleProtocolHelper.buildBrightnessFrame(level), throttled = false)
        }
        _ledState.update { it.copy(brightness = level) }
    }

    override suspend fun setMode(mode: LedMode, speed: Int) {
        activeEffectMode = if (mode == LedMode.STATIC_COLOR) null else mode
        if (!demoConnected) {
            bleManager.sendCommand(BleProtocolHelper.buildModeFrame(mode.code), throttled = false)
            bleManager.sendCommand(BleProtocolHelper.buildSpeedFrame(speed), throttled = false)
        }
        _ledState.update { it.copy(currentMode = mode, speed = speed) }
    }

    override suspend fun setColor(color: RgbColor, throttled: Boolean) {
        lastColorCommandAtMs = System.currentTimeMillis()
        val currentMode = _ledState.value.currentMode
        val effectToPreserve = activeEffectMode?.takeIf {
            it == LedMode.BREATHING || it == LedMode.CHASE_FLOW
        } ?: currentMode.takeIf {
            it == LedMode.BREATHING || it == LedMode.CHASE_FLOW
        }

        if (!demoConnected) {
            bleManager.sendCommand(
                BleProtocolHelper.buildRgbColorFrame(color.red, color.green, color.blue),
                throttled = throttled
            )
        }

        if (effectToPreserve != null) {
            activeEffectMode = effectToPreserve
            if (!demoConnected) {
                bleManager.sendCommand(BleProtocolHelper.buildModeFrame(effectToPreserve.code), throttled = false)
                bleManager.sendCommand(BleProtocolHelper.buildSpeedFrame(_ledState.value.speed), throttled = false)
            }
        }

        _ledState.update {
            it.copy(
                currentColor = color,
                currentMode = effectToPreserve ?: currentMode
            )
        }
    }

    override suspend fun sendMarquee(
        text: String,
        r: Int, g: Int, b: Int,
        speed: Int,
        size: Int,
        rainbow: Boolean,
        scrollMode: String
    ) {
        if (demoConnected) {
            _ledState.update { it.copy(currentMode = LedMode.MARQUEE_TEXT) }
            delay(120)
            _telemetryEvent.tryEmit(TelemetryEvent.MarqueeActive(text))
            return
        }
        bleManager.sendJson(BleProtocolHelper.buildMarqueeJson(text, r, g, b, speed, size, -1, rainbow, scrollMode))
        _ledState.update { it.copy(currentMode = LedMode.MARQUEE_TEXT) }
    }

    override suspend fun sendWifiConfig(ssid: String, password: String) {
        if (demoConnected) {
            _telemetryEvent.tryEmit(TelemetryEvent.WifiConnecting(ssid))
            delay(200)
            _telemetryEvent.tryEmit(TelemetryEvent.WifiConnected("192.168.1.99"))
            return
        }
        bleManager.sendJson(BleProtocolHelper.buildWifiConfigJson(ssid, password))
    }

    override suspend fun clearCanvas() {
        if (demoConnected) {
            _telemetryEvent.tryEmit(TelemetryEvent.CanvasCleared)
            return
        }
        bleManager.sendCommand(BleProtocolHelper.buildCanvasClearFrame(), throttled = false)
    }

    override suspend fun reloadProjection() {
        if (demoConnected) {
            _telemetryEvent.tryEmit(TelemetryEvent.ProjectionReloaded(LedMode.CUSTOM_PRESET.code))
            return
        }
        bleManager.sendJson(BleProtocolHelper.buildReloadProjectionJson())
    }

    override suspend fun uploadProjection(rgb565Data: ByteArray, width: Int, height: Int) =
        uploadAnimation(rgb565Data, frameCount = 1, frameDelayMs = 200, width = width, height = height)

    override suspend fun uploadAnimation(
        rgb565Data: ByteArray,
        frameCount: Int,
        frameDelayMs: Int,
        width: Int,
        height: Int
    ) {
        require(width > 0 && height > 0)
        require(frameCount in 1..255 && frameDelayMs in 1..65535)
        require(rgb565Data.size == width * height * 2 * frameCount) { "Invalid projection frame length" }

        if (demoConnected) {
            _telemetryEvent.tryEmit(TelemetryEvent.UploadStarted(rgb565Data.size))
            delay(180)
            _ledState.update { it.copy(currentMode = LedMode.CUSTOM_PRESET) }
            _telemetryEvent.tryEmit(TelemetryEvent.UploadComplete("ok", LedMode.CUSTOM_PRESET.code))
            return
        }

        bleManager.sendCommand(
            BleProtocolHelper.buildProjectionStartFrame(
                frameCount = frameCount, width = width, height = height, frameDelayMs = frameDelayMs
            ),
            throttled = false
        )
        delay(200)

        val chunkSize = 128
        var chunkIndex = 0
        var offset = 0
        while (offset < rgb565Data.size) {
            val end = minOf(offset + chunkSize, rgb565Data.size)
            val chunk = rgb565Data.copyOfRange(offset, end)
            bleManager.sendCommand(BleProtocolHelper.buildProjectionChunkFrame(chunkIndex, chunk), throttled = false)
            delay(25)
            offset = end
            chunkIndex++
        }

        delay(100)
        bleManager.sendCommand(BleProtocolHelper.buildProjectionFinishFrame(activateNow = true), throttled = false)
    }

    override suspend fun sendSinglePixel(x: Int, y: Int, r: Int, g: Int, b: Int) {
        if (demoConnected) return
        bleManager.sendCommand(BleProtocolHelper.buildDrawPixelFrame(x, y, r, g, b), throttled = false)
    }

    // One lock for both LIVE senders so a batch and a frame never interleave on the wire.
    private val liveWireLock = Mutex()

    private val liveSender = ConfirmedCanvasSender(
        events = telemetryEvent,
        write = { frame -> bleManager.sendCommand(frame, throttled = false) },
        mutex = liveWireLock
    )

    private val liveFrameSender = LiveFrameSender(
        events = telemetryEvent,
        write = { frame -> bleManager.sendCommand(frame, throttled = false) },
        chunkSize = { BleProtocolHelper.liveFrameChunkSize(bleManager.negotiatedMtu) },
        mutex = liveWireLock
    )

    override suspend fun sendBatchDraw(points: List<TouchPoint>) {
        if (demoConnected) return
        liveSender.send(points)
    }

    override fun supportsLiveFrame(): Boolean =
        demoConnected || (telemetryStatus.value.liveFrame &&
                BleProtocolHelper.liveFrameChunkSize(bleManager.negotiatedMtu) >= BleProtocolHelper.LIVE_FRAME_MIN_CHUNK)

    override suspend fun sendLiveFrame(rgb565: ByteArray) {
        if (demoConnected) return
        liveFrameSender.send(rgb565)
    }

    override suspend fun uploadVehicleSlotAnimation(
        slotId: Int,
        rgb565Data: ByteArray,
        frameCount: Int,
        frameDelayMs: Int,
        width: Int,
        height: Int
    ) {
        require(slotId in 1..4) { "Invalid CAN slot id: $slotId" }
        require(width == 64 && height == 32) { "CAN slot requires 64×32 panel size" }
        require(frameCount in 1..4) { "CAN slot supports at most 4 frames" }
        require(frameDelayMs in 1..65535)
        require(rgb565Data.size == width * height * 2 * frameCount) { "Invalid CAN slot frame length" }

        if (demoConnected) {
            val key = when (slotId) {
                1 -> "left"
                2 -> "right"
                3 -> "hazard"
                else -> "reverse"
            }
            delay(150)
            demoCustomSlots[key] = true
            _telemetryEvent.tryEmit(TelemetryEvent.UploadComplete("ok", _ledState.value.currentMode.code))
            return
        }

        bleManager.sendCommand(
            BleProtocolHelper.buildProjectionStartFrame(
                frameCount = frameCount, width = width, height = height, frameDelayMs = frameDelayMs
            ),
            throttled = false
        )
        delay(200)

        val chunkSize = 128
        var chunkIndex = 0
        var offset = 0
        while (offset < rgb565Data.size) {
            val end = minOf(offset + chunkSize, rgb565Data.size)
            val chunk = rgb565Data.copyOfRange(offset, end)
            bleManager.sendCommand(BleProtocolHelper.buildProjectionChunkFrame(chunkIndex, chunk), throttled = false)
            delay(25)
            offset = end
            chunkIndex++
        }

        delay(100)
        // activateNow = false so we don't disturb whatever normal pattern is currently showing on LED.
        bleManager.sendCommand(
            BleProtocolHelper.buildProjectionFinishFrame(activateNow = false, targetSlot = slotId),
            throttled = false
        )
    }

    override suspend fun fetchVehicleSlotCatalog(): Map<String, Boolean> {
        if (demoConnected) return demoCustomSlots.toMap()
        return coroutineScope {
            val requestId = UUID.randomUUID().toString()
            val reply = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) {
                    telemetryEvent.first {
                        it is TelemetryEvent.SlotCatalog && (it.requestId == requestId || it.requestId.isBlank())
                    } as TelemetryEvent.SlotCatalog
                }
            }
            try {
                bleManager.sendJson(BleProtocolHelper.buildSlotCatalogJson(requestId))
                val res = reply.await()
                check(res.error.isBlank()) { ledError(res.error, technical = res.error) }
                res.customSlots
            } finally {
                reply.cancel()
            }
        }
    }

    override suspend fun clearVehicleSlot(slotWireName: String): Map<String, Boolean> {
        if (demoConnected) {
            if (slotWireName.equals("all", ignoreCase = true)) {
                demoCustomSlots.keys.forEach { demoCustomSlots[it] = false }
            } else {
                demoCustomSlots[slotWireName.lowercase()] = false
            }
            return demoCustomSlots.toMap()
        }
        return coroutineScope {
            val requestId = UUID.randomUUID().toString()
            val reply = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5_000L) {
                    telemetryEvent.first {
                        it is TelemetryEvent.SlotCleared && (it.requestId == requestId || it.requestId.isBlank())
                    } as TelemetryEvent.SlotCleared
                }
            }
            try {
                bleManager.sendJson(BleProtocolHelper.buildSlotClearJson(slotWireName, requestId))
                val res = reply.await()
                check(res.error.isBlank()) { ledError(res.error, technical = res.error) }
                res.customSlots
            } finally {
                reply.cancel()
            }
        }
    }
}