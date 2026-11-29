package com.carled.app.presentation.screens.marquee

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.R
import com.carled.app.domain.model.RgbColor
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.components.*
import com.carled.app.presentation.screens.canvas.ColorEditor
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlin.math.ceil

private const val ProfilePageSize = 3

internal data class CanvasSizeOption(val width: Int, val height: Int, val label: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarqueeMenuSheet(
    isSending: Boolean,
    canSend: Boolean,
    connected: Boolean,
    enabled: Boolean,
    onOpenDeviceInfo: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenSize: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Cream) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Menu chạy chữ", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Ink)
                }
            }
            HardButton(
                text = if (connected) "Kết nối LED (Đã kết nối)" else "Kết nối LED",
                onClick = { onDismiss(); onOpenDeviceInfo() },
                enabled = enabled,
                shadowOffset = 3.dp,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("connectLedButton")
            )
            HardButton(
                text = if (isSending) "Đang gửi…" else "Hiển thị trên LED",
                onClick = { onDismiss(); onSend() },
                enabled = canSend,
                shadowOffset = 3.dp,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            )
            HardButton(
                text = "Dừng chạy chữ (Màu tĩnh)",
                onClick = { onDismiss(); onStop() },
                enabled = connected && enabled,
                filled = false,
                shadowOffset = 3.dp,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            )
            HardButton(
                text = "Kích thước canvas & tỷ lệ",
                onClick = { onDismiss(); onOpenSize() },
                enabled = enabled,
                filled = false,
                shadowOffset = 3.dp,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
internal fun CanvasSizeDialog(
    options: List<CanvasSizeOption>,
    selectedCanvas: CanvasSizeOption,
    customRatioText: String?,
    onDismiss: () -> Unit,
    onSelectCanvas: (CanvasSizeOption) -> Unit,
    onApplyRatio: (Int, Int) -> Unit
) {
    var ratioW by remember { mutableStateOf("64") }
    var ratioH by remember { mutableStateOf("32") }
    val w = ratioW.toIntOrNull()
    val h = ratioH.toIntOrNull()
    val valid = w != null && h != null && w > 0 && h > 0

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        WindowFrame(
            title = "Kích thước canvas",
            onClose = onDismiss,
            modifier = Modifier
                .padding(20.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Cream)
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                options.forEach { opt ->
                    val isSel = customRatioText == null && opt == selectedCanvas
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isSel) Modifier.hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                                else Modifier.flatSurface(color = Color.White, borderWidth = 1.5.dp)
                            )
                            .clickable { onSelectCanvas(opt) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(opt.label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = if (opt.width == opt.height) "Vuông" else "Chữ nhật",
                            color = MirageMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                Text("Tỷ lệ khung xem trước tùy ý:", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = ratioW,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) ratioW = it },
                        label = { Text("W") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Text(":", color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    OutlinedTextField(
                        value = ratioH,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) ratioH = it },
                        label = { Text("H") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                HardButton(
                    text = "Áp dụng tỷ lệ",
                    onClick = { if (valid) onApplyRatio(w!!, h!!) },
                    enabled = valid,
                    shadowOffset = 3.dp,
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                )
            }
        }
    }
}

@Composable
internal fun MarqueeColorWheelDialog(
    r: Int,
    g: Int,
    b: Int,
    rainbow: Boolean,
    onToggleRainbow: () -> Unit,
    onSelectColor: (Int, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var draftColor by remember { mutableIntStateOf(AndroidColor.rgb(r, g, b)) }
    var editorTab by remember { mutableIntStateOf(0) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        WindowFrame(
            title = "Màu sắc & bảng màu",
            onClose = onDismiss,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Cream)
                    .heightIn(max = 700.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ColorPresetRow(
                    selectedColor = RgbColor(
                        red = AndroidColor.red(draftColor),
                        green = AndroidColor.green(draftColor),
                        blue = AndroidColor.blue(draftColor)
                    ),
                    onColorSelected = { rgb -> draftColor = AndroidColor.rgb(rgb.red, rgb.green, rgb.blue) }
                )
                HardTabRow(
                    tabs = listOf("Wheel", "RGB", "HSV"),
                    selectedIndex = editorTab,
                    onSelectTab = { editorTab = it }
                )
                ColorEditor(value = draftColor, onChange = { draftColor = it }, tab = editorTab)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hiệu ứng cầu vồng", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Switch(checked = rainbow, onCheckedChange = { onToggleRainbow() })
                }
                HardButton(
                    text = "Áp dụng màu",
                    onClick = {
                        onSelectColor(
                            AndroidColor.red(draftColor),
                            AndroidColor.green(draftColor),
                            AndroidColor.blue(draftColor)
                        )
                        onDismiss()
                    },
                    shadowOffset = 3.dp,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }
        }
    }
}

@Composable
internal fun MarqueeProfileDialogs(
    profiles: TextProfilesState,
    editable: Boolean,
    canUpdateNow: Boolean,
    canCreateNow: Boolean,
    choosing: Boolean,
    saving: Boolean,
    updating: Boolean,
    dialogNameInput: String,
    deleting: TextProfile?,
    upgrade: Boolean,
    onUpdateProfile: () -> Unit,
    onCreateProfile: () -> Unit,
    onDialogNameChange: (String) -> Unit,
    onDismissChoosing: () -> Unit,
    onSelectProfile: (TextProfile) -> Unit,
    onRequestDelete: (TextProfile) -> Unit,
    onDismissSaving: () -> Unit,
    onConfirmSave: () -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: (TextProfile) -> Unit,
    onDismissUpgrade: () -> Unit
) {
    if (choosing) {
        var page by remember(choosing, profiles.entries.size) { mutableIntStateOf(0) }
        val totalPages =
            ceil(profiles.entries.size.toFloat() / ProfilePageSize).toInt().coerceAtLeast(1)
        val safePage = page.coerceIn(0, totalPages - 1)
        val pageItems = remember(profiles.entries, safePage) {
            profiles.entries.drop(safePage * ProfilePageSize).take(ProfilePageSize)
        }

        Dialog(
            onDismissRequest = { if (!profiles.busy) onDismissChoosing() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Profile đã lưu (${profiles.entries.size}/${profiles.plan.limit})",
                onClose = { if (!profiles.busy) onDismissChoosing() },
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 580.dp)
                    .padding(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Cream)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .alpha(if (canUpdateNow) 1f else 0.5f)
                                .flatSurface(color = Color.White, borderWidth = 1.5.dp)
                                .clickable(enabled = canUpdateNow) {
                                    onDismissChoosing()
                                    onUpdateProfile()
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("updateProfileButton"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_save),
                                contentDescription = "Cập nhật profile",
                                tint = Color.Unspecified,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Lưu cập nhật",
                                color = Ink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .alpha(if (canCreateNow) 1f else 0.5f)
                                .hardSurface(
                                    color = GreenLight,
                                    offset = 2.dp,
                                    borderWidth = 1.5.dp
                                )
                                .clickable(enabled = canCreateNow) {
                                    onDismissChoosing()
                                    onCreateProfile()
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("createProfileButton"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = "Tạo profile mới",
                                tint = Color.Unspecified,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Tạo mới",
                                color = Ink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        "Chọn để nạp cấu hình, sau đó nhấn Hiển thị trên LED để phát.",
                        color = MirageMuted,
                        fontSize = 12.sp
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 330.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pageItems.forEach { profile ->
                            val isActiveProfile = profile.id == profiles.selectedId
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isActiveProfile) {
                                            Modifier.hardSurface(
                                                color = GreenLight,
                                                offset = 2.dp,
                                                borderWidth = 1.5.dp
                                            )
                                        } else {
                                            Modifier.flatSurface(
                                                color = Color.White,
                                                borderWidth = 1.5.dp
                                            )
                                        }
                                    )
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    profile.name,
                                    color = Ink,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    profile.text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Ink,
                                    fontSize = 12.sp
                                )
                                Text(
                                    "${if (profile.size == 2) "10×14" else "${profile.size * 5}×${profile.size * 7}"} · ${
                                        when (profile.mode) {
                                            "static" -> "Đứng yên"
                                            "blink" -> "Nhấp nháy"
                                            else -> "Cuộn trái"
                                        }
                                    }",
                                    color = MirageMuted,
                                    fontSize = 11.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .alpha(if (editable) 1f else 0.5f)
                                            .hardSurface(
                                                color = GreenLight,
                                                offset = 2.dp,
                                                borderWidth = 1.5.dp
                                            )
                                            .clickable(enabled = editable) { onSelectProfile(profile) }
                                            .padding(horizontal = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Dùng ${profile.name}",
                                            color = Ink,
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
                                            .height(34.dp)
                                            .alpha(if (editable) 1f else 0.5f)
                                            .hardSurface(
                                                color = Color.White,
                                                offset = 2.dp,
                                                borderWidth = 1.5.dp
                                            )
                                            .clickable(enabled = editable) { onRequestDelete(profile) }
                                            .padding(horizontal = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Xóa ${profile.name}",
                                            color = Ink,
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
                        if (profiles.entries.isEmpty()) {
                            Text("Chưa có profile chữ.", color = Ink, fontSize = 12.sp)
                        }
                        profiles.error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        }
                    }

                    if (totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .alpha(if (safePage > 0 && !profiles.busy) 1f else 0.45f)
                                    .flatSurface(color = Color.White, borderWidth = 1.5.dp)
                                    .clickable(enabled = safePage > 0 && !profiles.busy) {
                                        page = (safePage - 1).coerceAtLeast(0)
                                    }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Trước",
                                    color = Ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .border(1.5.dp, Ink)
                                    .background(Color.White)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${safePage + 1} / $totalPages",
                                    color = Ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .alpha(if (safePage < totalPages - 1 && !profiles.busy) 1f else 0.45f)
                                    .hardSurface(
                                        color = GreenLight,
                                        offset = 2.dp,
                                        borderWidth = 1.5.dp
                                    )
                                    .clickable(enabled = safePage < totalPages - 1 && !profiles.busy) {
                                        page = (safePage + 1).coerceAtMost(totalPages - 1)
                                    }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Sau",
                                    color = Ink,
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
            }
        }
    }
}