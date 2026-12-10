package com.carled.app.presentation.screens.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carled.app.R
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.repository.DeviceGalleryRepositoryImpl
import com.carled.app.domain.model.User
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.model.device.isValidDeviceName
import com.carled.app.presentation.components.ChevronGlyph
import com.carled.app.presentation.components.ConnectedPanelCard
import com.carled.app.presentation.components.DeviceSection
import com.carled.app.presentation.components.EmptyRow
import com.carled.app.presentation.components.HardNavBar
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.commission.CommissionScreen
import com.carled.app.presentation.screens.control.ControlViewModel
import com.carled.app.presentation.screens.control.MirageControlScreen
import com.carled.app.presentation.screens.control.OwnedDevicesViewModel
import com.carled.app.presentation.screens.library.ContentLibraryScreen as LibraryContentLibraryScreen
import com.carled.app.presentation.screens.library.ContentLibraryViewModel as LibraryContentLibraryViewModel
import com.carled.app.presentation.screens.library.QuickImageSheet
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.ui.platform.testTag
import com.carled.app.presentation.screens.marquee.MarqueeViewModel
import com.carled.app.presentation.screens.marquee.MarqueeUiState
import com.carled.app.presentation.screens.marquee.TextProfilesState
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.screens.profile.ChangePasswordViewModel
import com.carled.app.presentation.screens.profile.EditProfileViewModel
import com.carled.app.presentation.screens.profile.MirageChangePasswordScreen
import com.carled.app.presentation.screens.profile.MirageEditProfileScreen
import com.carled.app.presentation.screens.profile.MirageProfileScreen
import com.carled.app.presentation.screens.scan.ScanViewModel
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val HOME_TAB_HOME = 0
const val HOME_TAB_LIBRARY = 1
const val HOME_TAB_CONTROL = 2
const val HOME_TAB_COMMISSION = 3
const val HOME_TAB_ACCOUNT = 4

private const val PROFILE_PAGE_SIZE = 3

@Composable
fun MirageHomeScreen(
    control: ControlViewModel, scanner: ScanViewModel, ownedDevices: OwnedDevicesViewModel, user: User?,
    marquee: MarqueeViewModel?,
    openScan: () -> Unit, openControl: () -> Unit, openCanvas: (String?) -> Unit,
    openMarquee: (String?, Boolean) -> Unit, logout: () -> Unit,
    openVehicleSlots: () -> Unit = {},
    openEffect: () -> Unit = {},
    openEditProfile: () -> Unit = {},
    openClaimDevice: () -> Unit = {},
    openDeviceInfo: (String) -> Unit = {},
    initialTab: Int = HOME_TAB_HOME,
    selectedTab: Int? = null,
    onTabSelected: ((Int) -> Unit)? = null,
    draftsRefreshKey: Int = 0
){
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
    var confirmDisconnect by remember { mutableStateOf(false) }
    var showQuickImages by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val renameScope = rememberCoroutineScope()
    val gateScope = rememberCoroutineScope()
    val ledGate = remember(gateScope) {
        LedAccessGate(gateScope, ServiceLocator.bleUseCases, readFirmware = { mac ->
            ServiceLocator.firmwareBleClient.readInfo(mac).version
        })
    }
    var renaming by remember { mutableStateOf(false) }
    var renameError by remember { mutableStateOf<String?>(null) }
    val connectionState by control.connectionState.collectAsState()
    val ledState by control.ledState.collectAsState()
    val feedbackMessage by control.feedbackMessage.collectAsState()
    val device = connectionState as? ConnectionState.Connected
    val alias = device?.deviceName ?: "CarLED-Ambient"
    var draftName by remember { mutableStateOf(alias) }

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
                userPreferences = ServiceLocator.userPreferences
            )
        }
    }
    LaunchedEffect(user) {
        user?.let { editProfileViewModel?.syncFromUpstream(it) }
    }

    val profilesFlow = remember(marquee) { marquee?.profiles ?: MutableStateFlow(TextProfilesState()).asStateFlow() }
    val profilesState by profilesFlow.collectAsState()
    val marqueeStateFlow = remember(marquee) { marquee?.uiState ?: MutableStateFlow(MarqueeUiState()).asStateFlow() }
    val marqueeState by marqueeStateFlow.collectAsState()
    var quickProfileToProject by remember { mutableStateOf<TextProfile?>(null) }

    val allowedProfiles = remember(profilesState.entries, profilesState.plan.limit) {
        profilesState.entries.take(profilesState.plan.limit.coerceAtLeast(0))
    }
    val canCreateProfile = marquee != null && allowedProfiles.size < profilesState.plan.limit

    var profilePage by rememberSaveable { mutableIntStateOf(0) }
    val totalPages = ((allowedProfiles.size + PROFILE_PAGE_SIZE - 1) / PROFILE_PAGE_SIZE).coerceAtLeast(1)
    LaunchedEffect(allowedProfiles.size) {
        if (profilePage >= totalPages) {
            profilePage = (totalPages - 1).coerceAtLeast(0)
        }
    }
    val pagedProfiles = remember(allowedProfiles, profilePage) {
        val fromIndex = (profilePage * PROFILE_PAGE_SIZE).coerceAtMost(allowedProfiles.size)
        val toIndex = (fromIndex + PROFILE_PAGE_SIZE).coerceAtMost(allowedProfiles.size)
        allowedProfiles.subList(fromIndex, toIndex)
    }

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
                // Thông báo cũ từ màn soạn mẫu chữ không liên quan tới màn chính.
                LaunchedEffect(Unit) { marquee?.clearFeedback() }
                Box(Modifier.padding(padding).fillMaxSize()) {
                    WindowFrame(
                        title = "Trang chủ",
                        onClose = null,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            DeviceSection(title = "Thiết bị đã kết nối", onNavigate = { setTab(HOME_TAB_CONTROL) }) {
                                if (device == null) {
                                    EmptyRow(
                                        if (connectionState is ConnectionState.Connecting) "Đang kết nối…"
                                        else "Chưa có thiết bị kết nối."
                                    )
                                } else {
                                    ConnectedPanelCard(
                                        name = device.deviceName,
                                        powerOn = ledState.isPowerOn,
                                        mode = ledState.currentMode.displayName,
                                        address = device.deviceAddress,
                                        onOpenControl = openControl
                                    )
                                }
                            }

                            DeviceSection(title = "Phím tắt các chức năng:") {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().flatSurface(color = Cream)
                                            .clickable { ledGate.request(LedFeature.PROJECT) { showQuickImages = true } }
                                            .testTag("quickImageShortcut").padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Slideshow,
                                                contentDescription = null,
                                                tint = Ink,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text("Trình chiếu ảnh: Chọn ảnh DIY / Gallery, chiếu ngay lên LED.", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        ChevronGlyph()
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().flatSurface(color = Cream)
                                            .clickable {
                                                context.startActivity(
                                                    android.content.Intent(
                                                        context,
                                                        com.carled.app.presentation.voice.VoiceCommandActivity::class.java
                                                    )
                                                )
                                            }.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                            Image(painterResource(R.drawable.ic_mic_led), contentDescription = null, modifier = Modifier.size(30.dp))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text("Ra lệnh giọng nói: Đổi nhanh mẫu chữ / Ảnh LED.", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        ChevronGlyph()
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().flatSurface(color = Cream)
                                            .clickable { ledGate.request(LedFeature.CAN, openVehicleSlots) }.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.DirectionsCar,
                                                contentDescription = null,
                                                tint = Ink,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text("Ảnh tín hiệu xe (CAN): Rẽ trái, phải, dừng, lùi.", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        ChevronGlyph()
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().flatSurface(color = Cream)
                                            .clickable(onClick = openEffect).padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.width(78.dp).height(66.dp), contentAlignment = Alignment.Center) {
                                            val ledScreenBitmap = ImageBitmap.imageResource(R.drawable.ic_pixelperfect_ledscreen)
                                            Image(
                                                painter = BitmapPainter(ledScreenBitmap, filterQuality = FilterQuality.None),
                                                contentDescription = null,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text("Màu đơn sắc & hiệu ứng LED.", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        ChevronGlyph()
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
                                            text = "Mẫu chữ cá nhân (${allowedProfiles.size}/${profilesState.plan.limit})",
                                            color = Ink,
                                            fontSize = 23.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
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
                                                    marquee?.clearSelectedProfile()
                                                    openMarquee(null, false)
                                                },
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
                                        allowedProfiles.isEmpty() -> EmptyRow("Chưa có bản lưu nào. Nhấn + để tạo profile mới.")
                                        else -> {
                                            pagedProfiles.forEach { profile ->
                                                Row(
                                                    Modifier.fillMaxWidth().flatSurface(color = Cream)
                                                        .clickable(enabled = !marqueeState.isSending) {
                                                            marquee.clearFeedback()
                                                            ledGate.request(LedFeature.PROJECT) { quickProfileToProject = profile }
                                                        }
                                                        .padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                                        Image(
                                                            painter = painterResource(R.drawable.ic_pixel_perfect_abc),
                                                            contentDescription = null,
                                                            modifier = Modifier.size(48.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(Modifier.weight(1f).align(Alignment.Top)) {
                                                        Text(profile.name, color = Ink, fontSize = 14.sp)
                                                        Text(profile.text, color = MirageMuted, fontSize = 12.sp, maxLines = 1)
                                                        if (profile.id == marqueeState.quickProfileId) {
                                                            Text(
                                                                text = marqueeState.quickRemainingSeconds?.let { "Đang chiếu · còn ${it}s" }
                                                                    ?: "Đang chiếu · vĩnh viễn",
                                                                color = Ink,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                                                            .clickable {
                                                                marquee.selectProfile(profile.id)
                                                                openMarquee(profile.id, true)
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.ic_edit),
                                                            contentDescription = "Sửa profile",
                                                            tint = Color.Unspecified,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                                                            .clickable { marquee.deleteProfile(profile.id) },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            Icons.Default.DeleteOutline,
                                                            contentDescription = "Xóa profile",
                                                            tint = Ink,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (totalPages > 1) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    PagerButton(
                                                        label = "< Trước",
                                                        enabled = profilePage > 0,
                                                        onClick = { profilePage = (profilePage - 1).coerceAtLeast(0) },
                                                        modifier = Modifier.weight(1f).height(40.dp)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .flatSurface(color = GreenLight)
                                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                                    ) {
                                                        Text(
                                                            text = "Trang ${profilePage + 1}/$totalPages",
                                                            color = Ink,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                    PagerButton(
                                                        label = "Sau >",
                                                        enabled = profilePage < totalPages - 1,
                                                        onClick = { profilePage = (profilePage + 1).coerceAtMost(totalPages - 1) },
                                                        modifier = Modifier.weight(1f).height(40.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (marquee != null) {
                                        QuickProjectionStatus(
                                            profileName = marqueeState.quickProfileId?.let { id ->
                                                profilesState.entries.firstOrNull { it.id == id }?.name
                                            },
                                            remainingSeconds = marqueeState.quickRemainingSeconds,
                                            feedback = marqueeState.feedbackMessage,
                                            busy = marqueeState.isSending,
                                            onStop = marquee::stopQuickProjection
                                        )
                                    }
                                }
                            }

                            feedbackMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                        }
                    }
                }
            }
            HOME_TAB_LIBRARY -> {
                val libraryViewModel = rememberLibraryViewModel(user)
                Box(Modifier.padding(padding).fillMaxSize()) {
                    LibraryContentLibraryScreen(
                        requireLed = { action -> ledGate.request(LedFeature.PROJECT, action) },
                        viewModel = libraryViewModel,
                        openCanvas = openCanvas,
                        back = { setTab(HOME_TAB_HOME) },
                        draftsRefreshKey = draftsRefreshKey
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
                        openDeviceInfo = openDeviceInfo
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
    LedAccessDialogs(ledGate, ownedDevices, openScan)
    if (showQuickImages) {
        QuickImageSheet(
            viewModel = rememberLibraryViewModel(user),
            connected = device != null,
            onConnect = { showQuickImages = false; openScan() },
            onDismiss = { showQuickImages = false }
        )
    }
    quickProfileToProject?.let { profile ->
        if (marquee != null) {
            QuickProjectSheet(
                profile = profile,
                initialSeconds = marqueeState.quickSeconds,
                initialForever = marqueeState.quickForever,
                connected = device != null,
                onDismiss = { quickProfileToProject = null },
                onProject = { seconds ->
                    quickProfileToProject = null
                    marquee.projectProfile(profile.id, seconds)
                }
            )
        }
    }
    if (confirmDisconnect) AlertDialog(onDismissRequest = { confirmDisconnect = false }, title = { Text("Ngắt kết nối LED?") },
        confirmButton = { TextButton(onClick = { scanner.disconnectDevice(); confirmDisconnect = false }) { Text("Ngắt kết nối") } }, dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Hủy") } })
    if (rename) AlertDialog(onDismissRequest = { if (!renaming) rename = false }, title = { Text("Tên Bluetooth của LED") }, text = {
        Column {
            OutlinedTextField(draftName, { draftName = it; renameError = null }, enabled = !renaming, singleLine = true,
                label = { Text("Tên thiết bị") }, supportingText = { Text("Tối đa 29 byte UTF-8 · Lưu trực tiếp trên LED") })
            renameError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(enabled = !renaming && device != null && isValidDeviceName(draftName), onClick = {
        renaming = true
        renameScope.launch {
            try { control.renameDevice(draftName); rename = false }
            catch (e: CancellationException) { if (e is kotlinx.coroutines.TimeoutCancellationException) renameError = "LED chưa xác nhận. Kiểm tra kết nối và cập nhật firmware LED." else throw e }
            catch (e: Exception) { renameError = if (e is kotlinx.coroutines.TimeoutCancellationException) "LED chưa xác nhận. Kiểm tra kết nối và cập nhật firmware LED." else e.message ?: "Không đổi được tên" }
            finally { renaming = false }
        }
    }) { Text(if (renaming) "Đang lưu…" else "Lưu trên LED") } }, dismissButton = { TextButton(enabled = !renaming, onClick = { rename = false }) { Text("Hủy") } })
    if (help) AlertDialog(onDismissRequest = { help = false }, title = { Text("Kết nối Bluetooth") }, text = { Text("Bật nguồn LED và Bluetooth trên điện thoại. Android 12 trở lên cần quyền Thiết bị ở gần; Android cũ hơn cần quyền Vị trí để quét BLE. Đặt điện thoại gần LED rồi chọn Thêm thiết bị. Điều khiển BLE không cần Internet.") }, confirmButton = { TextButton(onClick = { help = false }) { Text("Đã hiểu") } })
}

@Composable
private fun PagerButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .hardSurface(
                color = Cream,
                offset = HardStyle.CardOffset,
                borderWidth = 2.dp
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
/** Dùng chung một ViewModel thư viện cho tab Thư viện và bảng "Trình chiếu ảnh". */
@Composable
private fun rememberLibraryViewModel(user: User?): LibraryContentLibraryViewModel {
    val appContext = LocalContext.current.applicationContext
    return viewModel(
        key = "contentLibrary:${user?.id ?: ""}",
        factory = remember(appContext) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LibraryContentLibraryViewModel(
                        galleryRepository = DeviceGalleryRepositoryImpl(appContext)
                    ) as T
                }
            }
        }
    )
}
