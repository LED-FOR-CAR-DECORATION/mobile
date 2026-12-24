package com.carled.app.presentation.screens.marquee

import com.carled.app.domain.model.LedControlState
import com.carled.app.domain.model.LedMode
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.TextProfilePlan
import com.carled.app.domain.model.TextProfileRepository
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.repository.BleDeviceRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickProjectionTest {

    // ───────── Pure rules ─────────

    @Test fun durationIsClampedToOneToSixtySeconds() {
        assertEquals(10, QuickProjection.DEFAULT_SECONDS)
        assertEquals(1, QuickProjection.clampSeconds(0))
        assertEquals(60, QuickProjection.clampSeconds(90))
        assertEquals(25, QuickProjection.clampSeconds(25))
    }

    @Test fun restoreTargetFollowsWhatTheLedWasShowingBefore() {
        assertEquals(LedMode.BREATHING, QuickProjection.restoreModeFor(LedMode.BREATHING, "static"))
        assertEquals(LedMode.OFF, QuickProjection.restoreModeFor(LedMode.OFF, "scroll_left"))
        // A saved image survives scrolling text (no upload), but static/blink text overwrites it.
        assertEquals(LedMode.CUSTOM_PRESET, QuickProjection.restoreModeFor(LedMode.CUSTOM_PRESET, "scroll_left"))
        assertEquals(LedMode.STATIC_COLOR, QuickProjection.restoreModeFor(LedMode.CUSTOM_PRESET, "blink"))
        assertEquals(LedMode.STATIC_COLOR, QuickProjection.restoreModeFor(LedMode.MARQUEE_TEXT, "scroll_left"))
    }

    @Test fun userChoiceDuringCountdownIsNotOverwritten() {
        assertTrue(QuickProjection.shouldRestore(LedMode.MARQUEE_TEXT, LedMode.MARQUEE_TEXT))
        // Static text shows up as "image" at the next telemetry heartbeat.
        assertTrue(QuickProjection.shouldRestore(LedMode.STATIC_COLOR, LedMode.CUSTOM_PRESET))
        assertFalse(QuickProjection.shouldRestore(LedMode.MARQUEE_TEXT, LedMode.RAINBOW_WAVE))
    }

    // ───────── ViewModel with a fake LED ─────────

    private class MemoryStore(vararg initial: TextProfile) : TextProfileRepository {
        private val saved = initial.toMutableList()
        override fun plan() = TextProfilePlan.BASIC
        override fun list() = saved.toList()
        override fun save(profile: TextProfile) { saved.removeAll { it.id == profile.id }; saved.add(0, profile) }
        override fun delete(id: String) { saved.removeAll { it.id == id } }
    }

    private class FakeLed {
        val connection = MutableStateFlow<ConnectionState>(ConnectionState.Connected("Test LED", "AA:BB"))
        val led = MutableStateFlow(LedControlState(currentMode = LedMode.BREATHING, speed = 40))
        val telemetry = MutableSharedFlow<TelemetryEvent>(extraBufferCapacity = 8)
        val sentTexts = mutableListOf<String>()
        val modeCommands = mutableListOf<Pair<LedMode, Int>>()
        var reply: (String) -> TelemetryEvent = { TelemetryEvent.MarqueeActive(it) }
        var failModeCommand = false

        val repository: BleDeviceRepository = Proxy.newProxyInstance(
            BleDeviceRepository::class.java.classLoader,
            arrayOf(BleDeviceRepository::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getConnectionState" -> connection
                "getLedState" -> led
                "getTelemetryStatus" -> MutableStateFlow(com.carled.app.domain.model.DeviceTelemetryStatus())
                "getTelemetryEvent" -> telemetry
                "sendMarquee" -> {
                    val text = args!![0] as String
                    sentTexts += text
                    led.value = led.value.copy(currentMode = LedMode.MARQUEE_TEXT)
                    telemetry.tryEmit(reply(text))
                    Unit
                }
                "setMode" -> {
                    if (failModeCommand) throw IllegalStateException("BLE write failed")
                    val mode = args!![0] as LedMode
                    modeCommands += mode to (args[1] as Int)
                    led.value = led.value.copy(currentMode = mode)
                    Unit
                }
                else -> throw UnsupportedOperationException(method.name)
            }
        } as BleDeviceRepository

        val useCases: BleUseCases = BleUseCases::class.java.constructors.single().let { ctor ->
            ctor.newInstance(*ctor.parameterTypes.map {
                it.getConstructor(BleDeviceRepository::class.java).newInstance(repository)
            }.toTypedArray()) as BleUseCases
        }
    }

    private val scheduler = TestCoroutineScheduler()
    private val goToWork = TextProfile("p1", "Đi làm", "XIN NHUONG DUONG", 1, 60, "scroll_left", 255, 215, 0)

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher(scheduler)) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun viewModel(led: FakeLed): MarqueeViewModel {
        val vm = MarqueeViewModel(led.useCases, MemoryStore(goToWork))
        runBlocking { withTimeout(5_000) { vm.profiles.first { it.loaded && !it.busy } } }
        return vm
    }

    private fun advanceSeconds(seconds: Int) {
        scheduler.advanceTimeBy(seconds * 1_000L)
        scheduler.runCurrent()
    }

    @Test fun timedProjectionCountsDownThenRestoresThePreviousEffect() {
        val led = FakeLed()
        val vm = viewModel(led)

        vm.projectProfile("p1", 10)
        assertEquals(listOf("XIN NHUONG DUONG"), led.sentTexts)
        assertEquals("p1", vm.uiState.value.quickProfileId)
        assertEquals(10, vm.uiState.value.quickRemainingSeconds)

        advanceSeconds(9)
        assertEquals(1, vm.uiState.value.quickRemainingSeconds)
        assertTrue(led.modeCommands.isEmpty())

        advanceSeconds(1)
        assertEquals(listOf(LedMode.BREATHING to 40), led.modeCommands)
        assertNull(vm.uiState.value.quickProfileId)
        assertFalse(vm.uiState.value.isSending)
        assertTrue(vm.uiState.value.feedbackMessage!!.startsWith("Đã hết giờ chiếu"))
        // The choice is remembered as the default for next time.
        assertEquals(10, vm.uiState.value.quickSeconds)
        assertFalse(vm.uiState.value.quickForever)
    }

    @Test fun foreverProjectionStaysUntilStopped() {
        val led = FakeLed()
        val vm = viewModel(led)

        vm.projectProfile("p1", null)
        advanceSeconds(300)
        assertTrue(led.modeCommands.isEmpty())
        assertEquals("p1", vm.uiState.value.quickProfileId)
        assertNull(vm.uiState.value.quickRemainingSeconds)
        assertTrue(vm.uiState.value.quickForever)

        vm.stopQuickProjection()
        assertEquals(listOf(LedMode.BREATHING to 40), led.modeCommands)
        assertNull(vm.uiState.value.quickProfileId)
    }

    @Test fun durationAboveSixtySecondsIsCapped() {
        val led = FakeLed()
        val vm = viewModel(led)

        vm.projectProfile("p1", 600)
        assertEquals(60, vm.uiState.value.quickRemainingSeconds)
        advanceSeconds(60)
        assertEquals(1, led.modeCommands.size)
    }

    @Test fun disconnectedLedSendsNothingAndExplainsWhy() {
        val led = FakeLed().apply { connection.value = ConnectionState.Disconnected }
        val vm = viewModel(led)

        vm.projectProfile("p1", 10)
        assertTrue(led.sentTexts.isEmpty())
        assertNull(vm.uiState.value.quickProfileId)
        assertTrue(vm.uiState.value.feedbackMessage!!.startsWith("Chưa kết nối LED"))
    }

    @Test fun effectChosenDuringCountdownIsKept() {
        val led = FakeLed()
        val vm = viewModel(led)

        vm.projectProfile("p1", 10)
        led.led.value = led.led.value.copy(currentMode = LedMode.RAINBOW_WAVE) // user picks another effect
        advanceSeconds(10)

        assertTrue(led.modeCommands.isEmpty())
        assertNull(vm.uiState.value.quickProfileId)
    }

    @Test fun unconfirmedProjectionStartsNoTimer() {
        val led = FakeLed().apply { reply = { TelemetryEvent.MarqueeActive("OTHER TEXT") } }
        val vm = viewModel(led)

        vm.projectProfile("p1", 5)
        advanceSeconds(11) // the 10 s acknowledgement timeout expires
        assertNull(vm.uiState.value.quickProfileId)
        assertFalse(vm.uiState.value.isSending)
        assertTrue(vm.uiState.value.feedbackMessage!!.startsWith("Chưa nhận xác nhận"))
        assertTrue(led.modeCommands.isEmpty())
    }

    @Test fun failingToRestoreIsReportedToTheUser() {
        val led = FakeLed().apply { failModeCommand = true }
        val vm = viewModel(led)

        vm.projectProfile("p1", 3)
        advanceSeconds(3)
        assertFalse(vm.uiState.value.isSending)
        assertEquals(
            "Không đưa LED về hiệu ứng trước được: LED chưa nhận được lệnh. Hãy thử lại.",
            vm.uiState.value.feedbackMessage
        )
    }

    @Test fun sendingNewTextCancelsTheCountdown() {
        val led = FakeLed()
        val vm = viewModel(led)

        vm.projectProfile("p1", 10)
        vm.updateText("HELLO")
        vm.sendMarquee() // e.g. from the text editor
        advanceSeconds(20)

        assertEquals(listOf("XIN NHUONG DUONG", "HELLO"), led.sentTexts)
        assertTrue(led.modeCommands.isEmpty())
        assertNull(vm.uiState.value.quickProfileId)
    }
}
