package com.carled.app.presentation.screens.canvas.Model

import com.carled.app.core.common.TechnicalText
import com.carled.app.core.common.ledError
import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userError
import com.carled.app.core.common.userText
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.data.ble.BleProtocolHelper
import com.carled.app.data.ble.TouchPoint
import com.carled.app.domain.model.DiyDesignPlan
import com.carled.app.domain.model.LedMode
import com.carled.app.domain.model.PendingDiyDesignPlans
import com.carled.app.domain.model.ServerDiyDesignPlanProvider
import com.carled.app.domain.model.TelemetryEvent
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.usecase.ble.BleUseCases
import com.carled.app.presentation.screens.canvas.ExportFormat
import com.carled.app.presentation.screens.canvas.ImageExportHelper
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.screens.main.PixelPalette
import com.carled.app.presentation.screens.upload.MirrorMode
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.screens.upload.PixelFont
import com.carled.app.presentation.screens.upload.PixelShape
import com.carled.app.presentation.screens.upload.PixelText
import com.carled.app.presentation.screens.upload.PixelTool
import com.carled.app.presentation.screens.upload.clearRegion
import com.carled.app.presentation.screens.upload.regionPixels
import com.carled.app.presentation.screens.upload.scrollFrames
import com.carled.app.presentation.screens.upload.stampRegion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

data class SelectionRect(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    val left get() = minOf(x0, x1)
    val right get() = maxOf(x0, x1)
    val top get() = minOf(y0, y1)
    val bottom get() = maxOf(y0, y1)
}

data class StudioState(
    val document: PixelDocument? = null,
    val name: String = "Thiết kế của tôi",
    val isExistingDraft: Boolean = false,
    val tool: PixelTool = PixelTool.PEN,
    val color: Int = 0xff89c89b.toInt(),
    val brushSize: Int = 1,
    val mirror: MirrorMode = MirrorMode.NONE,
    val shape: PixelShape = PixelShape.RECTANGLE,
    val filled: Boolean = false,
    val grid: Boolean = true,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val dirty: Boolean = false,
    val palettes: List<PixelPalette> = emptyList(),
    val feedback: String? = null,
    val sending: Boolean = false,
    val connected: Boolean = false,
    val liveEnabled: Boolean = true,
    val syncing: Boolean = false,
    val liveError: String? = null,
    val selection: SelectionRect? = null,
    val hasClipboard: Boolean = false,
    val opacity: Int = 100,
    val movedSelection: Boolean = false,
    val diyPlan: DiyDesignPlan = DiyDesignPlan.BASIC,
    val savedDraftCount: Int = 0
)

/** Changed pixels above which LIVE sends one full frame instead of 12-pixel batches (about 8 batches). */
private const val LIVE_FRAME_THRESHOLD = 96

class StudioViewModel(
    private val ble: BleUseCases,
    context: Context,
    draftId: String? = null,
    private val diyPlanProvider: ServerDiyDesignPlanProvider? = null
) :
    ViewModel() {
    private val store = PixelDraftStore(context, diyPlanProvider ?: PendingDiyDesignPlans)
    private val _state = MutableStateFlow(StudioState())
    val state = _state.asStateFlow()
    private val id = draftId ?: UUID.randomUUID().toString()
    private val writes = Mutex()
    private val changed = Channel<Unit>(Channel.CONFLATED)
    private var wire: IntArray? = null
    private var generation = 0
    private val undo = ArrayDeque<PixelDocument>()
    private val redo = ArrayDeque<PixelDocument>()
    private var strokeStart: PixelDocument? = null
    private var moveOriginalDoc: PixelDocument? = null
    private var start: Pair<Int, Int>? = null
    private var previous: Pair<Int, Int>? = null
    private var saved: PixelDocument? = null
    private var savedName = "Thiết kế của tôi"

    private var clipboard: Pair<Int, List<Int>>? = null
    private var floating: Triple<Int, Int, List<Int>>? = null
    private var floatingAt: Pair<Int, Int>? = null

    init {
        runCatching {
            val allDrafts = store.drafts()
            val draft = draftId?.let { value -> allDrafts.firstOrNull { it.id == value } }
            saved = draft?.document
            savedName = draft?.name ?: "Thiết kế của tôi"
            _state.value = StudioState(
                document = saved,
                name = draft?.name ?: "Thiết kế của tôi",
                palettes = store.palettes(),
                diyPlan = store.plan(),
                savedDraftCount = allDrafts.size,
                isExistingDraft = draft != null
            )
        }.onFailure { feedback("Không thể đọc bản nháp hoặc bảng màu đã lưu.") }
        diyPlanProvider?.let { provider ->
            viewModelScope.launch {
                try {
                    provider.refresh()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("StudioVM", "DIY plan refresh failed; keeping last known plan", e)
                }
                _state.update { it.copy(diyPlan = provider.currentPlan()) }
            }
        }
        viewModelScope.launch {
            ble.getConnectionState().distinctUntilChanged { old, new -> old == new }
                .collect { connection ->
                    generation++; wire = null
                    _state.update {
                        it.copy(
                            connected = connection is ConnectionState.Connected,
                            syncing = false
                        )
                    }
                    changed.trySend(Unit)
                }
        }
        viewModelScope.launch {
            for (signal in changed) {
                try {
                    while (true) {
                        var legacyPacing = true
                        val more = writes.withLock {
                            val epoch = generation
                            val state = _state.value
                            if (!state.liveEnabled || !state.connected || state.sending) {
                                _state.update { it.copy(syncing = false) }
                                return@withLock false
                            }
                            val document = state.document ?: return@withLock false
                            val totalPixels = document.width * document.height
                            val useFrames = document.width == 64 && document.height == 32 &&
                                    ble.sendLiveFrame.isSupported()
                            legacyPacing = !useFrames
                            if (useFrames) {
                                val target = livePixels(document)
                                val sent = wire
                                val changedCount = if (sent == null || sent.size != totalPixels) Int.MAX_VALUE
                                else target.indices.count { target[it] != sent[it] }
                                if (changedCount > LIVE_FRAME_THRESHOLD) {
                                    _state.update { it.copy(syncing = true) }
                                    ble.sendLiveFrame(BleProtocolHelper.encodeRgb565Le(target))
                                    if (epoch != generation) return@withLock false
                                    wire = target
                                    return@withLock true
                                }
                            }
                            if (wire == null || wire?.size != totalPixels) {
                                _state.update { it.copy(syncing = true) }
                                ble.clearCanvas()
                                delay(40)
                                if (epoch != generation) return@withLock false
                                wire = IntArray(totalPixels)
                            }
                            val current = requireNotNull(wire)
                            val target = livePixels(document)
                            val indices = target.indices.filter { target[it] != current[it] }
                                .take(BleProtocolHelper.MAX_DRAW_POINTS)
                            if (indices.isEmpty()) {
                                _state.update { it.copy(syncing = false) }
                                return@withLock false
                            }

                            _state.update { it.copy(syncing = true) }
                            ble.sendBatchDraw(indices.map { index ->
                                val pixel = target[index]
                                TouchPoint(
                                    x = index % document.width,
                                    y = index / document.width,
                                    r = (pixel ushr 16) and 255,
                                    g = (pixel ushr 8) and 255,
                                    b = pixel and 255
                                )
                            })
                            if (epoch != generation) return@withLock false
                            indices.forEach { current[it] = target[it] }
                            true
                        }
                        if (!more) break
                        if (legacyPacing) delay(40)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    wire = null
                    _state.update {
                        it.copy(
                            liveEnabled = false,
                            syncing = false,
                            liveError = userError(
                                "Vẽ trực tiếp bị gián đoạn. Bật lại LIVE để tiếp tục.",
                                "LIVE bị gián đoạn: ${e.message}. Bật lại LIVE để đồng bộ canvas."
                            )
                        )
                    }
                }
            }
        }
    }

    private fun StudioState.nextToolState(newTool: PixelTool): StudioState {
        val shouldClearSelection =
            tool == PixelTool.MOVE && movedSelection && newTool != PixelTool.MOVE
        return copy(
            tool = newTool,
            selection = if (shouldClearSelection) null else selection,
            movedSelection = if (shouldClearSelection) false else movedSelection
        )
    }

    private fun PixelDocument.hasDrawnContent(): Boolean =
        pixels.any { it != 0 } || texts.isNotEmpty()

    private fun isEffectivelyDirty(document: PixelDocument?, name: String): Boolean {
        if (document == null) return false
        val nameChanged = name != savedName
        val docChanged = if (saved == null && !document.hasDrawnContent()) {
            false
        } else {
            document != saved
        }
        return nameChanged || docChanged
    }

    fun create(w: Int, h: Int) {
        if (_state.value.sending) return; undo.clear(); redo.clear(); saved = null; clipboard =
            null; show(PixelDocument(w, h))
    }

    fun name(value: String) {
        val trimmed = value.take(80)
        _state.update {
            it.copy(
                name = trimmed,
                dirty = isEffectivelyDirty(it.document, trimmed)
            )
        }
    }

    fun tool(value: PixelTool) {
        _state.update { it.nextToolState(value) }
    }

    fun color(value: Int) {
        _state.update { it.copy(color = value) }
    }

    fun brush(value: Int) {
        _state.update { it.copy(brushSize = value.coerceIn(1, 12)) }
    }

    fun opacity(value: Int) {
        _state.update { it.copy(opacity = value.coerceIn(10, 100)) }
    }

    fun mirror(value: MirrorMode) {
        _state.update { it.copy(mirror = value) }
    }

    fun shape(value: PixelShape, filled: Boolean) {
        _state.update { it.nextToolState(PixelTool.SHAPE).copy(shape = value, filled = filled) }
    }

    fun togglePenEraser() {
        _state.update { current ->
            val target = if (current.tool == PixelTool.PEN) PixelTool.ERASER else PixelTool.PEN
            current.nextToolState(target)
        }
    }

    fun cycleRectShape() {
        _state.update { current ->
            val nextShape =
                if (current.shape == PixelShape.RECTANGLE) PixelShape.ELLIPSE else PixelShape.RECTANGLE
            current.nextToolState(PixelTool.SHAPE).copy(shape = nextShape)
        }
    }

    fun applyTools(
        tool: PixelTool,
        shape: PixelShape,
        filled: Boolean,
        mirror: MirrorMode,
        grid: Boolean
    ) {
        if (_state.value.sending) return
        _state.update { current ->
            current.nextToolState(tool).copy(
                shape = shape,
                filled = filled && shape != PixelShape.LINE,
                mirror = mirror,
                grid = grid
            )
        }
    }

    fun grid() {
        _state.update { it.copy(grid = !it.grid) }
    }

    fun feedback(value: String?) {
        _state.update { it.copy(feedback = value) }
    }

    private fun history(document: PixelDocument) {
        undo.addLast(document); if (undo.size > 50) undo.removeFirst(); redo.clear()
    }

    private fun show(document: PixelDocument) {
        _state.update {
            it.copy(
                document = document,
                canUndo = undo.isNotEmpty(),
                canRedo = redo.isNotEmpty(),
                dirty = isEffectivelyDirty(document, it.name)
            )
        }
        changed.trySend(Unit)
    }

    private fun livePixels(document: PixelDocument): IntArray = document.composite().map { pixel ->
        if (pixel == 0) 0 else pixel and 0x00ffffff
    }.toIntArray()

    private fun applyOpacity(color: Int): Int {
        val o = _state.value.opacity
        if (o >= 100) return color
        val r = (((color ushr 16) and 0xff) * o / 100).coerceIn(0, 255)
        val g = (((color ushr 8) and 0xff) * o / 100).coerceIn(0, 255)
        val b = ((color and 0xff) * o / 100).coerceIn(0, 255)
        return 0xff000000.toInt() or (r shl 16) or (g shl 8) or b
    }

    fun live(enabled: Boolean) {
        if (_state.value.sending) return
        _state.update { it.copy(liveEnabled = enabled, liveError = null, syncing = false) }
        if (enabled) {
            wire = null; changed.trySend(Unit)
        }
    }

    fun clear() {
        if (!_state.value.sending) _state.value.document?.let {
            commit(
                PixelDocument(
                    it.width,
                    it.height
                )
            )
        }
    }

    private fun commit(document: PixelDocument) {
        if (_state.value.sending) return
        val before = _state.value.document ?: return; if (before != document) {
            history(before); show(document)
        }
    }

    fun down(x: Int, y: Int) {
        val s = _state.value; if (s.sending) return
        val d = s.document ?: return
        if (s.tool == PixelTool.PICKER) {
            if (x !in 0 until d.width || y !in 0 until d.height) return
            val picked = d.composite()[y * d.width + x]
            if (picked != 0) _state.update { it.copy(color = picked, tool = PixelTool.PEN) }
            else feedback("Pixel này chưa có màu. Chọn một pixel đã vẽ.")
            return
        }
        if (s.tool == PixelTool.TEXT) return
        if (s.tool == PixelTool.SELECT) {
            val cx = x.coerceIn(0, d.width - 1)
            val cy = y.coerceIn(0, d.height - 1)
            start = cx to cy; previous = cx to cy
            _state.update { it.copy(selection = SelectionRect(cx, cy, cx, cy), movedSelection = false) }
            return
        }
        if (s.tool == PixelTool.MOVE) {
            Log.d("CarLED_Move", "VM down($x, $y) doc=${d.width}x${d.height} sel=${s.selection}")
            val left: Int
            val top: Int
            val right: Int
            val bottom: Int
            val sel = s.selection
            if (sel != null) {
                if (x !in sel.left..sel.right || y !in sel.top..sel.bottom) {
                    Log.d("CarLED_Move", "VM down ignored: outside selection ${sel.left}..${sel.right}, ${sel.top}..${sel.bottom}")
                    return
                }
                left = sel.left.coerceIn(0, d.width - 1)
                top = sel.top.coerceIn(0, d.height - 1)
                right = sel.right.coerceIn(left, d.width - 1)
                bottom = sel.bottom.coerceIn(top, d.height - 1)
            } else {
                var minX = d.width
                var maxX = -1
                var minY = d.height
                var maxY = -1
                for (py in 0 until d.height) {
                    for (px in 0 until d.width) {
                        if (d.pixels[py * d.width + px] != 0) {
                            if (px < minX) minX = px
                            if (px > maxX) maxX = px
                            if (py < minY) minY = py
                            if (py > maxY) maxY = py
                        }
                    }
                }
                if (maxX < minX || maxY < minY) {
                    Log.d("CarLED_Move", "VM down ignored: no drawn pixels to move")
                    return
                }
                left = minX
                top = minY
                right = maxX
                bottom = maxY
            }

            val (w, data) = d.regionPixels(left, top, right, bottom)
            val h = if (w > 0) data.size / w else 0
            Log.d("CarLED_Move", "VM region left=$left top=$top right=$right bottom=$bottom w=$w h=$h size=${data.size}")
            if (w <= 0 || h <= 0 || data.size != w * h) {
                Log.d("CarLED_Move", "VM down aborted: invalid region dimensions")
                return
            }

            val cleared = d.clearRegion(left, top, right, bottom)
            moveOriginalDoc = d
            strokeStart = cleared
            floating = Triple(w, h, data)
            floatingAt = left to top
            start = x to y
            previous = x to y

            _state.update { it.copy(movedSelection = false) }
            show(cleared.stampRegion(left, top, w, data))
            return
        }
        if (x !in 0 until d.width || y !in 0 until d.height) return
        strokeStart = d; start = x to y; previous = x to y
        if (s.tool == PixelTool.FILL) show(d.fill(x, y, applyOpacity(s.color))) else move(x, y)
    }

    fun move(x: Int, y: Int) {
        val s = _state.value; if (s.sending) return
        val d = s.document ?: return
        if (s.tool == PixelTool.SELECT) {
            val anchor = start ?: return
            val cx = x.coerceIn(0, d.width - 1)
            val cy = y.coerceIn(0, d.height - 1)
            _state.update {
                it.copy(
                    selection = SelectionRect(
                        anchor.first,
                        anchor.second,
                        cx,
                        cy
                    )
                )
            }
            return
        }
        if (s.tool == PixelTool.MOVE) {
            val base = strokeStart ?: run {
                Log.d("CarLED_Move", "VM move($x, $y) aborted: strokeStart is null")
                return
            }
            val (w, h, data) = floating ?: run {
                Log.d("CarLED_Move", "VM move($x, $y) aborted: floating is null")
                return
            }
            if (w <= 0 || h <= 0 || data.size != w * h) {
                Log.d("CarLED_Move", "VM move($x, $y) aborted: bad floating w=$w h=$h size=${data.size}")
                return
            }
            val anchor = start ?: run {
                Log.d("CarLED_Move", "VM move($x, $y) aborted: start is null")
                return
            }
            val origin = floatingAt ?: run {
                Log.d("CarLED_Move", "VM move($x, $y) aborted: floatingAt is null")
                return
            }
            val maxNx = (d.width - w).coerceAtLeast(0)
            val maxNy = (d.height - h).coerceAtLeast(0)
            val nx = (origin.first + (x - anchor.first)).coerceIn(0, maxNx)
            val ny = (origin.second + (y - anchor.second)).coerceIn(0, maxNy)
            Log.d("CarLED_Move", "VM move($x, $y) anchor=$anchor origin=$origin -> nx=$nx ny=$ny (max=$maxNx,$maxNy)")
            show(base.stampRegion(nx, ny, w, data))
            _state.update {
                it.copy(
                    selection = if (s.selection != null) {
                        SelectionRect(nx, ny, nx + w - 1, ny + h - 1)
                    } else {
                        it.selection
                    },
                    movedSelection = it.movedSelection || nx != origin.first || ny != origin.second
                )
            }
            return
        }
        val base = strokeStart ?: return
        if (x !in 0 until d.width || y !in 0 until d.height) return
        val from = previous ?: return
        when (s.tool) {
            PixelTool.PEN, PixelTool.ERASER -> show(
                d.brush(
                    from.first,
                    from.second,
                    x,
                    y,
                    if (s.tool == PixelTool.ERASER) 0 else applyOpacity(s.color),
                    s.brushSize,
                    s.mirror
                )
            )

            PixelTool.SHAPE -> start?.let {
                show(
                    base.shape(
                        it.first,
                        it.second,
                        x,
                        y,
                        applyOpacity(s.color),
                        s.shape,
                        s.filled,
                        s.mirror
                    )
                )
            }

            else -> Unit
        }
        previous = x to y
    }

    fun end(cancel: Boolean = false) {
        val s = _state.value
        if (s.sending) {
            strokeStart = null; moveOriginalDoc = null; start = null; previous = null; floating = null; floatingAt =
                null; return
        }
        if (s.tool == PixelTool.SELECT) {
            val sel = s.selection
            if (sel != null && sel.left == sel.right && sel.top == sel.bottom) _state.update {
                it.copy(
                    selection = null,
                    movedSelection = false
                )
            }
            start = null; previous = null; return
        }
        if (s.tool == PixelTool.MOVE) {
            Log.d("CarLED_Move", "VM end(cancel=$cancel) docChanged=${_state.value.document != moveOriginalDoc}")
            if (cancel) {
                moveOriginalDoc?.let { show(it) }
                _state.update { it.copy(movedSelection = false) }
            } else {
                _state.value.document?.let { current ->
                    moveOriginalDoc?.let { before ->
                        if (current != before) {
                            history(before)
                            show(current)
                        }
                    }
                }
            }
            strokeStart = null; moveOriginalDoc = null; start = null; previous = null; floating = null; floatingAt = null
            return
        }
        strokeStart?.let { before ->
            if (cancel) show(before)
            else if (_state.value.document != before) {
                history(before); show(_state.value.document!!)
            }
        }
        strokeStart = null; start = null; previous = null
    }

    fun undo() {
        if (!_state.value.sending && undo.isNotEmpty()) {
            redo.addLast(_state.value.document!!); show(undo.removeLast())
        }
    }

    fun redo() {
        if (!_state.value.sending && redo.isNotEmpty()) {
            undo.addLast(_state.value.document!!); show(redo.removeLast())
        }
    }

    fun selectAll() {
        val d = _state.value.document ?: return
        _state.update {
            it.copy(
                selection = SelectionRect(0, 0, d.width - 1, d.height - 1),
                movedSelection = false,
                tool = PixelTool.SELECT
            )
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selection = null, movedSelection = false) }
    }

    fun copySelection() {
        val s = _state.value
        val d = s.document ?: return
        val sel = s.selection ?: run { feedback("Chọn một vùng trước khi sao chép."); return }
        clipboard = d.regionPixels(sel.left, sel.top, sel.right, sel.bottom)
        _state.update { it.copy(hasClipboard = true) }
    }

    fun cutSelection() {
        val s = _state.value; if (s.sending) return
        val d = s.document ?: return
        val sel = s.selection ?: run { feedback("Chọn một vùng trước khi cắt."); return }
        clipboard = d.regionPixels(sel.left, sel.top, sel.right, sel.bottom)
        _state.update { it.copy(hasClipboard = true, movedSelection = false) }
        commit(d.clearRegion(sel.left, sel.top, sel.right, sel.bottom))
    }

    fun pasteClipboard() {
        val s = _state.value; if (s.sending) return
        val d = s.document ?: return
        val (w, data) = clipboard ?: run { feedback("Chưa có nội dung đã sao chép."); return }
        val h = if (w > 0) data.size / w else 0
        val x = ((d.width - w) / 2).coerceAtLeast(0)
        val y = ((d.height - h) / 2).coerceAtLeast(0)
        commit(d.stampRegion(x, y, w, data))
        _state.update {
            it.copy(
                selection = SelectionRect(x, y, x + w - 1, y + h - 1),
                movedSelection = false,
                tool = PixelTool.MOVE
            )
        }
    }

    fun text(block: PixelText): Boolean {
        if (_state.value.sending) return false
        val d = _state.value.document ?: return false
        if (!PixelFont.fits(block, d.width, d.height)) {
            feedback("Chỉ dùng ký tự tiếng Anh; khối chữ phải nằm trong canvas."); return false
        }
        commit(d.copy(texts = d.texts.filterNot { it.id == block.id } + block)); return true
    }

    fun deleteText(id: String) {
        _state.value.document?.let { commit(it.copy(texts = it.texts.filterNot { b -> b.id == id })) }
    }

    fun importPixels(pixels: List<Int>) {
        _state.value.document?.let { commit(it.copy(pixels = pixels)) }
    }

    fun palettes(value: List<PixelPalette>) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { store.savePalettes(value) } }
                .onSuccess { _state.update { it.copy(palettes = value) } }
                .onFailure { feedback("Không thể lưu bảng màu: ${it.userMessage("Hãy thử lại.")}") }
        }
    }

    fun save(customName: String? = null, onSaved: () -> Unit = {}) {
        val s = _state.value; if (s.sending) return
        val d = s.document ?: return
        val targetName = (customName ?: s.name).trim().ifBlank { "Thiết kế của tôi" }.take(80)
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    store.save(
                        PixelDraft(
                            id,
                            targetName,
                            d
                        )
                    )
                    store.drafts().size to store.plan()
                }
            }
                .onSuccess { (count, plan) ->
                    saved = d; savedName = targetName; _state.update {
                    it.copy(
                        name = targetName,
                        dirty = isEffectivelyDirty(it.document, targetName),
                        savedDraftCount = count,
                        isExistingDraft = true,
                        diyPlan = plan,
                        feedback = "Đã lưu bản nháp $targetName ($count/${plan.limit})"
                    )
                }
                    onSaved()
                }
                .onFailure { err ->
                    feedback(err.userMessage("Không thể lưu bản nháp."))
                }
        }
    }

    fun stopProjection() {
        if (_state.value.sending) return
        if (!_state.value.connected) {
            feedback("Kết nối thiết bị trước khi dừng hiển thị."); return
        }
        _state.update { it.copy(sending = true, feedback = null) }
        viewModelScope.launch {
            try {
                writes.withLock {
                    generation++
                    wire = null
                    ble.sendModeCommand(LedMode.STATIC_COLOR, 50)
                }
                feedback("Đã dừng hiển thị (chuyển về Màu tĩnh).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedback("Không dừng được hiển thị: ${e.userMessage("LED chưa nhận được lệnh. Hãy thử lại.")}")
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun send() {
        val s = _state.value; if (s.sending) return
        val d = s.document ?: return
        if (!s.connected) {
            feedback("Kết nối thiết bị trước khi gửi."); return
        }
        val isValidSize = (d.width == 32 && d.height == 32) ||
                (d.width == 64 && d.height == 32) ||
                (d.width == 64 && d.height == 64)
        if (!isValidSize) {
            feedback("Giao thức LED hiện tại chỉ hỗ trợ 32×32, 64×32 và 64×64."); return
        }
        _state.update { it.copy(sending = true, feedback = "Đang lưu vào bộ nhớ LED…") }
        viewModelScope.launch {
            var uploadSucceededSameEpoch = false
            try {
                writes.withLock {
                    val epoch = generation
                    coroutineScope {
                        val ack = async(start = CoroutineStart.UNDISPATCHED) {
                            withTimeout(30_000) {
                                ble.getTelemetryEvent()
                                    .first { it is TelemetryEvent.UploadComplete || it is TelemetryEvent.UploadError }
                            }
                        }

                        val frames = d.scrollFrames()
                        if (frames.isEmpty()) {
                            error("Không có khung hình nào để gửi lên LED.")
                        }
                        val combined = frames.map { it.rgb565() }.reduce { acc, f -> acc + f }
                        ble.uploadProjection(
                            rgb565Data = combined,
                            width = d.width,
                            height = d.height,
                            frameCount = frames.size,
                            frameDelayMs = if (frames.size > 1) 80 else 200
                        )
                        when (val event = ack.await()) {
                            is TelemetryEvent.UploadComplete -> {
                                if (epoch != generation) {
                                    error("Kết nối đã thay đổi trong khi lưu. Hãy kiểm tra và lưu lại.")
                                }
                                wire = livePixels(d)
                                uploadSucceededSameEpoch = true
                                feedback(userText("Đã lưu hình vào LED.", "LED đã xác nhận lưu vào bộ nhớ thiết bị (SPIFFS)."))
                            }

                            is TelemetryEvent.UploadError -> feedback(ledError(event.error, technical = "Không gửi được: ${event.error}"))
                            else -> Unit
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                feedback("Chưa nhận xác nhận từ LED. Kiểm tra kết nối trước khi thử lại.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedback(
                    if (TechnicalText.enabled) "Not sent: ${e.message}"
                    else e.userMessage("Chưa gửi được lên LED. Hãy thử lại.")
                )
            } finally {
                _state.update { it.copy(sending = false) }
                if (!uploadSucceededSameEpoch) {
                    changed.trySend(Unit)
                }
            }
        }
    }

    fun exportGallery(context: Context, format: ExportFormat) {
        val s = _state.value
        val d = s.document ?: return
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                ImageExportHelper.exportDocument(context, d, s.name, format)
            }
            if (success) {
                feedback("Đã xuất ảnh vào thư mục Pictures/CarLED thành công!")
            } else {
                feedback("Không thể xuất ảnh vào Gallery.")
            }
        }
    }
}