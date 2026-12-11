package com.carled.app.presentation.screens.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.R
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageCard
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.canvas.Model.StudioState
import com.carled.app.presentation.screens.canvas.Model.StudioViewModel
import com.carled.app.presentation.screens.upload.PixelShape
import com.carled.app.presentation.screens.upload.PixelTool
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.FieldGrey
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlin.math.roundToInt

@Composable
fun CanvasSidebar(
    state: StudioState,
    vm: StudioViewModel,
    onOptions: () -> Unit,
    onColor: () -> Unit,
    onText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sideButtonSize = 52.dp
    val sideIconSize = 40.dp

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(56.dp)
            .background(FieldGrey)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SidebarAssetButton(
            R.drawable.ic_eyedropper,
            "Hút màu",
            state.tool == PixelTool.PICKER,
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.tool(PixelTool.PICKER) }
        SidebarAssetButton(
            R.drawable.ic_pixel_perfect_abc,
            "Chèn chữ",
            state.tool == PixelTool.TEXT,
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.tool(PixelTool.TEXT); onText() }
        SidebarAssetButton(
            if (state.tool == PixelTool.ERASER) R.drawable.ic_erase_mode
            else R.drawable.ic_pen_mode,
            if (state.tool == PixelTool.ERASER) "Tẩy" else "Bút",
            state.tool == PixelTool.PEN || state.tool == PixelTool.ERASER,
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.togglePenEraser() }
        SidebarAssetButton(
            R.drawable.ic_move,
            "Di chuyển",
            state.tool == PixelTool.MOVE,
            enabled = true,
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.tool(PixelTool.MOVE) }
        SidebarAssetButton(
            R.drawable.ic_paint_bucket,
            "Đổ màu",
            state.tool == PixelTool.FILL,
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.tool(PixelTool.FILL) }
        SidebarAssetButton(
            R.drawable.ic_line,
            "Đường thẳng",
            state.tool == PixelTool.SHAPE && state.shape == PixelShape.LINE,
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.shape(PixelShape.LINE, false) }
        SidebarAssetButton(
            R.drawable.ic_square,
            "Hình chữ nhật / Elip",
            state.tool == PixelTool.SHAPE && state.shape in listOf(
                PixelShape.RECTANGLE,
                PixelShape.ELLIPSE
            ),
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.cycleRectShape() }
        SidebarAssetButton(
            R.drawable.ic_star,
            "Ngôi sao",
            state.tool == PixelTool.SHAPE && state.shape == PixelShape.STAR,
            size = sideButtonSize,
            iconSize = sideIconSize
        ) { vm.shape(PixelShape.STAR, true) }

        HorizontalDivider(Modifier.width(36.dp), color = MirageInk.copy(alpha = .15f))
        SizeSlider(state.brushSize, 1..12) { vm.brush(it) }

        HorizontalDivider(Modifier.width(36.dp), color = MirageInk.copy(alpha = .15f))
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(state.color))
                .border(1.dp, MirageInk, RoundedCornerShape(8.dp))
                .clickable(onClick = onColor)
                .testTag("colorSwatch")
        )

        HorizontalDivider(Modifier.width(36.dp), color = MirageInk.copy(alpha = .15f))
        SidebarAssetButton(
            R.drawable.ic_settings,
            "Tùy chọn canvas",
            false,
            size = sideButtonSize,
            iconSize = sideIconSize,
            onClick = onOptions
        )
        Spacer(Modifier.height(8.dp))
    }
}

private data class ToolbarAction(
    val iconRes: Int,
    val label: String,
    val selected: Boolean,
    val enabled: Boolean = true,
    val iconSizeRatio: Float = 24f / 44f,
    val onClick: () -> Unit
)

@Composable
fun CanvasBottomBar(
    state: StudioState,
    vm: StudioViewModel,
    onImport: () -> Unit,
    onOpenMenu: () -> Unit,
    onSaveDraft: () -> Unit,
    onExportToGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showOpacity by remember { mutableStateOf(false) }

    val editActions = listOf(
        ToolbarAction(R.drawable.ic_undo, "Hoàn tác", false, state.canUndo) { vm.undo() },
        ToolbarAction(R.drawable.ic_redo, "Làm lại", false, state.canRedo) { vm.redo() },
        ToolbarAction(
            R.drawable.ic_opacity, "Độ đậm màu", showOpacity,
            iconSizeRatio = 36f / 44f
        ) { showOpacity = !showOpacity },
        ToolbarAction(R.drawable.ic_select, "Chọn vùng", state.tool == PixelTool.SELECT) { vm.tool(PixelTool.SELECT) },
        ToolbarAction(R.drawable.ic_cut, "Cắt vùng chọn", false, state.selection != null) { vm.cutSelection() },
        ToolbarAction(
            R.drawable.ic_copy, "Sao chép (giữ để dán)", false,
            state.selection != null || state.hasClipboard
        ) { vm.copySelection() },
        ToolbarAction(
            if (state.hasClipboard) R.drawable.ic_paste else R.drawable.ic_paste_disabled,
            "Dán", false, state.hasClipboard
        ) { vm.pasteClipboard() }
    )
    val fileActions = listOf(
        ToolbarAction(R.drawable.ic_image_upload, "Nhập ảnh", false, onClick = onImport)
    )

    val idealButtonSize = 44.dp
    val minButtonSize = 30.dp
    val itemGap = 4.dp
    val horizontalPadding = 8.dp
    val totalButtons = editActions.size + fileActions.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
    ) {
        if (showOpacity) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(FieldGrey)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                OpacityPopover(state.opacity) { vm.opacity(it) }
            }
        }

        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .background(FieldGrey)
                .border(width = 1.dp, color = MirageInk.copy(alpha = .15f))
        ) {
            val gapsWidth = itemGap * totalButtons + horizontalPadding * 2
            val availableForButtons = (maxWidth - gapsWidth).coerceAtLeast(0.dp)
            val fittedSize = availableForButtons / totalButtons
            val buttonSize = fittedSize.coerceIn(minButtonSize, idealButtonSize)
            val needsScroll = buttonSize <= minButtonSize && fittedSize < minButtonSize

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (needsScroll) it.horizontalScroll(rememberScrollState()) else it }
                    .padding(horizontal = horizontalPadding, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(itemGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                editActions.forEach { action ->
                    SidebarAssetButton(
                        action.iconRes,
                        action.label,
                        action.selected,
                        enabled = action.enabled,
                        size = buttonSize,
                        iconSize = buttonSize * action.iconSizeRatio
                    ) { action.onClick() }
                }

                if (!needsScroll) {
                    Spacer(Modifier.weight(1f))
                } else {
                    Spacer(Modifier.width(itemGap))
                }

                fileActions.forEach { action ->
                    SidebarAssetButton(
                        action.iconRes,
                        action.label,
                        action.selected,
                        enabled = action.enabled,
                        size = buttonSize,
                        iconSize = buttonSize * action.iconSizeRatio
                    ) { action.onClick() }
                }
            }
        }

        val canSave = !state.sending && state.document != null && (!state.isExistingDraft || state.dirty)
        val canExport = !state.sending && state.document != null

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Cream)
                .border(width = 1.dp, color = MirageInk.copy(alpha = 0.25f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .flatSurface(color = Color.White, borderWidth = 1.5.dp)
                    .clickable(enabled = !state.sending, onClick = onOpenMenu)
                    .testTag("canvasMenu"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Menu",
                    tint = Ink,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .alpha(if (canSave) 1f else 0.45f)
                    .hardSurface(
                        color = if (canSave) GreenLight else Color(0xFFD6D8D4),
                        offset = 2.dp,
                        borderWidth = 1.5.dp,
                        shadowColor = if (canSave) GreenDark else MirageInk
                    )
                    .clickable(enabled = canSave, onClick = onSaveDraft)
                    .padding(horizontal = 8.dp)
                    .testTag("saveDraftButton"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.isExistingDraft) "Lưu thay đổi" else "Lưu",
                    color = if (canSave) Ink else MirageMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .alpha(if (canExport) 1f else 0.45f)
                    .flatSurface(color = Color.White, borderWidth = 1.5.dp)
                    .clickable(enabled = canExport, onClick = onExportToGallery)
                    .padding(horizontal = 8.dp)
                    .testTag("exportToGalleryButton"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Xuất ảnh",
                    color = if (canExport) Ink else MirageMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SidebarAssetButton(
    iconRes: Int,
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MirageSage else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, MirageInk) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = Color.Unspecified,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun SizeSlider(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${value}px", style = MaterialTheme.typography.labelSmall, color = MirageInk)
        Box(
            Modifier
                .width(32.dp)
                .height(96.dp),
            contentAlignment = Alignment.Center
        ) {
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange(it.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                steps = (range.last - range.first - 1).coerceAtLeast(0),
                modifier = Modifier
                    .graphicsLayer { rotationZ = -90f }
                    .width(96.dp)
                    .testTag("brushSizeSlider")
            )
        }
    }
}

@Composable
private fun OpacityPopover(value: Int, onChange: (Int) -> Unit) {
    MirageCard(Modifier.padding(horizontal = 4.dp)) {
        Text(
            "Độ đậm $value%",
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 10f..100f,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavMenuSheet(
    state: StudioState,
    onSendToLed: () -> Unit,
    onStopProjection: () -> Unit,
    close: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = close, containerColor = Cream) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Menu", style = MaterialTheme.typography.titleMedium, color = Ink)
                IconButton(onClick = close) { Icon(Icons.Default.Close, "Đóng", tint = Ink) }
            }

            val doc = state.document
            val isValidSize = doc != null && (
                    (doc.width == 32 && doc.height == 32) ||
                            (doc.width == 64 && doc.height == 32) ||
                            (doc.width == 64 && doc.height == 64)
                    )

            HardButton(
                text = if (state.sending) "Đang lưu lên LED…" else "Lưu lên thiết bị LED",
                onClick = { close(); onSendToLed() },
                shadowOffset = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("saveToLedMenu"),
                enabled = state.connected && !state.sending && isValidSize
            )

            HardButton(
                text = "Dừng hiển thị (Màu tĩnh)",
                onClick = { close(); onStopProjection() },
                filled = false,
                shadowOffset = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                enabled = state.connected && !state.sending
            )

            Spacer(Modifier.height(8.dp))
        }
    }
}