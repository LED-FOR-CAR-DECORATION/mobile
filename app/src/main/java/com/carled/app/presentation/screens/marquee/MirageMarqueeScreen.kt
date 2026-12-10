package com.carled.app.presentation.screens.marquee

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.carled.app.domain.model.MarqueeLayout
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.delay
import kotlin.math.max

private const val NAME_MAX = 40

private data class ProfileComparableSettings(
    val text: String,
    val size: Int,
    val speed: Int,
    val mode: String,
    val r: Int,
    val g: Int,
    val b: Int,
    val rainbow: Boolean,
    val blinkSpeed: Int
)

private fun MarqueeUiState.toComparableSettings() = ProfileComparableSettings(
    text = MarqueeLayout.clean(text),
    size = size.coerceIn(1, 2),
    speed = speed,
    mode = scrollMode,
    r = r,
    g = g,
    b = b,
    rainbow = rainbow,
    blinkSpeed = blinkSpeed
)

private fun TextProfile.toComparableSettings() = ProfileComparableSettings(
    text = MarqueeLayout.clean(text),
    size = size.coerceIn(1, 2),
    speed = speed,
    mode = mode,
    r = r,
    g = g,
    b = b,
    rainbow = rainbow,
    blinkSpeed = blinkSpeed
)

/**
 * Trình tạo / sửa mẫu chữ, trình bày như một form từng bước:
 * xem trước → 1. Tên → 2. Nội dung → 3. Kiểu hiển thị → 4. Cỡ chữ → 5. Màu → 6. Kích thước màn LED.
 * Hai nút cố định ở dưới: "Chiếu thử" (gửi lên LED, không lưu) và "Lưu mẫu chữ".
 */
@Composable
fun MirageMarqueeScreen(
    vm: MarqueeViewModel,
    back: () -> Unit,
    isNewProfile: Boolean = false
) {
    val state by vm.uiState.collectAsState()
    val connection by vm.connection.collectAsState()
    val profiles by vm.profiles.collectAsState()

    val canvasOptions = remember {
        val base = PixelDocument.sizes.map { (w, h) -> CanvasSizeOption(w, h, "$w×$h") }
        if (base.none { it.width == 64 && it.height == 32 }) {
            listOf(CanvasSizeOption(64, 32, "64×32")) + base
        } else {
            base
        }
    }
    var selectedCanvas by remember {
        mutableStateOf(canvasOptions.firstOrNull { it.width == 64 && it.height == 32 } ?: canvasOptions.first())
    }
    val effectiveSize = state.size.coerceIn(1, 2)

    val layout = remember(state.text, effectiveSize, selectedCanvas.width, selectedCanvas.height) {
        MarqueeLayout.fit(state.text, effectiveSize, selectedCanvas.width, selectedCanvas.height)
    }
    // Profile được kiểm tra trên khung mặc định 64×32 khi lưu (TextProfile.validate).
    val saveLayoutFits = remember(state.text, effectiveSize) { MarqueeLayout.fit(state.text, effectiveSize).fits }
    val static = state.scrollMode != "scroll_left"
    val textValid = state.text.isNotBlank() && state.text.all { it.code in 32..126 }
    val connected = connection is ConnectionState.Connected
    val enabled = !state.isSending && !profiles.busy
    val canSend = connected && !state.isSending && textValid && (!static || layout.fits)

    val selected = profiles.entries.firstOrNull { it.id == profiles.selectedId }
    val editing = !isNewProfile && selected != null

    var name by rememberSaveable(selected?.id) { mutableStateOf(selected?.name.orEmpty()) }
    var showColorDialog by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var savingNow by remember { mutableStateOf(false) }
    LaunchedEffect(profiles.busy) { if (!profiles.busy) savingNow = false }

    val baselineSettings = remember(selected) {
        selected?.toComparableSettings() ?: MarqueeUiState(text = "").toComparableSettings()
    }
    val hasChanges = state.toComparableSettings() != baselineSettings ||
        name.trim() != (selected?.name ?: "").trim()

    // Lý do chưa lưu được — hiện ngay trên nút Lưu để người dùng biết cần làm gì.
    val saveBlocker: String? = when {
        !profiles.loaded -> "Đang tải danh sách mẫu chữ…"
        name.isBlank() -> "Đặt tên cho mẫu chữ ở bước 1 để lưu."
        state.text.isBlank() -> "Nhập nội dung hiển thị ở bước 2."
        static && !saveLayoutFits ->
            "Nội dung quá dài để đứng yên trên màn LED. Rút ngắn, chọn cỡ Nhỏ hoặc chọn kiểu Chữ chạy."
        !editing && profiles.entries.size >= profiles.plan.limit ->
            "Đã đủ ${profiles.plan.limit} mẫu chữ của gói hiện tại. Xoá bớt mẫu cũ ở màn hình chính để tạo mẫu mới."
        editing && !hasChanges -> "Chưa có thay đổi nào để lưu."
        else -> null
    }
    val canSave = saveBlocker == null && enabled && textValid

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshPlan()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val save: (() -> Unit) -> Unit = { after ->
        vm.clearProfileError()
        savingNow = true
        vm.saveProfile(name.trim(), update = editing) { after() }
    }

    val requestClose: () -> Unit = {
        when {
            state.isSending || profiles.busy -> Unit
            hasChanges -> confirmLeave = true
            else -> back()
        }
    }
    BackHandler(onBack = requestClose)

    // ---- Xem trước động trên ma trận LED ----
    var scrollOffset by remember { mutableIntStateOf(0) }
    var blinkLit by remember { mutableStateOf(true) }
    var rainbowHue by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.scrollMode, state.speed, state.text) {
        scrollOffset = 0
        if (state.scrollMode == "scroll_left") {
            while (true) {
                delay((130L - (state.speed.coerceIn(1, 100) * 1.1f).toLong()).coerceAtLeast(16L))
                scrollOffset += 1
            }
        }
    }
    LaunchedEffect(state.scrollMode, state.blinkSpeed) {
        blinkLit = true
        if (state.scrollMode == "blink") {
            val halfPeriod = (MarqueeViewModel.blinkDelayMs(state.blinkSpeed) / 2).coerceAtLeast(75)
            while (true) {
                delay(halfPeriod.toLong())
                blinkLit = !blinkLit
            }
        }
    }
    LaunchedEffect(state.rainbow) {
        if (state.rainbow) {
            while (true) {
                delay(40L)
                rainbowHue = (rainbowHue + 5f) % 360f
            }
        } else {
            rainbowHue = 0f
        }
    }
    val activeColorInt = remember(state.r, state.g, state.b, state.rainbow, rainbowHue) {
        if (state.rainbow) AndroidColor.HSVToColor(floatArrayOf(rainbowHue, 1f, 1f))
        else AndroidColor.rgb(state.r, state.g, state.b)
    }
    val previewDoc = remember(
        state.text, effectiveSize, state.scrollMode, activeColorInt, scrollOffset, blinkLit,
        layout, selectedCanvas.width, selectedCanvas.height
    ) {
        when (state.scrollMode) {
            "scroll_left" -> MarqueeLayout.scrollingPreview(
                text = state.text,
                size = effectiveSize,
                color = activeColorInt,
                offsetColumns = scrollOffset,
                width = selectedCanvas.width,
                height = selectedCanvas.height
            )
            "blink" -> if (blinkLit) layout.render(activeColorInt)
            else PixelDocument(selectedCanvas.width, selectedCanvas.height)
            else -> layout.render(activeColorInt)
        }
    }
    val previewAspect = remember(selectedCanvas) {
        (selectedCanvas.width.toFloat() / max(1, selectedCanvas.height).toFloat()).coerceIn(0.5f, 4f)
    }

    Scaffold(
        containerColor = MirageBackground,
        bottomBar = {
            EditorBottomBar(
                blocker = saveBlocker,
                error = profiles.error,
                isNew = !editing,
                isSending = state.isSending,
                saving = savingNow && profiles.busy,
                canSend = canSend,
                canSave = canSave,
                onSend = { vm.sendMarquee(targetWidth = selectedCanvas.width, targetHeight = selectedCanvas.height) },
                onSave = { save(back) }
            )
        }
    ) { padding ->
        WindowFrame(
            title = if (editing) "Sửa mẫu chữ" else "Tạo mẫu chữ mới",
            onClose = requestClose,
            fillContent = true,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            MarqueePreviewSection(
                previewDoc = previewDoc,
                previewAspect = previewAspect,
                layout = layout,
                staticMode = static,
                scrollMode = state.scrollMode,
                size = effectiveSize,
                connected = connected
            )
            state.feedbackMessage?.let { msg ->
                Text(msg, color = Ink, fontSize = 13.sp, modifier = Modifier.testTag("marqueeFeedback"))
            }
            if (connected && state.lastEventText != null) {
                TextButton(onClick = vm::stopMarquee, enabled = !state.isSending) {
                    Text("Dừng chiếu chữ trên LED", fontWeight = FontWeight.Bold)
                }
            }

            EditorStep(
                number = 1,
                title = "Tên mẫu chữ",
                hint = "Tên để bạn nhận ra mẫu trên màn hình chính, VD: Đi làm, Cảm ơn."
            ) {
                EditorTextField(
                    value = name,
                    onValueChange = { name = it.take(NAME_MAX); vm.clearProfileError() },
                    placeholder = "VD: Nhường đường",
                    enabled = enabled,
                    isError = profiles.error != null,
                    modifier = Modifier.testTag("profileNameField")
                )
            }

            EditorStep(
                number = 2,
                title = "Nội dung hiển thị",
                hint = "Chữ sẽ hiện trên LED. Dấu tiếng Việt được tự động bỏ (VD: \"Cảm ơn\" → \"Cam on\")."
            ) {
                EditorTextField(
                    value = state.text,
                    onValueChange = { vm.updateText(sanitizeLedText(it)) },
                    placeholder = "VD: XIN NHUONG DUONG",
                    enabled = enabled,
                    singleLine = false,
                    monospace = true,
                    capitalization = KeyboardCapitalization.Characters,
                    modifier = Modifier.testTag("marqueeTextInput")
                )
                Text("Gợi ý nhanh:", color = MirageMuted, fontSize = 12.sp)
                QuickTextChips(enabled = enabled, onPick = vm::applyPreset)
            }

            EditorStep(number = 3, title = "Kiểu hiển thị") {
                ModePicker(mode = state.scrollMode, enabled = enabled, onSelect = vm::updateScrollMode)
                when (state.scrollMode) {
                    "scroll_left" -> SpeedSlider(
                        label = "Tốc độ chạy",
                        value = state.speed,
                        enabled = enabled,
                        onChange = vm::updateSpeed,
                        testTag = "scrollSpeedSlider"
                    )
                    "blink" -> SpeedSlider(
                        label = "Tốc độ nháy",
                        value = state.blinkSpeed,
                        enabled = enabled,
                        onChange = vm::updateBlinkSpeed,
                        testTag = "blinkSpeedSlider"
                    )
                }
            }

            EditorStep(
                number = 4,
                title = "Cỡ chữ",
                hint = if (static) "Với kiểu Đứng yên / Nhấp nháy, chữ tự thu nhỏ nếu không vừa màn hình." else null
            ) {
                SizePicker(size = effectiveSize, enabled = enabled, onSelect = vm::updateSize)
            }

            EditorStep(number = 5, title = "Màu chữ") {
                ColorPicker(
                    r = state.r,
                    g = state.g,
                    b = state.b,
                    rainbow = state.rainbow,
                    enabled = enabled,
                    onPick = vm::updateColor,
                    onToggleRainbow = vm::toggleRainbow,
                    onOpenCustom = { showColorDialog = true }
                )
            }

            EditorStep(
                number = 6,
                title = "Kích thước màn LED",
                hint = "Chọn đúng kích thước màn của bạn để xem trước và chiếu thử chính xác. Không lưu vào mẫu."
            ) {
                LedSizeChips(
                    options = canvasOptions,
                    selected = selectedCanvas,
                    enabled = enabled,
                    onSelect = { selectedCanvas = it }
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showColorDialog) {
        MarqueeColorWheelDialog(
            r = state.r,
            g = state.g,
            b = state.b,
            rainbow = state.rainbow,
            onToggleRainbow = vm::toggleRainbow,
            onSelectColor = { r, g, b -> vm.updateColor(r, g, b) },
            onDismiss = { showColorDialog = false }
        )
    }

    if (confirmLeave) {
        LeaveEditorDialog(
            canSave = canSave,
            busy = profiles.busy,
            onStay = { confirmLeave = false },
            onDiscard = {
                confirmLeave = false
                selected?.let { vm.selectProfile(it.id) } // trả nội dung về bản đã lưu
                back()
            },
            onSave = {
                save {
                    confirmLeave = false
                    back()
                }
            }
        )
    }
}
