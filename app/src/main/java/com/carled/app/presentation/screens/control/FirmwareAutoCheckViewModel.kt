package com.carled.app.presentation.screens.control

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.data.ble.FirmwareBleClient
import com.carled.app.data.remote.dto.FirmwareCheck
import com.carled.app.data.repository.BleDeviceRepositoryImpl
import com.carled.app.data.repository.FirmwareRepository
import com.carled.app.domain.model.OwnedDevice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class FirmwareUpdateNotice(
    val deviceId: String,
    val deviceIdLong: Long,
    val deviceName: String,
    val macAddress: String,
    val currentVersion: String?,
    val targetVersion: String,
    val targetFirmwareId: Long,
    val changelog: String?,
    val isRollback: Boolean
)

data class FirmwareAutoCheckUiState(
    /** Map deviceId (String) -> available update notice for badges on device cards & sections. */
    val availableByDeviceId: Map<String, FirmwareUpdateNotice> = emptyMap(),
    /** Active modal prompt (null if no undismissed update is available). */
    val modalNotice: FirmwareUpdateNotice? = null,
    val isChecking: Boolean = false
) {
    val hasAnyUpdate: Boolean get() = availableByDeviceId.isNotEmpty()
    val updateCount: Int get() = availableByDeviceId.size
}

interface FirmwareDismissalStore {
    fun getDismissedVersion(accountId: String, deviceId: Long): String?
    fun setDismissedVersion(accountId: String, deviceId: Long, version: String)
    fun clearDismissedVersion(accountId: String, deviceId: Long)
}

class SharedPrefsFirmwareDismissalStore(
    private val prefs: SharedPreferences
) : FirmwareDismissalStore {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private fun key(accountId: String, deviceId: Long) = "dismissed_version:$accountId:$deviceId"

    override fun getDismissedVersion(accountId: String, deviceId: Long): String? =
        prefs.getString(key(accountId, deviceId), null)?.takeIf { it.isNotBlank() }

    override fun setDismissedVersion(accountId: String, deviceId: Long, version: String) {
        prefs.edit().putString(key(accountId, deviceId), version).apply()
    }

    override fun clearDismissedVersion(accountId: String, deviceId: Long) {
        prefs.edit().remove(key(accountId, deviceId)).apply()
    }

    companion object {
        private const val PREFS_NAME = "firmware_update_notices"
    }
}

internal class FirmwareAutoCheckCoordinator(
    private val checkDevice: suspend (deviceId: Long, version: String?, accountId: String) -> FirmwareCheck,
    private val readBleVersion: suspend (mac: String) -> String?,
    private val dismissalStore: FirmwareDismissalStore
) {
    suspend fun evaluate(
        accountId: String,
        devices: List<OwnedDevice>,
        connectedMac: String?,
        previous: FirmwareAutoCheckUiState
    ): FirmwareAutoCheckUiState {
        val realDevices = devices.filter { device ->
            val idLong = device.id.toLongOrNull()
            idLong != null && idLong > 0L && !BleDeviceRepositoryImpl.isDemoMac(device.macAddress)
        }
        if (realDevices.isEmpty()) {
            return FirmwareAutoCheckUiState(isChecking = false)
        }

        val updatedMap = linkedMapOf<String, FirmwareUpdateNotice>()
        for (device in realDevices) {
            val idLong = device.id.toLongOrNull() ?: continue
            val isConnected = connectedMac != null && device.macAddress.equals(connectedMac, ignoreCase = true)
            val bleVersion = if (isConnected) {
                runCatching { readBleVersion(device.macAddress) }.getOrNull()
            } else {
                null
            }

            val result = runCatching { checkDevice(idLong, bleVersion, accountId) }.getOrNull()
            if (result == null) {
                // Keep previously discovered notice on transient network error so badge doesn't flicker away.
                previous.availableByDeviceId[device.id]?.let { updatedMap[device.id] = it }
                continue
            }

            val target = result.targetFirmware
            if (result.updateAvailable && target != null) {
                updatedMap[device.id] = FirmwareUpdateNotice(
                    deviceId = device.id,
                    deviceIdLong = idLong,
                    deviceName = device.deviceName.ifBlank { "LED #${device.id}" },
                    macAddress = device.macAddress,
                    currentVersion = result.currentVersion ?: bleVersion,
                    targetVersion = target.version,
                    targetFirmwareId = target.firmwareId,
                    changelog = target.changelog?.takeIf { it.isNotBlank() },
                    isRollback = result.isRollback
                )
            } else {
                // Device is now up-to-date — clear any old dismissed marker so future updates prompt cleanly.
                dismissalStore.clearDismissedVersion(accountId, idLong)
            }
        }

        val nextModal = pickModalNotice(accountId, updatedMap.values, connectedMac)
        return FirmwareAutoCheckUiState(
            availableByDeviceId = updatedMap,
            modalNotice = nextModal,
            isChecking = false
        )
    }

    fun dismissForLater(
        accountId: String,
        state: FirmwareAutoCheckUiState,
        notice: FirmwareUpdateNotice,
        connectedMac: String?
    ): FirmwareAutoCheckUiState {
        dismissalStore.setDismissedVersion(accountId, notice.deviceIdLong, notice.targetVersion)
        val nextModal = pickModalNotice(accountId, state.availableByDeviceId.values, connectedMac)
        return state.copy(modalNotice = nextModal)
    }

    private fun pickModalNotice(
        accountId: String,
        notices: Collection<FirmwareUpdateNotice>,
        connectedMac: String?
    ): FirmwareUpdateNotice? {
        val undismissed = notices.filter { notice ->
            dismissalStore.getDismissedVersion(accountId, notice.deviceIdLong) != notice.targetVersion
        }
        if (undismissed.isEmpty()) return null
        if (connectedMac != null) {
            undismissed.firstOrNull { it.macAddress.equals(connectedMac, ignoreCase = true) }?.let { return it }
        }
        return undismissed.first()
    }
}

class FirmwareAutoCheckViewModel(
    private val firmwareRepository: FirmwareRepository,
    private val firmwareBleClient: FirmwareBleClient,
    private val dismissalStore: FirmwareDismissalStore
) : ViewModel() {

    private val coordinator = FirmwareAutoCheckCoordinator(
        checkDevice = { deviceId, version, accountId ->
            firmwareRepository.check(deviceId, version, accountId)
        },
        readBleVersion = { mac ->
            if (!firmwareBleClient.isConnected(mac)) {
                null
            } else {
                withTimeoutOrNull(4_000L) {
                    runCatching { firmwareBleClient.readInfo(mac).version }.getOrNull()
                }
            }
        },
        dismissalStore = dismissalStore
    )

    private val _uiState = MutableStateFlow(FirmwareAutoCheckUiState())
    val uiState: StateFlow<FirmwareAutoCheckUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var lastConnectedMac: String? = null

    fun checkDevices(
        devices: List<OwnedDevice>,
        connectedMac: String?,
        delayMs: Long = 0L
    ) {
        lastConnectedMac = connectedMac
        val accountId = runCatching { firmwareRepository.accountId() }.getOrNull()
        if (accountId == null) {
            checkJob?.cancel()
            _uiState.value = FirmwareAutoCheckUiState()
            return
        }

        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            _uiState.update { it.copy(isChecking = true) }
            try {
                val updated = withContext(Dispatchers.IO) {
                    coordinator.evaluate(
                        accountId = accountId,
                        devices = devices,
                        connectedMac = connectedMac,
                        previous = _uiState.value
                    )
                }
                _uiState.value = updated
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isChecking = false) }
            }
        }
    }

    /** User clicked "Để sau": save dismissedVersion in SharedPreferences so same version won't re-prompt. */
    fun dismissForLater(notice: FirmwareUpdateNotice) {
        val accountId = runCatching { firmwareRepository.accountId() }.getOrNull() ?: return
        _uiState.update { current ->
            coordinator.dismissForLater(accountId, current, notice, lastConnectedMac)
        }
    }

    /** User clicked "Cập nhật ngay": hide modal in-memory while navigating to DeviceInfoScreen. */
    fun acknowledgeForNavigation() {
        _uiState.update { it.copy(modalNotice = null) }
    }
}
