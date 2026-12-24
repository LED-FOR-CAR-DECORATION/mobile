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
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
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
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.Dispatchers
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
    TEXT_PROFILE
}

@Composable
fun PhotoProjectionScreen(
    vm: UploadViewModel,
    back: () -> Unit,
    onConnectDevice: () -> Unit,
    character: CustomerOwnedCharacterResponse? = null
) {
    val state by vm.uiState.collectAsState()
    val connection by vm.connection.collectAsState()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { vm.onImageSelected(context, it) } }

    var showSourceDialog by remember { mutableStateOf(false) }
    val guideController = LocalUserGuideController.current
    val isGuideActive = guideController?.isActive == true

    LaunchedEffect(guideController, showSourceDialog, state.previewDocument != null) {
        if (showSourceDialog) {
            guideController?.setActivityScreenContext(GuideScreenContext.NONE)
        } else if (state.previewDocument == null) {
            guideController?.setActivityScreenContext(GuideScreenContext.PHOTO_EMPTY)
        } else {
            guideController?.setActivityScreenContext(GuideScreenContext.PHOTO_READY_TO_PROJECT)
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
    val isConnected = connection is ConnectionState.Connected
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
                    onClick = { showSourceDialog = true },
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
                    )
                }

                HardButton(
                    text = if (state.isUploading) "Đang chiếu…" else "Chiếu lên LED",
                    onClick = {
                        if (canProject) {
                            vm.startUpload()
                            if (isGuideActive) guideController?.stop()
                        } else if (!isConnected && isGuideActive) {
                            guideController?.stop()
                            onConnectDevice()
                        }
                    },
                    enabled = canProject || (isGuideActive && state.previewDocument != null && editable && !state.isProcessing),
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
            onDismiss = { showSourceDialog = false },
            onSelectDraft = { draft ->
                showSourceDialog = false
                vm.onDraftSelected(draft)
            },
            onSelectOwnedCharacter = { owned ->
                showSourceDialog = false
                vm.loadRemoteCharacter(
                    context = context,
                    imageUrl = owned.previewGifUrl,
                    forceReload = true,
                    label = owned.characterName
                )
            },
            onPickPhoneGallery = {
                showSourceDialog = false
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onSelectTextProfile = { profile ->
                showSourceDialog = false
                vm.onTextProfileSelected(profile)
            }
        )
    }
}

@Composable
private fun ImageSourcePickerDialog(
    onDismiss: () -> Unit,
    onSelectDraft: (PixelDraft) -> Unit,
    onSelectOwnedCharacter: (CustomerOwnedCharacterResponse) -> Unit,
    onPickPhoneGallery: () -> Unit,
    onSelectTextProfile: (TextProfile) -> Unit
) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(SourceDialogTab.MENU) }
    val activeUserId = ServiceLocator.userPreferences.getUserId()
    val drafts = remember(currentTab, activeUserId) {
        if (currentTab == SourceDialogTab.DIY) {
            runCatching { PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider, activeUserId).drafts() }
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

    LaunchedEffect(currentTab, activeUserId) {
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
                },
                onClose = onDismiss,
                guideHost = GuideOverlayHost.SOURCE_DIALOG,
                compact = true,
                scrollable = false,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 420.dp)
                    .heightIn(max = 520.dp)
            ) {
                if (currentTab != SourceDialogTab.MENU) {
                    Row(
                        modifier = Modifier
                            .flatSurface(color = Cream, borderWidth = 1.5.dp)
                            .clickable { currentTab = SourceDialogTab.MENU }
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
                                icon = { Icon(Icons.Default.Brush, null, tint = Ink, modifier = Modifier.size(28.dp)) },
                                onClick = { currentTab = SourceDialogTab.DIY },
                                modifier = Modifier.weight(1f)
                            )
                            SourceOptionCard(
                                title = "Kho ảnh mua",
                                subtitle = "Ảnh đã sở hữu",
                                icon = { Icon(Icons.Default.Storefront, null, tint = Ink, modifier = Modifier.size(28.dp)) },
                                onClick = { currentTab = SourceDialogTab.OWNED },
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
                                icon = { Icon(Icons.Default.PhotoLibrary, null, tint = Ink, modifier = Modifier.size(28.dp)) },
                                onClick = onPickPhoneGallery,
                                modifier = Modifier.weight(1f)
                            )
                            SourceOptionCard(
                                title = "Mẫu chữ",
                                subtitle = "Mẫu chữ đã lưu",
                                icon = { Icon(Icons.Default.TextFields, null, tint = Ink, modifier = Modifier.size(28.dp)) },
                                onClick = { currentTab = SourceDialogTab.TEXT_PROFILE },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                SourceDialogTab.DIY -> {
                    if (drafts.isEmpty()) {
                        EmptyRow("Chưa có bản vẽ DIY nào.")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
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
                                        .heightIn(max = 380.dp),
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
                            .heightIn(min = 180.dp, max = 380.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            loadingProfiles -> CircularProgressIndicator(color = Ink)
                            textProfiles.isEmpty() -> EmptyRow("Chưa có mẫu chữ nào.")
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
            }
        }
        }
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
            .height(112.dp)
            .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.height(8.dp))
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
