package com.carled.app.presentation.screens.marquee

import com.carled.app.core.common.Resource
import com.carled.app.data.remote.dto.CustomerActiveSubscriptionResponse
import com.carled.app.domain.model.DeviceTelemetryStatus
import com.carled.app.domain.model.LedControlState
import com.carled.app.domain.model.ServerTextProfilePlanProvider
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.TextProfileRepository
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.repository.BleDeviceRepository
import com.carled.app.domain.repository.SubscriptionRepository
import com.carled.app.domain.usecase.ble.BleUseCases
import java.io.IOException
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Nút làm mới "Mẫu chữ cá nhân" ở màn chính. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileRefreshTest {

    private class Store(private val provider: ServerTextProfilePlanProvider) : TextProfileRepository {
        val saved = mutableListOf(TextProfile("p1", "Đi làm", "XIN CHAO", 1, 60, "scroll_left", 255, 215, 0))
        var failRead = false
        override fun plan() = provider.currentPlan()
        override fun list(): List<TextProfile> { if (failRead) throw IOException("disk"); return saved.toList() }
        override fun save(profile: TextProfile) { saved += profile }
        override fun delete(id: String) { saved.removeAll { it.id == id } }
    }

    private class Subscriptions : SubscriptionRepository {
        var result: Resource<List<CustomerActiveSubscriptionResponse>> = Resource.Success(emptyList())
        var thrown: Exception? = null
        override suspend fun getActiveSubscriptions(): Resource<List<CustomerActiveSubscriptionResponse>> {
            thrown?.let { throw it }
            return result
        }
        override suspend fun getActiveSubscription(): Resource<CustomerActiveSubscriptionResponse?> =
            Resource.Success(null)
    }

    private val ble: BleUseCases = run {
        val repository = Proxy.newProxyInstance(
            BleDeviceRepository::class.java.classLoader, arrayOf(BleDeviceRepository::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getConnectionState" -> MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
                "getLedState" -> MutableStateFlow(LedControlState())
                "getTelemetryStatus" -> MutableStateFlow(DeviceTelemetryStatus())
                "getTelemetryEvent" -> MutableSharedFlow<TelemetryEvent>()
                else -> throw UnsupportedOperationException(method.name)
            }
        } as BleDeviceRepository
        BleUseCases::class.java.constructors.single().let { ctor ->
            ctor.newInstance(*ctor.parameterTypes.map {
                it.getConstructor(BleDeviceRepository::class.java).newInstance(repository)
            }.toTypedArray()) as BleUseCases
        }
    }

    private val subscriptions = Subscriptions()
    private val provider = ServerTextProfilePlanProvider(subscriptions)
    private val store = Store(provider)

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun vm() = MarqueeViewModel(ble, store, provider).also { it.awaitIdle() }

    private fun MarqueeViewModel.awaitIdle() = runBlocking {
        withTimeout(5_000) { profiles.first { !it.busy && (it.loaded || it.error != null) } }
    }

    private fun vip(limit: Int) = CustomerActiveSubscriptionResponse(
        subscriptionId = 1, planCode = "VIP", planName = "VIP", isLifetime = true, maxMobileProfiles = limit
    )

    @Test fun refreshPicksUpNewProfilesAndANewPlan() {
        val vm = vm()
        assertEquals(3, vm.profiles.value.plan.limit)

        store.saved += TextProfile("p2", "Về nhà", "HELLO", 1, 60, "static", 0, 255, 0)
        subscriptions.result = Resource.Success(listOf(vip(10)))
        vm.refreshProfiles()
        vm.awaitIdle()

        assertEquals(listOf("p1", "p2"), vm.profiles.value.entries.map { it.id })
        assertEquals(10, vm.profiles.value.plan.limit)
        assertNull(vm.profiles.value.error)
    }

    @Test fun serverRejectingThePlanKeepsTheLastPlanAndStillReloads() {
        val vm = vm()
        store.saved += TextProfile("p2", "Về nhà", "HELLO", 1, 60, "static", 0, 255, 0)
        subscriptions.result = Resource.Error("403")
        vm.refreshProfiles()
        vm.awaitIdle()

        assertEquals(2, vm.profiles.value.entries.size)
        assertEquals(3, vm.profiles.value.plan.limit)
    }

    @Test fun noNetworkStillReloadsSavedProfiles() {
        val vm = vm()
        subscriptions.thrown = IOException("offline")
        vm.refreshProfiles()
        vm.awaitIdle()

        assertEquals(1, vm.profiles.value.entries.size)
        assertNull(vm.profiles.value.error)
    }

    @Test fun unreadableStorageShowsAnError() {
        val vm = vm()
        store.failRead = true
        vm.refreshProfiles()
        vm.awaitIdle()

        assertEquals("Không đọc được profile đã lưu. Hãy thử lại.", vm.profiles.value.error)
    }
}
