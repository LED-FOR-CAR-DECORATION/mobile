package com.carled.app.presentation.screens.marquee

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
class TextProfilesViewModelTest {

    /** In-memory store with the same quota rule as TextProfileStore. */
    private class MemoryStore(private val limit: Int = 3) : TextProfileRepository {
        val saved = mutableListOf<TextProfile>()
        override fun plan() = TextProfilePlan.fromServerLimit(limit)
        override fun list() = saved.toList()
        override fun save(profile: TextProfile) {
            profile.validate()
            require(saved.any { it.id == profile.id } || saved.size < limit) { "Đã đủ $limit profile." }
            saved.removeAll { it.id == profile.id }
            saved.add(0, profile)
        }
        override fun delete(id: String) { saved.removeAll { it.id == id } }
    }

    /** Fake LED: records what was sent and answers with the configured telemetry event. */
    private class FakeLed {
        val connection = MutableStateFlow<ConnectionState>(ConnectionState.Connected("Test LED", "AA:BB"))
        val telemetry = MutableSharedFlow<TelemetryEvent>(extraBufferCapacity = 8)
        val sentTexts = mutableListOf<String>()
        var modeCommands = 0
        var uploads = 0
        var reply: (String) -> TelemetryEvent = { TelemetryEvent.MarqueeActive(it) }
        var uploadReply: TelemetryEvent = TelemetryEvent.UploadComplete("ok", 6)

        val repository: BleDeviceRepository = Proxy.newProxyInstance(
            BleDeviceRepository::class.java.classLoader,
            arrayOf(BleDeviceRepository::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getConnectionState" -> connection
                "getTelemetryEvent" -> telemetry
                "sendMarquee" -> {
                    val text = args!![0] as String
                    sentTexts += text
                    telemetry.tryEmit(reply(text))
                    Unit
                }
                "uploadProjection", "uploadAnimation" -> {
                    uploads++
                    telemetry.tryEmit(uploadReply)
                    Unit
                }
                "setMode" -> { modeCommands++; Unit }
                else -> throw UnsupportedOperationException(method.name)
            }
        } as BleDeviceRepository

        /** Every BLE use case only wraps the repository, so build them all around the fake. */
        val useCases: BleUseCases = BleUseCases::class.java.constructors.single().let { ctor ->
            ctor.newInstance(*ctor.parameterTypes.map {
                it.getConstructor(BleDeviceRepository::class.java).newInstance(repository)
            }.toTypedArray()) as BleUseCases
        }
    }

    private fun profile(id: String, name: String, text: String = "XIN NHUONG DUONG", mode: String = "scroll_left") =
        TextProfile(id, name, text, size = 1, speed = 60, mode = mode, r = 255, g = 215, b = 0)

    private fun loadedViewModel(led: FakeLed, store: MemoryStore): MarqueeViewModel {
        val vm = MarqueeViewModel(led.useCases, store)
        runBlocking { withTimeout(5_000) { vm.profiles.first { it.loaded && !it.busy } } }
        return vm
    }

    private fun MarqueeViewModel.awaitIdle() =
        runBlocking { withTimeout(5_000) { uiState.first { !it.isSending } } }

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun tappingAProfileProjectsItAndMarksItLive() {
        val led = FakeLed()
        val store = MemoryStore().apply { saved += profile("p1", "Đi làm", "CAM ON!") }
        val vm = loadedViewModel(led, store)

        vm.playProfile("p1")
        vm.awaitIdle()

        assertEquals(listOf("CAM ON!"), led.sentTexts)
        val state = vm.uiState.value
        assertEquals("p1", state.liveProfileId)
        assertNull(state.playingProfileId)
        assertTrue(state.feedbackMessage!!.contains("Đi làm"))
    }

    @Test fun tappingWhileDisconnectedSendsNothingAndExplainsWhy() {
        val led = FakeLed().apply { connection.value = ConnectionState.Disconnected }
        val store = MemoryStore().apply { saved += profile("p1", "Đi làm") }
        val vm = loadedViewModel(led, store)

        vm.playProfile("p1")

        assertTrue(led.sentTexts.isEmpty())
        assertFalse(vm.uiState.value.isSending)
        assertNull(vm.uiState.value.liveProfileId)
        assertTrue(vm.uiState.value.feedbackMessage!!.startsWith("Chưa kết nối LED"))
    }

    @Test fun ledErrorIsReportedAndDoesNotMarkTheProfileLive() {
        // Static text is uploaded as a projection; the LED answers with an upload error.
        val led = FakeLed().apply { uploadReply = TelemetryEvent.UploadError("flash_write_fail") }
        val store = MemoryStore().apply { saved += profile("p1", "Đi làm", text = "LED", mode = "static") }
        val vm = loadedViewModel(led, store)

        vm.playProfile("p1")
        vm.awaitIdle()

        assertEquals(1, led.uploads)
        assertNull(vm.uiState.value.liveProfileId)
        assertNull(vm.uiState.value.playingProfileId)
        assertTrue(vm.uiState.value.feedbackMessage!!.contains("flash_write_fail"))
    }

    @Test fun stoppingAndDeletingClearTheLiveProfile() {
        val led = FakeLed()
        val store = MemoryStore().apply { saved += profile("p1", "Đi làm"); saved += profile("p2", "Cảm ơn") }
        val vm = loadedViewModel(led, store)

        vm.playProfile("p1"); vm.awaitIdle()
        vm.stopMarquee(); vm.awaitIdle()
        assertEquals(1, led.modeCommands)
        assertNull(vm.uiState.value.liveProfileId)

        vm.playProfile("p2"); vm.awaitIdle()
        vm.deleteProfile("p2")
        runBlocking { withTimeout(5_000) { vm.profiles.first { !it.busy && it.entries.size == 1 } } }
        assertNull(vm.uiState.value.liveProfileId)
    }

    @Test fun newProfileStartsBlankAndSavesTheDraft() {
        val led = FakeLed()
        val store = MemoryStore().apply { saved += profile("p1", "Đi làm", "CAM ON!") }
        val vm = loadedViewModel(led, store)

        vm.selectProfile("p1")
        vm.startNewProfile()
        assertEquals("", vm.uiState.value.text)
        assertNull(vm.profiles.value.selectedId)

        vm.updateText(sanitizeLedText("Xin nhường đường"))
        vm.updateScrollMode("blink")
        vm.updateBlinkSpeed(80)
        var saved = false
        vm.saveProfile("Nhường đường", update = false) { saved = true }
        runBlocking { withTimeout(5_000) { vm.profiles.first { !it.busy && it.entries.size == 2 } } }

        assertTrue(saved)
        val created = store.saved.first()
        assertEquals("Xin nhuong duong", created.text)
        assertEquals("blink", created.mode)
        assertEquals(80, created.blinkSpeed)
        assertEquals(created.id, vm.profiles.value.selectedId)
    }

    @Test fun savingBeyondThePlanLimitShowsAnErrorAndKeepsExistingProfiles() {
        val led = FakeLed()
        val store = MemoryStore(limit = 1).apply { saved += profile("p1", "Đi làm") }
        val vm = loadedViewModel(led, store)

        vm.startNewProfile()
        vm.updateText("HELLO")
        var saved = false
        vm.saveProfile("Thứ hai", update = false) { saved = true }
        runBlocking { withTimeout(5_000) { vm.profiles.first { !it.busy && it.error != null } } }

        assertFalse(saved)
        assertEquals(listOf("p1"), store.saved.map { it.id })
    }

    @Test fun sanitizeStripsVietnameseTonesAndUnsupportedCharacters() {
        assertEquals("Cam on ban", sanitizeLedText("Cảm ơn bạn"))
        assertEquals("DUONG 1 2", sanitizeLedText("ĐƯỜNG 1\n2"))
        assertEquals("OK", sanitizeLedText("OK😀"))
    }

    @Test fun saveBlockerExplainsWhatIsMissingInFormOrder() {
        val ok = ProfileDraftCheck(
            profilesLoaded = true, name = "Đi làm", text = "HELLO", staticMode = false,
            fitsDefaultCanvas = true, editing = false, hasChanges = true, savedCount = 0, planLimit = 3
        )
        assertNull(profileSaveBlocker(ok))
        assertTrue(profileSaveBlocker(ok.copy(profilesLoaded = false))!!.startsWith("Đang tải"))
        assertTrue(profileSaveBlocker(ok.copy(name = " ", text = ""))!!.contains("bước 1"))
        assertTrue(profileSaveBlocker(ok.copy(text = ""))!!.contains("bước 2"))
        assertTrue(profileSaveBlocker(ok.copy(staticMode = true, fitsDefaultCanvas = false))!!.contains("quá dài"))
        // Scrolling text never has to fit on screen.
        assertNull(profileSaveBlocker(ok.copy(staticMode = false, fitsDefaultCanvas = false)))
        assertTrue(profileSaveBlocker(ok.copy(savedCount = 3))!!.contains("Đã đủ 3"))
        // Editing an existing profile is allowed even when the plan is full.
        assertNull(profileSaveBlocker(ok.copy(editing = true, savedCount = 3)))
        assertTrue(profileSaveBlocker(ok.copy(editing = true, hasChanges = false))!!.contains("Chưa có thay đổi"))
    }
}
