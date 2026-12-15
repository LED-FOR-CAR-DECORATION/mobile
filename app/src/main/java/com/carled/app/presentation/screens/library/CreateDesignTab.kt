package com.carled.app.presentation.screens.library

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.core.di.ServiceLocator
import com.carled.app.presentation.components.EmptyRow
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.canvas.ExportDialog
import com.carled.app.presentation.screens.canvas.ImageExportHelper
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DraftsPageSize = 4

@Composable
internal fun CreateDesignContent(
    openCanvas: (String?) -> Unit,
    onProject: (PixelDraft) -> Unit,
    modifier: Modifier = Modifier,
    externalRefreshKey: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableStateOf(0) }
    val activeAccountId = ServiceLocator.userPreferences.getUserId()
    val draftStore = remember(context, activeAccountId) {
        PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider, activeAccountId)
    }
    val diyPlan = remember(refreshKey, externalRefreshKey, activeAccountId) { draftStore.plan() }
    val draftsResult = remember(refreshKey, externalRefreshKey, activeAccountId) { runCatching { draftStore.drafts() } }
    val drafts = draftsResult.getOrDefault(emptyList())

    var detailDraft by remember { mutableStateOf<PixelDraft?>(null) }
    var draftPendingAction by remember { mutableStateOf<PixelDraft?>(null) }
    var showExportFormatDialog by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    fun closeActionFlows() {
        if (isWorking) return
        showExportFormatDialog = false
        draftPendingAction = null
    }

    var draftPage by rememberSaveable { mutableIntStateOf(0) }
    val totalDraftPages = calculateTotalPages(drafts.size, DraftsPageSize)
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
    val rows = remember(pagedDrafts) { pagedDrafts.chunked(2) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header pills matching the exact compact size of "Tải lại" in Kho ảnh Web
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Bản vẽ: ${drafts.size}/${diyPlan.limit} · ${diyPlan.title}",
                    color = Ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .flatSurface(color = GreenLight, borderWidth = HardStyle.Border * 2)
                    .clickable {
                        if (drafts.size >= diyPlan.limit) {
                            feedback = "Đã đủ ${diyPlan.limit} bản DIY của gói ${diyPlan.title}. Xóa bớt bản cũ hoặc nâng cấp gói."
                        } else {
                            feedback = null
                            openCanvas(null)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Tạo thiết kế",
                    tint = Ink,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Tạo thiết kế",
                    color = Ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }

        when {
            draftsResult.isFailure -> Box(Modifier.fillMaxWidth().weight(1f)) {
                EmptyRow("Không đọc được bản nháp.")
            }
            drafts.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f)) {
                EmptyRow("Chưa có thiết kế nào. Vẽ DIY rồi chọn Lưu nháp để thêm vào đây.")
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Uniform 2x2 grid mirroring Kho ảnh Web so all 4 items fit in 1 viewport
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (rowIndex in 0 until 2) {
                            val rowItems = rows.getOrNull(rowIndex).orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (rowItems.isNotEmpty()) {
                                    rowItems.forEach { draft ->
                                        SavedDraftCell(
                                            draft = draft,
                                            onClick = { detailDraft = draft },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(0.dp))
                }
            }
        }

        // Always render pagination bar so "Trước | 1 / 1 | Sau" shows even on a single page
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HardButton(
                text = "Trước",
                onClick = { draftPage = (draftPage - 1).coerceAtLeast(0) },
                enabled = draftPage > 0,
                filled = false,
                shadowOffset = HardStyle.SmallOffset,
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
            )
            Box(
                modifier = Modifier
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border * 2)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${draftPage + 1} / $totalDraftPages",
                    color = Ink,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            HardButton(
                text = "Sau",
                onClick = { draftPage = (draftPage + 1).coerceAtMost(totalDraftPages - 1) },
                enabled = draftPage < totalDraftPages - 1,
                filled = true,
                shadowOffset = HardStyle.SmallOffset,
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
            )
        }

        feedback?.let {
            Text(it, color = MirageMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    detailDraft?.let { draft ->
        DraftDetailModal(
            draft = draft,
            onDismiss = { detailDraft = null },
            onContinueDrawing = {
                detailDraft = null
                openCanvas(draft.id)
            },
            onProject = {
                detailDraft = null
                onProject(draft)
            },
            onDelete = {
                detailDraft = null
                isWorking = false
                showExportFormatDialog = false
                draftPendingAction = draft
            }
        )
    }

    draftPendingAction?.let { draft ->
        if (!showExportFormatDialog) {
            DraftActionDialog(
                draftName = draft.name,
                busy = isWorking,
                onDismiss = ::closeActionFlows,
                onDelete = {
                    if (isWorking) return@DraftActionDialog
                    isWorking = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching { draftStore.delete(draft.id) }.isSuccess
                        }
                        feedback = if (ok) "Đã xóa bản nháp." else "Không thể xóa bản nháp."
                        isWorking = false
                        showExportFormatDialog = false
                        draftPendingAction = null
                        if (ok) refreshKey++
                    }
                },
                onExport = {
                    if (!isWorking) showExportFormatDialog = true
                }
            )
        } else {
            ExportDialog(
                onDismiss = ::closeActionFlows,
                onConfirm = { format ->
                    if (isWorking) return@ExportDialog
                    isWorking = true
                    scope.launch {
                        val exported = withContext(Dispatchers.IO) {
                            ImageExportHelper.exportDocument(context, draft.document, draft.name, format)
                        }
                        val deleted = if (exported) {
                            withContext(Dispatchers.IO) {
                                runCatching { draftStore.delete(draft.id) }.isSuccess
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
internal fun SavedDraftCell(
    draft: PixelDraft,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .hardSurface(color = Cream, borderWidth = 2.dp, shadowColor = Ink)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PixelPreview(
            document = draft.document,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        Text(
            text = draft.name,
            color = Ink,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${draft.document.width}×${draft.document.height} · DIY",
            color = MirageMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DraftDetailModal(
    draft: PixelDraft,
    onDismiss: () -> Unit,
    onContinueDrawing: () -> Unit,
    onProject: () -> Unit,
    onDelete: () -> Unit
) {
    val safeHeight = draft.document.height.coerceAtLeast(1).toFloat()
    val safeWidth = draft.document.width.coerceAtLeast(1).toFloat()
    val docAspect = (safeWidth / safeHeight).coerceIn(0.6f, 2.2f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = "Chi tiết bản vẽ",
            onClose = onDismiss,
            compact = true,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Full preview image on Cream container matching Kho ảnh Web modal
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .flatSurface(color = Cream, borderWidth = 2.dp)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PixelPreview(
                        document = draft.document,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(docAspect)
                    )
                }

                // Detail info card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = 2.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = draft.name,
                            color = Ink,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .flatSurface(color = GreenLight, borderWidth = 1.5.dp)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Tự thiết kế",
                                color = Ink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = "Kích thước: ${draft.document.width}×${draft.document.height}",
                        color = MirageMuted,
                        fontSize = 12.sp
                    )
                }

                // 3 actions: Vẽ tiếp, Chiếu ảnh, Xóa ảnh
                HardButton(
                    text = "Chiếu ảnh",
                    onClick = onProject,
                    filled = true,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HardButton(
                        text = "Vẽ tiếp",
                        onClick = onContinueDrawing,
                        filled = false,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    )
                    HardButton(
                        text = "Xóa ảnh",
                        onClick = onDelete,
                        filled = false,
                        textColor = ErrorRed,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    )
                }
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
