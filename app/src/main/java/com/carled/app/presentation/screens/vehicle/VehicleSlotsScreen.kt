package com.carled.app.presentation.screens.vehicle

import com.carled.app.core.common.userText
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TextFields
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
import androidx.compose.runtime.LaunchedEffect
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
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.local.TextProfileStore
import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.TextProfile
import com.carled.app.domain.model.VehicleSignalSlot
import com.carled.app.domain.model.VehicleSlotSourceType
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.EmptyRow
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageBar
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageCard
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.guide.GuidePassthroughId
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.guidePassthrough
import com.carled.app.presentation.guide.guideTarget
import com.carled.app.presentation.screens.library.ownedCharacterSourceLabel
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.library.ownedCharacterSourceLabel
import com.carled.app.presentation.screens.main.PixelDraftStore
import com.carled.app.presentation.screens.main.TextProfilePreviewCard
import com.carled.app.presentation.screens.upload.PhotoFit
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class VehicleSourceTab {
    MENU,
    DIY,
    WEB,
    TEXT_PROFILE
}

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

    val guideController = LocalUserGuideController.current
    val isVehicleSurface = state.galleryPickerSlot == null && !confirmResetAll
    LaunchedEffect(guideController, isVehicleSurface) {
        guideController?.setActivityScreenContext(
            if (isVehicleSurface) GuideScreenContext.VEHICLE_SLOTS_SCREEN else GuideScreenContext.NONE
        )
    }

    Scaffold(
        containerColor = MirageBackground,
        topBar = {
            Box(modifier = Modifier.guidePassthrough(GuidePassthroughId.WINDOW_CLOSE_BUTTON)) {
                MirageBar(
                    title = "Ảnh tín hiệu xe",
                    back = onBack,
                    actions = {
                        if (connected != null) {
                            if (hasAnyCustom) {
                                IconButton(
                                    onClick = { confirmResetAll = true },
                                    enabled = state.busySlot == null && !state.isResettingAll
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = "Khôi phục tất cả", tint = ErrorRed)
                                }
                            }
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
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.bannerMessage?.let { msg ->
                val bg = if (state.bannerIsError) Color(0xFFFFF1F1) else Color(0xFFDFF5E5)
                val fg = if (state.bannerIsError) ErrorRed else Ink
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg, RoundedCornerShape(8.dp))
                        .border(1.5.dp, if (state.bannerIsError) ErrorRed else MirageInk, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = msg,
                        color = fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = vm::dismissBanner, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = fg, modifier = Modifier.size(15.dp))
                    }
                }
            }

            // Responsive 4 equal-height cards filling the single phone viewport without scrolling
            state.slots.forEachIndexed { index, row ->
                VehicleSlotCard(
                    row = row,
                    isConnected = connected != null,
                    isBusy = state.busySlot == row.slot || state.isResettingAll,
                    anyBusy = state.busySlot != null || state.isResettingAll,
                    onChooseImage = { vm.openGalleryPicker(row.slot) },
                    onResetDefault = { vm.resetSlotToDefault(row.slot) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(
                            if (index == 0) {
                                Modifier.guideTarget(GuideTargetId.VEHICLE_FIRST_SLOT)
                            } else {
                                Modifier.guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE)
                            }
                        )
                )
            }
        }
    }

    state.galleryPickerSlot?.let { targetSlot ->
        VehicleSourcePickerDialog(
            slot = targetSlot,
            isLoadingWeb = state.isLoadingGallery,
            characters = state.ownedCharacters,
            webError = state.galleryError,
            onRetryWeb = vm::refreshOwnedCharacters,
            onSelectDraft = { draft -> vm.onDraftSelected(targetSlot, draft) },
            onSelectWebCharacter = { ch -> vm.onGalleryCharacterSelected(targetSlot, ch) },
            onPickPhone = {
                vm.dismissGalleryPicker()
                pendingPhoneSlot = targetSlot
                phonePicker.launch("image/*")
            },
            onSelectTextProfile = { profile -> vm.onTextProfileSelected(targetSlot, profile) },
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
            title = { Text("Khôi phục tất cả?") },
            text = { Text("Toàn bộ 4 tín hiệu xe sẽ khôi phục về mặc định.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmResetAll = false
                    vm.resetAllSlotsToDefault()
                }) {
                    Text("Khôi phục", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun VehicleSlotCard(
    row: VehicleSlotRowState,
    isConnected: Boolean,
    isBusy: Boolean,
    anyBusy: Boolean,
    onChooseImage: () -> Unit,
    onResetDefault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val slot = row.slot
    Column(
        modifier = modifier
            .flatSurface(color = Color.White, borderWidth = 1.5.dp, cornerRadius = 8.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header: icon + title + status badge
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
                Text(
                    text = slot.label,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            if (row.isCustomConfigured) Color(0xFFDFF5E5) else Cream,
                            RoundedCornerShape(6.dp)
                        )
                        .border(1.dp, MirageInk, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (row.isCustomConfigured) "Tùy chỉnh" else "Mặc định",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                }

                if (row.isCustomConfigured) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .flatSurface(color = Cream, borderWidth = 1.dp, cornerRadius = 6.dp)
                            .clickable(enabled = isConnected && !anyBusy, onClick = onResetDefault),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.5.dp, color = MirageInk)
                        } else {
                            Icon(
                                Icons.Default.Restore,
                                contentDescription = "Khôi phục mặc định",
                                tint = Ink,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // Body: 2:1 LED preview on the left, source info + single "Chọn ảnh" button on the right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(2f, matchHeightConstraintsFirst = true)
                    .widthIn(max = 150.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF121417))
                    .border(1.5.dp, MirageInk, RoundedCornerShape(6.dp)),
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
                        fontSize = if (row.isCustomConfigured) 10.sp else 16.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (row.savedConfig != null) {
                    Text(
                        text = row.savedConfig.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val srcLabel = when (row.savedConfig.sourceType) {
                        VehicleSlotSourceType.DIY -> "Kho DIY"
                        VehicleSlotSourceType.GALLERY -> "Kho Web"
                        VehicleSlotSourceType.PHONE -> "Ảnh máy"
                        VehicleSlotSourceType.TEXT_PROFILE -> "Mẫu chữ"
                    }
                    val frameLabel = if (row.savedConfig.frameCount > 1) "${row.savedConfig.frameCount} khung" else "Ảnh tĩnh"
                    Text(
                        text = "$srcLabel · $frameLabel",
                        fontSize = 11.sp,
                        color = MirageMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (row.isCustomConfigured) {
                    Text(
                        text = "Ảnh tùy chỉnh trên LED",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onChooseImage,
                    enabled = !anyBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.5.dp, MirageInk),
                    colors = ButtonDefaults.buttonColors(containerColor = MirageSage, contentColor = MirageInk),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Chọn ảnh", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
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
            .size(28.dp)
            .background(bg, RoundedCornerShape(6.dp))
            .border(1.5.dp, MirageInk, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        when (slot) {
            VehicleSignalSlot.HAZARD -> Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
            VehicleSignalSlot.REVERSE -> Text("R", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Ink)
            VehicleSignalSlot.LEFT -> Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Ink, modifier = Modifier.size(16.dp))
            VehicleSignalSlot.RIGHT -> Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Ink, modifier = Modifier.size(16.dp))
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
private fun VehicleSourcePickerDialog(
    slot: VehicleSignalSlot,
    isLoadingWeb: Boolean,
    characters: List<CustomerOwnedCharacterResponse>,
    webError: String?,
    onRetryWeb: () -> Unit,
    onSelectDraft: (PixelDraft) -> Unit,
    onSelectWebCharacter: (CustomerOwnedCharacterResponse) -> Unit,
    onPickPhone: () -> Unit,
    onSelectTextProfile: (TextProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(VehicleSourceTab.MENU) }

    val drafts = remember(currentTab) {
        if (currentTab == VehicleSourceTab.DIY) {
            runCatching { PixelDraftStore(context, ServiceLocator.diyDesignPlanProvider).drafts() }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }

    val currentUser by ServiceLocator.authRepository.getCurrentUser().collectAsState(initial = null)
    var textProfiles by remember { mutableStateOf<List<TextProfile>>(emptyList()) }
    var loadingProfiles by remember { mutableStateOf(false) }

    LaunchedEffect(currentTab, currentUser?.id) {
        if (currentTab == VehicleSourceTab.TEXT_PROFILE) {
            val uid = currentUser?.id
            if (uid.isNullOrBlank()) {
                textProfiles = emptyList()
            } else {
                loadingProfiles = true
                textProfiles = withContext(Dispatchers.IO) {
                    runCatching {
                        val store = TextProfileStore(context, uid, ServiceLocator.textProfilePlanProvider)
                        store.list().take(store.plan().limit.coerceAtLeast(0))
                    }.getOrDefault(emptyList())
                }
                loadingProfiles = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = when (currentTab) {
                VehicleSourceTab.MENU -> "Chọn ảnh · ${slot.label}"
                VehicleSourceTab.DIY -> "Kho DIY · ${slot.label}"
                VehicleSourceTab.WEB -> "Kho Web · ${slot.label}"
                VehicleSourceTab.TEXT_PROFILE -> "Kho mẫu chữ · ${slot.label}"
            },
            onClose = onDismiss,
            compact = true,
            scrollable = false,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp)
                .heightIn(max = 520.dp)
        ) {
            if (currentTab != VehicleSourceTab.MENU) {
                Row(
                    modifier = Modifier
                        .flatSurface(color = Cream, borderWidth = 1.5.dp)
                        .clickable { currentTab = VehicleSourceTab.MENU }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Quay lại",
                        tint = Ink,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Quay lại", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            when (currentTab) {
                VehicleSourceTab.MENU -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SourceOptionTile(
                                title = "Kho DIY",
                                subtitle = "Bản vẽ tự tạo",
                                icon = { Icon(Icons.Default.Brush, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                onClick = { currentTab = VehicleSourceTab.DIY },
                                modifier = Modifier.weight(1f)
                            )
                            SourceOptionTile(
                                title = "Kho Web",
                                subtitle = "Ảnh đã sở hữu",
                                icon = { Icon(Icons.Default.Storefront, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                onClick = { currentTab = VehicleSourceTab.WEB },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SourceOptionTile(
                                title = "Kho điện thoại",
                                subtitle = "Ảnh / GIF từ máy",
                                icon = { Icon(Icons.Default.PhotoLibrary, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                onClick = onPickPhone,
                                modifier = Modifier.weight(1f)
                            )
                            SourceOptionTile(
                                title = "Kho mẫu chữ",
                                subtitle = "Mẫu chữ đã lưu",
                                icon = { Icon(Icons.Default.TextFields, null, tint = Ink, modifier = Modifier.size(26.dp)) },
                                onClick = { currentTab = VehicleSourceTab.TEXT_PROFILE },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                VehicleSourceTab.DIY -> {
                    if (drafts.isEmpty()) {
                        EmptyRow("Chưa có bản vẽ DIY nào.")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(drafts, key = { it.id }) { draft ->
                                Column(
                                    modifier = Modifier
                                        .hardSurface(color = Cream, offset = 2.dp, borderWidth = 2.dp)
                                        .clickable { onSelectDraft(draft) }
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .background(MirageInk),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PixelPreview(
                                            document = draft.document,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(draft.document.width.toFloat() / draft.document.height.toFloat())
                                        )
                                    }
                                    Text(
                                        text = draft.name,
                                        color = Ink,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                VehicleSourceTab.WEB -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 380.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isLoadingWeb -> CircularProgressIndicator(color = MirageInk)
                            webError != null -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(webError, color = ErrorRed, fontSize = 13.sp, textAlign = TextAlign.Center)
                                MirageButton(text = "Thử lại", onClick = onRetryWeb, secondary = true)
                            }
                            characters.isEmpty() -> EmptyRow("Kho Web của bạn chưa có ảnh nào.")
                            else -> LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(characters, key = { it.characterId }) { ch ->
                                    Column(
                                        modifier = Modifier
                                            .hardSurface(color = Cream, offset = 2.dp, borderWidth = 2.dp)
                                            .clickable { onSelectWebCharacter(ch) }
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AsyncImage(
                                            model = ch.previewGifUrl,
                                            contentDescription = ch.characterName,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .background(MirageInk)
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
                                                "${ch.frameCount} khung → ${VehicleSignalSlot.MAX_FRAMES} khung"
                                            } else if (ch.frameCount > 1) {
                                                "${ch.frameCount} khung hình"
                                            } else {
                                                ownedCharacterSourceLabel(ch.sourceType)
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

                VehicleSourceTab.TEXT_PROFILE -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 380.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            loadingProfiles -> CircularProgressIndicator(color = MirageInk)
                            textProfiles.isEmpty() -> EmptyRow("Chưa có mẫu chữ nào.")
                            else -> LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(textProfiles, key = { it.id }) { profile ->
                                    TextProfilePreviewCard(
                                        profile = profile,
                                        onSelect = { onSelectTextProfile(profile) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceOptionTile(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(98.dp)
            .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            color = Ink,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = MirageMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
                userText(
                    "Ảnh động ${draft.originalFrameCount} khung hình, tự rút gọn còn ${draft.frameCount}",
                    "GIF ${draft.originalFrameCount} khung hình → rút gọn còn ${draft.frameCount} (${draft.frameDelayMs} ms) · ~${sizeKb} KB"
                )
            } else if (draft.frameCount > 1) {
                userText(
                    "Ảnh động ${draft.frameCount} khung hình",
                    "GIF động ${draft.frameCount} khung hình (${draft.frameDelayMs} ms) · ~${sizeKb} KB"
                )
            } else {
                userText("Ảnh tĩnh", "Ảnh tĩnh 64×32 · ~${sizeKb} KB")
            }
            Text(
                text = frameInfo,
                fontSize = 11.sp,
                color = MirageMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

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
