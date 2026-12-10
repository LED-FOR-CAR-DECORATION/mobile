package com.carled.app.presentation.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.DeleteOutline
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.R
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
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DraftsPageSize = 3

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
    val draftStore = remember(context) {
        PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider)
    }
    val diyPlan = remember(refreshKey, externalRefreshKey) { draftStore.plan() }
    val draftsResult = remember(refreshKey, externalRefreshKey) { runCatching { draftStore.drafts() } }
    val drafts = draftsResult.getOrDefault(emptyList())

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
                text = "Bản nháp đã lưu · ${drafts.size}/${diyPlan.limit}",
                color = Ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Gói ${diyPlan.title} · Lưu trên điện thoại",
                color = MirageMuted,
                fontSize = 12.sp
            )
            when {
                draftsResult.isFailure -> EmptyRow("Không đọc được bản nháp.")
                drafts.isEmpty() -> EmptyRow("Chưa có thiết kế nào. Vẽ DIY rồi chọn Lưu nháp để thêm vào đây.")
                else -> {
                    pagedDrafts.forEach { draft ->
                        SavedDraftCard(
                            draft = draft,
                            onOpen = { openCanvas(draft.id) },
                            onDelete = {
                                isWorking = false
                                showExportFormatDialog = false
                                draftPendingAction = draft
                            },
                            onProject = { onProject(draft) }
                        )
                    }

                    if (totalDraftPages > 1) {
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
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .flatSurface(color = GreenLight, borderWidth = HardStyle.Border * 2)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${draftPage + 1} / $totalDraftPages",
                                    color = Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            HardButton(
                                text = "Sau",
                                onClick = { draftPage = (draftPage + 1).coerceAtMost(totalDraftPages - 1) },
                                enabled = draftPage < totalDraftPages - 1,
                                filled = true,
                                shadowOffset = HardStyle.SmallOffset,
                                modifier = Modifier.weight(1f)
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
                onDismiss = ::closeActionFlows,
                onDelete = {
                    if (isWorking) return@DraftActionDialog
                    isWorking = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching { PixelDraftStore(context).delete(draft.id) }.isSuccess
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
            .hardSurface(color = Cream, borderWidth = HardStyle.Border * 2, shadowColor = Ink)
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