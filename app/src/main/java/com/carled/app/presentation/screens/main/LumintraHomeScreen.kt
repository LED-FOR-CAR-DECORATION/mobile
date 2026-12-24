package com.carled.app.presentation.screens.main

import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userText
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BurstMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.carled.app.presentation.guide.GuideOverlayHost
import com.carled.app.presentation.guide.GuidePassthroughId
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.UserGuideHostContainer
import com.carled.app.presentation.guide.guidePassthrough
import com.carled.app.presentation.guide.guideTarget
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carled.app.R
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.ble.bleScanPermissions
import com.carled.app.data.local.ImageReel
import com.carled.app.data.local.ImageReelStore
import com.carled.app.domain.model.MarqueeLayout
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.User
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.model.device.isValidDeviceName
import com.carled.app.presentation.components.DeviceSection
import com.carled.app.presentation.components.EmptyRow
import com.carled.app.presentation.components.GuideRow
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardNavBar
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.HardTextField
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.components.sectionSurface
import com.carled.app.presentation.screens.commission.CommissionScreen
import com.carled.app.presentation.screens.control.ControlViewModel
import com.carled.app.presentation.screens.control.FirmwareUpdateNotice
import com.carled.app.presentation.screens.control.MirageControlScreen
import com.carled.app.presentation.screens.control.OwnedDevicesUiState
import com.carled.app.presentation.screens.control.OwnedDevicesViewModel
import com.carled.app.presentation.screens.library.ContentLibraryScreen as LibraryContentLibraryScreen
import com.carled.app.presentation.screens.library.ContentLibraryViewModel as LibraryContentLibraryViewModel
import com.carled.app.presentation.screens.library.SavedDraftCell
import com.carled.app.presentation.screens.marquee.CrispMatrixCanvas
import com.carled.app.presentation.screens.marquee.MarqueeUiState
import com.carled.app.presentation.screens.marquee.MarqueeViewModel
import com.carled.app.presentation.screens.marquee.TextProfilesState
import com.carled.app.presentation.screens.profile.ChangePasswordViewModel
import com.carled.app.presentation.screens.profile.EditProfileViewModel
import com.carled.app.presentation.screens.profile.MirageChangePasswordScreen
import com.carled.app.presentation.screens.profile.MirageEditProfileScreen
import com.carled.app.presentation.screens.profile.MirageProfileScreen
import com.carled.app.presentation.screens.reel.ImageReelProjector
import com.carled.app.presentation.screens.scan.ScanViewModel
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val HOME_TAB_HOME = 0
const val HOME_TAB_LIBRARY = 1
const val HOME_TAB_CONTROL = 2
const val HOME_TAB_COMMISSION = 3
const val HOME_TAB_ACCOUNT = 4

private fun Modifier.hardOffsetShadow(
    offset: Dp = HardStyle.CardOffset,
    shadowColor: Color = GreenDark
): Modifier = this
    .drawBehind {
        val ox = offset.toPx()
        val oy = offset.toPx()
        drawRect(
            color = shadowColor,
            topLeft = Offset(ox, oy),
            size = Size(
                (size.width - ox).coerceAtLeast(0f),
                (size.height - oy).coerceAtLeast(0f)
            )
        )
    }
    .padding(end = offset, bottom = offset)

@Composable
fun MirageHomeScreen(
    control: ControlViewModel,
    scanner: ScanViewModel,
    ownedDevices: OwnedDevicesViewModel,
    user: User?,
    marquee: MarqueeViewModel?,
    openScan: () -> Unit,
    openControl: () -> Unit,
    openCanvas: (String?) -> Unit,
    openMarquee: (String?, Boolean) -> Unit,
    logout: () -> Unit,
    openUpload: () -> Unit = {},
    openVehicleSlots: () -> Unit = {},
    openImageReelEditor: (String?) -> Unit = {},
    openEffect: () -> Unit = {},
    openEditProfile: () -> Unit = {},
    openClaimDevice: () -> Unit = {},
    openDeviceInfo: (String) -> Unit = {},
    initialTab: Int = HOME_TAB_HOME,
    selectedTab: Int? = null,
    onTabSelected: ((Int) -> Unit)? = null,
    quotaRefreshKey: Int = 0,
    firmwareUpdatesByDeviceId: Map<String, FirmwareUpdateNotice> = emptyMap(),
    openReelsTrigger: Int = 0,
    openTextProfilesTrigger: Int = 0
) {
    var localTab by rememberSaveable { mutableIntStateOf(initialTab) }
    val tab = selectedTab ?: localTab
    val setTab: (Int) -> Unit = { newTab ->
        localTab = newTab
        onTabSelected?.invoke(newTab)
    }

    BackHandler(enabled = tab == HOME_TAB_COMMISSION) { setTab(HOME_TAB_HOME) }
    var showChangePassword by remember { mutableStateOf(false) }
    BackHandler(enabled = showChangePassword) { showChangePassword = false }
    var showEditProfile by remember { mutableStateOf(false) }
    BackHandler(enabled = showEditProfile) { showEditProfile = false }

    var showDeviceDrawer by remember { mutableStateOf(false) }
    var deviceDrawerPrompt by remember { mutableStateOf<String?>(null) }
    var pendingLedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var showTextProfiles by rememberSaveable { mutableStateOf(false) }
    var showDesignDrafts by remember { mutableStateOf(false) }
    var showImageReels by remember { mutableStateOf(false) }
    var draftsRefreshKey by remember { mutableIntStateOf(0) }
    var projectingReelName by remember { mutableStateOf<String?>(null) }
    var reelFeedback by remember { mutableStateOf<String?>(null) }
    val reelScope = rememberCoroutineScope()

    fun projectImageReel(reel: ImageReel) {
        if (projectingReelName != null) return
        projectingReelName = reel.name
        reelFeedback = "Đang gửi cuộn \"${reel.name}\" (${reel.slides.size} ảnh)…"
        reelScope.launch {
            val result = ImageReelProjector.project(reel, ServiceLocator.bleUseCases)
            projectingReelName = null
            reelFeedback = result.fold(
                onSuccess = { it },
                onFailure = { it.userMessage("Không thể chiếu cuộn ảnh. Hãy thử lại.") }
            )
        }
    }

    fun dismissDeviceDrawer() {
        showDeviceDrawer = false
        deviceDrawerPrompt = null
        pendingLedAction = null
    }

    BackHandler(enabled = showDeviceDrawer) { dismissDeviceDrawer() }
    BackHandler(enabled = showTextProfiles && !showDeviceDrawer) { showTextProfiles = false }

    LaunchedEffect(tab) {
        if (tab != HOME_TAB_HOME) {
            showTextProfiles = false
            showDesignDrafts = false
            showImageReels = false
        }
    }

    LaunchedEffect(openReelsTrigger) {
        if (openReelsTrigger > 0) {
            draftsRefreshKey++
            reelFeedback = null
            showImageReels = true
        }
    }

    LaunchedEffect(openTextProfilesTrigger) {
        if (openTextProfilesTrigger > 0) {
            showTextProfiles = true
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                draftsRefreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var confirmDisconnect by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val renameScope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf(false) }
    var renameError by remember { mutableStateOf<String?>(null) }
    val connectionState by control.connectionState.collectAsState()
    val ledState by control.ledState.collectAsState()
    val feedbackMessage by control.feedbackMessage.collectAsState()
    val devicesState by ownedDevices.uiState.collectAsState()
    val device = connectionState as? ConnectionState.Connected
    val alias = device?.deviceName ?: "CarLED-Ambient"
    var draftName by remember { mutableStateOf(alias) }

    val blePermissions = remember { bleScanPermissions() }
    var pendingPermissionMac by remember { mutableStateOf<String?>(null) }
    var connectingMac by remember { mutableStateOf<String?>(null) }
    var connectError by remember { mutableStateOf<String?>(null) }

    fun dialMac(mac: String) {
        connectError = null
        connectingMac = mac
        scanner.connectDevice(mac)
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val mac = pendingPermissionMac
        pendingPermissionMac = null
        if (result.values.all { it } && mac != null) {
            dialMac(mac)
        } else {
            connectError = "Cần cấp quyền Thiết bị ở gần (Bluetooth) để kết nối LED."
        }
    }

    fun connectDirectly(mac: String) {
        if (mac.isBlank()) {
            connectError = "Thiết bị chưa có địa chỉ Bluetooth."
            return
        }
        val granted = blePermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) {
            dialMac(mac)
        } else {
            pendingPermissionMac = mac
            blePermissionLauncher.launch(blePermissions)
        }
    }

    LaunchedEffect(connectionState) {
        when (val s = connectionState) {
            is ConnectionState.Connected -> {
                connectingMac = null
                connectError = null
                val pending = pendingLedAction
                if (pending != null) {
                    pendingLedAction = null
                    deviceDrawerPrompt = null
                    showDeviceDrawer = false
                    pending()
                }
            }
            is ConnectionState.Error -> {
                connectingMac = null
                connectError = s.message
            }
            ConnectionState.Disconnected -> {
                connectingMac = null
            }
            ConnectionState.Connecting,
            ConnectionState.Scanning -> Unit
        }
    }

    fun requireLedConnected(action: () -> Unit) {
        if (connectionState is ConnectionState.Connected) {
            action()
        } else {
            pendingLedAction = action
            deviceDrawerPrompt = "Vui lòng kết nối LED trước"
            connectError = null
            if (devicesState !is OwnedDevicesUiState.Loaded) {
                ownedDevices.refresh()
            }
            showDeviceDrawer = true
        }
    }

    val changePasswordViewModel: ChangePasswordViewModel? = remember(user?.email) {
        user?.email?.takeIf { it.isNotBlank() }?.let { email ->
            ChangePasswordViewModel(
                userEmail = email,
                forgotPasswordUseCase = ServiceLocator.forgotPasswordUseCase,
                resetPasswordUseCase = ServiceLocator.resetPasswordUseCase
            )
        }
    }

    val editProfileViewModel: EditProfileViewModel? = remember(user?.id) {
        user?.let {
            EditProfileViewModel(
                user = it,
                updateProfileUseCase = ServiceLocator.updateProfileUseCase,
                userPreferences = ServiceLocator.userPreferences,
                updateProfileCoverUseCase = ServiceLocator.updateProfileCoverUseCase,
                mediaRepository = ServiceLocator.mediaRepository
            )
        }
    }
    LaunchedEffect(user) {
        user?.let { editProfileViewModel?.syncFromUpstream(it) }
    }

    val profilesFlow = remember(marquee) { marquee?.profiles ?: MutableStateFlow(TextProfilesState()).asStateFlow() }
    val profilesState by profilesFlow.collectAsState()
    val marqueeUiFlow = remember(marquee) { marquee?.uiState ?: MutableStateFlow(MarqueeUiState()).asStateFlow() }
    val marqueeUiState by marqueeUiFlow.collectAsState()

    val allowedProfiles = remember(profilesState.entries, profilesState.plan.limit) {
        profilesState.entries.take(profilesState.plan.limit.coerceAtLeast(0))
    }
    val canCreateProfile = marquee != null && allowedProfiles.size < profilesState.plan.limit
    val guideController = LocalUserGuideController.current

    val isHomeSurfaceVisible = tab == HOME_TAB_HOME &&
        !showDeviceDrawer &&
        !showDesignDrafts &&
        !showTextProfiles &&
        !showImageReels

    LaunchedEffect(guideController, isHomeSurfaceVisible, showTextProfiles, showDeviceDrawer, device) {
        val nextContext = when {
            showDeviceDrawer && device == null -> GuideScreenContext.DEVICE_CONNECT_DRAWER
            showTextProfiles -> GuideScreenContext.TEXT_PROFILES_LIST
            isHomeSurfaceVisible -> GuideScreenContext.HOME
            else -> GuideScreenContext.NONE
        }
        guideController?.setActivityScreenContext(nextContext)
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                HardNavBar(
                    selectedIndex = tab,
                    onTabSelected = setTab,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            },
            containerColor = MirageBackground
        ) { padding ->
            when (tab) {
                HOME_TAB_HOME -> {
                    Box(Modifier.padding(padding).fillMaxSize()) {
                        WindowFrame(
                            title = "Trang chủ",
                            onClose = null,
                            trailingAction = if (guideController != null) {
                                {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .background(GreenLight)
                                            .border(0.75.dp, Ink)
                                            .clickable {
                                                if (guideController.isActive) guideController.stop()
                                                else guideController.start()
                                            }
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                            contentDescription = "Hướng dẫn",
                                            tint = Ink,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Hướng dẫn",
                                            color = Ink,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            } else null,
                            compact = true,
                            fillContent = true,
                            scrollable = false,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 1. Official Lumintra Logo
                                HomeLogoHeader(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.24f)
                                )

                                // 2. Thiết bị của tôi (sharp corners + offset shadow)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hardOffsetShadow()
                                ) {
                                    DeviceSection(
                                        title = "Thiết bị của tôi",
                                        showRedDot = firmwareUpdatesByDeviceId.isNotEmpty(),
                                        badgeLabel = if (firmwareUpdatesByDeviceId.isNotEmpty()) "Firmware mới" else null
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (device == null) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .flatSurface(
                                                            color = Cream,
                                                            borderWidth = 2.dp,
                                                            cornerRadius = 0.dp
                                                        )
                                                        .clickable {
                                                            deviceDrawerPrompt = null
                                                            pendingLedAction = null
                                                            showDeviceDrawer = true
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(38.dp)
                                                            .flatSurface(
                                                                color = GreenLight,
                                                                borderWidth = 1.5.dp,
                                                                cornerRadius = 0.dp
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Devices,
                                                            contentDescription = null,
                                                            tint = Ink,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Thiết bị đã kết nối",
                                                            color = Ink,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = if (connectionState is ConnectionState.Connecting) {
                                                                "Đang kết nối…"
                                                            } else {
                                                                "Chưa kết nối · Nhấn để kết nối LED"
                                                            },
                                                            color = MirageMuted,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            } else {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .flatSurface(
                                                            color = Cream,
                                                            borderWidth = 1.5.dp,
                                                            cornerRadius = 0.dp
                                                        )
                                                        .clickable(onClick = openControl)
                                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(38.dp)
                                                            .flatSurface(
                                                                color = GreenLight,
                                                                borderWidth = 1.5.dp,
                                                                cornerRadius = 0.dp
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Devices,
                                                            contentDescription = null,
                                                            tint = Ink,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            text = device.deviceName,
                                                            color = Ink,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "● Đã kết nối · ${if (ledState.isPowerOn) "Đang bật" else "Đang tắt"} · Nhấn để điều khiển",
                                                            color = GreenDark,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .guideTarget(GuideTargetId.HOME_DEVICE_ACTIONS),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                HomeDeviceQuickAction(
                                                    label = "Thêm thiết bị",
                                                    icon = {
                                                        Icon(
                                                            imageVector = Icons.Default.Add,
                                                            contentDescription = null,
                                                            tint = Ink,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    onClick = openClaimDevice,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                HomeDeviceQuickAction(
                                                    label = "Danh sách LED",
                                                    icon = {
                                                        Icon(
                                                            imageVector = Icons.Default.Devices,
                                                            contentDescription = null,
                                                            tint = GreenDark,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    onClick = {
                                                        deviceDrawerPrompt = null
                                                        pendingLedAction = null
                                                        showDeviceDrawer = true
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // 3. Các chức năng của thiết bị (boxed section with hard offset shadow & 0dp corners)
                                val ledScreenBitmap = ImageBitmap.imageResource(R.drawable.ic_pixelperfect_ledscreen)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.76f)
                                        .hardOffsetShadow()
                                        .sectionSurface(
                                            color = Green,
                                            borderWidth = 2.dp,
                                            cornerRadius = 0.dp
                                        )
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Các chức năng của thiết bị",
                                        color = Ink,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .guideTarget(GuideTargetId.HOME_FEATURE_GRID),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            HomeFeatureTile(
                                                label = "Chiếu ảnh",
                                                onClick = { requireLedConnected(openUpload) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Slideshow,
                                                    contentDescription = "Chiếu ảnh",
                                                    tint = Ink,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            HomeFeatureTile(
                                                label = "Thiết kế",
                                                onClick = {
                                                    draftsRefreshKey++
                                                    showDesignDrafts = true
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                Image(
                                                    painter = painterResource(R.drawable.ic_pen_mode),
                                                    contentDescription = "Thiết kế",
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            HomeFeatureTile(
                                                label = "Mẫu chữ",
                                                onClick = { showTextProfiles = true },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                Image(
                                                    painter = painterResource(R.drawable.ic_pixel_perfect_abc),
                                                    contentDescription = "Mẫu chữ",
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                            HomeFeatureTile(
                                                label = "Đơn sắc",
                                                onClick = { requireLedConnected(openEffect) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                Image(
                                                    painter = BitmapPainter(ledScreenBitmap, filterQuality = FilterQuality.None),
                                                    contentDescription = "Đơn sắc",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            HomeFeatureTile(
                                                label = "Tín hiệu xe",
                                                onClick = {
                                                    if (guideController?.isActive == true) {
                                                        openVehicleSlots()
                                                    } else {
                                                        requireLedConnected(openVehicleSlots)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DirectionsCar,
                                                    contentDescription = "Tín hiệu xe",
                                                    tint = Ink,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            HomeFeatureTile(
                                                label = "Giọng nói",
                                                onClick = {
                                                    val intent = android.content.Intent(
                                                        context,
                                                        com.carled.app.presentation.voice.VoiceCommandActivity::class.java
                                                    ).apply {
                                                        putExtra(
                                                            com.carled.app.presentation.voice.VoiceCommandActivity.EXTRA_GUIDE_MODE,
                                                            guideController?.isActive == true
                                                        )
                                                    }
                                                    context.startActivity(intent)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                Image(
                                                    painter = painterResource(R.drawable.ic_mic_led),
                                                    contentDescription = "Giọng nói",
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            HomeFeatureTile(
                                                label = "Cuộn ảnh",
                                                onClick = {
                                                    draftsRefreshKey++
                                                    reelFeedback = null
                                                    showImageReels = true
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.BurstMode,
                                                    contentDescription = "Cuộn ảnh",
                                                    tint = Ink,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HOME_TAB_LIBRARY -> {
                    val libraryKey = user?.id ?: ""
                    val libraryViewModel: LibraryContentLibraryViewModel = viewModel(
                        key = "contentLibrary:$libraryKey",
                        factory = remember {
                            object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    return LibraryContentLibraryViewModel() as T
                                }
                            }
                        }
                    )
                    Box(Modifier.padding(padding).fillMaxSize()) {
                        LibraryContentLibraryScreen(
                            viewModel = libraryViewModel,
                            openCanvas = openCanvas,
                            back = { setTab(HOME_TAB_HOME) },
                            draftsRefreshKey = draftsRefreshKey + quotaRefreshKey,
                            requireLed = { action -> requireLedConnected(action) }
                        )
                    }
                }
                HOME_TAB_CONTROL -> {
                    Box(Modifier.padding(padding).fillMaxSize()) {
                        MirageControlScreen(
                            vm = control,
                            ownedDevices = ownedDevices,
                            back = { setTab(HOME_TAB_HOME) },
                            scanner = openScan,
                            openClaimDevice = openClaimDevice,
                            openDeviceInfo = openDeviceInfo,
                            firmwareUpdatesByDeviceId = firmwareUpdatesByDeviceId
                        )
                    }
                }
                HOME_TAB_ACCOUNT -> {
                    Box(Modifier.padding(padding).fillMaxSize()) {
                        when {
                            showChangePassword && changePasswordViewModel != null -> {
                                MirageChangePasswordScreen(
                                    vm = changePasswordViewModel,
                                    back = { showChangePassword = false }
                                )
                            }
                            showEditProfile && editProfileViewModel != null -> {
                                MirageEditProfileScreen(
                                    vm = editProfileViewModel,
                                    back = { showEditProfile = false }
                                )
                            }
                            else -> {
                                MirageProfileScreen(
                                    user = user,
                                    back = { setTab(HOME_TAB_HOME) },
                                    onOpenLibraryTab = { setTab(HOME_TAB_LIBRARY) },
                                    onOpenAccountSecurity = {
                                        if (changePasswordViewModel != null) showChangePassword = true
                                    },
                                    onOpenEditProfile = {
                                        if (editProfileViewModel != null) {
                                            showEditProfile = true
                                        } else {
                                            openEditProfile()
                                        }
                                    },
                                    onLogout = { scanner.disconnectDevice(); logout() }
                                )
                            }
                        }
                    }
                }
                HOME_TAB_COMMISSION -> {
                    user?.let { CommissionScreen(it, Modifier.padding(padding), back = { setTab(HOME_TAB_HOME) }) }
                }
            }
        }

        if (showDesignDrafts) {
            DesignDraftsModal(
                refreshKey = draftsRefreshKey + quotaRefreshKey,
                onClose = { showDesignDrafts = false },
                onCreateNew = {
                    showDesignDrafts = false
                    openCanvas(null)
                },
                onOpenDraft = { draftId ->
                    showDesignDrafts = false
                    openCanvas(draftId)
                }
            )
        }

        if (showImageReels) {
            ImageReelsModal(
                refreshKey = draftsRefreshKey + quotaRefreshKey,
                projectingReelName = projectingReelName,
                feedbackMessage = reelFeedback,
                onClose = { showImageReels = false },
                onCreateNew = {
                    showImageReels = false
                    openImageReelEditor(null)
                },
                onEditReel = { reelId ->
                    showImageReels = false
                    openImageReelEditor(reelId)
                },
                onProjectReel = { reel ->
                    if (device == null) {
                        showImageReels = false
                        requireLedConnected { projectImageReel(reel) }
                    } else {
                        projectImageReel(reel)
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = showTextProfiles,
            enter = slideInHorizontally(animationSpec = tween(240)) { it },
            exit = slideOutHorizontally(animationSpec = tween(200)) { it },
            modifier = Modifier.fillMaxSize()
        ) {
            TextProfilesSlideScreen(
                marquee = marquee,
                marqueeUiState = marqueeUiState,
                profilesState = profilesState,
                allowedProfiles = allowedProfiles,
                canCreateProfile = canCreateProfile,
                isConnected = device != null,
                feedbackMessage = marqueeUiState.feedbackMessage ?: feedbackMessage,
                onClose = { showTextProfiles = false },
                onEditProfile = { profileId ->
                    marquee?.selectProfile(profileId)
                    openMarquee(profileId, false)
                },
                onOpenCreatedProfile = { profileId ->
                    openMarquee(profileId, false)
                },
                onProjectProfile = { profile, durationSeconds ->
                    requireLedConnected {
                        marquee?.projectProfile(profile.id, durationSeconds)
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = showDeviceDrawer,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { dismissDeviceDrawer() }
            )
        }

        AnimatedVisibility(
            visible = showDeviceDrawer,
            enter = slideInHorizontally(animationSpec = tween(260)) { it },
            exit = slideOutHorizontally(animationSpec = tween(220)) { it },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            ConnectedDevicesSlidePanel(
                promptMessage = deviceDrawerPrompt,
                connectedDevice = device,
                connectingMac = connectingMac,
                connectError = connectError,
                ledPowerOn = ledState.isPowerOn,
                ledModeName = ledState.currentMode.displayName,
                devicesState = devicesState,
                firmwareUpdatesByDeviceId = firmwareUpdatesByDeviceId,
                feedbackMessage = feedbackMessage,
                onClose = ::dismissDeviceDrawer,
                onAddDevice = {
                    dismissDeviceDrawer()
                    openClaimDevice()
                },
                onConnectDevice = ::connectDirectly,
                onDisconnectDevice = { scanner.disconnectDevice() },
                onOpenControl = {
                    dismissDeviceDrawer()
                    openControl()
                },
                onOpenDeviceInfo = { deviceId ->
                    dismissDeviceDrawer()
                    openDeviceInfo(deviceId)
                },
                onOpenBluetoothHelp = { help = true }
            )
        }
    }

    if (confirmDisconnect) AlertDialog(
        onDismissRequest = { confirmDisconnect = false },
        title = { Text("Ngắt kết nối LED?") },
        confirmButton = {
            TextButton(onClick = { scanner.disconnectDevice(); confirmDisconnect = false }) { Text("Ngắt kết nối") }
        },
        dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Hủy") } }
    )
    if (rename) AlertDialog(
        onDismissRequest = { if (!renaming) rename = false },
        title = { Text("Tên Bluetooth của LED") },
        text = {
            Column {
                OutlinedTextField(
                    draftName,
                    { draftName = it; renameError = null },
                    enabled = !renaming,
                    singleLine = true,
                    label = { Text("Tên thiết bị") },
                    supportingText = { Text(userText("Tối đa 29 ký tự (ít hơn nếu có dấu)", "Tối đa 29 byte UTF-8 · Lưu trực tiếp trên LED")) }
                )
                renameError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !renaming && device != null && isValidDeviceName(draftName),
                onClick = {
                    renaming = true
                    renameScope.launch {
                        try {
                            control.renameDevice(draftName); rename = false
                        } catch (e: CancellationException) {
                            if (e is kotlinx.coroutines.TimeoutCancellationException) {
                                renameError = "LED chưa xác nhận. Kiểm tra kết nối và cập nhật firmware LED."
                            } else {
                                throw e
                            }
                        } catch (e: Exception) {
                            renameError = if (e is kotlinx.coroutines.TimeoutCancellationException) {
                                "LED chưa xác nhận. Kiểm tra kết nối và cập nhật firmware LED."
                            } else {
                                e.userMessage("Không đổi được tên. Hãy thử lại.")
                            }
                        } finally {
                            renaming = false
                        }
                    }
                }
            ) { Text(if (renaming) "Đang lưu…" else "Lưu trên LED") }
        },
        dismissButton = { TextButton(enabled = !renaming, onClick = { rename = false }) { Text("Hủy") } }
    )
    if (help) AlertDialog(
        onDismissRequest = { help = false },
        title = { Text("Kết nối Bluetooth") },
        text = {
            Text(
                userText(
                    "Bật nguồn LED và Bluetooth trên điện thoại. Khi được hỏi, hãy cho phép ứng dụng tìm Thiết bị ở gần (máy cũ hơn sẽ hỏi quyền Vị trí). Đặt điện thoại gần LED rồi chọn Thêm thiết bị. Điều khiển LED không cần Internet.",
                    "Bật nguồn LED và Bluetooth trên điện thoại. Android 12 trở lên cần quyền Thiết bị ở gần; Android cũ hơn cần quyền Vị trí để quét BLE. Đặt điện thoại gần LED rồi chọn Thêm thiết bị. Điều khiển BLE không cần Internet."
                )
            )
        },
        confirmButton = { TextButton(onClick = { help = false }) { Text("Đã hiểu") } }
    )
}

@Composable
private fun HomeLogoHeader(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_lumintra_logo),
            contentDescription = "Lumintra",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun HomeDeviceQuickAction(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(42.dp)
            .hardSurface(
                color = Cream,
                offset = HardStyle.SmallOffset,
                borderWidth = HardStyle.Border,
                shadowColor = GreenDark,
                cornerRadius = 0.dp
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeFeatureTile(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .hardSurface(
                color = Cream,
                offset = HardStyle.SmallOffset,
                borderWidth = HardStyle.Border,
                shadowColor = GreenDark,
                cornerRadius = 0.dp
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .flatSurface(
                    color = GreenLight,
                    borderWidth = 1.5.dp,
                    cornerRadius = 0.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 14.sp,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ConnectedDevicesSlidePanel(
    promptMessage: String?,
    connectedDevice: ConnectionState.Connected?,
    connectingMac: String?,
    connectError: String?,
    ledPowerOn: Boolean,
    ledModeName: String,
    devicesState: OwnedDevicesUiState,
    firmwareUpdatesByDeviceId: Map<String, FirmwareUpdateNotice>,
    feedbackMessage: String?,
    onClose: () -> Unit,
    onAddDevice: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnectDevice: () -> Unit,
    onOpenControl: () -> Unit,
    onOpenDeviceInfo: (String) -> Unit,
    onOpenBluetoothHelp: () -> Unit
) {
    val connectedMac = connectedDevice?.deviceAddress

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.88f)
            .widthIn(max = 380.dp)
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(
            title = "Thiết bị đã kết nối",
            onClose = onClose,
            compact = true,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                promptMessage?.let { prompt ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .flatSurface(color = Color(0xFFFFF1C2), borderWidth = 2.dp)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = prompt,
                            color = Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                HardButton(
                    text = "+ Thêm thiết bị",
                    onClick = onAddDevice,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE)
                )

                if (connectedDevice != null) {
                    DeviceSection(title = "Đang kết nối") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .flatSurface(color = Cream, borderWidth = 2.5.dp)
                                    .clickable(onClick = onOpenControl)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = connectedDevice.deviceName,
                                        color = Ink,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "● Đã kết nối · ${if (ledPowerOn) "Bật" else "Tắt"} · $ledModeName",
                                        color = GreenDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Nhấn vào khung để điều khiển",
                                        color = MirageMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            HardButton(
                                text = "Ngắt kết nối",
                                onClick = onDisconnectDevice,
                                filled = false,
                                shadowOffset = HardStyle.SmallOffset,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .guideTarget(GuideTargetId.DEVICE_DRAWER_LIST)
                ) {
                    DeviceSection(title = "Danh sách thiết bị") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                        when (devicesState) {
                            is OwnedDevicesUiState.Loading -> EmptyRow("Đang tải danh sách thiết bị…")
                            is OwnedDevicesUiState.Error -> EmptyRow(devicesState.message)
                            is OwnedDevicesUiState.Loaded -> {
                                if (devicesState.devices.isEmpty()) {
                                    EmptyRow("Chưa có thiết bị nào. Nhấn \"+ Thêm thiết bị\" để quét mã QR và thêm LED.")
                                } else {
                                    val orderedDevices = remember(devicesState.devices, connectedMac) {
                                        if (connectedMac == null) {
                                            devicesState.devices
                                        } else {
                                            val inUse = devicesState.devices.filter { it.macAddress == connectedMac }
                                            val rest = devicesState.devices.filterNot { it.macAddress == connectedMac }
                                            inUse + rest
                                        }
                                    }
                                    orderedDevices.forEach { item ->
                                        val isConnectedDevice = connectedMac != null && item.macAddress == connectedMac
                                        val isConnectingThis = connectingMac != null && item.macAddress.equals(connectingMac, ignoreCase = true)
                                        val canConnect = connectedMac == null && connectingMac == null && item.macAddress.isNotBlank()
                                        val firmwareNotice = firmwareUpdatesByDeviceId[item.id]
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .flatSurface(color = Cream)
                                                .clickable {
                                                    if (isConnectedDevice && firmwareNotice == null) onOpenControl() else onOpenDeviceInfo(item.id)
                                                }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = item.deviceName,
                                                        color = Ink,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (firmwareNotice != null) {
                                                        Box(
                                                            Modifier
                                                                .size(9.dp)
                                                                .background(ErrorRed, CircleShape)
                                                                .border(1.dp, Ink, CircleShape)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = when {
                                                        firmwareNotice != null -> "Có firmware mới v${firmwareNotice.targetVersion} · Nhấn để cập nhật"
                                                        isConnectedDevice -> "● Đã kết nối Bluetooth"
                                                        isConnectingThis -> "Đang kết nối…"
                                                        else -> "Nhấn để xem chi tiết"
                                                    },
                                                    color = when {
                                                        firmwareNotice != null -> ErrorRed
                                                        isConnectedDevice -> GreenDark
                                                        else -> MirageMuted
                                                    },
                                                    fontSize = 12.sp,
                                                    fontWeight = if (firmwareNotice != null) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            if (isConnectedDevice) {
                                                Box(
                                                    modifier = Modifier
                                                        .flatSurface(color = GreenLight, borderWidth = 1.5.dp)
                                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "Đã kết nối",
                                                        color = GreenDark,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .alpha(if (canConnect || isConnectingThis) 1f else 0.45f)
                                                        .hardSurface(
                                                            color = if (canConnect || isConnectingThis) GreenLight else MirageMuted.copy(alpha = 0.25f),
                                                            offset = 3.dp,
                                                            borderWidth = 2.dp
                                                        )
                                                        .clickable(enabled = canConnect) {
                                                            onConnectDevice(item.macAddress)
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isConnectingThis) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(14.dp),
                                                            color = Ink,
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Text(
                                                            text = "Kết nối",
                                                            color = Ink,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }

                connectError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                GuideRow(text = "Hướng dẫn Bluetooth", onClick = onOpenBluetoothHelp)

                feedbackMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DesignDraftsModal(
    refreshKey: Int,
    onClose: () -> Unit,
    onCreateNew: () -> Unit,
    onOpenDraft: (String) -> Unit
) {
    val context = LocalContext.current
    val activeAccountId = ServiceLocator.userPreferences.getUserId()
    val draftStore = remember(context, activeAccountId) {
        PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider, activeAccountId)
    }
    val diyPlan = remember(refreshKey, activeAccountId) { draftStore.plan() }
    val drafts = remember(refreshKey, activeAccountId) {
        runCatching { draftStore.drafts() }.getOrDefault(emptyList())
    }
    val atLimit = drafts.size >= diyPlan.limit
    var limitError by remember(refreshKey) { mutableStateOf<String?>(null) }

    val guideController = LocalUserGuideController.current
    LaunchedEffect(guideController) {
        guideController?.setDialogScreenContext(GuideScreenContext.DESIGN_DRAFTS_MODAL)
    }
    DisposableEffect(guideController) {
        onDispose { guideController?.setDialogScreenContext(null) }
    }
    val isDialogGuideActive = guideController?.activeSpecFor(GuideOverlayHost.DESIGN_DIALOG) != null

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        UserGuideHostContainer(
            controller = guideController,
            host = GuideOverlayHost.DESIGN_DIALOG,
            modifier = Modifier.fillMaxSize()
        ) {
            if (!isDialogGuideActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onClose)
                )
            }
            WindowFrame(
                title = "Thiết kế",
                onClose = onClose,
                guideHost = GuideOverlayHost.DESIGN_DIALOG,
                compact = true,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .heightIn(max = 560.dp),
                footer = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        limitError?.let { msg ->
                            Text(
                                text = msg,
                                color = ErrorRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        HardButton(
                            text = "+ Tạo mới",
                            onClick = {
                                if (atLimit) {
                                    limitError = "Đã đạt tối đa ${diyPlan.limit} ảnh DIY của gói ${diyPlan.title}. Xóa bớt ảnh cũ hoặc nâng cấp gói hội viên."
                                } else {
                                    limitError = null
                                    onCreateNew()
                                }
                            },
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .guideTarget(GuideTargetId.DESIGN_CREATE_NEW, host = GuideOverlayHost.DESIGN_DIALOG)
                        )
                    }
                }
            ) {
                Text(
                    text = "Ảnh đã vẽ (${drafts.size}/${diyPlan.limit}) · ${diyPlan.title}",
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                if (drafts.isEmpty()) {
                    EmptyRow("Chưa có ảnh đã vẽ. Nhấn \"+ Tạo mới\" để bắt đầu.")
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE, host = GuideOverlayHost.DESIGN_DIALOG),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        drafts.chunked(2).forEach { rowDrafts ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowDrafts.forEach { draft ->
                                    SavedDraftCell(
                                        draft = draft,
                                        onClick = { onOpenDraft(draft.id) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(0.95f)
                                    )
                                }
                                if (rowDrafts.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageReelsModal(
    refreshKey: Int,
    projectingReelName: String?,
    feedbackMessage: String?,
    onClose: () -> Unit,
    onCreateNew: () -> Unit,
    onEditReel: (String) -> Unit,
    onProjectReel: (ImageReel) -> Unit
) {
    val context = LocalContext.current
    val activeAccountId = ServiceLocator.userPreferences.getUserId()
    val reelStore = remember(context, activeAccountId) {
        ImageReelStore(context, activeAccountId)
    }
    var localRefresh by remember { mutableIntStateOf(0) }
    val reels = remember(refreshKey, localRefresh, activeAccountId) {
        runCatching { reelStore.reels() }.getOrDefault(emptyList())
    }
    val atLimit = reels.size >= ImageReelStore.MAX_REELS
    var limitError by remember(refreshKey, localRefresh) { mutableStateOf<String?>(null) }

    val guideController = LocalUserGuideController.current
    LaunchedEffect(guideController) {
        guideController?.setDialogScreenContext(GuideScreenContext.REELS_MODAL)
    }
    DisposableEffect(guideController) {
        onDispose { guideController?.setDialogScreenContext(null) }
    }
    val isDialogGuideActive = guideController?.activeSpecFor(GuideOverlayHost.REEL_DIALOG) != null

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        UserGuideHostContainer(
            controller = guideController,
            host = GuideOverlayHost.REEL_DIALOG,
            modifier = Modifier.fillMaxSize()
        ) {
            if (!isDialogGuideActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onClose)
                )
            }
            WindowFrame(
                title = "Cuộn ảnh",
                onClose = onClose,
                guideHost = GuideOverlayHost.REEL_DIALOG,
                compact = true,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .heightIn(max = 580.dp),
                footer = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        limitError?.let { msg ->
                            Text(
                                text = msg,
                                color = ErrorRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        HardButton(
                            text = "+ Tạo mới",
                            onClick = {
                                if (atLimit) {
                                    limitError = "Đã đạt tối đa ${ImageReelStore.MAX_REELS} cuộn ảnh. Xóa bớt cuộn cũ để tạo mới."
                                } else {
                                    limitError = null
                                    onCreateNew()
                                }
                            },
                            enabled = projectingReelName == null,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .guideTarget(GuideTargetId.REEL_CREATE_NEW, host = GuideOverlayHost.REEL_DIALOG)
                        )
                    }
                }
            ) {
                Text(
                    text = "Cuộn ảnh đã tạo (${reels.size}/${ImageReelStore.MAX_REELS})",
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                feedbackMessage?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .flatSurface(color = GreenLight, borderWidth = 1.5.dp)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (projectingReelName != null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Ink
                            )
                        }
                        Text(
                            text = msg,
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (reels.isEmpty()) {
                    EmptyRow("Chưa có cuộn ảnh nào. Nhấn \"+ Tạo mới\" để bắt đầu.")
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE, host = GuideOverlayHost.REEL_DIALOG),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        reels.chunked(2).forEach { rowReels ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowReels.forEach { reel ->
                                    ImageReelGridCell(
                                        reel = reel,
                                        busy = projectingReelName != null,
                                        onProject = { onProjectReel(reel) },
                                        onEdit = { onEditReel(reel.id) },
                                        onDelete = {
                                            reelStore.delete(reel.id)
                                            limitError = null
                                            localRefresh++
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(0.92f)
                                    )
                                }
                                if (rowReels.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageReelGridCell(
    reel: ImageReel,
    busy: Boolean,
    onProject: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var slideIndex by remember(reel.id, reel.slides.size) { mutableIntStateOf(0) }
    LaunchedEffect(reel.id, reel.slides.size) {
        slideIndex = 0
        if (reel.slides.size > 1) {
            while (true) {
                delay(1_200L)
                slideIndex = (slideIndex + 1) % reel.slides.size
            }
        }
    }
    val activeDoc = reel.slides.getOrNull(slideIndex)?.document

    Column(
        modifier = modifier
            .hardSurface(color = Cream, borderWidth = 2.dp, shadowColor = Ink)
            .clickable(enabled = !busy, onClick = onProject)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PixelPreview(
            document = activeDoc,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        Text(
            text = reel.name,
            color = Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${reel.slides.size} ảnh · ${reel.intervalSeconds}s",
                color = MirageMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .flatSurface(color = GreenLight, borderWidth = 1.dp)
                        .clickable(enabled = !busy, onClick = onEdit),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = "Sửa cuộn ảnh",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .flatSurface(color = Cream, borderWidth = 1.dp)
                        .clickable(enabled = !busy, onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Xóa cuộn ảnh",
                        tint = ErrorRed,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TextProfilesSlideScreen(
    marquee: MarqueeViewModel?,
    marqueeUiState: MarqueeUiState,
    profilesState: TextProfilesState,
    allowedProfiles: List<TextProfile>,
    canCreateProfile: Boolean,
    isConnected: Boolean,
    feedbackMessage: String?,
    onClose: () -> Unit,
    onEditProfile: (String) -> Unit,
    onOpenCreatedProfile: (String) -> Unit,
    onProjectProfile: (TextProfile, Int?) -> Unit
) {
    var pickingProfile by remember { mutableStateOf<TextProfile?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var createNameInput by remember { mutableStateOf("") }
    var deletingProfile by remember { mutableStateOf<TextProfile?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(
            title = "Mẫu chữ cá nhân",
            onClose = onClose,
            compact = true,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (marqueeUiState.quickProfileId != null) {
                    val activeName = allowedProfiles.firstOrNull { it.id == marqueeUiState.quickProfileId }?.name
                        ?: "Mẫu chữ"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .flatSurface(color = GreenLight, borderWidth = 2.dp)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Đang chiếu: $activeName",
                                color = Ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = marqueeUiState.quickRemainingSeconds?.let { "Còn $it giây" }
                                    ?: "Không giới hạn thời gian",
                                color = GreenDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .hardSurface(color = Cream, offset = 2.dp, borderWidth = 2.dp)
                                .clickable { marquee?.stopQuickProjection() }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Dừng", color = Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                DeviceSection(title = "") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Danh sách mẫu chữ (${allowedProfiles.size}/${profilesState.plan.limit})",
                                color = Ink,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .hardSurface(color = Cream, offset = 2.dp, borderWidth = 2.dp)
                                    .clickable(
                                        enabled = marquee != null && !profilesState.busy,
                                        onClickLabel = "Làm mới mẫu chữ cá nhân"
                                    ) { marquee?.refreshProfiles() }
                                    .testTag("refreshProfiles"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (profilesState.busy) {
                                    CircularProgressIndicator(Modifier.size(16.dp), color = Ink, strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "Làm mới mẫu chữ cá nhân",
                                        tint = Ink,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .alpha(if (canCreateProfile) 1f else 0.45f)
                                    .hardSurface(
                                        color = if (canCreateProfile) Cream else MirageMuted.copy(alpha = 0.25f),
                                        offset = 2.dp,
                                        borderWidth = 2.dp
                                    )
                                    .clickable(enabled = canCreateProfile) {
                                        marquee?.clearProfileError()
                                        createNameInput = ""
                                        showCreateDialog = true
                                    }
                                    .guideTarget(GuideTargetId.TEXT_PROFILE_CREATE_NEW),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+",
                                    color = if (canCreateProfile) Ink else MirageMuted,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        when {
                            marquee == null -> EmptyRow("Đăng nhập để xem mẫu chữ đã lưu.")
                            allowedProfiles.isEmpty() -> EmptyRow("Chưa có mẫu chữ nào. Nhấn + để tạo mới.")
                            else -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    allowedProfiles.forEach { profile ->
                                        TextProfilePreviewCard(
                                            profile = profile,
                                            onSelect = { pickingProfile = profile },
                                            onEdit = { onEditProfile(profile.id) },
                                            onDelete = {
                                                marquee.clearProfileError()
                                                deletingProfile = profile
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                feedbackMessage?.let {
                    Text(it, color = Ink, fontSize = 13.sp)
                }
            }
        }
    }

    pickingProfile?.let { profile ->
        QuickProjectSheet(
            profile = profile,
            initialSeconds = marqueeUiState.quickSeconds,
            initialForever = marqueeUiState.quickForever,
            connected = isConnected,
            onDismiss = { pickingProfile = null },
            onProject = { durationSeconds ->
                pickingProfile = null
                onProjectProfile(profile, durationSeconds)
            }
        )
    }

    if (showCreateDialog && marquee != null) {
        Dialog(
            onDismissRequest = { if (!profilesState.busy) showCreateDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Tạo mẫu chữ mới",
                onClose = { if (!profilesState.busy) showCreateDialog = false },
                compact = true,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 420.dp)
                    .padding(14.dp)
            ) {
                Text(
                    text = "Nhập tên mẫu chữ mới trước khi chỉnh sửa nội dung.",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
                HardTextField(
                    value = createNameInput,
                    onValueChange = {
                        createNameInput = it.take(40)
                        marquee.clearProfileError()
                    },
                    label = "Tên mẫu chữ",
                    enabled = !profilesState.busy,
                    modifier = Modifier.fillMaxWidth().testTag("createTextProfileNameField")
                )
                profilesState.error?.let { err ->
                    Text(err, color = ErrorRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (profilesState.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HardButton(
                        text = "Hủy",
                        onClick = { showCreateDialog = false },
                        enabled = !profilesState.busy,
                        filled = false,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier.weight(0.8f).height(44.dp)
                    )
                    HardButton(
                        text = "Lưu tên & sửa",
                        onClick = {
                            marquee.createGenericProfile(createNameInput) { createdId ->
                                showCreateDialog = false
                                onOpenCreatedProfile(createdId)
                            }
                        },
                        enabled = createNameInput.isNotBlank() && !profilesState.busy,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier.weight(1.2f).height(44.dp).testTag("confirmCreateTextProfileButton")
                    )
                }
            }
        }
    }

    deletingProfile?.let { target ->
        Dialog(
            onDismissRequest = { if (!profilesState.busy) deletingProfile = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Xóa mẫu chữ?",
                onClose = { if (!profilesState.busy) deletingProfile = null },
                compact = true,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 420.dp)
                    .padding(14.dp)
            ) {
                Text(
                    text = "Bạn có chắc chắn muốn xóa mẫu chữ \"${target.name}\"?",
                    color = Ink,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                profilesState.error?.let { err ->
                    Text(err, color = ErrorRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HardButton(
                        text = "Hủy",
                        onClick = { deletingProfile = null },
                        enabled = !profilesState.busy,
                        filled = false,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier.weight(1f).height(42.dp)
                    )
                    HardButton(
                        text = "Xác nhận xóa",
                        onClick = {
                            marquee?.deleteProfile(target.id) {
                                deletingProfile = null
                            }
                        },
                        enabled = !profilesState.busy,
                        filled = true,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier.weight(1f).height(42.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun TextProfileLedPreview(
    profile: TextProfile,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(82.dp)
) {
    val effectiveSize = profile.size.coerceIn(1, 2)
    val layout = remember(profile.text, effectiveSize) {
        MarqueeLayout.fit(profile.text, effectiveSize, width = 64, height = 32)
    }
    var scrollOffset by remember(profile.id, profile.text, profile.mode, profile.speed) {
        mutableIntStateOf(0)
    }
    var blinkLit by remember(profile.id, profile.mode, profile.blinkSpeed) {
        mutableStateOf(true)
    }
    var rainbowHue by remember(profile.id, profile.rainbow) {
        mutableFloatStateOf(0f)
    }

    LaunchedEffect(profile.id, profile.mode, profile.speed, profile.text) {
        scrollOffset = 0
        if (profile.mode == "scroll_left") {
            while (true) {
                delay((130L - (profile.speed.coerceIn(1, 100) * 1.1f).toLong()).coerceAtLeast(24L))
                scrollOffset += 1
            }
        }
    }

    LaunchedEffect(profile.id, profile.mode, profile.blinkSpeed) {
        blinkLit = true
        if (profile.mode == "blink") {
            val halfPeriod = (MarqueeViewModel.blinkDelayMs(profile.blinkSpeed) / 2).coerceAtLeast(90)
            while (true) {
                delay(halfPeriod.toLong())
                blinkLit = !blinkLit
            }
        }
    }

    LaunchedEffect(profile.id, profile.rainbow) {
        if (profile.rainbow) {
            while (true) {
                delay(50L)
                rainbowHue = (rainbowHue + 6f) % 360f
            }
        } else {
            rainbowHue = 0f
        }
    }

    val activeColorInt = remember(profile.r, profile.g, profile.b, profile.rainbow, rainbowHue) {
        if (profile.rainbow) android.graphics.Color.HSVToColor(floatArrayOf(rainbowHue, 1f, 1f))
        else android.graphics.Color.rgb(profile.r, profile.g, profile.b)
    }

    val previewDoc = remember(profile.text, effectiveSize, profile.mode, activeColorInt, scrollOffset, blinkLit, layout) {
        when (profile.mode) {
            "scroll_left" -> MarqueeLayout.scrollingPreview(
                text = profile.text,
                size = effectiveSize,
                color = activeColorInt,
                offsetColumns = scrollOffset,
                width = 64,
                height = 32
            )
            "blink" -> if (blinkLit) layout.render(activeColorInt) else PixelDocument(64, 32)
            else -> if (layout.fits) layout.render(activeColorInt) else MarqueeLayout.movingPreview(
                text = profile.text,
                size = effectiveSize,
                color = activeColorInt,
                width = 64,
                height = 32
            )
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFF050706))
            .border(1.5.dp, Ink)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        CrispMatrixCanvas(
            document = previewDoc,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
internal fun TextProfilePreviewCard(
    profile: TextProfile,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream)
            .clickable(onClick = onSelect)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = profile.name,
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 128.dp)
                )
                Text(
                    text = "· ${profile.text.ifBlank { "(Trống)" }}",
                    color = Ink.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (onEdit != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = "Sửa mẫu chữ",
                        tint = Color.Unspecified,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (onDelete != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Xóa mẫu chữ",
                        tint = Ink,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        TextProfileLedPreview(profile = profile)
    }
}