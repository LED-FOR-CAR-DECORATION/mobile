package com.carled.app.presentation.screens.marquee

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import com.carled.app.presentation.theme.Green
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
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
internal fun CanvasSizeDialog(
    options: List<CanvasSizeOption>,
    selectedCanvas: CanvasSizeOption,
    onDismiss: () -> Unit,
    onSelectCanvas: (CanvasSizeOption) -> Unit
) {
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
                    val isSel = opt == selectedCanvas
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
                            text = when {
                                opt.width > opt.height -> "Ngang"
                                opt.height > opt.width -> "Dọc"
                                else -> "Vuông"
                            },
                            color = MirageMuted,
                            fontSize = 12.sp
                        )
                    }
                }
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
internal fun UnsavedProfileChangesDialog(
    isExistingProfile: Boolean,
    canSave: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit
) {
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = "Unsaved change detected",
            onClose = if (!busy) onDismiss else null,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 440.dp)
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Cream)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isExistingProfile) {
                        "Unsaved change detected in this profile. Discard changes or save them to the existing profile?"
                    } else {
                        "Unsaved change detected. Discard changes or save as a new profile?"
                    },
                    color = Ink,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HardButton(
                        text = "Discard",
                        onClick = onDiscard,
                        enabled = !busy,
                        filled = false,
                        shadowOffset = 2.dp,
                        modifier = Modifier.weight(1f).height(44.dp)
                    )
                    HardButton(
                        text = if (isExistingProfile) "Lưu thay đổi profile" else "Lưu profile mới",
                        onClick = onSave,
                        enabled = !busy && canSave,
                        filled = true,
                        shadowOffset = 2.dp,
                        modifier = Modifier.weight(1f).height(44.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun MarqueeProfileDialogs(
    profiles: TextProfilesState,
    editable: Boolean,
    choosing: Boolean,
    saving: Boolean,
    updating: Boolean,
    dialogNameInput: String,
    deleting: TextProfile?,
    upgrade: Boolean,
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
                title = "Mẫu chữ đã lưu (${profiles.entries.size}/${profiles.plan.limit})",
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
                            val canSelectItem = editable && !isActiveProfile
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
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                        .alpha(if (editable) 1f else 0.5f)
                                        .hardSurface(
                                            color = if (isActiveProfile) Green else GreenLight,
                                            offset = 2.dp,
                                            borderWidth = 1.5.dp
                                        )
                                        .clickable(enabled = canSelectItem) { onSelectProfile(profile) }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isActiveProfile) "✓ Đang dùng · ${profile.name}" else "Dùng ${profile.name}",
                                        color = if (isActiveProfile) Color.White else Ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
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

    if (saving) {
        Dialog(
            onDismissRequest = { if (!profiles.busy) onDismissSaving() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = if (updating) "Đổi tên profile" else "Lưu profile mới",
                onClose = { if (!profiles.busy) onDismissSaving() },
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .widthIn(max = 420.dp)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Cream)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (updating) "Đặt tên mới cho profile đang dùng." else "Đặt tên cho profile mới, lưu nội dung, màu, cỡ chữ, hiệu ứng và tốc độ hiện tại.",
                            color = MirageMuted,
                            fontSize = 12.sp
                        )
                    }
                    HardTextField(
                        value = dialogNameInput,
                        onValueChange = onDialogNameChange,
                        label = "Tên profile",
                        enabled = !profiles.busy,
                        modifier = Modifier.fillMaxWidth().testTag("profileNameDialogField")
                    )
                    profiles.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                    if (profiles.busy) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    HardButton(
                        text = "Lưu",
                        onClick = onConfirmSave,
                        enabled = dialogNameInput.isNotBlank() && !profiles.busy,
                        shadowOffset = 3.dp,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirmSaveProfileButton")
                    )
                }
            }
        }
    }
}