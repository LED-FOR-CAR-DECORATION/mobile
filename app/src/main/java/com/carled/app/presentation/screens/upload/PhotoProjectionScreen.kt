package com.carled.app.presentation.screens.upload

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Storefront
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
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.*
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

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
    OWNED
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
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    onClick = vm::startUpload,
                    enabled = canProject,
                    filled = true,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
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
            }
        )
    }
}

@Composable
private fun ImageSourcePickerDialog(
    onDismiss: () -> Unit,
    onSelectDraft: (PixelDraft) -> Unit,
    onSelectOwnedCharacter: (CustomerOwnedCharacterResponse) -> Unit,
    onPickPhoneGallery: () -> Unit
) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(SourceDialogTab.MENU) }
    val drafts = remember(currentTab) {
        if (currentTab == SourceDialogTab.DIY) {
            runCatching { PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider).drafts() }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }
    var ownedState by remember {
        mutableStateOf<Resource<List<CustomerOwnedCharacterResponse>>>(Resource.Loading)
    }

    LaunchedEffect(currentTab) {
        if (currentTab == SourceDialogTab.OWNED) {
            ownedState = Resource.Loading
            ownedState = ServiceLocator.characterRepository.getOwnedCharacters()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = when (currentTab) {
                SourceDialogTab.MENU -> "Chọn nguồn ảnh"
                SourceDialogTab.DIY -> "Kho tự thiết kế (DIY)"
                SourceDialogTab.OWNED -> "Kho ảnh đã mua"
            },
            onClose = onDismiss,
            compact = true,
            scrollable = false,
            modifier = Modifier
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
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 2 primary options: DIY & Kho ảnh mua
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(112.dp)
                                    .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                                    .clickable { currentTab = SourceDialogTab.DIY }
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Brush,
                                    contentDescription = null,
                                    tint = Ink,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Kho DIY",
                                    color = Ink,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Bản vẽ tự tạo",
                                    color = MirageMuted,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(112.dp)
                                    .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                                    .clickable { currentTab = SourceDialogTab.OWNED }
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = null,
                                    tint = Ink,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Kho ảnh mua",
                                    color = Ink,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Ảnh đã sở hữu",
                                    color = MirageMuted,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Secondary option: Phone Gallery
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .flatSurface(color = Cream, borderWidth = 2.dp)
                                .clickable(onClick = onPickPhoneGallery)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = Ink,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Chọn ảnh từ thư viện điện thoại",
                                color = Ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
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
                                Column(
                                    modifier = Modifier
                                        .hardSurface(color = Cream, offset = 2.dp, borderWidth = 2.dp)
                                        .clickable { onSelectDraft(draft) }
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .background(MirageInk),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PixelPreview(
                                            document = draft.document,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(draft.document.width.toFloat() / draft.document.height.toFloat())
                                        )
                                    }
                                    Text(
                                        text = draft.name,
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
            }
        }
    }
}
