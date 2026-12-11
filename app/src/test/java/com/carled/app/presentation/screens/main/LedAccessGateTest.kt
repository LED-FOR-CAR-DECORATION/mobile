package com.carled.app.presentation.screens.main

import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.repository.BleDeviceRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LedAccessGateTest {

    // ───────── Firmware version rule ─────────

    @Test fun firmwareFromOnePointOnePointZeroIsAllowed() {
        assertTrue(FirmwareVersion.atLeast("1.1.0", "1.1.0"))
        assertTrue(FirmwareVersion.atLeast("1.2", "1.1.0"))
        assertTrue(FirmwareVersion.atLeast("v1.10.0-beta", "1.1.0"))
        assertTrue(FirmwareVersion.atLeast("2.0.0", "1.1.0"))
        assertFalse(FirmwareVersion.atLeast("1.0.9", "1.1.0"))
        assertFalse(FirmwareVersion.atLeast("1.0.0", "1.1.0"))
        assertFalse(FirmwareVersion.atLeast("", "1.1.0"))
        assertFalse(FirmwareVersion.atLeast("unknown", "1.1.0"))
    }

    // ───────── Gate with a fake LED ─────────

    private class FakeLed {
        val connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        val connects = mutableListOf<String>()
        /** What happens when the app connects: null = LED never answers. */
        var onConnect: ((String) -> ConnectionState)? = { ConnectionState.Connected("LED", it) }

        val useCases: BleUseCases = run {
            val repository = Proxy.newProxyInstance(
                BleDeviceRepository::class.java.classLoader, arrayOf(BleDeviceRepository::class.java)
            ) { _, method, args ->
                when (method.name) {
                    "getConnectionState" -> connection
                    "connect" -> {
                        val mac = args!![0] as String
                        connects += mac
                        onConnect?.let { connection.value = it(mac) }
                        Unit
                    }
                    "disconnect" -> { connection.value = ConnectionState.Disconnected; Unit }
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as BleDeviceRepository
            BleUseCases::class.java.constructors.single().let { ctor ->
                ctor.newInstance(*ctor.parameterTypes.map {
                    it.getConstructor(BleDeviceRepository::class.java).newInstance(repository)
                }.toTypedArray()) as BleUseCases
            }
        }
    }

    private val scope = TestScope(UnconfinedTestDispatcher())
    private val led = FakeLed()
    private var firmware: suspend (String) -> String = { "1.1.0" }
    private var firmwareReads = 0
    private val gate = LedAccessGate(scope, led.useCases, readFirmware = { firmwareReads++; firmware(it) })
    private var opened = 0

    @Test fun connectedLedOpensProjectionStraightAway() {
        led.connection.value = ConnectionState.Connected("LED", "AA:BB")
        gate.request(LedFeature.PROJECT) { opened++ }
        assertEquals(1, opened)
        assertEquals(LedGateState.Hidden, gate.state.value)
        assertEquals(0, firmwareReads) // projection has no firmware requirement
    }

    @Test fun notConnectedShowsDevicesThenOpensRightAfterConnecting() {
        gate.request(LedFeature.PROJECT) { opened++ }
        assertTrue(gate.state.value is LedGateState.Picking)
        assertEquals(0, opened)

        gate.connect("AA:BB")
        assertEquals(listOf("AA:BB"), led.connects)
        assertEquals(1, opened)
        assertEquals(LedGateState.Hidden, gate.state.value)
    }

    @Test fun canOnOldFirmwareIsBlockedWithTheVersion() {
        led.connection.value = ConnectionState.Connected("LED", "AA:BB")
        firmware = { "1.0.0" }
        gate.request(LedFeature.CAN) { opened++ }
        assertEquals(0, opened)
        assertEquals(LedGateState.FirmwareTooOld(LedFeature.CAN, "1.0.0"), gate.state.value)
    }

    @Test fun canOnNewFirmwareOpensAndVersionIsRemembered() {
        gate.request(LedFeature.CAN) { opened++ }
        gate.connect("AA:BB")
        assertEquals(1, opened)

        gate.request(LedFeature.CAN) { opened++ }
        assertEquals(2, opened)
        assertEquals(1, firmwareReads)
    }

    @Test fun ledThatNeverAnswersTheVersionQuestionCountsAsTooOld() {
        led.connection.value = ConnectionState.Connected("LED", "AA:BB")
        firmware = { kotlinx.coroutines.withTimeout(8_000) { CompletableDeferred<String>().await() } }
        gate.request(LedFeature.CAN) { opened++ }
        assertTrue(gate.state.value is LedGateState.CheckingFirmware)

        scope.advanceTimeBy(8_001); scope.runCurrent()
        assertEquals(LedGateState.FirmwareTooOld(LedFeature.CAN, null), gate.state.value)
        assertEquals(0, opened)
    }

    @Test fun bluetoothErrorWhileReadingFirmwareIsShown() {
        led.connection.value = ConnectionState.Connected("LED", "AA:BB")
        firmware = { error("Kết nối Bluetooth đã thay đổi.") }
        gate.request(LedFeature.CAN) { opened++ }
        assertEquals(LedGateState.Failed(LedFeature.CAN, "Kết nối Bluetooth đã thay đổi."), gate.state.value)
    }

    @Test fun connectionRefusedKeepsTheListOpenWithTheReason() {
        led.onConnect = { ConnectionState.Error("GATT 133") }
        gate.request(LedFeature.PROJECT) { opened++ }
        gate.connect("AA:BB")

        val state = gate.state.value as LedGateState.Picking
        assertEquals(null, state.connectingMac)
        assertTrue(state.error!!.contains("GATT 133"))
        assertEquals(0, opened)
    }

    @Test fun ledOutOfRangeTimesOutAndCanBeRetried() {
        led.onConnect = null
        gate.request(LedFeature.PROJECT) { opened++ }
        gate.connect("AA:BB")
        assertEquals("AA:BB", (gate.state.value as LedGateState.Picking).connectingMac)

        scope.advanceTimeBy(20_001); scope.runCurrent()
        val state = gate.state.value as LedGateState.Picking
        assertTrue(state.error!!.startsWith("Không tìm thấy LED"))
        assertEquals(ConnectionState.Disconnected, led.connection.value)
    }

    @Test fun dismissingNeverRunsTheFeature() {
        gate.request(LedFeature.PROJECT) { opened++ }
        gate.dismiss()
        led.connection.value = ConnectionState.Connected("LED", "AA:BB")
        assertEquals(0, opened)
        assertEquals(LedGateState.Hidden, gate.state.value)
    }

    // ───────── Commission artwork in the web library ─────────

    @Test fun commissionArtworkGetsItsOwnIdAndStillFrameDefaults() {
        // Gson leaves missing primitives at 0 for commission rows.
        val raw = CustomerOwnedCharacterResponse(0, "Logo xe", "https://cdn/a.png", 0, 0,
            sourceType = "COMMISSION", commissionId = 31, submissionId = 77)
        val item = raw.normalized()
        assertTrue(item.isCommission)
        assertEquals(-77L, item.characterId)
        assertEquals(1, item.frameCount)
        assertEquals(200, item.frameDelayMs)

        val bought = CustomerOwnedCharacterResponse(5, "Mèo", "https://cdn/5.gif", 16, 60, sourceType = "ORDER")
        assertEquals(bought, bought.normalized())
    }
}
