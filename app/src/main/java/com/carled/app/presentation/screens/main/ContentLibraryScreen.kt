package com.carled.app.presentation.screens.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.presentation.components.*
import com.carled.app.presentation.screens.upload.FitMode
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlin.math.ceil
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.carled.app.presentation.screens.canvas.ExportDialog
import com.carled.app.presentation.screens.canvas.ImageExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.carled.app.R
import androidx.compose.ui.draw.alpha

private val LibraryCardBorder = 3.dp
private const val PageSize = 8
private const val DraftsPageSize = 3

private enum class PictureFilter(val label: String) {
    CREATE_DESIGN("Tự thiết kế"),
    OWNED_CHARACTERS("Kho ảnh web"),
    DEVICE_GALLERY("Kho ảnh của bạn")
}

private sealed interface PictureDetailItem {
    data class OwnedCharacter(val character: CustomerOwnedCharacterResponse) : PictureDetailItem
    data class LocalDraft(val draft: PixelDraft) : PictureDetailItem
    data class DeviceImage(val photo: DevicePhoto) : PictureDetailItem
}

@Composable
fun ContentLibraryScreen(
    userId: String,
    openCanvas: (String?) -> Unit,
    back: () -> Unit = {}
) {
    WindowFrame(
        title = "Thư viện nội dung",
        onClose = back,
        modifier = Modifier.fillMaxSize()
    ) {
        PictureGridContent(userId = userId, openCanvas = openCanvas)
    }
}

@Composable
private fun CreateDesignContent(
    openCanvas: (String?) -> Unit,
    onProject: (PixelDraft) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableStateOf(0) }
    val draftsResult = remember(refreshKey) { runCatching { PixelDraftStore(context).drafts() } }
    val drafts = draftsResult.getOrDefault(emptyList())

    var draftPendingAction by remember { mutableStateOf<PixelDraft?>(null) }
    var showExportFormatDialog by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    var draftPage by rememberSaveable { mutableIntStateOf(0) }
    val totalDraftPages = ((drafts.size + DraftsPageSize - 1) / DraftsPageSize).coerceAtLeast(1)
    LaunchedEffect(drafts.size) {
        if (draftPage >= totalDraftPages) {
            draftPage = (totalDraftPages - 1).coerceAtLeast(0)
        }
    }
    val pagedDrafts = remember(drafts, draftPage) {
        val fromIndex = (draftPage * DraftsPageSize).coerceAtMost(drafts.size)
        val toIndex = (fromIndex + DraftsPageSize).coerceAtMost(drafts.size)
        drafts.subList(fromIndex, toIndex)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HardButton(
            text = "+ Tạo thiết kế",
            onClick = { openCanvas(null) },
            shadowOffset = HardStyle.CardOffset,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Bản nháp đã lưu",
                color = Ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
            when {
                draftsResult.isFailure -> {
                    EmptyRow("Không đọc được bản nháp.")
                }
                drafts.isEmpty() -> {
                    EmptyRow("Chưa có thiết kế nào. Vẽ DIY rồi chọn Lưu nháp để thêm vào đây.")
                }
                else -> {
                    pagedDrafts.forEach { draft ->
                        SavedDraftCard(
                            draft = draft,
                            onOpen = { openCanvas(draft.id) },
                            onDelete = { draftPendingAction = draft },
                            onProject = { onProject(draft) }
                        )
                    }

                    if (totalDraftPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DraftPagerButton(
                                label = "< Trước",
                                enabled = draftPage > 0,
                                onClick = { draftPage = (draftPage - 1).coerceAtLeast(0) },
                                modifier = Modifier.weight(1f).height(40.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .flatSurface(color = GreenLight)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Trang ${draftPage + 1}/$totalDraftPages",
                                    color = Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            DraftPagerButton(
                                label = "Sau >",
                                enabled = draftPage < totalDraftPages - 1,
                                onClick = { draftPage = (draftPage + 1).coerceAtMost(totalDraftPages - 1) },
                                modifier = Modifier.weight(1f).height(40.dp)
                            )
                        }
                    }
                }
            }
        }

        feedback?.let {
            Text(it, color = MirageMuted, fontSize = 12.sp)
        }
    }

    draftPendingAction?.let { draft ->
        if (!showExportFormatDialog) {
            DraftActionDialog(
                draftName = draft.name,
                busy = isWorking,
                onDismiss = { draftPendingAction = null },
                onDelete = {
                    isWorking = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching { PixelDraftStore(context).delete(draft.id) }.isSuccess
                        }
                        feedback = if (ok) "Đã xóa bản nháp." else "Không thể xóa bản nháp."
                        isWorking = false
                        draftPendingAction = null
                        if (ok) refreshKey++
                    }
                },
                onExport = { showExportFormatDialog = true }
            )
        } else {
            ExportDialog(
                onDismiss = {
                    showExportFormatDialog = false
                    draftPendingAction = null
                },
                onConfirm = { format ->
                    isWorking = true
                    scope.launch {
                        val exported = withContext(Dispatchers.IO) {
                            ImageExportHelper.exportDocument(context, draft.document, draft.name, format)
                        }
                        val deleted = if (exported) {
                            withContext(Dispatchers.IO) {
                                runCatching { PixelDraftStore(context).delete(draft.id) }.isSuccess
                            }
                        } else false
                        feedback = when {
                            exported && deleted -> "Đã xuất ảnh vào Gallery và xóa bản nháp."
                            exported -> "Đã xuất ảnh, nhưng không xóa được bản nháp."
                            else -> "Không thể xuất ảnh vào Gallery."
                        }
                        isWorking = false
                        showExportFormatDialog = false
                        draftPendingAction = null
                        if (exported) refreshKey++
                    }
                }
            )
        }
    }
}

@Composable
private fun DraftPagerButton(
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
@Composable
private fun SavedDraftCard(
    draft: PixelDraft,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onProject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeHeight = draft.document.height.coerceAtLeast(1).toFloat()
    val safeWidth = draft.document.width.coerceAtLeast(1).toFloat()
    val ratio = (safeWidth / safeHeight).coerceIn(0.5f, 3f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .hardSurface(color = Cream, borderWidth = LibraryCardBorder, shadowColor = Ink)
            .clickable(onClick = onOpen)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                .padding(6.dp)
        ) {
            PixelPreview(
                draft.document,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = draft.name,
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${draft.document.width}×${draft.document.height} · Bản nháp DIY",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                    .clickable(onClick = onOpen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = "Sửa bản nháp",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .flatSurface(color = GreenLight, borderWidth = HardStyle.Border)
                    .clickable(onClick = onProject),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Cast,
                    contentDescription = "Chiếu lên LED",
                    tint = Ink,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "Xóa bản nháp",
                    tint = Ink,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun DraftActionDialog(
    draftName: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit
) {
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = "Xóa bản nháp?",
            onClose = if (!busy) onDismiss else null,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(min = 340.dp, max = 560.dp)
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "\"$draftName\" sẽ bị xóa khỏi điện thoại. Chọn Xuất ra PNG/JPEG để giữ lại ảnh trước khi xóa.",
                    color = Ink,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                HardButton(
                    text = if (busy) "Đang xử lý…" else "Xuất ra PNG/JPEG rồi xóa",
                    onClick = onExport,
                    enabled = !busy,
                    filled = true,
                    shadowOffset = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HardButton(
                        text = "Hủy bỏ",
                        onClick = onDismiss,
                        enabled = !busy,
                        filled = false,
                        shadowOffset = 2.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    )
                    HardButton(
                        text = "Xóa",
                        onClick = onDelete,
                        enabled = !busy,
                        filled = false,
                        shadowOffset = 2.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PaginationControls(
    currentPage: Int,
    totalPages: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalPages <= 1) return

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        HardButton(
            text = "Trước",
            onClick = onPrevious,
            enabled = currentPage > 0,
            filled = false,
            shadowOffset = 4.dp,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .flatSurface(color = Cream, borderWidth = LibraryCardBorder)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${currentPage + 1} / $totalPages",
                color = Ink,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.labelLarge
            )
        }
        HardButton(
            text = "Sau",
            onClick = onNext,
            enabled = currentPage < totalPages - 1,
            filled = true,
            shadowOffset = 4.dp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PictureGridContent(
    userId: String,
    openCanvas: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: ContentLibraryViewModel = viewModel(key = "contentLibrary:$userId")
    val context = LocalContext.current
    var filter by remember { mutableStateOf(PictureFilter.OWNED_CHARACTERS) }
    var page by remember { mutableIntStateOf(0) }
    var selectedItem by remember { mutableStateOf<PictureDetailItem?>(null) }
    val ownedCharactersState by viewModel.ownedCharacters.collectAsState()

    LaunchedEffect(filter) { page = 0 }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PictureFilter.entries.forEach { option ->
                LibraryFilterChip(
                    label = option.label,
                    selected = filter == option,
                    onClick = { filter = option }
                )
            }
        }

        if (filter == PictureFilter.OWNED_CHARACTERS) {
            val refreshing = ownedCharactersState is Resource.Loading
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .flatSurface(color = Cream, borderWidth = LibraryCardBorder)
                        .clickable(
                            enabled = !refreshing,
                            role = Role.Button,
                            onClickLabel = "Tải lại danh sách Character",
                            onClick = {
                                page = 0
                                viewModel.loadOwnedCharacters()
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Ink, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Tải lại danh sách Character",
                            tint = Ink,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Tải lại",
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        when (filter) {
            PictureFilter.CREATE_DESIGN -> {
                CreateDesignContent(
                    openCanvas = openCanvas,
                    onProject = { draft -> selectedItem = PictureDetailItem.LocalDraft(draft) }
                )
            }

            PictureFilter.DEVICE_GALLERY -> {
                DeviceGalleryContent(
                    viewModel = viewModel,
                    onPhotoClick = { photo -> selectedItem = PictureDetailItem.DeviceImage(photo) }
                )
            }

            PictureFilter.OWNED_CHARACTERS -> {
                when (val s = ownedCharactersState) {
                    is Resource.Loading -> Box(
                        Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Ink)
                    }

                    is Resource.Error -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .flatSurface(color = Cream, borderWidth = LibraryCardBorder)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(s.message, color = MaterialTheme.colorScheme.error)
                        MirageButton("Thử lại", viewModel::loadOwnedCharacters, Modifier.fillMaxWidth())
                    }

                    is Resource.Success -> {
                        if (s.data.isEmpty()) {
                            EmptyRow("Bạn chưa sở hữu character nào. Mua trong Store để xem tại đây.")
                        } else {
                            val totalPages = ceil(s.data.size.toFloat() / PageSize).toInt().coerceAtLeast(1)
                            val safePage = page.coerceIn(0, totalPages - 1)
                            val pageItems = remember(s.data, safePage) {
                                s.data.drop(safePage * PageSize).take(PageSize)
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pageItems.chunked(2).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        rowItems.forEach { character ->
                                            OwnedCharacterCell(
                                                character = character,
                                                onClick = {
                                                    selectedItem = PictureDetailItem.OwnedCharacter(character)
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (rowItems.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }

                                PaginationControls(
                                    currentPage = safePage,
                                    totalPages = totalPages,
                                    onPrevious = { page = (safePage - 1).coerceAtLeast(0) },
                                    onNext = { page = (safePage + 1).coerceAtMost(totalPages - 1) }
                                )
                            }
                        }
                    }
                }
            }

        }
    }

    selectedItem?.let { item ->
        val editorState by viewModel.editorState.collectAsState()
        LaunchedEffect(item) {
            when (item) {
                is PictureDetailItem.OwnedCharacter -> viewModel.prepareCharacter(item.character)
                is PictureDetailItem.LocalDraft -> viewModel.prepareDraft(item.draft)
                is PictureDetailItem.DeviceImage -> viewModel.prepareDevicePhoto(context, item.photo)
            }
        }
        PictureDetailModal(
            item = item,
            editorState = editorState,
            onFitModeChange = viewModel::setFitMode,
            onBrightnessChange = viewModel::setBrightness,
            onContrastChange = viewModel::setContrast,
            onDismiss = {
                selectedItem = null
                viewModel.resetQuickProjection()
            },
            onQuickProjection = {
                when (item) {
                    is PictureDetailItem.OwnedCharacter -> viewModel.quickProjectCharacter(item.character)
                    is PictureDetailItem.LocalDraft -> viewModel.quickProjectDraft(item.draft)
                    is PictureDetailItem.DeviceImage -> viewModel.quickProjectDevicePhoto(context, item.photo)
                }
            }
        )
    }
}

@Composable
private fun LibraryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .flatSurface(
                color = if (selected) GreenLight else Cream,
                borderWidth = LibraryCardBorder
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = Ink,
            fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun PictureDetailModal(
    item: PictureDetailItem,
    editorState: LibraryProjectionEditorState,
    onFitModeChange: (FitMode) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onContrastChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onQuickProjection: () -> Unit
) {
    val status = editorState.status
    val busy = status.isBusy || editorState.isPreparing

    val radioColors = RadioButtonDefaults.colors(
        selectedColor = Green,
        unselectedColor = Ink,
        disabledSelectedColor = Ink.copy(alpha = 0.4f),
        disabledUnselectedColor = Ink.copy(alpha = 0.4f)
    )

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = when (item) {
                is PictureDetailItem.OwnedCharacter -> item.character.characterName
                is PictureDetailItem.LocalDraft -> item.draft.name
                is PictureDetailItem.DeviceImage -> item.photo.name
            },
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f),
            onClose = if (!busy) onDismiss else null,
            compact = true,
            footer = {
                when (status) {
                    QuickProjectionStatus.Success -> MirageButton(
                        text = "Xong",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                    is QuickProjectionStatus.Error -> MirageButton(
                        text = "Thử lại",
                        onClick = onQuickProjection,
                        modifier = Modifier.fillMaxWidth()
                    )
                    else -> MirageButton(
                        text = if (status.isBusy) "Đang chiếu…" else "Quick projection",
                        onClick = onQuickProjection,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && editorState.previewDocument != null
                    )
                }
            }
        ) {
            if (editorState.previewDocument != null) {
                PixelPreview(
                    document = editorState.previewDocument,
                    modifier = Modifier.fillMaxWidth().aspectRatio(2f)
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().aspectRatio(2f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Ink)
                }
            }

            when (item) {
                is PictureDetailItem.OwnedCharacter -> {
                    val c = item.character
                    Text("ID: #${c.characterId}", color = MirageMuted, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "Số khung hình: ${editorState.frameCount.coerceAtLeast(1)} · Delay: ${editorState.frameDelayMs} ms",
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                is PictureDetailItem.LocalDraft -> {
                    val d = item.draft
                    Text(
                        text = "Resolution: ${d.document.width}×${d.document.height} · Số khung hình: ${editorState.frameCount.coerceAtLeast(1)} · Delay: ${editorState.frameDelayMs} ms",
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                is PictureDetailItem.DeviceImage -> {
                    val p = item.photo
                    Text(
                        text = "Ảnh gốc: ${p.width}×${p.height} · Số khung hình: ${editorState.frameCount.coerceAtLeast(1)}",
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Text("Khung hình", color = Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FitMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { onFitModeChange(mode) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = editorState.fitMode == mode,
                        onClick = { onFitModeChange(mode) },
                        enabled = !busy,
                        colors = radioColors
                    )
                    Text(mode.displayName, color = Ink)
                }
            }

            Text("Độ sáng ảnh · ${editorState.brightnessPercent}%", color = Ink)
            HardSlider(
                value = editorState.brightnessPercent.toFloat(),
                onValueChange = { onBrightnessChange(it.toInt()) },
                valueRange = 40f..220f,
                enabled = !busy && editorState.previewDocument != null
            )

            Text("Độ tương phản · ${editorState.contrastPercent}%", color = Ink)
            HardSlider(
                value = editorState.contrastPercent.toFloat(),
                onValueChange = { onContrastChange(it.toInt()) },
                valueRange = 40f..220f,
                enabled = !busy && editorState.previewDocument != null
            )

            QuickProjectionStatusRow(status)
        }
    }
}

@Composable
private fun QuickProjectionStatusRow(status: QuickProjectionStatus) {
    val label = when (status) {
        QuickProjectionStatus.Idle -> null
        QuickProjectionStatus.Connecting -> "Đang kiểm tra kết nối LED…"
        QuickProjectionStatus.Downloading -> "Đang tải ảnh động…"
        QuickProjectionStatus.Decoding -> "Đang xử lý khung hình…"
        QuickProjectionStatus.Sending -> "Đang gửi lên LED…"
        QuickProjectionStatus.WaitingAck -> "Đang chờ LED xác nhận…"
        QuickProjectionStatus.Success -> "LED đã xác nhận chiếu thành công!"
        is QuickProjectionStatus.Error -> status.message
    } ?: return

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (status.isBusy) {
            CircularProgressIndicator(Modifier.size(16.dp), color = Ink, strokeWidth = 2.dp)
        }
        Text(
            label,
            color = when (status) {
                is QuickProjectionStatus.Error -> MaterialTheme.colorScheme.error
                QuickProjectionStatus.Success -> MaterialTheme.colorScheme.primary
                else -> MirageMuted
            }
        )
    }
}

@Composable
private fun TruncatableTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    var hasOverflow by remember(title, expanded) { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            color = Ink,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = if (expanded) TextOverflow.Clip else TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) {
                    hasOverflow = result.hasVisualOverflow
                }
            }
        )
        if (!expanded && hasOverflow) {
            Text(
                text = "Xem thêm",
                color = Green,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(
                    role = Role.Button,
                    onClickLabel = "Xem thêm tiêu đề"
                ) {
                    expanded = true
                }
            )
        } else if (expanded) {
            Text(
                text = "Rút gọn",
                color = Green,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(
                    role = Role.Button,
                    onClickLabel = "Rút gọn tiêu đề"
                ) {
                    expanded = false
                }
            )
        }
    }
}

@Composable
private fun OwnedCharacterCell(
    character: CustomerOwnedCharacterResponse,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .hardSurface(color = Cream, borderWidth = LibraryCardBorder, shadowColor = Ink)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        RemoteThumbnail(character.previewGifUrl, character.characterName, Modifier.fillMaxWidth().aspectRatio(1f))
        TruncatableTitle(title = character.characterName)
        Text("${character.frameCount} khung hình", color = MirageMuted, style = MaterialTheme.typography.labelSmall)
    }
}

private fun galleryPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

// On Android 14+ the user may grant only "selected photos", which still lets MediaStore return those photos.
private fun hasGalleryAccess(context: Context): Boolean =
    galleryPermissions().any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

@Composable
private fun DeviceGalleryContent(
    viewModel: ContentLibraryViewModel,
    onPhotoClick: (DevicePhoto) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.galleryState.collectAsState()
    var hasAccess by remember { mutableStateOf(hasGalleryAccess(context)) }
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasAccess = hasGalleryAccess(context)
        permissionDenied = !hasAccess
    }

    // Ask for permission automatically the first time the tab is opened; the buttons below remain as a fallback.
    LaunchedEffect(hasAccess) {
        if (hasAccess) {
            viewModel.loadDeviceGallery(context, 0)
        } else if (!viewModel.galleryPermissionAutoRequested) {
            viewModel.galleryPermissionAutoRequested = true
            permissionLauncher.launch(galleryPermissions())
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!hasAccess) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .flatSurface(color = Cream, borderWidth = LibraryCardBorder)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Cho phép ứng dụng đọc ảnh trong điện thoại để chọn ảnh chiếu lên LED.",
                    color = Ink,
                    fontSize = 14.sp
                )
                HardButton(
                    text = "Cấp quyền truy cập ảnh",
                    onClick = { permissionLauncher.launch(galleryPermissions()) },
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
                if (permissionDenied) {
                    HardButton(
                        text = "Mở cài đặt ứng dụng",
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                            )
                        },
                        filled = false,
                        shadowOffset = HardStyle.CardOffset,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.totalCount > 0) "${state.totalCount} ảnh trong điện thoại" else "",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
                Row(
                    Modifier
                        .flatSurface(color = Cream, borderWidth = LibraryCardBorder)
                        .clickable(
                            enabled = !state.isLoading,
                            role = Role.Button,
                            onClickLabel = "Tải lại kho ảnh",
                            onClick = { viewModel.loadDeviceGallery(context, state.page) }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Ink, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Tải lại kho ảnh",
                            tint = Ink,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text("Tải lại", color = Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            when {
                state.error != null -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = LibraryCardBorder)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    MirageButton(
                        "Thử lại",
                        { viewModel.loadDeviceGallery(context, state.page) },
                        Modifier.fillMaxWidth()
                    )
                }

                state.isLoading && state.photos.isEmpty() -> Box(
                    Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Ink)
                }

                state.photos.isEmpty() -> EmptyRow("Không tìm thấy ảnh nào trong thư viện điện thoại.")

                else -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.photos.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { photo ->
                                DevicePhotoCell(
                                    photo = photo,
                                    onClick = { onPhotoClick(photo) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    PaginationControls(
                        currentPage = state.page,
                        totalPages = state.totalPages,
                        onPrevious = {
                            if (!state.isLoading) viewModel.loadDeviceGallery(context, state.page - 1)
                        },
                        onNext = {
                            if (!state.isLoading) viewModel.loadDeviceGallery(context, state.page + 1)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DevicePhotoCell(
    photo: DevicePhoto,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .hardSurface(color = Cream, borderWidth = LibraryCardBorder, shadowColor = Ink)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DevicePhotoThumbnail(
            photo = photo,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        )
        TruncatableTitle(title = photo.name)
        Text(
            text = if (photo.isGif) "GIF · ${photo.width}×${photo.height}" else "${photo.width}×${photo.height}",
            color = MirageMuted,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun DevicePhotoThumbnail(photo: DevicePhoto, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, photo.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { decodeThumbnail(context, photo.uri) }.getOrNull()
        }
    }
    Box(
        modifier = modifier.flatSurface(color = Cream, borderWidth = HardStyle.Border),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = photo.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(Modifier.size(20.dp), color = Ink, strokeWidth = 2.dp)
        }
    }
}

private fun decodeThumbnail(context: Context, uri: Uri, targetPx: Int = 320): ImageBitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
    return resolver.openInputStream(uri).use { input ->
        BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }?.asImageBitmap()
}