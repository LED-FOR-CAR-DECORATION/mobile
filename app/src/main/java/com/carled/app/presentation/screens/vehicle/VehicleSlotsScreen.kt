package com.carled.app.presentation.screens.vehicle

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.VehicleSignalSlot
import com.carled.app.domain.model.VehicleSlotSourceType
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.screens.upload.PhotoFit
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageBar
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageCard
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Ink

@Composable
fun VehicleSlotsScreen(
    vm: VehicleSlotsViewModel,
    onBack: () -> Unit,
    onConnectDevice: () -> Unit
) {
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current
    val connected = state.connectionState as? ConnectionState.Connected
    var pendingPhoneSlot by remember { mutableStateOf<VehicleSignalSlot?>(null) }
    var confirmResetAll by remember { mutableStateOf(false) }

    val phonePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val slot = pendingPhoneSlot
        pendingPhoneSlot = null
        if (uri != null && slot != null) {
            vm.onPhoneImageSelected(context, slot, uri)
        }
    }

    val hasAnyCustom = state.slots.any { it.isCustomConfigured }

    Scaffold(
        containerColor = MirageBackground,
        topBar = {
            MirageBar(
                title = "Ảnh tín hiệu xe (CAN)",
                back = onBack,
                actions = {
                    if (connected != null) {
                        IconButton(
                            onClick = vm::syncFromLed,
                            enabled = !state.isSyncingFromLed && state.busySlot == null
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Đồng bộ LED", tint = Ink)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ConnectionBannerCard(
                    connected = connected,
                    isSyncing = state.isSyncingFromLed,
                    onConnectDevice = onConnectDevice
                )
            }

            state.bannerMessage?.let { msg ->
                item {
                    val bg = if (state.bannerIsError) Color(0xFFFFF1F1) else Color(0xFFDFF5E5)
                    val fg = if (state.bannerIsError) ErrorRed else Ink
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg, RoundedCornerShape(10.dp))
                            .border(1.5.dp, if (state.bannerIsError) ErrorRed else MirageInk, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            color = fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = vm::dismissBanner, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng", tint = fg, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            item {
                MirageCard(color = Cream) {
                    Text(
                        text = "Thứ tự ưu tiên tín hiệu CAN",
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = Ink
                    )
                    Text(
                        text = "Dừng xe (Hazard) → Lùi xe → Rẽ trái / Rẽ phải → Ảnh mặc định đang chiếu.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                    Text(
                        text = "Hỗ trợ ảnh tĩnh & GIF động (tối đa ${VehicleSignalSlot.MAX_FRAMES} frame/slot). Ảnh được lưu trực tiếp trong LED, không cần mở điện thoại khi lái xe.",
                        fontSize = 11.sp,
                        color = MirageMuted
                    )
                }
            }

            items(state.slots, key = { it.slot.slotId }) { row ->
                VehicleSlotCard(
                    row = row,
                    isConnected = connected != null,
                    isBusy = state.busySlot == row.slot || state.isResettingAll,
                    anyBusy = state.busySlot != null || state.isResettingAll,
                    onPickGallery = { vm.openGalleryPicker(row.slot) },
                    onPickPhone = {
                        pendingPhoneSlot = row.slot
                        phonePicker.launch("image/*")
                    },
                    onResetDefault = { vm.resetSlotToDefault(row.slot) }
                )
            }

            if (hasAnyCustom && connected != null) {
                item {
                    OutlinedButton(
                        onClick = { confirmResetAll = true },
                        enabled = state.busySlot == null && !state.isResettingAll,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.5.dp, ErrorRed),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = ErrorRed
                        )
                    ) {
                        if (state.isResettingAll) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ErrorRed)
                            Spacer(Modifier.width(8.dp))
                            Text("Đang khôi phục tất cả...", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        } else {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Khôi phục tất cả về mũi tên mặc định", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    state.galleryPickerSlot?.let { targetSlot ->
        GalleryCharacterPickerDialog(
            slot = targetSlot,
            isLoading = state.isLoadingGallery,
            characters = state.ownedCharacters,
            error = state.galleryError,
            onRetry = vm::refreshOwnedCharacters,
            onSelect = { character -> vm.onGalleryCharacterSelected(targetSlot, character) },
            onDismiss = vm::dismissGalleryPicker
        )
    }

    state.draft?.let { draft ->
        SlotDraftConfirmDialog(
            draft = draft,
            isConnected = connected != null,
            onFitChange = vm::setDraftFit,
            onConfirmUpload = vm::uploadDraftToLed,
            onDismiss = vm::cancelDraft
        )
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            containerColor = Color.White,
            title = { Text("Khôi phục tất cả tín hiệu CAN?", fontWeight = FontWeight.Black, color = Ink) },
            text = {
                Text("Tất cả 4 slot (Hazard, Lùi, Rẽ trái, Rẽ phải) sẽ xóa ảnh tùy chỉnh trên LED và quay về mũi tên mặc định của firmware.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmResetAll = false
                    vm.resetAllSlotsToDefault()
                }) {
                    Text("Khôi phục tất cả", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) {
                    Text("Hủy", color = Ink)
                }
            }
        )
    }
}

@Composable
private fun ConnectionBannerCard(
    connected: ConnectionState.Connected?,
    isSyncing: Boolean,
    onConnectDevice: () -> Unit
) {
    val bg = if (connected != null) Color(0xFFDFF5E5) else Color(0xFFFFF7E0)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(10.dp))
            .border(1.5.dp, MirageInk, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
            Column {
                Text(
                    text = if (connected != null) "Đã kết nối: ${connected.deviceName}" else "Chưa kết nối bảng LED",
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = Ink
                )
                Text(
                    text = when {
                        connected == null -> "Kết nối Bluetooth để nạp hoặc xóa ảnh tín hiệu CAN."
                        isSyncing -> "Đang đồng bộ trạng thái slot từ LED..."
                        else -> connected.deviceAddress
                    },
                    fontSize = 11.sp,
                    color = MirageMuted
                )
            }
        }
        if (connected == null) {
            Button(
                onClick = onConnectDevice,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.5.dp, MirageInk),
                colors = ButtonDefaults.buttonColors(containerColor = MirageSage, contentColor = MirageInk),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Kết nối", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun VehicleSlotCard(
    row: VehicleSlotRowState,
    isConnected: Boolean,
    isBusy: Boolean,
    anyBusy: Boolean,
    onPickGallery: () -> Unit,
    onPickPhone: () -> Unit,
    onResetDefault: () -> Unit
) {
    val slot = row.slot
    MirageCard(color = Color.White) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                SlotIconBadge(slot)
                Column {
                    Text(
                        text = slot.label,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = Ink
                    )
                    Text(
                        text = slot.subtitle,
                        fontSize = 11.sp,
                        color = MirageMuted
                    )
                }
            }

            Box(
                modifier = Modifier
                    .background(
                        if (row.isCustomConfigured) Color(0xFFDFF5E5) else Cream,
                        RoundedCornerShape(6.dp)
                    )
                    .border(1.dp, MirageInk, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (row.isCustomConfigured) "Ảnh tùy chỉnh" else "Mặc định",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
            }
        }

        // Preview row: 64x32 (2:1) pixel-art box + metadata
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .aspectRatio(2f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF121417))
                    .border(1.5.dp, MirageInk, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (row.previewBitmap != null) {
                    Image(
                        bitmap = row.previewBitmap.asImageBitmap(),
                        contentDescription = slot.label,
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = if (row.isCustomConfigured) "Đã lưu trên LED" else defaultArrowGlyph(slot),
                        color = if (row.isCustomConfigured) MirageSage else defaultArrowColor(slot),
                        fontWeight = FontWeight.Black,
                        fontSize = if (row.isCustomConfigured) 11.sp else 18.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (row.savedConfig != null) {
                    Text(
                        text = row.savedConfig.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val srcLabel = if (row.savedConfig.sourceType == VehicleSlotSourceType.GALLERY) "Kho ảnh" else "Thư viện máy"
                    val frameLabel = if (row.savedConfig.frameCount > 1) {
                        "GIF ${row.savedConfig.frameCount} frame"
                    } else {
                        "Ảnh tĩnh 1 frame"
                    }
                    Text(
                        text = "$srcLabel · $frameLabel",
                        fontSize = 11.sp,
                        color = MirageMuted
                    )
                } else if (row.isCustomConfigured) {
                    Text(
                        text = "Đã có ảnh tùy chỉnh trên LED",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Ink
                    )
                    Text(
                        text = "Chọn ảnh mới để thay thế hoặc khôi phục mặc định.",
                        fontSize = 11.sp,
                        color = MirageMuted
                    )
                } else {
                    Text(
                        text = "Đang dùng mũi tên mặc định của LED",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = Ink
                    )
                    Text(
                        text = "Chọn từ Kho ảnh hoặc Ảnh máy để tùy chỉnh.",
                        fontSize = 11.sp,
                        color = MirageMuted
                    )
                }
            }
        }

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPickGallery,
                enabled = !anyBusy,
                modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.5.dp, MirageInk),
                colors = ButtonDefaults.buttonColors(containerColor = MirageSage, contentColor = MirageInk),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Kho ảnh", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }

            OutlinedButton(
                onClick = onPickPhone,
                enabled = !anyBusy,
                modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.5.dp, MirageInk),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Cream, contentColor = MirageInk),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Ảnh máy", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }
        }

        if (row.isCustomConfigured) {
            OutlinedButton(
                onClick = onResetDefault,
                enabled = isConnected && !anyBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MirageInk.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Ink),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = MirageInk)
                    Spacer(Modifier.width(6.dp))
                    Text("Đang xử lý...", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Khôi phục mặc định", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SlotIconBadge(slot: VehicleSignalSlot) {
    val bg = when (slot) {
        VehicleSignalSlot.HAZARD -> Color(0xFFFFE4C4)
        VehicleSignalSlot.REVERSE -> Color(0xFFE6EEF8)
        VehicleSignalSlot.LEFT, VehicleSignalSlot.RIGHT -> Color(0xFFFFF2CC)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .background(bg, RoundedCornerShape(8.dp))
            .border(1.5.dp, MirageInk, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        when (slot) {
            VehicleSignalSlot.HAZARD -> Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
            VehicleSignalSlot.REVERSE -> Text("R", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Ink)
            VehicleSignalSlot.LEFT -> Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
            VehicleSignalSlot.RIGHT -> Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
        }
    }
}

private fun defaultArrowGlyph(slot: VehicleSignalSlot): String = when (slot) {
    VehicleSignalSlot.HAZARD -> "◄◄  ►►"
    VehicleSignalSlot.REVERSE -> "▲ ▲ ▲"
    VehicleSignalSlot.LEFT -> "◄ ◄ ◄"
    VehicleSignalSlot.RIGHT -> "► ► ►"
}

private fun defaultArrowColor(slot: VehicleSignalSlot): Color = when (slot) {
    VehicleSignalSlot.REVERSE -> Color.White
    else -> Color(0xFFFF9800)
}

@Composable
private fun GalleryCharacterPickerDialog(
    slot: VehicleSignalSlot,
    isLoading: Boolean,
    characters: List<CustomerOwnedCharacterResponse>,
    error: String?,
    onRetry: () -> Unit,
    onSelect: (CustomerOwnedCharacterResponse) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        MirageCard(
            color = Cream,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chọn từ Kho ảnh",
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = Ink
                    )
                    Text(
                        text = "Gán cho: ${slot.label}",
                        fontSize = 12.sp,
                        color = MirageMuted
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Ink)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 420.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> CircularProgressIndicator(color = MirageInk)
                    error != null -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(error, color = ErrorRed, fontSize = 13.sp, textAlign = TextAlign.Center)
                        MirageButton(text = "Thử lại", onClick = onRetry, secondary = true)
                    }
                    characters.isEmpty() -> Text(
                        text = "Kho ảnh của bạn chưa có nhân vật nào đã mua. Bạn có thể chọn \"Ảnh máy\" để tải ảnh/GIF từ điện thoại.",
                        fontSize = 13.sp,
                        color = MirageMuted,
                        textAlign = TextAlign.Center
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(characters, key = { it.characterId }) { ch ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White, RoundedCornerShape(10.dp))
                                    .border(1.5.dp, MirageInk, RoundedCornerShape(10.dp))
                                    .clickable { onSelect(ch) }
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AsyncImage(
                                    model = ch.previewGifUrl,
                                    contentDescription = ch.characterName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF121417))
                                )
                                Text(
                                    text = ch.characterName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (ch.frameCount > VehicleSignalSlot.MAX_FRAMES) {
                                        "${ch.frameCount} frame → tối ưu ${VehicleSignalSlot.MAX_FRAMES} frame"
                                    } else {
                                        "${ch.frameCount} frame"
                                    },
                                    fontSize = 10.sp,
                                    color = MirageMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotDraftConfirmDialog(
    draft: VehicleSlotDraft,
    isConnected: Boolean,
    onFitChange: (PhotoFit) -> Unit,
    onConfirmUpload: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = { if (!draft.isUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        MirageCard(
            color = Cream,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Xem trước · ${draft.slot.label}",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = Ink
                    )
                    Text(
                        text = draft.displayName,
                        fontSize = 12.sp,
                        color = MirageMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = !draft.isUploading,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Ink)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E1012))
                    .border(2.dp, MirageInk, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    draft.isProcessing -> CircularProgressIndicator(color = MirageSage)
                    draft.previewBitmap != null -> Image(
                        bitmap = draft.previewBitmap.asImageBitmap(),
                        contentDescription = "Xem trước 64x32",
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            val sizeKb = draft.frameCount * 4
            val frameInfo = if (draft.originalFrameCount > VehicleSignalSlot.MAX_FRAMES) {
                "GIF ${draft.originalFrameCount} frame → tự rút gọn còn ${draft.frameCount} frame (${draft.frameDelayMs} ms) · ~${sizeKb} KB Flash"
            } else if (draft.frameCount > 1) {
                "GIF động ${draft.frameCount} frame (${draft.frameDelayMs} ms) · ~${sizeKb} KB Flash"
            } else {
                "Ảnh tĩnh 64×32 · ~${sizeKb} KB Flash"
            }
            Text(
                text = frameInfo,
                fontSize = 11.sp,
                color = MirageMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Fit mode selector (Contain vs Cover)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    PhotoFit.CONTAIN to "Vừa khung",
                    PhotoFit.COVER to "Lấp đầy",
                    PhotoFit.STRETCH to "Kéo giãn"
                ).forEach { (fit, title) ->
                    val selected = draft.fit == fit
                    OutlinedButton(
                        onClick = { onFitChange(fit) },
                        enabled = !draft.isProcessing && !draft.isUploading,
                        modifier = Modifier.weight(1f).heightIn(min = 36.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, MirageInk),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) MirageSage else Color.White,
                            contentColor = MirageInk
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            if (!isConnected) {
                Text(
                    text = "Bảng LED chưa kết nối Bluetooth. Vui lòng kết nối LED trước khi lưu.",
                    color = ErrorRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(2.dp))

            MirageButton(
                text = when {
                    draft.isUploading -> "Đang lưu vào bảng LED..."
                    draft.isProcessing -> "Đang xử lý ảnh..."
                    else -> "Lưu vào bảng LED"
                },
                onClick = onConfirmUpload,
                enabled = isConnected && !draft.isProcessing && !draft.isUploading && draft.previewBitmap != null,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
