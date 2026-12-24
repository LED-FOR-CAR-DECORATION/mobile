package com.carled.app.presentation.screens.upload

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.BurstMode
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.local.ImageReel
import com.carled.app.data.local.ImageReelStore
import com.carled.app.data.local.TextProfileStore
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.*
import com.carled.app.presentation.guide.GuideOverlayHost
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.UserGuideHostContainer
import com.carled.app.presentation.guide.guideTarget
import com.carled.app.presentation.screens.library.SavedDraftCell
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.screens.main.TextProfilePreviewCard
import com.carled.app.presentation.screens.marquee.MarqueeViewModel
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val ConsumeAllDragConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.Drag) available else Offset.Zero

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset = if (source == NestedScrollSource.Drag) available else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

private enum class SourceDialogTab {
    MENU,
    DIY,
    OWNED,
    TEXT_PROFILE,
    IMAGE_REEL
}

@Composable
fun PhotoProjectionScreen(
    vm: UploadViewModel,
    back: () -> Unit,
    onConnectDevice: () -> Unit,
    character: CustomerOwnedCharacterResponse? = null,
    marquee: MarqueeViewModel? = null,
    onCreateDiyDesign: () -> Unit = {},
    onOpenMarqueeProfile: (String) -> Unit = {},
    onCreateImageReel: () -> Unit = {}
) {
    val state by vm.uiState.collectAsState()
    val connection by vm.connection.collectAsState()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { vm.onImageSelected(context, it) } }

    var showSourceDialog by rememberSaveable { mutableStateOf(false) }
    var sourceDialogTabName by rememberSaveable { mutableStateOf(SourceDialogTab.MENU.name) }
    val sourceDialogTab = remember(sourceDialogTabName) {
        runCatching { SourceDialogTab.valueOf(sourceDialogTabName) }.getOrDefault(SourceDialogTab.MENU)
    }
    var sourceRefreshTick by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                sourceRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val guideController = LocalUserGuideController.current
    val isGuideActive = guideController?.isActive == true
    val isConnected = connection is ConnectionState.Connected

    LaunchedEffect(guideController, showSourceDialog, isConnected, state.previewDocument != null) {
        when {
            showSourceDialog -> guideController?.setActivityScreenContext(GuideScreenContext.NONE)
            !isConnected -> guideController?.setActivityScreenContext(GuideScreenContext.PHOTO_NEED_CONNECT)
            state.previewDocument == null -> guideController?.setActivityScreenContext(GuideScreenContext.PHOTO_EMPTY)
            else -> guideController?.setActivityScreenContext(GuideScreenContext.PHOTO_READY_TO_PROJECT)
        }
    }

    DisposableEffect(guideController) {
        onDispose {
            guideController?.setSourceDialogScreenContext(null)
        }
    }

    LaunchedEffect(character?.characterId) {
        character?.let {
            vm.loadRemoteCharacter(
                context = context,
                imageUrl = it.previewGifUrl,
                forceReload = false,
                label = it.characterName
            )
        }
    }

    BackHandler(state.isUploading) { }
    val editable = !state.isUploading && !state.isLoadingImage
    val canProject = isConnected &&
            state.previewDocument != null &&
            editable &&
            !state.isProcessing

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
            .padding(8.dp)
    ) {
        WindowFrame(
            title = character?.characterName ?: "Chiếu ảnh",
            modifier = Modifier.fillMaxSize(),
            onClose = if (!state.isUploading) back else null,
            compact = true,
            fillContent = true,
            scrollable = false
        ) {
            // Top action: Chọn ảnh (when not pre-selected from a character detail)
            if (character == null) {
                HardButton(
                    text = if (state.previewDocument == null) "Chọn ảnh" else "Đổi ảnh",
                    onClick = {
                        sourceDialogTabName = SourceDialogTab.MENU.name
                        sourceRefreshTick++
                        showSourceDialog = true
                    },
                    enabled = editable,
                    filled = false,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .guideTarget(GuideTargetId.PHOTO_SELECT_IMAGE)
                )
            } else if (character.frameCount > 1) {
                Text(
                    text = "${character.frameCount} khung hình · ${character.frameDelayMs} ms/khung",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
            }

            // Middle: Combined Xem trước LED + Khung hình + Độ tương phản (Retro OS frame, no scrolling)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .sectionSurface(color = Green, borderWidth = 2.dp)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Xem trước LED · ${state.panelSize.label}",
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (state.canPan) {
                        Text(
                            text = "Kéo để chỉnh vùng",
                            color = Ink.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .flatSurface(color = Cream)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Responsive LED preview canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        val panelAspect = state.panelSize.width.toFloat() / state.panelSize.height.toFloat()
                        if (state.previewDocument != null) {
                            var previewSizePx by remember { mutableStateOf(IntSize.Zero) }
                            val currentPreviewSizePx by rememberUpdatedState(previewSizePx)
                            val currentCanPan by rememberUpdatedState(editable && state.canPan)

                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .aspectRatio(panelAspect, matchHeightConstraintsFirst = false)
                                    .widthIn(max = 500.dp)
                                    .onSizeChanged { previewSizePx = it }
                                    .nestedScroll(ConsumeAllDragConnection)
                                    .pointerInput(Unit) {
                                        detectDragGestures { _, dragAmount ->
                                            if (!currentCanPan) return@detectDragGestures
                                            val size = currentPreviewSizePx
                                            val widthPx = size.width.takeIf { it > 0 } ?: return@detectDragGestures
                                            val heightPx = size.height.takeIf { it > 0 } ?: return@detectDragGestures
                                            vm.pan(dragAmount.x / widthPx, dragAmount.y / heightPx)
                                        }
                                    }
                            ) {
                                PixelPreview(
                                    document = state.previewDocument,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(panelAspect)
                                    .background(MirageInk)
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (state.isLoadingImage) "Đang đọc ảnh…" else "Nhấn \"Chọn ảnh\" để xem trước",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Always reserve space for the processing bar so dragging contrast never shifts the LED preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                    ) {
                        if (state.isProcessing || state.isLoadingImage) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxSize(),
                                color = Green,
                                trackColor = Cream
                            )
                        }
                    }

                    state.imageNote?.let {
                        Text(
                            text = it,
                            fontSize = 11.sp,
                            color = MirageMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Integrated Khung hình (compact 3-chip row)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .guideTarget(GuideTargetId.PHOTO_FIT_MODES),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Khung hình",
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FitMode.entries.forEach { mode ->
                                val selected = state.fitMode == mode
                                val shortLabel = when (mode) {
                                    FitMode.STRETCH -> "Kéo dãn"
                                    FitMode.COVER -> "Vừa khung"
                                    FitMode.CONTAIN -> "Giữ tỉ lệ"
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (selected) {
                                                Modifier.hardSurface(color = GreenLight, offset = 2.dp, borderWidth = 2.dp)
                                            } else {
                                                Modifier.flatSurface(color = Cream, borderWidth = 1.5.dp)
                                            }
                                        )
                                        .clickable(enabled = editable) { vm.setFitMode(mode) }
                                        .padding(vertical = 7.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = shortLabel,
                                        color = Ink,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Integrated Độ tương phản
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Độ tương phản",
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        HardSlider(
                            value = state.contrastPercent.toFloat(),
                            onValueChange = { vm.setContrast(it.toInt()) },
                            valueRange = 40f..220f,
                            enabled = editable && state.previewDocument != null
                        )
                    }
                }
            }

            // Bottom section: status + Chiếu lên LED button
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.isUploading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Green,
                        trackColor = Cream
                    )
                }

                state.feedbackMessage?.let {
                    Text(
                        text = it,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (state.uploadStatus == UploadStatus.Error) MaterialTheme.colorScheme.error else Ink
                    )
                }

                if (!isConnected) {
                    HardButton(
                        text = "Kết nối LED",
                        onClick = onConnectDevice,
                        enabled = !state.isUploading,
                        filled = false,
                        shadowOffset = HardStyle.CardOffset,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .guideTarget(GuideTargetId.PHOTO_CONNECT_LED)
                    )
                }

                HardButton(
                    text = if (state.isUploading) "Đang chiếu…" else "Chiếu lên LED",
                    onClick = {
                        if (canProject) {
                            vm.startUpload()
                            if (isGuideActive) guideController?.stop()
                        }
                    },
                    enabled = canProject,
                    filled = true,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .guideTarget(GuideTargetId.PHOTO_PROJECT_BUTTON)
                )
            }
        }
    }

    if (showSourceDialog) {
        ImageSourcePickerDialog(
            currentTab = sourceDialogTab,
            onTabChange = { sourceDialogTabName = it.name },
            refreshTick = sourceRefreshTick,
            marquee = marquee,
            onDismiss = {
                showSourceDialog = false
                sourceDialogTabName = SourceDialogTab.MENU.name
            },
            onSelectDraft = { draft ->
                showSourceDialog = false
                sourceDialogTabName = SourceDialogTab.MENU.name
                vm.onDraftSelected(draft)
            },
            onSelectOwnedCharacter = { owned ->
                showSourceDialog = false
                sourceDialogTabName = SourceDialogTab.MENU.name
                vm.loadRemoteCharacter(
                    context = context,
                    imageUrl = owned.previewGifUrl,
                    forceReload = true,
                    label = owned.characterName
                )
            },
            onPickPhoneGallery = {
                showSourceDialog = false
                sourceDialogTabName = SourceDialogTab.MENU.name
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onSelectTextProfile = { profile ->
                showSourceDialog = false
                sourceDialogTabName = SourceDialogTab.MENU.name
                vm.onTextProfileSelected(profile)
            },
            onSelectImageReel = { reel ->
                showSourceDialog = false
                sourceDialogTabName = SourceDialogTab.MENU.name
                vm.onImageReelSelected(reel)
            },
            onCreateDiyDesign = onCreateDiyDesign,
            onOpenMarqueeProfile = onOpenMarqueeProfile,
            onCreateImageReel = onCreateImageReel
        )
    }
}

@Composable
private fun ImageSourcePickerDialog(
    currentTab: SourceDialogTab,
    onTabChange: (SourceDialogTab) -> Unit,
    refreshTick: Int,
    marquee: MarqueeViewModel?,
    onDismiss: () -> Unit,
    onSelectDraft: (PixelDraft) -> Unit,
    onSelectOwnedCharacter: (CustomerOwnedCharacterResponse) -> Unit,
    onPickPhoneGallery: () -> Unit,
    onSelectTextProfile: (TextProfile) -> Unit,
    onSelectImageReel: (ImageReel) -> Unit,
    onCreateDiyDesign: () -> Unit,
    onOpenMarqueeProfile: (String) -> Unit,
    onCreateImageReel: () -> Unit
) {
    val context = LocalContext.current
    val activeUserId = ServiceLocator.userPreferences.getUserId()
    val diyPlan = ServiceLocator.diyDesignPlanProvider.currentPlan()
    val textPlan = ServiceLocator.textProfilePlanProvider.currentPlan()
    val drafts = remember(currentTab, activeUserId, refreshTick) {
        if (currentTab == SourceDialogTab.DIY) {
            runCatching { PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider, activeUserId).drafts() }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }
    val reels = remember(currentTab, activeUserId, refreshTick) {
        if (currentTab == SourceDialogTab.IMAGE_REEL) {
            runCatching { ImageReelStore(context, activeUserId).reels() }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }
    var ownedState by remember {
        mutableStateOf<Resource<List<CustomerOwnedCharacterResponse>>>(Resource.Loading)
    }
    var textProfiles by remember { mutableStateOf<List<TextProfile>>(emptyList()) }
    var loadingProfiles by remember { mutableStateOf(false) }
    var limitError by remember(currentTab, refreshTick) { mutableStateOf<String?>(null) }

    var showCreateTextDialog by remember { mutableStateOf(false) }
    var createTextName by remember { mutableStateOf("") }
    val marqueeProfilesState = marquee?.profiles?.collectAsState()?.value

    LaunchedEffect(currentTab, activeUserId, refreshTick) {
        if (currentTab == SourceDialogTab.OWNED) {
            ownedState = Resource.Loading
            ownedState = ServiceLocator.characterRepository.getOwnedCharacters()
        } else if (currentTab == SourceDialogTab.TEXT_PROFILE) {
            val uid = activeUserId?.takeIf { it.isNotBlank() }
            if (uid == null) {
                textProfiles = emptyList()
            } else {
                loadingProfiles = true
                textProfiles = withContext(Dispatchers.IO) {
                    runCatching {
                        val store = TextProfileStore(context, uid, ServiceLocator.textProfilePlanProvider)
                        store.list().take(store.plan().limit.coerceAtLeast(1))
                    }.getOrDefault(emptyList())
                }
                loadingProfiles = false
            }
        }
    }

    val guideController = LocalUserGuideController.current

    LaunchedEffect(guideController, currentTab) {
        guideController?.setSourceDialogScreenContext(
            if (currentTab == SourceDialogTab.MENU) {
                GuideScreenContext.PHOTO_SOURCE_MENU
            } else {
                GuideScreenContext.PHOTO_SOURCE_PICKING
            }
        )
    }

    DisposableEffect(guideController) {
        onDispose {
            guideController?.setSourceDialogScreenContext(null)
        }
    }

    val isDialogGuideActive = guideController?.activeSpecFor(GuideOverlayHost.SOURCE_DIALOG) != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        UserGuideHostContainer(
            controller = guideController,
            host = GuideOverlayHost.SOURCE_DIALOG,
            modifier = Modifier.fillMaxSize()
        ) {
            if (!isDialogGuideActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onDismiss)
                )
            }
            WindowFrame(
                title = when (currentTab) {
                    SourceDialogTab.MENU -> "Chọn nguồn ảnh"
                    SourceDialogTab.DIY -> "Kho tự thiết kế (DIY)"
                    SourceDialogTab.OWNED -> "Kho ảnh đã mua"
                    SourceDialogTab.TEXT_PROFILE -> "Kho mẫu chữ"
                    SourceDialogTab.IMAGE_REEL -> "Cuộn ảnh"
                },
                onClose = onDismiss,
                guideHost = GuideOverlayHost.SOURCE_DIALOG,
                compact = true,
                scrollable = false,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 420.dp)
                    .heightIn(max = 540.dp)
            ) {
                if (currentTab != SourceDialogTab.MENU) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .flatSurface(color = Cream, borderWidth = 1.5.dp)
                                .clickable {
                                    limitError = null
                                    onTabChange(SourceDialogTab.MENU)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Quay lại",
                                tint = Ink,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Quay lại",
                                color = Ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        when (currentTab) {
                            SourceDialogTab.DIY -> {
                                SourceCreateActionChip(
                                    label = "Tạo mới",
                                    onClick = {
                                        if (drafts.size >= diyPlan.limit) {
                                            limitError = "Đã đạt tối đa ${diyPlan.limit} bản vẽ DIY của gói hiện tại."
                                        } else {
                                            limitError = null
                                            onCreateDiyDesign()
                                        }
                                    }
                                )
                            }
                            SourceDialogTab.TEXT_PROFILE -> {
                                if (marquee != null) {
                                    SourceCreateActionChip(
                                        label = "Tạo mới",
                                        onClick = {
                                            if (textProfiles.size >= textPlan.limit) {
                                                limitError = "Đã đạt tối đa ${textPlan.limit} mẫu chữ của gói hiện tại."
                                            } else {
                                                limitError = null
                                                marquee.clearProfileError()
                                                createTextName = ""
                                                showCreateTextDialog = true
                                            }
                                        }
                                    )
                                }
                            }
                            SourceDialogTab.IMAGE_REEL -> {
                                SourceCreateActionChip(
                                    label = "Tạo mới",
                                    onClick = {
                                        if (reels.size >= ImageReelStore.MAX_REELS) {
                                            limitError = "Đã đạt tối đa ${ImageReelStore.MAX_REELS} cuộn ảnh. Xóa bớt cuộn cũ để tạo mới."
                                        } else {
                                            limitError = null
                                            onCreateImageReel()
                                        }
                                    }
                                )
                            }
                            else -> Unit
                        }
                    }

                    limitError?.let { msg ->
                        Text(
                            text = msg,
                            color = ErrorRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                when (currentTab) {
                    SourceDialogTab.MENU -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .guideTarget(GuideTargetId.PHOTO_SOURCE_GRID, host = GuideOverlayHost.SOURCE_DIALOG),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SourceOptionCard(
                                    title = "Kho DIY",
                                    subtitle = "Bản vẽ tự tạo",
                                    icon = { Icon(Icons.Default.Brush, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                    onClick = { onTabChange(SourceDialogTab.DIY) },
                                    modifier = Modifier.weight(1f)
                                )
                                SourceOptionCard(
                                    title = "Kho ảnh mua",
                                    subtitle = "Ảnh đã sở hữu",
                                    icon = { Icon(Icons.Default.Storefront, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                    onClick = { onTabChange(SourceDialogTab.OWNED) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SourceOptionCard(
                                    title = "Thư viện điện thoại",
                                    subtitle = "Ảnh trên máy",
                                    icon = { Icon(Icons.Default.PhotoLibrary, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                    onClick = onPickPhoneGallery,
                                    modifier = Modifier.weight(1f)
                                )
                                SourceOptionCard(
                                    title = "Mẫu chữ",
                                    subtitle = "Mẫu chữ đã lưu",
                                    icon = { Icon(Icons.Default.TextFields, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                    onClick = { onTabChange(SourceDialogTab.TEXT_PROFILE) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp)
                                    .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                                    .clickable { onTabChange(SourceDialogTab.IMAGE_REEL) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BurstMode,
                                    contentDescription = null,
                                    tint = Ink,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Cuộn ảnh",
                                        color = Ink,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Trình chiếu nhiều ảnh lặp liên tục",
                                        color = MirageMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    SourceDialogTab.DIY -> {
                        if (drafts.isEmpty()) {
                            EmptyRow("Chưa có bản vẽ DIY nào. Nhấn \"+ Tạo mới\" để vẽ.")
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(drafts, key = { it.id }) { draft ->
                                    SavedDraftCell(
                                        draft = draft,
                                        onClick = { onSelectDraft(draft) },
                                        modifier = Modifier.aspectRatio(0.95f)
                                    )
                                }
                            }
                        }
                    }

                    SourceDialogTab.OWNED -> {
                        when (val state = ownedState) {
                            is Resource.Loading -> Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Ink)
                            }
                            is Resource.Error -> EmptyRow(state.message)
                            is Resource.Success -> {
                                if (state.data.isEmpty()) {
                                    EmptyRow("Bạn chưa có ảnh đã mua nào.")
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(2),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 360.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(state.data, key = { it.characterId }) { item ->
                                            Column(
                                                modifier = Modifier
                                                    .hardSurface(color = Cream, offset = 2.dp, borderWidth = 2.dp)
                                                    .clickable { onSelectOwnedCharacter(item) }
                                                    .padding(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                RemoteThumbnail(
                                                    url = item.previewGifUrl,
                                                    label = item.characterName,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .background(MirageInk)
                                                )
                                                Text(
                                                    text = item.characterName,
                                                    color = Ink,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SourceDialogTab.TEXT_PROFILE -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 360.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                loadingProfiles -> CircularProgressIndicator(color = Ink)
                                textProfiles.isEmpty() -> EmptyRow("Chưa có mẫu chữ nào. Nhấn \"+ Tạo mới\" để tạo.")
                                else -> LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(textProfiles, key = { it.id }) { profile ->
                                        TextProfilePreviewCard(
                                            profile = profile,
                                            onSelect = { onSelectTextProfile(profile) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SourceDialogTab.IMAGE_REEL -> {
                        if (reels.isEmpty()) {
                            EmptyRow("Chưa có cuộn ảnh nào. Nhấn \"+ Tạo mới\" để tạo.")
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(reels, key = { it.id }) { reel ->
                                    PhotoSourceReelCell(
                                        reel = reel,
                                        onClick = { onSelectImageReel(reel) },
                                        modifier = Modifier.aspectRatio(0.95f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateTextDialog && marquee != null) {
        val busy = marqueeProfilesState?.busy == true
        Dialog(
            onDismissRequest = { if (!busy) showCreateTextDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Tạo mẫu chữ mới",
                onClose = { if (!busy) showCreateTextDialog = false },
                compact = true,
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .widthIn(max = 420.dp)
                    .padding(14.dp)
            ) {
                Text(
                    text = "Nhập tên mẫu chữ mới trước khi chỉnh sửa nội dung.",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
                HardTextField(
                    value = createTextName,
                    onValueChange = {
                        createTextName = it.take(40)
                        marquee.clearProfileError()
                    },
                    label = "Tên mẫu chữ",
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                marqueeProfilesState?.error?.let { err ->
                    Text(err, color = ErrorRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HardButton(
                        text = "Hủy",
                        onClick = { showCreateTextDialog = false },
                        enabled = !busy,
                        filled = false,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier.weight(0.8f).height(42.dp)
                    )
                    HardButton(
                        text = "Lưu tên & sửa",
                        onClick = {
                            marquee.createGenericProfile(createTextName) { createdId ->
                                showCreateTextDialog = false
                                onOpenMarqueeProfile(createdId)
                            }
                        },
                        enabled = createTextName.isNotBlank() && !busy,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier.weight(1.2f).height(42.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceCreateActionChip(
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .hardSurface(color = GreenLight, offset = 2.dp, borderWidth = 1.5.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = label,
            tint = Ink,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun PhotoSourceReelCell(
    reel: ImageReel,
    onClick: () -> Unit,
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
            .hardSurface(color = Cream, offset = 2.dp, borderWidth = 2.dp)
            .clickable(onClick = onClick)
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
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${reel.slides.size} ảnh · ${reel.intervalSeconds}s",
            color = MirageMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SourceOptionCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(98.dp)
            .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            color = Ink,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
        Text(
            text = subtitle,
            color = MirageMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
