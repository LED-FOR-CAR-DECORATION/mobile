package com.carled.app.presentation.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.carled.app.presentation.components.DeviceSection
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardSlider
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.screens.upload.FitMode
import com.carled.app.presentation.screens.upload.PanelSize
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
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
    onClose: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(item) {
        when (item) {
            is PictureDetailItem.OwnedCharacter -> viewModel.prepareCharacter(item.character)
            is PictureDetailItem.LocalDraft -> viewModel.prepareDraft(item.draft)
            is PictureDetailItem.DeviceImage -> viewModel.prepareDevicePhoto(context, item.photo)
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
            onClose = if (!busy) onClose else null
        ) {
            // 1. Screen sizes
            DeviceSection(title = "Kích thước màn hình LED") {
                PanelSizeDropdown(
                    selected = state.panelSize,
                    enabled = !busy,
                    onSelect = viewModel::setPanelSize
                )
            }

            // 2. Preview
            DeviceSection(title = "Xem trước LED · ${state.panelSize.label}") {
                PreviewArea(
                    state = state,
                    enabled = !busy,
                    onPan = viewModel::pan
                )
            }

            // 3. Displays (cover, stretch, etc.)
            DeviceSection(title = "Khung hình") {
                FitModeList(
                    selected = state.fitMode,
                    enabled = !busy,
                    onSelect = viewModel::setFitMode
                )
            }

            // 4. Brightness and contrast
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .flatSurface(color = Cream)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Độ sáng ảnh · ${state.brightnessPercent}%", color = Ink, fontWeight = FontWeight.Bold)
                HardSlider(
                    value = state.brightnessPercent.toFloat(),
                    onValueChange = { viewModel.setBrightness(it.toInt()) },
                    valueRange = 40f..220f,
                    enabled = !busy && state.previewDocument != null
                )

                Text("Độ tương phản · ${state.contrastPercent}%", color = Ink, fontWeight = FontWeight.Bold)
                HardSlider(
                    value = state.contrastPercent.toFloat(),
                    onValueChange = { viewModel.setContrast(it.toInt()) },
                    valueRange = 40f..220f,
                    enabled = !busy && state.previewDocument != null
                )
            }

            // 5. Chiếu lên LED
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Chỉnh ảnh trước khi chiếu lên LED",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Ink
                )
                ItemSummary(item, state)

                HardButton(
                    text = when {
                        state.status is QuickProjectionStatus.Success -> "Đã chiếu xong"
                        busy -> "Đang chiếu…"
                        else -> "Chiếu lên LED"
                    },
                    onClick = viewModel::project,
                    enabled = !busy && state.previewDocument != null,
                    filled = true,
                    shadowOffset = HardStyle.CardOffset,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                )

                if (busy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Green,
                        trackColor = Cream
                    )
                }

                QuickProjectionStatusRow(state.status)
            }
        }
    }
}

@Composable
private fun ItemSummary(item: PictureDetailItem, state: LibraryProjectionEditorState) {
    val text = when (item) {
        is PictureDetailItem.OwnedCharacter ->
            "ID: #${item.character.characterId} · Số khung hình: ${state.frameCount.coerceAtLeast(1)} · Delay: ${state.frameDelayMs} ms"
        is PictureDetailItem.LocalDraft ->
            "Resolution gốc: ${item.draft.document.width}×${item.draft.document.height} · Số khung hình: ${state.frameCount.coerceAtLeast(1)} · Delay: ${state.frameDelayMs} ms"
        is PictureDetailItem.DeviceImage -> {
            val sizeLabel = if (item.photo.width > 0 && item.photo.height > 0) {
                "${item.photo.width}×${item.photo.height}"
            } else {
                "Không rõ kích thước"
            }
            "Ảnh gốc: $sizeLabel · Số khung hình: ${state.frameCount.coerceAtLeast(1)}"
        }
    }
    Text(text = text, color = MirageMuted, style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PanelSizeDropdown(
    selected: PanelSize,
    enabled: Boolean,
    onSelect: (PanelSize) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (!enabled) expanded = false
    }
    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selected.label,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text("Kích thước") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            PanelSize.entries.forEach { size ->
                DropdownMenuItem(
                    text = { Text(size.label) },
                    onClick = {
                        onSelect(size)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun FitModeList(selected: FitMode, enabled: Boolean, onSelect: (FitMode) -> Unit) {
    val radioColors = RadioButtonDefaults.colors(
        selectedColor = Green,
        unselectedColor = Ink,
        disabledSelectedColor = Ink.copy(alpha = 0.4f),
        disabledUnselectedColor = Ink.copy(alpha = 0.4f)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FitMode.entries.forEach { mode ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onSelect(mode) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = selected == mode,
                    onClick = { onSelect(mode) },
                    enabled = enabled,
                    colors = radioColors
                )
                Text(mode.displayName, color = Ink)
            }
        }
    }
}

@Composable
private fun PreviewArea(
    state: LibraryProjectionEditorState,
    enabled: Boolean,
    onPan: (Float, Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val safeHeight = state.panelSize.height.coerceAtLeast(1).toFloat()
        val panelAspect = state.panelSize.width.coerceAtLeast(1).toFloat() / safeHeight

        if (state.previewDocument != null) {
            var previewSizePx by remember { mutableStateOf(IntSize.Zero) }
            val currentPreviewSizePx by rememberUpdatedState(previewSizePx)
            val currentCanPan by rememberUpdatedState(enabled && state.canPan)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 260.dp)
                    .aspectRatio(panelAspect)
                    .onSizeChanged { previewSizePx = it }
                    .nestedScroll(ConsumeAllDragConnection)
                    .pointerInput(Unit) {
                        detectDragGestures { _, dragAmount ->
                            if (!currentCanPan) return@detectDragGestures
                            val size = currentPreviewSizePx
                            val widthPx = size.width.takeIf { it > 0 } ?: return@detectDragGestures
                            val heightPx = size.height.takeIf { it > 0 } ?: return@detectDragGestures
                            onPan(dragAmount.x / widthPx, dragAmount.y / heightPx)
                        }
                    }
            ) {
                PixelPreview(document = state.previewDocument, modifier = Modifier.fillMaxSize())
            }

            if (state.canPan) {
                Text(
                    text = "Kéo trên ảnh để chọn vùng hiển thị",
                    style = MaterialTheme.typography.bodySmall,
                    color = MirageMuted
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 260.dp)
                    .aspectRatio(panelAspect)
                    .background(MirageInk),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color.White)
            }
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
            text = label,
            color = when (status) {
                is QuickProjectionStatus.Error -> MaterialTheme.colorScheme.error
                QuickProjectionStatus.Success -> MaterialTheme.colorScheme.primary
                else -> MirageMuted
            }
        )
    }
}