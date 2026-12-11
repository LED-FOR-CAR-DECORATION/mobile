package com.carled.app.presentation.screens.library

import com.carled.app.core.common.Resource
import com.carled.app.domain.model.DeviceTelemetryStatus
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.repository.BleDeviceRepository
import com.carled.app.domain.repository.CharacterRepository
import com.carled.app.domain.repository.DeviceGalleryRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.upload.PanelSize
import com.carled.app.presentation.screens.upload.PixelDocument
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
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickImageProjectionTest {

    private class Upload(val method: String, val bytes: Int, val width: Int, val height: Int)

    private class FakeLed(panelWidth: Int = 64, panelHeight: Int = 64) {
        val connection = MutableStateFlow<ConnectionState>(ConnectionState.Connected("Test LED", "AA:BB"))
        val status = MutableStateFlow(DeviceTelemetryStatus(panelWidth = panelWidth, panelHeight = panelHeight))
        val telemetry = MutableSharedFlow<TelemetryEvent>(extraBufferCapacity = 8)
        val uploads = mutableListOf<Upload>()
        var reply: TelemetryEvent = TelemetryEvent.UploadComplete("ok", 6)

        val repository: BleDeviceRepository = Proxy.newProxyInstance(
            BleDeviceRepository::class.java.classLoader,
            arrayOf(BleDeviceRepository::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getConnectionState" -> connection
                "getTelemetryStatus" -> status
                "getTelemetryEvent" -> telemetry
                "uploadProjection" -> {
                    uploads += Upload(method.name, (args!![0] as ByteArray).size, args[1] as Int, args[2] as Int)
                    telemetry.tryEmit(reply); Unit
                }
                "uploadAnimation" -> {
                    uploads += Upload(method.name, (args!![0] as ByteArray).size, args[3] as Int, args[4] as Int)
                    telemetry.tryEmit(reply); Unit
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

    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(
        T::class.java.classLoader, arrayOf(T::class.java)
    ) { _, method, _ ->
        if (method.name == "getOwnedCharacters") Resource.Success(emptyList<Any>())
        else throw UnsupportedOperationException(method.name)
    } as T

    private fun viewModel(led: FakeLed) = ContentLibraryViewModel(
        repository = unused<CharacterRepository>(),
        galleryRepository = unused<DeviceGalleryRepository>(),
        ble = led.useCases,
        httpClient = OkHttpClient()
    )

    private val logo = PixelDraft("d1", "Logo", PixelDocument(64, 32, List(64 * 32) { 0xffff0000.toInt() }))

    private fun ContentLibraryViewModel.awaitDone() = runBlocking {
        withTimeout(10_000) {
            editorState.first {
                it.status is QuickProjectionStatus.Success || it.status is QuickProjectionStatus.Error
            }.status
        }
    }

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun panelSizeFollowsTheConnectedLed() {
        assertEquals(PanelSize.S64x64, panelSizeFor(64, 64))
        assertEquals(PanelSize.S32x64, panelSizeFor(32, 64))
        // Unknown sizes fall back to the most common panel.
        assertEquals(PanelSize.S64x32, panelSizeFor(128, 32))
    }

    @Test fun tappingADraftProjectsItAtTheLedsSizeWithoutTheEditor() {
        val led = FakeLed(panelWidth = 64, panelHeight = 64)
        val vm = viewModel(led)

        vm.quickProjectDraft(logo)

        assertEquals(QuickProjectionStatus.Success, vm.awaitDone())
        val upload = led.uploads.single()
        assertEquals(64 to 64, upload.width to upload.height)
        assertEquals(64 * 64 * 2, upload.bytes)
        assertEquals("draft:d1", vm.quickTarget.value)
    }

    @Test fun disconnectedLedUploadsNothing() {
        val led = FakeLed().apply { connection.value = ConnectionState.Disconnected }
        val vm = viewModel(led)

        vm.quickProjectDraft(logo)

        val status = vm.awaitDone()
        assertTrue(status is QuickProjectionStatus.Error)
        assertTrue((status as QuickProjectionStatus.Error).message.contains("Kết nối thiết bị LED"))
        assertTrue(led.uploads.isEmpty())
    }

    @Test fun ledRejectingTheImageIsShownToTheUser() {
        val led = FakeLed().apply { reply = TelemetryEvent.UploadError("SPIFFS full") }
        val vm = viewModel(led)

        vm.quickProjectDraft(logo)

        val status = vm.awaitDone() as QuickProjectionStatus.Error
        assertEquals("LED báo lỗi: SPIFFS full", status.message)
    }

    @Test fun closingTheSheetClearsTheSelection() {
        val led = FakeLed()
        val vm = viewModel(led)

        vm.quickProjectDraft(logo)
        vm.awaitDone()
        vm.clearQuickProjection()

        assertNull(vm.quickTarget.value)
        assertEquals(QuickProjectionStatus.Idle, vm.editorState.value.status)
    }
}
