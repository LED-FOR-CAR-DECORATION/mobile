package com.carled.app.data.firmware

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.presentation.screens.control.FirmwareAutoCheckCoordinator
import com.carled.app.presentation.screens.control.FirmwareAutoCheckUiState
import com.carled.app.presentation.screens.control.SharedPrefsFirmwareDismissalStore
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Periodic, app-closed-safe firmware check. Runs the same evaluation logic the
 * in-app FirmwareAutoCheckViewModel uses while the app is open, but with
 * connectedMac = null (BLE is never connected in the background — there is no
 * foreground BLE session to read a live version from, so this is equivalent to
 * the "device not currently connected" path the coordinator already handles),
 * and posts a system notification instead of updating in-memory UI state.
 */
class FirmwareCheckWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val firmwareRepository = ServiceLocator.firmwareRepository
        val firmwareBleClient = ServiceLocator.firmwareBleClient
        val deviceRepository = ServiceLocator.deviceRepository

        val accountId = runCatching { firmwareRepository.accountId() }.getOrNull()
            ?: return Result.success() // not logged in — nothing to check, not an error

        val devices = when (val res = deviceRepository.getOwnedDevices()) {
            is Resource.Success -> res.data
            // Offline / server error: skip this cycle rather than burning battery on
            // retry backoff for what's likely to be the same transient failure next run too.
            is Resource.Error -> return Result.success()
            Resource.Loading -> return Result.success()
        }
        if (devices.isEmpty()) return Result.success()

        val notificationStore = SharedPrefsFirmwareNotificationStore(applicationContext)
        val coordinator = FirmwareAutoCheckCoordinator(
            checkDevice = { deviceId, version, acc -> firmwareRepository.check(deviceId, version, acc) },
            readBleVersion = { mac ->
                if (!firmwareBleClient.isConnected(mac)) {
                    null
                } else {
                    withTimeoutOrNull(4_000L) {
                        runCatching { firmwareBleClient.readInfo(mac).version }.getOrNull()
                    }
                }
            },
            dismissalStore = SharedPrefsFirmwareDismissalStore(applicationContext)
        )

        return try {
            val result = coordinator.evaluate(
                accountId = accountId,
                devices = devices,
                connectedMac = null,
                previous = FirmwareAutoCheckUiState()
            )
            for (notice in result.availableByDeviceId.values) {
                val alreadyNotifiedThisVersion =
                    notificationStore.getNotifiedVersion(accountId, notice.deviceIdLong) == notice.targetVersion
                if (!alreadyNotifiedThisVersion) {
                    FirmwareUpdateNotifier.notify(applicationContext, notice)
                    notificationStore.setNotifiedVersion(accountId, notice.deviceIdLong, notice.targetVersion)
                }
            }
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        } catch (_: Exception) {
            Result.failure()
        }
    }
}