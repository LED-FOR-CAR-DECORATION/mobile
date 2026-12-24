package com.carled.app.presentation.navigation

import com.carled.app.core.common.userError
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.carled.app.core.common.JwtUtils
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.local.TextProfileStore
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.User
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.voice.VoiceNavigationTarget
import com.carled.app.presentation.guide.GuideOverlayHost
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.UserGuideController
import com.carled.app.presentation.guide.UserGuideHostContainer
import com.carled.app.presentation.screens.auth.Model.LoginViewModel
import com.carled.app.presentation.screens.auth.Screen.LoginScreen
import com.carled.app.presentation.screens.canvas.Model.StudioViewModel
import com.carled.app.presentation.screens.canvas.Screen.StudioScreen
import com.carled.app.presentation.screens.claim.ClaimDeviceScreen
import com.carled.app.presentation.screens.claim.ClaimDeviceViewModel
import com.carled.app.presentation.screens.control.*
import com.carled.app.presentation.screens.main.HOME_TAB_ACCOUNT
import com.carled.app.presentation.screens.main.HOME_TAB_COMMISSION
import com.carled.app.presentation.screens.main.HOME_TAB_CONTROL
import com.carled.app.presentation.screens.main.HOME_TAB_HOME
import com.carled.app.presentation.screens.main.HOME_TAB_LIBRARY
import com.carled.app.presentation.screens.main.MirageEffectScreen
import com.carled.app.presentation.screens.main.MirageHomeScreen
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.screens.marquee.*
import com.carled.app.presentation.screens.reel.ImageReelEditorScreen
import com.carled.app.presentation.screens.reel.ImageReelEditorViewModel
import com.carled.app.presentation.screens.scan.ScanViewModel
import com.carled.app.presentation.screens.staff.StaffOrderFulfillmentScreen
import com.carled.app.presentation.screens.staff.StaffOrderFulfillmentViewModel
import com.carled.app.presentation.screens.staff.StaffOrdersScreen
import com.carled.app.presentation.screens.staff.StaffOrdersViewModel
import com.carled.app.presentation.screens.subscription.SubscriptionQuotaTrimScreen
import com.carled.app.presentation.screens.subscription.SubscriptionQuotaViewModel
import com.carled.app.presentation.screens.upload.*
import com.carled.app.presentation.screens.vehicle.VehicleSlotsScreen
import com.carled.app.presentation.screens.vehicle.VehicleSlotsViewModel
import kotlinx.coroutines.launch

private fun <T : ViewModel> factory(create: () -> T) = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <V : ViewModel> create(modelClass: Class<V>): V = create() as V
}

@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    pendingVoiceTarget: VoiceNavigationTarget? = null,
    onVoiceTargetConsumed: () -> Unit = {}
) {
    val context = LocalContext.current.applicationContext
    val control: ControlViewModel = viewModel(factory = factory { ControlViewModel(ServiceLocator.bleUseCases) })
    val scanner: ScanViewModel = viewModel(factory = factory { ScanViewModel(ServiceLocator.bleUseCases) })
    val ownedDevices: OwnedDevicesViewModel = viewModel(factory = factory { OwnedDevicesViewModel(ServiceLocator.deviceRepository) })
    val userFlow = remember { ServiceLocator.authRepository.getCurrentUser() }
    val user by userFlow.collectAsState(initial = null)

    val isStaffUser = user?.isStaffFulfillmentRole == true

    LaunchedEffect(user?.id, isStaffUser) {
        if (user != null && !isStaffUser) ownedDevices.onUserLoggedIn()
    }

    val hasPersistedSession = remember {
        ServiceLocator.userPreferences.getAuthToken()?.isNotBlank() == true
    }
    val initialStaffSession = remember {
        val token = ServiceLocator.userPreferences.getAuthToken()?.takeIf { it.isNotBlank() }
        val role = token?.let { JwtUtils.decodeClaims(it)?.primaryRole().orEmpty() }.orEmpty()
        role.removePrefix("ROLE_").uppercase() in setOf("STAFF", "MANAGER", "ADMIN")
    }
    val start = when {
        !hasPersistedSession -> NavRoute.Login.route
        initialStaffSession -> NavRoute.StaffOrders.route
        else -> NavRoute.Main.route
    }

    val scope = rememberCoroutineScope()

    val accountId = user?.id
    val marquee: MarqueeViewModel? = if (accountId != null && !isStaffUser) {
        viewModel(
            key = "marquee:$accountId",
            factory = factory {
                MarqueeViewModel(
                    ServiceLocator.bleUseCases,
                    TextProfileStore(context, accountId, ServiceLocator.textProfilePlanProvider),
                    ServiceLocator.textProfilePlanProvider
                )
            }
        )
    } else null

    val quotaVm: SubscriptionQuotaViewModel? = if (accountId != null && !isStaffUser) {
        viewModel(
            key = "subscription_quota:$accountId",
            factory = factory {
                SubscriptionQuotaViewModel(
                    subscriptionRepository = ServiceLocator.subscriptionRepository,
                    textProfilePlanProvider = ServiceLocator.textProfilePlanProvider,
                    diyDesignPlanProvider = ServiceLocator.diyDesignPlanProvider,
                    textProfileRepository = TextProfileStore(context, accountId, ServiceLocator.textProfilePlanProvider),
                    diyDraftRepository = PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider, accountId)
                )
            }
        )
    } else null

    val firmwareAutoCheckVm: FirmwareAutoCheckViewModel? = if (accountId != null && !isStaffUser) {
        viewModel(
            key = "firmware_auto_check:$accountId",
            factory = factory {
                FirmwareAutoCheckViewModel(
                    firmwareRepository = ServiceLocator.firmwareRepository,
                    firmwareBleClient = ServiceLocator.firmwareBleClient,
                    dismissalStore = SharedPrefsFirmwareDismissalStore(context)
                )
            }
        )
    } else null

    val ownedDevicesState by ownedDevices.uiState.collectAsState()
    val loadedOwnedDevices = (ownedDevicesState as? OwnedDevicesUiState.Loaded)?.devices.orEmpty()
    val bleConnectionState by control.connectionState.collectAsState()
    val connectedBleMac = (bleConnectionState as? ConnectionState.Connected)?.deviceAddress
    val latestOwnedDevices by rememberUpdatedState(loadedOwnedDevices)
    val latestConnectedMac by rememberUpdatedState(connectedBleMac)

    val quotaState = quotaVm?.uiState?.collectAsState()?.value
    val firmwareAutoCheckState = firmwareAutoCheckVm?.uiState?.collectAsState()?.value
    val firmwareUpdatesByDeviceId = firmwareAutoCheckState?.availableByDeviceId.orEmpty()

    var homeTab by rememberSaveable { mutableIntStateOf(HOME_TAB_HOME) }
    var quotaRefreshTick by remember { mutableIntStateOf(0) }
    var openReelsTick by remember { mutableIntStateOf(0) }
    var openTextProfilesTick by remember { mutableIntStateOf(0) }

    val onQuotaVerified: () -> Unit = {
        marquee?.reloadProfiles()
        quotaRefreshTick++
    }

    LaunchedEffect(marquee) { marquee?.refreshPlan() }

    LaunchedEffect(quotaVm, accountId) {
        quotaVm?.checkQuota(onVerified = onQuotaVerified)
    }

    LaunchedEffect(firmwareAutoCheckVm, loadedOwnedDevices) {
        if (loadedOwnedDevices.isNotEmpty()) {
            firmwareAutoCheckVm?.checkDevices(loadedOwnedDevices, latestConnectedMac)
        }
    }

    LaunchedEffect(firmwareAutoCheckVm, connectedBleMac) {
        if (connectedBleMac != null && latestOwnedDevices.isNotEmpty()) {
            firmwareAutoCheckVm?.checkDevices(latestOwnedDevices, connectedBleMac, delayMs = 600L)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, quotaVm, firmwareAutoCheckVm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                quotaVm?.checkQuota(onVerified = onQuotaVerified)
                if (latestOwnedDevices.isNotEmpty()) {
                    firmwareAutoCheckVm?.checkDevices(latestOwnedDevices, latestConnectedMac)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var backNavigationInFlight by remember { mutableStateOf(false) }
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(currentBackStackEntry) {
        backNavigationInFlight = false
        val route = currentBackStackEntry?.destination?.route
        if (route == NavRoute.Main.route || route == NavRoute.Library.route || route == NavRoute.Commission.route) {
            quotaVm?.checkQuota(onVerified = onQuotaVerified)
            if (latestOwnedDevices.isNotEmpty()) {
                firmwareAutoCheckVm?.checkDevices(latestOwnedDevices, latestConnectedMac)
            }
        }
    }
    val goBack: () -> Unit = {
        if (!backNavigationInFlight) {
            backNavigationInFlight = true
            navController.popBackStack()
        }
    }
    val goConnectDevice: () -> Unit = {
        homeTab = HOME_TAB_CONTROL
        if (navController.currentDestination?.route != NavRoute.Main.route) {
            navController.navigate(NavRoute.Main.route) {
                launchSingleTop = true
            }
        }
    }
    val logout: () -> Unit = {
        scope.launch {
            ServiceLocator.logoutUseCase()
            homeTab = HOME_TAB_HOME
            navController.navigate(NavRoute.Login.route) { popUpTo(0) { inclusive = true } }
        }
    }

    var wasLoggedIn by remember { mutableStateOf(hasPersistedSession) }
    LaunchedEffect(user) {
        if (user != null) {
            wasLoggedIn = true
        } else if (wasLoggedIn) {
            wasLoggedIn = false
            homeTab = HOME_TAB_HOME
            navController.navigate(NavRoute.Login.route) { popUpTo(0) { inclusive = true } }
        }
    }

    LaunchedEffect(pendingVoiceTarget, user?.id, marquee) {
        val target = pendingVoiceTarget ?: return@LaunchedEffect
        if (user == null) return@LaunchedEffect

        when (target) {
            VoiceNavigationTarget.Home -> {
                homeTab = HOME_TAB_HOME
                navController.navigate(NavRoute.Main.route) {
                    popUpTo(NavRoute.Main.route) { inclusive = false }
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.Gallery -> {
                homeTab = HOME_TAB_LIBRARY
                navController.navigate(NavRoute.Main.route) {
                    popUpTo(NavRoute.Main.route) { inclusive = false }
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.Control -> {
                homeTab = HOME_TAB_CONTROL
                navController.navigate(NavRoute.Main.route) {
                    popUpTo(NavRoute.Main.route) { inclusive = false }
                    launchSingleTop = true
                }
            }
            is VoiceNavigationTarget.TextProfiles -> {
                val profileId = target.selectProfileId
                if (profileId == null) {
                    homeTab = HOME_TAB_HOME
                    openTextProfilesTick++
                    navController.navigate(NavRoute.Main.route) {
                        popUpTo(NavRoute.Main.route) { inclusive = false }
                        launchSingleTop = true
                    }
                } else {
                    marquee?.selectProfile(profileId)
                    navController.navigate(NavRoute.Marquee.create(profileId, openModal = false)) {
                        launchSingleTop = true
                    }
                }
            }
            is VoiceNavigationTarget.CharacterDetail -> {
                navController.navigate(NavRoute.Character.create(target.characterId.toString())) {
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.PhotoUpload -> {
                navController.navigate(NavRoute.Photo.route) {
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.Studio -> {
                navController.navigate(NavRoute.Studio.create(null)) {
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.Effect -> {
                navController.navigate(NavRoute.Effect.route) {
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.VehicleSlots -> {
                navController.navigate(NavRoute.VehicleSlots.route) {
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.ImageReels -> {
                homeTab = HOME_TAB_HOME
                openReelsTick++
                navController.navigate(NavRoute.Main.route) {
                    popUpTo(NavRoute.Main.route) { inclusive = false }
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.Commission -> {
                homeTab = HOME_TAB_COMMISSION
                navController.navigate(NavRoute.Main.route) {
                    popUpTo(NavRoute.Main.route) { inclusive = false }
                    launchSingleTop = true
                }
            }
            VoiceNavigationTarget.Account -> {
                homeTab = HOME_TAB_ACCOUNT
                navController.navigate(NavRoute.Main.route) {
                    popUpTo(NavRoute.Main.route) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
        onVoiceTargetConsumed()
    }

    val guideController = remember { UserGuideController() }
    val activeNavRoute = currentBackStackEntry?.destination?.route

    // Khi rời khỏi các màn hình có hướng dẫn (vd: sang Quét QR thêm thiết bị),
    // bỏ lớp phủ tối để người dùng thao tác tự do, nhưng vẫn giữ chế độ Hướng dẫn đang bật.
    LaunchedEffect(activeNavRoute) {
        val guidedRoutes = setOf(
            NavRoute.Main.route,
            NavRoute.Photo.route,
            NavRoute.Studio.route,
            NavRoute.Marquee.route,
            NavRoute.Effect.route,
            NavRoute.ImageReelEditor.route,
            NavRoute.VehicleSlots.route
        )
        if (activeNavRoute !in guidedRoutes) {
            guideController.setActivityScreenContext(GuideScreenContext.NONE)
            guideController.setDialogScreenContext(null)
        }
    }

    CompositionLocalProvider(LocalUserGuideController provides guideController) {
        UserGuideHostContainer(
            controller = guideController,
            host = GuideOverlayHost.ACTIVITY,
            modifier = Modifier.fillMaxSize()
        ) {
            NavHost(navController, startDestination = start) {
        composable(NavRoute.Login.route) { entry ->
            val vm: LoginViewModel = viewModel(
                entry,
                factory = factory {
                    LoginViewModel(
                        loginUseCase = ServiceLocator.loginUseCase,
                        registerUseCase = ServiceLocator.registerUseCase,
                        verifyEmailUseCase = ServiceLocator.verifyEmailUseCase,
                        resendVerificationUseCase = ServiceLocator.resendVerificationUseCase,
                        googleAuthUseCase = ServiceLocator.googleAuthUseCase
                    )
                }
            )
            LoginScreen(
                viewModel = vm,
                onLoginSuccess = {
                    val token = ServiceLocator.userPreferences.getAuthToken()
                    val roleFromToken = token?.let { JwtUtils.decodeClaims(it)?.primaryRole().orEmpty() }.orEmpty()
                    val loggedInIsStaff = user?.isStaffFulfillmentRole == true ||
                            roleFromToken.removePrefix("ROLE_").uppercase() in setOf("STAFF", "MANAGER", "ADMIN")

                    if (loggedInIsStaff) {
                        navController.navigate(NavRoute.StaffOrders.route) {
                            popUpTo(NavRoute.Login.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    } else {
                        ownedDevices.onUserLoggedIn()
                        homeTab = HOME_TAB_HOME
                        navController.navigate(NavRoute.Main.route) {
                            popUpTo(NavRoute.Login.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            )
        }
        composable(NavRoute.Main.route) {
            HomeRoute(
                navController = navController,
                control = control,
                scanner = scanner,
                ownedDevices = ownedDevices,
                user = user,
                marquee = marquee,
                tab = homeTab,
                onTabChange = { homeTab = it },
                onLogout = logout,
                onOpenDeviceTab = goConnectDevice,
                quotaRefreshKey = quotaRefreshTick,
                firmwareUpdatesByDeviceId = firmwareUpdatesByDeviceId,
                openReelsTrigger = openReelsTick,
                openTextProfilesTrigger = openTextProfilesTick
            )
        }
        composable(NavRoute.Library.route) {
            HomeRoute(
                navController = navController,
                control = control,
                scanner = scanner,
                ownedDevices = ownedDevices,
                user = user,
                marquee = marquee,
                tab = HOME_TAB_LIBRARY,
                onTabChange = { homeTab = it },
                onLogout = logout,
                onOpenDeviceTab = goConnectDevice,
                quotaRefreshKey = quotaRefreshTick,
                firmwareUpdatesByDeviceId = firmwareUpdatesByDeviceId
            )
        }
        composable(NavRoute.Commission.route) {
            HomeRoute(
                navController = navController,
                control = control,
                scanner = scanner,
                ownedDevices = ownedDevices,
                user = user,
                marquee = marquee,
                tab = HOME_TAB_COMMISSION,
                onTabChange = { homeTab = it },
                onLogout = logout,
                onOpenDeviceTab = goConnectDevice,
                quotaRefreshKey = quotaRefreshTick,
                firmwareUpdatesByDeviceId = firmwareUpdatesByDeviceId
            )
        }
        composable(NavRoute.Effect.route) { MirageEffectScreen(control, goBack, goConnectDevice) }
        composable(NavRoute.Studio.route) { entry ->
            val id = entry.arguments?.getString("draft")?.takeIf { it.isNotBlank() }
            val vm: StudioViewModel = viewModel(
                entry,
                factory = factory { StudioViewModel(ServiceLocator.bleUseCases, context, id) }
            )
            StudioScreen(vm, goBack)
        }
        composable(
            route = NavRoute.ImageReelEditor.route,
            arguments = listOf(navArgument("reelId") { type = NavType.StringType; nullable = true; defaultValue = "" })
        ) { entry ->
            val reelId = entry.arguments?.getString("reelId")?.takeIf { it.isNotBlank() }
            val vm: ImageReelEditorViewModel = viewModel(
                entry,
                factory = factory {
                    ImageReelEditorViewModel(
                        context = context,
                        reelId = reelId,
                        accountId = accountId
                    )
                }
            )
            ImageReelEditorScreen(vm = vm, back = goBack)
        }
        composable(NavRoute.Photo.route) { entry ->
            val vm: UploadViewModel = viewModel(entry, factory = factory { UploadViewModel(ServiceLocator.bleUseCases) })
            PhotoProjectionScreen(
                vm = vm,
                back = goBack,
                onConnectDevice = goConnectDevice,
                marquee = marquee,
                onCreateDiyDesign = { navController.navigate(NavRoute.Studio.create(null)) },
                onOpenMarqueeProfile = { profileId ->
                    navController.navigate(NavRoute.Marquee.create(profileId = profileId, openModal = false))
                },
                onCreateImageReel = { navController.navigate(NavRoute.ImageReelEditor.create(null)) }
            )
        }
        composable(NavRoute.Character.route) { entry ->
            val account = user
            if (account == null) {
                RouteMessage("Đang tải tài khoản…")
            } else {
                val characterIdArg = entry.arguments?.getString("id")
                var characterState by remember(characterIdArg) {
                    mutableStateOf<Resource<CustomerOwnedCharacterResponse>>(Resource.Loading)
                }
                LaunchedEffect(characterIdArg) {
                    val characterId = characterIdArg?.toLongOrNull()
                    characterState = if (characterId == null) {
                        Resource.Error(userError("Không tìm thấy hình này.", "ID character không hợp lệ."))
                    } else {
                        when (val result = ServiceLocator.characterRepository.getOwnedCharacters()) {
                            is Resource.Success -> result.data.firstOrNull { it.characterId == characterId }
                                ?.let { Resource.Success(it) }
                                ?: Resource.Error("Không tìm thấy Character trong Inventory.")
                            is Resource.Error -> Resource.Error(result.message)
                            Resource.Loading -> Resource.Loading
                        }
                    }
                }
                when (val s = characterState) {
                    is Resource.Loading -> RouteMessage("Đang tải Character…")
                    is Resource.Error -> RouteMessage(s.message)
                    is Resource.Success -> {
                        val vm: UploadViewModel = viewModel(
                            entry,
                            factory = factory { UploadViewModel(ServiceLocator.bleUseCases) }
                        )
                        PhotoProjectionScreen(vm, goBack, goConnectDevice, s.data)
                    }
                }
            }
        }
        composable(
            route = NavRoute.Marquee.route,
            arguments = listOf(
                navArgument("profileId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("openModal") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { entry ->
            if (marquee == null) {
                RouteMessage("Đang tải tài khoản…")
            } else {
                val targetProfileId = entry.arguments?.getString("profileId")?.takeIf { it.isNotBlank() }
                val openModal = entry.arguments?.getBoolean("openModal") == true
                val profilesState by marquee.profiles.collectAsState()

                LaunchedEffect(targetProfileId, profilesState.loaded) {
                    if (targetProfileId != null && profilesState.loaded) {
                        if (profilesState.selectedId != targetProfileId && profilesState.entries.any { it.id == targetProfileId }) {
                            marquee.selectProfile(targetProfileId)
                        }
                    } else if (targetProfileId == null) {
                        marquee.clearSelectedProfile()
                    }
                }

                MirageMarqueeScreen(
                    vm = marquee,
                    back = goBack,
                    initialChoosing = openModal && targetProfileId == null
                )
            }
        }
        composable(NavRoute.VehicleSlots.route) { entry ->
            val vm: VehicleSlotsViewModel = viewModel(
                entry,
                factory = factory {
                    VehicleSlotsViewModel(
                        bleUseCases = ServiceLocator.bleUseCases,
                        characterRepository = ServiceLocator.characterRepository,
                        slotStore = ServiceLocator.vehicleSlotPreferencesStore
                    )
                }
            )
            VehicleSlotsScreen(
                vm = vm,
                onBack = goBack,
                onConnectDevice = goConnectDevice
            )
        }
        composable(NavRoute.PanelControl.route) { entry ->
            val id = entry.arguments?.getString("id")
            PanelControlScreen(control, id, goBack, goConnectDevice)
        }
        composable(NavRoute.ClaimDevice.route) { entry ->
            val vm: ClaimDeviceViewModel = viewModel(
                entry,
                factory = factory {
                    ClaimDeviceViewModel(
                        repository = ServiceLocator.deviceClaimRepository,
                        deviceRepository = ServiceLocator.deviceRepository,
                        bleUseCases = ServiceLocator.bleUseCases
                    )
                }
            )
            ClaimDeviceScreen(
                vm = vm,
                back = goBack,
                onFinished = { connected ->
                    ownedDevices.refresh()
                    if (connected) {
                        navController.navigate(NavRoute.PanelControl.create("current")) {
                            popUpTo(NavRoute.ClaimDevice.route) { inclusive = true }
                        }
                    } else {
                        goBack()
                    }
                }
            )
        }
        composable(NavRoute.DeviceInfo.route) { entry ->
            val id = entry.arguments?.getString("id")
            DeviceInfoScreen(
                vm = control,
                ownedDevices = ownedDevices,
                panelId = id,
                back = goBack,
                openPanelControl = { deviceId -> navController.navigate(NavRoute.PanelControl.create(deviceId)) },
                connectDevice = { mac -> scanner.connectDevice(mac) },
                disconnectDevice = { ServiceLocator.bleUseCases.disconnectDevice() }
            )
        }
        composable(NavRoute.StaffOrders.route) { entry ->
            val vm: StaffOrdersViewModel = viewModel(
                entry,
                factory = factory { StaffOrdersViewModel(ServiceLocator.staffOrderRepository) }
            )
            StaffOrdersScreen(
                vm = vm,
                user = user,
                onOpenOrder = { orderId ->
                    navController.navigate(NavRoute.StaffOrderFulfillment.create(orderId))
                },
                onLogout = logout
            )
        }
        composable(NavRoute.StaffOrderFulfillment.route) { entry ->
            val orderId = entry.arguments?.getString("orderId")?.toLongOrNull()
            if (orderId == null) {
                RouteMessage("Mã đơn hàng không hợp lệ.")
            } else {
                val vm: StaffOrderFulfillmentViewModel = viewModel(
                    entry,
                    factory = factory {
                        StaffOrderFulfillmentViewModel(
                            orderId = orderId,
                            repository = ServiceLocator.staffOrderRepository
                        )
                    }
                )
                StaffOrderFulfillmentScreen(
                    vm = vm,
                    onBack = goBack
                )
            }
        }
    }

    if (quotaVm != null && quotaState != null && quotaState.requiresTrim) {
        SubscriptionQuotaTrimScreen(
            state = quotaState,
            onToggleTextProfile = quotaVm::toggleTextProfile,
            onToggleDiyDraft = quotaVm::toggleDiyDraft,
            onConfirmDelete = {
                quotaVm.confirmTrim {
                    marquee?.reloadProfiles()
                    quotaRefreshTick++
                }
            },
            onRecheckPlan = {
                quotaVm.checkQuota(onVerified = onQuotaVerified)
            },
            onLogout = logout
        )
    }

    val currentRoute = currentBackStackEntry?.destination?.route
    val canShowFirmwareModal = quotaState?.requiresTrim != true &&
        currentRoute != NavRoute.Login.route &&
        currentRoute != NavRoute.DeviceInfo.route
    val modalFirmwareNotice = firmwareAutoCheckState?.modalNotice
    if (canShowFirmwareModal && firmwareAutoCheckVm != null && modalFirmwareNotice != null) {
        FirmwareUpdateNoticeModal(
            notice = modalFirmwareNotice,
            totalUpdates = firmwareAutoCheckState.updateCount,
            onUpdateNow = {
                firmwareAutoCheckVm.acknowledgeForNavigation()
                navController.navigate(NavRoute.DeviceInfo.create(modalFirmwareNotice.deviceId)) {
                    launchSingleTop = true
                }
            },
            onDismissLater = {
                firmwareAutoCheckVm.dismissForLater(modalFirmwareNotice)
            }
        )
    }
        }
    }
}

@Composable
private fun HomeRoute(
    navController: NavHostController,
    control: ControlViewModel,
    scanner: ScanViewModel,
    ownedDevices: OwnedDevicesViewModel,
    user: User?,
    marquee: MarqueeViewModel?,
    tab: Int,
    onTabChange: (Int) -> Unit,
    onLogout: () -> Unit,
    onOpenDeviceTab: () -> Unit,
    quotaRefreshKey: Int = 0,
    firmwareUpdatesByDeviceId: Map<String, FirmwareUpdateNotice> = emptyMap(),
    openReelsTrigger: Int = 0,
    openTextProfilesTrigger: Int = 0
) {
    val controlState by control.uiState.collectAsState()
    val connected = controlState.connectionState is ConnectionState.Connected

    MirageHomeScreen(
        control = control,
        scanner = scanner,
        ownedDevices = ownedDevices,
        user = user,
        marquee = marquee,
        openScan = { navController.navigate(NavRoute.Scan.route) },
        openControl = {
            if (connected) {
                navController.navigate(NavRoute.PanelControl.create("current"))
            } else {
                onOpenDeviceTab()
            }
        },
        openCanvas = { navController.navigate(NavRoute.Studio.create(it)) },
        openMarquee = { profileId, openModal ->
            navController.navigate(NavRoute.Marquee.create(profileId = profileId, openModal = openModal))
        },
        openUpload = { navController.navigate(NavRoute.Photo.route) },
        openVehicleSlots = { navController.navigate(NavRoute.VehicleSlots.route) },
        openImageReelEditor = { reelId -> navController.navigate(NavRoute.ImageReelEditor.create(reelId)) },
        logout = onLogout,
        openEffect = { navController.navigate(NavRoute.Effect.route) },
        openClaimDevice = { navController.navigate(NavRoute.ClaimDevice.route) },
        openDeviceInfo = { id -> navController.navigate(NavRoute.DeviceInfo.create(id)) },
        selectedTab = tab,
        onTabSelected = onTabChange,
        quotaRefreshKey = quotaRefreshKey,
        firmwareUpdatesByDeviceId = firmwareUpdatesByDeviceId,
        openReelsTrigger = openReelsTrigger,
        openTextProfilesTrigger = openTextProfilesTrigger
    )
}

@Composable
private fun RouteMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text)
    }
}