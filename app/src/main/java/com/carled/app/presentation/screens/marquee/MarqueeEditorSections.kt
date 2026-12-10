package com.carled.app.presentation.screens.marquee

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.SolidColor
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.FieldGrey
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlin.math.roundToInt

/** Câu mẫu hay dùng — chạm để điền nhanh. */
internal val QuickTexts = listOf(
    "XIN NHUONG DUONG",
    "CAM ON!",
    "XIN LOI",
    "CHO 1 CHUT",
    "DI CHAM THOI"
)

private data class ColorChoice(val name: String, val r: Int, val g: Int, val b: Int)

private val ColorChoices = listOf(
    ColorChoice("Vàng", 255, 215, 0),
    ColorChoice("Trắng", 255, 255, 255),
    ColorChoice("Đỏ", 255, 40, 40),
    ColorChoice("Cam", 255, 120, 0),
    ColorChoice("Xanh lá", 40, 220, 80),
    ColorChoice("Xanh dương", 0, 120, 255),
    ColorChoice("Xanh ngọc", 0, 200, 255),
    ColorChoice("Hồng", 255, 60, 170)
)

private val RainbowBrush = Brush.horizontalGradient(
    listOf(Color.Red, Color(0xFFFF9800), Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta)
)

/**
 * Đổi chữ người dùng gõ sang dạng LED hiển thị được: bỏ dấu tiếng Việt,
 * gộp xuống dòng thành dấu cách, loại ký tự ngoài bảng ASCII in được.
 */
internal fun sanitizeLedText(input: String): String =
    MarqueeViewModel.removeVietnameseTones(input)
        .replace('\n', ' ')
        .filter { it.code in 32..126 }

/** Một bước trong form: tiêu đề có số thứ tự + mô tả ngắn + nội dung. */
@Composable
internal fun EditorStep(
    number: Int,
    title: String,
    hint: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(Ink, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("$number", color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        hint?.let { Text(it, color = MirageMuted, fontSize = 12.sp, lineHeight = 16.sp) }
        content()
    }
}

@Composable
internal fun EditorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    monospace: Boolean = false,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    isError: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (singleLine) 48.dp else 96.dp)
            .background(FieldGrey)
            .border(if (isError) 2.dp else 1.5.dp, if (isError) ErrorRed else Ink)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        val style = TextStyle(
            color = Ink,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            fontWeight = if (monospace) FontWeight.Bold else FontWeight.Normal
        )
        if (value.isEmpty()) {
            Text(placeholder, style = style.copy(color = MirageMuted, fontWeight = FontWeight.Normal))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = style,
            cursorBrush = SolidColor(Ink),
            keyboardOptions = KeyboardOptions(
                capitalization = capitalization,
                keyboardType = KeyboardType.Text,
                imeAction = if (singleLine) ImeAction.Next else ImeAction.Done
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun QuickTextChips(enabled: Boolean, onPick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickTexts.forEach { text ->
            Box(
                modifier = Modifier
                    .alpha(if (enabled) 1f else 0.5f)
                    .flatSurface(color = Cream)
                    .clickable(enabled = enabled, role = Role.Button) { onPick(text) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(text, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

/** Một lựa chọn dạng thẻ: tiêu đề đậm + mô tả, đánh dấu khi đang chọn. */
@Composable
internal fun OptionCard(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .then(
                if (selected) Modifier.hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                else Modifier.flatSurface(color = Cream, borderWidth = 1.5.dp)
            )
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(if (selected) Ink else Color.White, CircleShape)
                .border(1.5.dp, Ink, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = Cream, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(description, color = if (selected) Ink else MirageMuted, fontSize = 12.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
internal fun ModePicker(mode: String, enabled: Boolean, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionCard(
            title = "Chữ chạy",
            description = "Chữ chạy từ phải sang trái. Hợp với câu dài.",
            selected = mode == "scroll_left",
            enabled = enabled,
            onClick = { onSelect("scroll_left") },
            modifier = Modifier.fillMaxWidth().testTag("mode:scroll_left")
        )
        OptionCard(
            title = "Đứng yên",
            description = "Chữ đứng giữa màn hình. Hợp với câu ngắn.",
            selected = mode == "static",
            enabled = enabled,
            onClick = { onSelect("static") },
            modifier = Modifier.fillMaxWidth().testTag("mode:static")
        )
        OptionCard(
            title = "Nhấp nháy",
            description = "Chữ bật/tắt liên tục để gây chú ý.",
            selected = mode == "blink",
            enabled = enabled,
            onClick = { onSelect("blink") },
            modifier = Modifier.fillMaxWidth().testTag("mode:blink")
        )
    }
}

@Composable
internal fun SpeedSlider(
    label: String,
    value: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Chậm", color = MirageMuted, fontSize = 12.sp)
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange(it.roundToInt()) },
                valueRange = 1f..100f,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = Ink,
                    activeTrackColor = GreenDark,
                    inactiveTrackColor = FieldGrey
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .testTag(testTag)
            )
            Text("Nhanh", color = MirageMuted, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun SizePicker(size: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionCard(
            title = "Nhỏ",
            description = "5×7 · chứa được nhiều chữ",
            selected = size < 2,
            enabled = enabled,
            onClick = { onSelect(1) },
            modifier = Modifier.weight(1f).testTag("size:1")
        )
        OptionCard(
            title = "Lớn",
            description = "10×14 · dễ đọc từ xa",
            selected = size >= 2,
            enabled = enabled,
            onClick = { onSelect(2) },
            modifier = Modifier.weight(1f).testTag("size:2")
        )
    }
}

@Composable
internal fun ColorPicker(
    r: Int,
    g: Int,
    b: Int,
    rainbow: Boolean,
    enabled: Boolean,
    onPick: (Int, Int, Int) -> Unit,
    onToggleRainbow: () -> Unit,
    onOpenCustom: () -> Unit
) {
    val presetSelected = !rainbow && ColorChoices.any { it.r == r && it.g == g && it.b == b }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ColorChoices.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { choice ->
                    val selected = !rainbow && choice.r == r && choice.g == g && choice.b == b
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (enabled) 1f else 0.5f)
                            .clickable(enabled = enabled, role = Role.RadioButton, onClickLabel = choice.name) {
                                if (rainbow) onToggleRainbow()
                                onPick(choice.r, choice.g, choice.b)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .background(Color(choice.r, choice.g, choice.b))
                                .border(if (selected) 3.dp else 1.5.dp, Ink),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Box(
                                    Modifier.size(20.dp).background(Ink, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Cream, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        Text(
                            choice.name,
                            color = if (selected) Ink else MirageMuted,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .alpha(if (enabled) 1f else 0.5f)
                    .then(
                        if (rainbow) Modifier.hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                        else Modifier.flatSurface(color = Cream)
                    )
                    .clickable(enabled = enabled, role = Role.Switch, onClick = onToggleRainbow)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(RainbowBrush).border(1.5.dp, Ink, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(if (rainbow) "Cầu vồng: Bật" else "Cầu vồng", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .alpha(if (enabled) 1f else 0.5f)
                    .then(
                        if (!rainbow && !presetSelected) Modifier.hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                        else Modifier.flatSurface(color = Cream)
                    )
                    .clickable(enabled = enabled, role = Role.Button, onClick = onOpenCustom)
                    .padding(10.dp)
                    .testTag("marqueeColorSwatch"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(20.dp).background(Color(r, g, b)).border(1.5.dp, Ink))
                Spacer(Modifier.width(8.dp))
                Text("Màu khác…", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun LedSizeChips(
    options: List<CanvasSizeOption>,
    selected: CanvasSizeOption,
    enabled: Boolean,
    onSelect: (CanvasSizeOption) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { opt ->
            val isSel = opt == selected
            Box(
                modifier = Modifier
                    .alpha(if (enabled) 1f else 0.5f)
                    .then(
                        if (isSel) Modifier.hardSurface(color = GreenLight, offset = 2.dp, borderWidth = 2.dp)
                        else Modifier.flatSurface(color = Cream)
                    )
                    .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(opt) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("canvasSize:${opt.label}")
            ) {
                Text(opt.label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

/** Thanh dưới cùng: lý do chưa lưu được (nếu có) + 2 nút lớn Chiếu thử / Lưu. */
@Composable
internal fun EditorBottomBar(
    blocker: String?,
    error: String?,
    isNew: Boolean,
    isSending: Boolean,
    saving: Boolean,
    canSend: Boolean,
    canSave: Boolean,
    onSend: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Green)
            .border(1.5.dp, Ink)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val message = error ?: blocker
        if (message != null) {
            Text(
                text = message,
                color = if (error != null) ErrorRed else Ink,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Cream)
                    .border(1.dp, Ink)
                    .padding(8.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HardButton(
                text = "Chiếu thử",
                onClick = onSend,
                enabled = canSend,
                loading = isSending,
                filled = false,
                shadowOffset = 3.dp,
                modifier = Modifier.weight(1f).height(52.dp).testTag("sendMarqueeButton")
            )
            HardButton(
                text = if (isNew) "Lưu mẫu chữ" else "Lưu thay đổi",
                onClick = onSave,
                enabled = canSave,
                loading = saving,
                shadowOffset = 3.dp,
                modifier = Modifier.weight(1f).height(52.dp).testTag("saveProfileButton")
            )
        }
    }
}

@Composable
internal fun LeaveEditorDialog(
    canSave: Boolean,
    busy: Boolean,
    onStay: () -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onStay() },
        title = { Text("Bạn chưa lưu thay đổi", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                if (canSave) "Lưu lại trước khi thoát, hay bỏ các thay đổi vừa làm?"
                else "Mẫu chữ chưa đủ thông tin để lưu. Thoát sẽ bỏ các thay đổi vừa làm.",
                color = Ink
            )
        },
        confirmButton = {
            if (canSave) {
                TextButton(onClick = onSave, enabled = !busy) { Text("Lưu", fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onStay, enabled = !busy) { Text("Ở lại sửa", fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDiscard, enabled = !busy) { Text("Thoát không lưu", color = ErrorRed) }
                if (canSave) TextButton(onClick = onStay, enabled = !busy) { Text("Ở lại") }
            }
        }
    )
}
