package com.carled.app.presentation.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardSlider
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.components.sectionSurface
import com.carled.app.presentation.screens.upload.FitMode
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

private val ConsumeAllDragConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.Drag) available else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.Drag) available else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

@Composable
internal fun ProjectionEditorScreen(
    viewModel: ContentLibraryViewModel,
    item: PictureDetailItem,
    onClose: () -> Unit,
    requireLed: (() -> Unit) -> Unit = { it() }
) {
    LaunchedEffect(item) {
        when (item) {
            is PictureDetailItem.OwnedCharacter -> viewModel.prepareCharacter(item.character)
            is PictureDetailItem.LocalDraft -> viewModel.prepareDraft(item.draft)
        }
    }

    val state by viewModel.editorState.collectAsState()
    val busy = state.status.isBusy || state.isPreparing

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .padding(8.dp)
    ) {
        WindowFrame(
            title = item.title,
            modifier = Modifier.fillMaxSize(),
            onClose = if (!busy) onClose else null,
            compact = true,
            fillContent = true,
            scrollable = false
        ) {
            // Combined Xem trước LED + Khung hình + Độ tương phản (Retro OS frame, no scroll needed)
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
                            fontSize = 11.sp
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
                            val currentCanPan by rememberUpdatedState(!busy && state.canPan)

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
                                            viewModel.pan(dragAmount.x / widthPx, dragAmount.y / heightPx)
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
                                if (state.isPreparing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Text("Chưa có ảnh xem trước", color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // Compact Khung hình selector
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
                                        .clickable(enabled = !busy) { viewModel.setFitMode(mode) }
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

                    // Compact Độ tương phản slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Độ tương phản",
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        HardSlider(
                            value = state.contrastPercent.toFloat(),
                            onValueChange = { viewModel.setContrast(it.toInt()) },
                            valueRange = 40f..220f,
                            enabled = !busy && state.previewDocument != null
                        )
                    }
                }
            }

            // Bottom action: status + Chiếu lên LED
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                ) {
                    if (busy) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxSize(),
                            color = Green,
                            trackColor = Cream
                        )
                    }
                }

                QuickProjectionStatusRow(state.status)

                HardButton(
                    text = when {
                        state.status is QuickProjectionStatus.Success -> "Đã chiếu xong"
                        busy -> "Đang chiếu…"
                        else -> "Chiếu lên LED"
                    },
                    onClick = { requireLed(viewModel::project) },
                    enabled = !busy && state.previewDocument != null,
                    filled = true,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickProjectionStatusRow(status: QuickProjectionStatus) {
    val (text, isError) = when (status) {
        QuickProjectionStatus.Idle -> return
        QuickProjectionStatus.Connecting -> "Đang kết nối LED…" to false
        QuickProjectionStatus.Downloading -> "Đang tải ảnh…" to false
        QuickProjectionStatus.Decoding -> "Đang xử lý khung hình…" to false
        QuickProjectionStatus.Sending -> "Đang gửi lên LED…" to false
        QuickProjectionStatus.WaitingAck -> "Đang chờ LED xác nhận…" to false
        QuickProjectionStatus.Success -> "LED đã xác nhận hiển thị ảnh." to false
        is QuickProjectionStatus.Error -> status.message to true
    }
    Text(
        text = text,
        fontSize = 12.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        color = if (isError) MaterialTheme.colorScheme.error else Ink
    )
}
