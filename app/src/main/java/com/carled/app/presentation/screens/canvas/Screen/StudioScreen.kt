package com.carled.app.presentation.screens.canvas.Screen

import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardTextField
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.guide.GuidePassthroughId
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.guidePassthrough
import com.carled.app.presentation.guide.guideTarget
import com.carled.app.presentation.components.miragePanel
import com.carled.app.presentation.screens.canvas.CanvasBottomBar
import com.carled.app.presentation.screens.canvas.CanvasSidebar
import com.carled.app.presentation.screens.canvas.Model.StudioState
import com.carled.app.presentation.screens.canvas.Model.StudioViewModel
import com.carled.app.presentation.screens.canvas.NavMenuSheet
import com.carled.app.presentation.screens.upload.MirrorMode
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.screens.upload.PixelTool
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.max

fun rasterizeBitmapToPixels(bitmap: Bitmap, targetWidth: Int, targetHeight: Int): List<Int> {
    val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    val pixels = IntArray(targetWidth * targetHeight)
    scaled.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)
    if (scaled !== bitmap) scaled.recycle()
    return pixels.toList()
}

private fun PixelDocument.hasDrawnContent(): Boolean =
    pixels.any { it != 0 } || texts.isNotEmpty()

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onProfile: () -> Unit = {},
    importOnOpen: Boolean = false
) {
    val state by viewModel.state.collectAsState()
    val doc = state.document
    var panel by remember { mutableStateOf<String?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var draftNameInput by remember { mutableStateOf("") }
    var saveAndExitAfterName by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var imageBusy by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var initialImport by remember { mutableStateOf(importOnOpen) }
    var showExportDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) scope.launch {
                imageBusy = true; imageError = null
                try {
                    image = withContext(Dispatchers.IO) {
                        val bounds = android.graphics.BitmapFactory.Options()
                            .apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)
                            .use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                        require(bounds.outWidth > 0 && bounds.outHeight > 0)
                        var sample = 1
                        while (max(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
                        val options =
                            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                        context.contentResolver.openInputStream(uri).use {
                            requireNotNull(
                                android.graphics.BitmapFactory.decodeStream(
                                    it,
                                    null,
                                    options
                                )
                            )
                        }
                    }; panel = "import"
                } catch (e: Exception) {
                    imageError = "Không thể đọc ảnh. Hãy chọn ảnh khác."
                } finally {
                    imageBusy = false
                }
            }
        }

    fun selectImage() {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun requestSave(exitWhenDone: Boolean = false) {
        if (state.sending || doc == null) return
        if (state.isExistingDraft) {
            viewModel.save {
                if (exitWhenDone) onBack()
            }
        } else {
            draftNameInput = state.name.takeIf { it.isNotBlank() && it != "Thiết kế của tôi" }.orEmpty()
            saveAndExitAfterName = exitWhenDone
            showNameDialog = true
        }
    }

    fun back() {
        val hasActualWork = doc?.hasDrawnContent() == true
        if (state.sending) viewModel.feedback("Đang gửi nội dung. Chờ thiết bị phản hồi trước khi rời màn hình.")
        else if (state.dirty && hasActualWork) leave = true else onBack()
    }
    BackHandler { back() }
    LaunchedEffect(doc != null) {
        if (doc != null && initialImport) {
            initialImport = false; selectImage()
        }
    }

    val guideController = LocalUserGuideController.current
    val isStudioEditorSurface = doc != null &&
        panel == null &&
        !showNameDialog &&
        !leave &&
        !showMenu &&
        !showExportDialog

    LaunchedEffect(guideController, isStudioEditorSurface) {
        guideController?.setActivityScreenContext(
            if (isStudioEditorSurface) GuideScreenContext.STUDIO_EDITOR else GuideScreenContext.NONE
        )
    }

    Scaffold(
        containerColor = Cream,
        bottomBar = {
            if (doc != null) {
                CanvasBottomBar(
                    state = state,
                    vm = viewModel,
                    onImport = { if (!state.sending && !imageBusy) selectImage() },
                    onOpenMenu = { showMenu = true },
                    onSaveDraft = { requestSave(exitWhenDone = false) },
                    onExportToGallery = { showExportDialog = true },
                    modifier = Modifier.guideTarget(GuideTargetId.STUDIO_BOTTOM_BAR)
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Ink)
        ) {
            LiveEditorTitleBar(
                title = state.name.ifBlank { "Live editor" },
                syncing = state.syncing,
                onClose = ::back
            )
            Row(Modifier.fillMaxSize()) {
                CanvasSidebar(
                    state = state, vm = viewModel,
                    onOptions = { panel = "options" },
                    onColor = { panel = "colors" },
                    onText = { panel = "text" },
                    modifier = Modifier.guideTarget(GuideTargetId.STUDIO_SIDEBAR)
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                ) {
                    if (doc != null) {
                        InteractiveGrid(state, viewModel)

                        if (state.tool == PixelTool.PICKER) Text(
                            "Chạm pixel để lấy màu. Chọn Bút để hủy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MirageMuted
                        )
                        if (state.tool == PixelTool.SELECT) Text(
                            "Kéo để chọn vùng, dùng Cắt/Sao chép rồi chuyển sang Di chuyển.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MirageMuted
                        )
                        if (state.tool == PixelTool.MOVE && state.selection == null) Text(
                            "Chọn một vùng trước khi di chuyển.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MirageMuted
                        )
                        if (state.mirror != MirrorMode.NONE) Text(
                            "Đối xứng: ${mirrorLabel(state.mirror)}",
                            color = MirageMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (!state.connected) Text(
                            "Bạn vẫn có thể vẽ và lưu vào Gallery. Kết nối LED để bật LIVE và lưu lên thiết bị.",
                            color = MirageMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (doc.width != 64 || doc.height != 32) Text(
                            "Thiết kế này chỉ lưu nháp: giao thức hiện tại chỉ gửi được 64×32.",
                            color = MirageMuted,
                            style = MaterialTheme.typography.bodySmall
                        )

                        if (imageBusy) Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp)); Text("Đang đọc ảnh…")
                        }
                        imageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        state.feedback?.let {
                            Text(it, Modifier.miragePanel(MirageSage.copy(alpha = .15f)).padding(12.dp))
                        }
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f)
                                .border(2.dp, Cream.copy(alpha = .3f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Chọn kích thước canvas để bắt đầu", color = Cream.copy(alpha = .5f))
                        }
                    }
                }
            }
        }
    }

    if (doc == null) _root_ide_package_.com.carled.app.presentation.screens.canvas.CreateCanvasDialog(
        onDismiss = onBack,
        onCreate = { w, h -> viewModel.create(w, h) }
    )

    if (showNameDialog) {
        Dialog(
            onDismissRequest = {
                showNameDialog = false
                saveAndExitAfterName = false
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Lưu thiết kế mới",
                onClose = {
                    showNameDialog = false
                    saveAndExitAfterName = false
                },
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 420.dp)
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Cream)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Đặt tên cho thiết kế để lưu vào danh sách bản nháp.",
                        color = MirageMuted,
                        fontSize = 12.sp
                    )
                    HardTextField(
                        value = draftNameInput,
                        onValueChange = { draftNameInput = it.take(40) },
                        label = "Tên thiết kế",
                        enabled = !state.sending,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HardButton(
                        text = "Lưu",
                        onClick = {
                            val cleanName = draftNameInput.trim()
                            val shouldExit = saveAndExitAfterName
                            showNameDialog = false
                            saveAndExitAfterName = false
                            viewModel.save(customName = cleanName) {
                                if (shouldExit) onBack()
                            }
                        },
                        enabled = draftNameInput.isNotBlank() && !state.sending,
                        shadowOffset = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }
            }
        }
    }

    if (leave) {
        Dialog(
            onDismissRequest = { leave = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Rời bản vẽ?",
                onClose = { leave = false },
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
                        text = "Thay đổi chưa lưu sẽ bị mất. Chọn Lưu để giữ bản vẽ trên điện thoại. LIVE không tự lưu.",
                        color = Ink,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    HardButton(
                        text = "Lưu & Thoát",
                        onClick = {
                            leave = false
                            requestSave(exitWhenDone = true)
                        },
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
                            text = "Tiếp tục vẽ",
                            onClick = { leave = false },
                            filled = false,
                            shadowOffset = 2.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        )
                        HardButton(
                            text = "Bỏ thay đổi",
                            onClick = {
                                leave = false
                                onBack()
                            },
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

    if (showMenu) NavMenuSheet(
        state = state,
        onSendToLed = viewModel::send,
        onStopProjection = viewModel::stopProjection,
        close = { showMenu = false }
    )

    if (showExportDialog && doc != null) {
        _root_ide_package_.com.carled.app.presentation.screens.canvas.ExportDialog(
            onDismiss = { showExportDialog = false },
            onConfirm = { format -> viewModel.exportGallery(context, format) }
        )
    }

    if (doc != null) when (panel) {
        "colors" -> _root_ide_package_.com.carled.app.presentation.screens.canvas.PaletteDialog(
            state,
            viewModel
        ) { panel = null }
        "options" -> CanvasOptionsSheet(
            state,
            viewModel
        ) { panel = null }
        "text" -> PixelTextDialog(
            doc,
            state.color,
            viewModel
        ) { panel = null }
        "import" -> image?.let {
            _root_ide_package_.com.carled.app.presentation.screens.canvas.ImportImageDialog(
                it,
                doc,
                { bmp ->
                    val rasterizedPixels = rasterizeBitmapToPixels(bmp, doc.width, doc.height)
                    viewModel.importPixels(rasterizedPixels)
                    panel = null
                },
                { panel = null },
                ::selectImage
            )
        }
    }
}

private fun mirrorLabel(m: MirrorMode) = when (m) {
    MirrorMode.NONE -> "Tắt"; MirrorMode.HORIZONTAL -> "Trái–phải"; MirrorMode.VERTICAL -> "Trên–dưới"; MirrorMode.BOTH -> "Cả hai trục"
}

@Composable
private fun LiveEditorTitleBar(title: String, syncing: Boolean, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(Cream)
            .border(2.dp, Ink),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .padding(start = 10.dp)
                .size(16.dp)
                .clip(CircleShape)
                .background(Green)
                .border(1.5.dp, Ink, CircleShape)
        )
        Text(
            text = title,
            color = Ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f)
        )
        Icon(
            Icons.Default.Sync,
            contentDescription = if (syncing) "Đang đồng bộ" else null,
            tint = Green.copy(alpha = if (syncing) 1f else 0.4f),
            modifier = Modifier
                .padding(end = 10.dp)
                .size(18.dp)
        )
        Box(
            Modifier
                .fillMaxHeight()
                .width(48.dp)
                .background(Green)
                .border(1.5.dp, Ink)
                .clickable(onClick = onClose)
                .guidePassthrough(GuidePassthroughId.WINDOW_CLOSE_BUTTON),
            contentAlignment = Alignment.Center
        ) {
            Text("X", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InteractiveGrid(state: StudioState, vm: StudioViewModel) {
    val doc = state.document ?: return
    val pixels = remember(doc) { doc.composite() }
    var zoom by remember(doc.width, doc.height) { mutableFloatStateOf(1f) }
    var pan by remember(doc.width, doc.height) { mutableStateOf<Offset?>(null) }
    var imageBitmap by remember(doc.width, doc.height) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(pixels, doc.width, doc.height) {
        val nextBitmap = withContext(Dispatchers.Default) {
            val bmp = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
            val argbPixels = IntArray(pixels.size) { i ->
                val p = pixels[i]
                if (p == 0) {
                    val x = i % doc.width
                    val y = i / doc.width
                    if ((x + y) % 2 == 0) 0xff24372b.toInt() else 0xff2d4435.toInt()
                } else {
                    p
                }
            }
            bmp.setPixels(argbPixels, 0, doc.width, 0, 0, doc.width, doc.height)
            bmp.asImageBitmap()
        }
        imageBitmap = nextBitmap
    }

    val currentZoom by rememberUpdatedState(zoom)
    val currentPan by rememberUpdatedState(pan)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            Modifier
                .testTag("pixelCanvas")
                .fillMaxWidth()
                .height(360.dp)
                .clipToBounds()
                .background(Color(0xff10160f))
                .pointerInput(doc.width, doc.height) {
                    awaitEachGesture {
                        fun baseCell() =
                            minOf(size.width.toFloat() / doc.width, size.height.toFloat() / doc.height)

                        var activeZoom = currentZoom
                        var activePan = currentPan ?: run {
                            val bc = baseCell()
                            Offset(
                                (size.width - doc.width * bc) / 2f,
                                (size.height - doc.height * bc) / 2f
                            ).also { pan = it }
                        }

                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()

                        fun position(point: Offset, cellSize: Float): Pair<Int, Int> =
                            floor((point.x - activePan.x) / cellSize).toInt() to
                                    floor((point.y - activePan.y) / cellSize).toInt()

                        val p0 = position(down.position, baseCell() * activeZoom)
                        Log.d(
                            "CarLED_Move",
                            "UI down raw=${down.position} grid=$p0 zoom=$activeZoom pan=$activePan tool=${state.tool} sel=${state.selection}"
                        )
                        vm.down(p0.first, p0.second)
                        var transforming = false
                        var completedNormally = false
                        try {
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } > 1) {
                                    if (!transforming) {
                                        vm.end(cancel = true)
                                        transforming = true
                                    }
                                    val center = event.calculateCentroid(useCurrent = false)
                                    val previousZoom = activeZoom
                                    val nextZoom = (previousZoom * event.calculateZoom()).coerceIn(0.5f, 16f)
                                    activePan = center - (center - activePan) * (nextZoom / previousZoom) + event.calculatePan()
                                    activeZoom = nextZoom
                                    zoom = activeZoom
                                    pan = activePan
                                } else if (!transforming) {
                                    event.changes.firstOrNull()?.let { change ->
                                        val at = position(change.position, baseCell() * activeZoom)
                                        Log.d("CarLED_Move", "UI move raw=${change.position} grid=$at")
                                        vm.move(at.first, at.second)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            if (!transforming) {
                                vm.end(cancel = false)
                                completedNormally = true
                            }
                        } finally {
                            if (!completedNormally && !transforming) {
                                vm.end(cancel = true)
                            }
                        }
                    }
                }
        ) {
            val baseCell = minOf(size.width / doc.width, size.height / doc.height)
            val cell = baseCell * zoom
            val p = pan ?: Offset(
                (size.width - doc.width * baseCell) / 2f,
                (size.height - doc.height * baseCell) / 2f
            )
            val canvasSize = Size(doc.width * cell, doc.height * cell)

            imageBitmap?.let { bmp ->
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(p.x.toInt(), p.y.toInt()),
                    dstSize = IntSize(canvasSize.width.toInt(), canvasSize.height.toInt()),
                    filterQuality = FilterQuality.None
                )
            }
            drawRect(MirageInk, topLeft = Offset(p.x, p.y), size = canvasSize, style = Stroke(2f))

            if (state.grid && cell >= 3) {
                val gridColor = Color(0xff56655b)
                for (x in 0..doc.width) {
                    val xPos = p.x + x * cell
                    drawLine(gridColor, Offset(xPos, p.y), Offset(xPos, p.y + doc.height * cell), strokeWidth = 0.5f)
                }
                for (y in 0..doc.height) {
                    val yPos = p.y + y * cell
                    drawLine(gridColor, Offset(p.x, yPos), Offset(p.x + doc.width * cell, yPos), strokeWidth = 0.5f)
                }
            }

            if (state.mirror == MirrorMode.HORIZONTAL || state.mirror == MirrorMode.BOTH) drawLine(
                MirageSage,
                Offset(p.x + doc.width * cell / 2, p.y),
                Offset(p.x + doc.width * cell / 2, p.y + doc.height * cell),
                2f
            )
            if (state.mirror == MirrorMode.VERTICAL || state.mirror == MirrorMode.BOTH) drawLine(
                MirageSage,
                Offset(p.x, p.y + doc.height * cell / 2),
                Offset(p.x + doc.width * cell, p.y + doc.height * cell / 2),
                2f
            )
            if (state.tool == PixelTool.TEXT) doc.texts.forEach { b ->
                drawRect(
                    Color.White,
                    Offset(p.x + b.x * cell, p.y + b.y * cell),
                    Size((b.text.length * (b.glyphWidth + 1) - 1) * cell, b.glyphHeight * cell),
                    style = Stroke(2f)
                )
            }
            state.selection?.let { sel ->
                val left = p.x + sel.left * cell
                val top = p.y + sel.top * cell
                val w = (sel.right - sel.left + 1) * cell
                val h = (sel.bottom - sel.top + 1) * cell
                drawRect(
                    Color.White,
                    Offset(left, top),
                    Size(w, h),
                    style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Thu phóng ${(zoom * 100).toInt()}%",
                Modifier.weight(1f),
                color = MirageMuted,
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = { zoom = 1f; pan = null }) {
                Text("Căn giữa", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}