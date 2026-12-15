package com.carled.app.presentation.screens.control

import com.carled.app.data.remote.dto.FirmwareCheck
import com.carled.app.data.remote.dto.FirmwareTarget
import com.carled.app.data.repository.BleDeviceRepositoryImpl
import com.carled.app.domain.model.OwnedDevice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareAutoCheckTest {

    private class InMemoryDismissalStore : FirmwareDismissalStore {
        private val map = mutableMapOf<String, String>()
        override fun getDismissedVersion(accountId: String, deviceId: Long): String? = map["$accountId:$deviceId"]
        override fun setDismissedVersion(accountId: String, deviceId: Long, version: String) {
            map["$accountId:$deviceId"] = version
        }
        override fun clearDismissedVersion(accountId: String, deviceId: Long) {
            map.remove("$accountId:$deviceId")
        }
    }

    private fun ownedDevice(id: String, name: String, mac: String) = OwnedDevice(
        id = id,
        deviceName = name,
        macAddress = mac,
        serialNumber = "SN-$id",
        firmwareVersion = "1.0.0",
        lastUpdated = "2026-01-01"
    )

    private fun checkResult(
        deviceId: Long,
        currentVersion: String?,
        targetVersion: String?,
        updateAvailable: Boolean = targetVersion != null,
        isRollback: Boolean = false
    ) = FirmwareCheck(
        deviceId = deviceId,
        currentVersion = currentVersion,
        currentVersionStatus = if (updateAvailable) "SUPERSEDED" else "ACTIVE",
        updateAvailable = updateAvailable,
        isRollback = isRollback,
        targetFirmware = targetVersion?.let {
            FirmwareTarget(
                firmwareId = 100L + deviceId,
                version = it,
                changelog = "Cải thiện độ sáng LED",
                fileSizeBytes = 123456L,
                sha256 = "0".repeat(64)
            )
        }
    )

    @Test
    fun skipsDemoDeviceAndReadsBleVersionOnlyForConnectedDevice() = runBlocking {
        val dismissalStore = InMemoryDismissalStore()
        val queried = mutableListOf<Pair<Long, String?>>()

        val coordinator = FirmwareAutoCheckCoordinator(
            checkDevice = { id, version, _ ->
                queried += id to version
                checkResult(id, version ?: "1.0.0", "1.3.0")
            },
            readBleVersion = { mac ->
                if (mac == "AA:BB:CC:DD:EE:02") "1.1.0" else null
            },
            dismissalStore = dismissalStore
        )

        val devices = listOf(
            ownedDevice(BleDeviceRepositoryImpl.DEMO_DEVICE_ID, "Demo", BleDeviceRepositoryImpl.DEMO_MAC_ADDRESS),
            ownedDevice("10", "LED Trước", "AA:BB:CC:DD:EE:01"),
            ownedDevice("20", "LED Sau", "AA:BB:CC:DD:EE:02")
        )

        val state = coordinator.evaluate(
            accountId = "user-1",
            devices = devices,
            connectedMac = "AA:BB:CC:DD:EE:02",
            previous = FirmwareAutoCheckUiState()
        )

        assertEquals(listOf(10L to null, 20L to "1.1.0"), queried)
        assertTrue(state.hasAnyUpdate)
        assertEquals(2, state.updateCount)
        // Connected device takes priority in the modal
        assertEquals("20", state.modalNotice?.deviceId)
        assertEquals("1.3.0", state.modalNotice?.targetVersion)
    }

    @Test
    fun dismissForLaterSuppressesSameVersionModalButKeepsBadgeAndRepromptsOnNewerVersion() = runBlocking {
        val dismissalStore = InMemoryDismissalStore()
        var serverVersion = "1.3.0"

        val coordinator = FirmwareAutoCheckCoordinator(
            checkDevice = { id, version, _ ->
                checkResult(id, version ?: "1.0.0", serverVersion)
            },
            readBleVersion = { null },
            dismissalStore = dismissalStore
        )

        val devices = listOf(ownedDevice("10", "LED Xe", "AA:BB:CC:DD:EE:01"))
        val initial = coordinator.evaluate("user-1", devices, null, FirmwareAutoCheckUiState())
        val notice = initial.modalNotice
        assertNotNull(notice)

        // User taps "Để sau"
        val afterDismiss = coordinator.dismissForLater("user-1", initial, notice!!, null)
        assertNull(afterDismiss.modalNotice)
        assertTrue(afterDismiss.hasAnyUpdate) // Red dot badge remains visible!

        // Re-check on ON_RESUME with same version 1.3.0 -> modal stays suppressed
        val recheckSame = coordinator.evaluate("user-1", devices, null, afterDismiss)
        assertNull(recheckSame.modalNotice)
        assertTrue(recheckSame.hasAnyUpdate)

        // Admin publishes newer version 1.4.0 -> modal shows again!
        serverVersion = "1.4.0"
        val recheckNewer = coordinator.evaluate("user-1", devices, null, recheckSame)
        assertNotNull(recheckNewer.modalNotice)
        assertEquals("1.4.0", recheckNewer.modalNotice?.targetVersion)
    }

    @Test
    fun clearsBadgeAndDismissalOnceDeviceIsUpdated() = runBlocking {
        val dismissalStore = InMemoryDismissalStore()
        var updateAvailable = true

        val coordinator = FirmwareAutoCheckCoordinator(
            checkDevice = { id, _, _ ->
                checkResult(id, "1.3.0", if (updateAvailable) "1.3.0" else null, updateAvailable = updateAvailable)
            },
            readBleVersion = { null },
            dismissalStore = dismissalStore
        )

        val devices = listOf(ownedDevice("10", "LED Xe", "AA:BB:CC:DD:EE:01"))
        val initial = coordinator.evaluate("user-1", devices, null, FirmwareAutoCheckUiState())
        val dismissed = coordinator.dismissForLater("user-1", initial, initial.modalNotice!!, null)
        assertEquals("1.3.0", dismissalStore.getDismissedVersion("user-1", 10L))

        updateAvailable = false
        val afterUpdate = coordinator.evaluate("user-1", devices, null, dismissed)
        assertFalse(afterUpdate.hasAnyUpdate)
        assertNull(afterUpdate.modalNotice)
        assertNull(dismissalStore.getDismissedVersion("user-1", 10L))
    }
}
