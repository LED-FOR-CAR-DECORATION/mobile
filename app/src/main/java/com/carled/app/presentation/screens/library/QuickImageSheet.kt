package com.carled.app.presentation.screens.library

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.core.di.ServiceLocator
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

/**
 * "Trình chiếu ảnh" trên màn hình chính: chọn nhanh một bản thiết kế DIY,
 * chạm là chiếu lên LED (ảnh được LED lưu nên ở lại tới khi chọn nội dung khác).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickImageSheet(
    viewModel: ContentLibraryViewModel,
    connected: Boolean,
    onConnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val state by viewModel.editorState.collectAsState()
    val target by viewModel.quickTarget.collectAsState()
    var hint by remember { mutableStateOf<String?>(null) }
    val busy = state.status.isBusy

    ModalBottomSheet(
        onDismissRequest = {
            if (!busy) viewModel.clearQuickProjection()
            onDismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Cream
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Trình chiếu ảnh", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "Chạm vào bản thiết kế DIY để chiếu lên LED. Ảnh ở lại trên LED cho tới khi bạn chọn nội dung khác.",
                color = MirageMuted,
                fontSize = 13.sp
            )
            if (!connected) {
                Row(
                    Modifier.fillMaxWidth().flatSurface(color = Cream).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Chưa kết nối LED.", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    HardButton(text = "Kết nối", onClick = onConnect, modifier = Modifier.height(40.dp))
                }
            }

            val choose: (() -> Unit) -> Unit = { project ->
                if (!connected) hint = "Kết nối LED trước rồi chọn lại ảnh."
                else if (!busy) { hint = null; project() }
            }
            Box(Modifier.fillMaxWidth().height(380.dp)) {
                QuickDraftGrid(target, busy) { draft -> choose { viewModel.quickProjectDraft(draft) } }
            }
            QuickStatusLine(hint = hint, status = if (target != null) state.status else QuickProjectionStatus.Idle)
        }
    }
}

@Composable
private fun QuickStatusLine(hint: String?, status: QuickProjectionStatus) {
    val (text, color) = when {
        hint != null -> hint to MaterialTheme.colorScheme.error
        status is QuickProjectionStatus.Error -> status.message to MaterialTheme.colorScheme.error
        status is QuickProjectionStatus.Success -> "Đã chiếu ảnh lên LED ✓" to Ink
        status.isBusy -> "Đang gửi ảnh lên LED…" to Ink
        else -> return
    }
    Text(
        text,
        color = color,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().testTag("quickImageStatus")
    )
}

@Composable
private fun QuickDraftGrid(target: String?, busy: Boolean, onPick: (PixelDraft) -> Unit) {
    val context = LocalContext.current
    val result = remember(context) {
        runCatching { PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider).drafts() }
    }
    val drafts = result.getOrDefault(emptyList())
    when {
        result.isFailure -> EmptyNote("Không đọc được bản thiết kế đã lưu.")
        drafts.isEmpty() -> EmptyNote("Chưa có bản thiết kế DIY nào. Tạo trong Thư viện › Tự thiết kế.")
        else -> LazyVerticalGrid(
            GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(drafts, key = { it.id }) { draft ->
                QuickCell(
                    name = draft.name,
                    selected = target == quickKey(draft),
                    busy = busy,
                    onClick = { onPick(draft) }
                ) {
                    PixelPreview(
                        draft.document,
                        Modifier.fillMaxWidth().aspectRatio(
                            (draft.document.width.toFloat() / draft.document.height.coerceAtLeast(1)).coerceIn(0.5f, 3f)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickCell(
    name: String,
    selected: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    image: @Composable () -> Unit
) {
    Column(
        Modifier
            .flatSurface(color = if (selected) GreenLight else Cream, borderWidth = HardStyle.Border)
            .then(if (selected) Modifier.border(2.dp, Ink) else Modifier)
            .clickable(enabled = !busy, onClick = onClick)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.fillMaxWidth().flatSurface(color = Color.Black, borderWidth = 0.dp)) { image() }
        Text(
            name,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(
        text,
        color = Ink,
        fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().flatSurface(color = Cream).padding(12.dp)
    )
}