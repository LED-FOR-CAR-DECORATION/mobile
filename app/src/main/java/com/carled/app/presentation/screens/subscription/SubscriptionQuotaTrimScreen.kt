package com.carled.app.presentation.screens.subscription

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.SubscriptionQuotaUiState
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.components.DeviceSection
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.FieldGrey
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

@Composable
fun SubscriptionQuotaTrimScreen(
    state: SubscriptionQuotaUiState,
    onToggleTextProfile: (String) -> Unit,
    onToggleDiyDraft: (String) -> Unit,
    onConfirmDelete: () -> Unit,
    onRecheckPlan: () -> Unit,
    onLogout: () -> Unit
) {
    BackHandler(enabled = true) {
        // Bắt buộc chọn xóa đủ số lượng vượt giới hạn trước khi sử dụng app.
    }

    var confirmDeleteDialog by remember { mutableStateOf(false) }
    var confirmLogoutDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(
            title = "Điều chỉnh dữ liệu theo gói",
            onClose = null,
            fillContent = true,
            modifier = Modifier.fillMaxSize(),
            footer = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = buildFooterSummary(state),
                        color = Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    HardButton(
                        text = if (state.isDeleting) "Đang xóa…" else "Xác nhận xóa & tiếp tục",
                        onClick = { confirmDeleteDialog = true },
                        enabled = state.canConfirmTrim,
                        loading = state.isDeleting,
                        filled = true,
                        shadowOffset = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HardButton(
                            text = if (state.isChecking) "Đang kiểm tra…" else "Kiểm tra lại gói",
                            onClick = onRecheckPlan,
                            enabled = !state.isChecking && !state.isDeleting,
                            loading = state.isChecking,
                            filled = false,
                            shadowOffset = 2.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        )
                        HardButton(
                            text = "Đăng xuất",
                            onClick = { confirmLogoutDialog = true },
                            enabled = !state.isDeleting,
                            filled = false,
                            shadowOffset = 2.dp,
                            modifier = Modifier
                                .weight(0.75f)
                                .height(42.dp)
                        )
                    }
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hardSurface(color = Cream, offset = HardStyle.SmallOffset, borderWidth = 2.dp)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = ErrorRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Gói hội viên đã thay đổi hoặc hết hạn",
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "Gói hiện tại (${state.textProfilePlan.title}) cho phép lưu tối đa ${state.textProfilePlan.limit} mẫu chữ (Text Profile) và ${state.diyDesignPlan.limit} bản vẽ DIY. Dữ liệu đang lưu trên thiết bị vượt quá giới hạn, vui lòng chọn các mục muốn xóa để tiếp tục sử dụng ứng dụng.",
                    color = MirageMuted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }

            if (state.requiredTextProfileDeletions > 0) {
                DeviceSection(
                    title = "Mẫu chữ (Text Profile) · ${state.textProfiles.size}/${state.textProfilePlan.limit}"
                ) {
                    QuotaStatusPill(
                        requiredDeletions = state.requiredTextProfileDeletions,
                        selectedCount = state.selectedTextProfileIds.size,
                        remainingAfterDelete = state.remainingTextProfilesAfterDelete,
                        limit = state.textProfilePlan.limit,
                        unitLabel = "mẫu chữ"
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.textProfiles.forEach { profile ->
                            SelectableTextProfileCard(
                                profile = profile,
                                markedForDeletion = profile.id in state.selectedTextProfileIds,
                                enabled = !state.isDeleting && !state.isChecking,
                                onToggle = { onToggleTextProfile(profile.id) }
                            )
                        }
                    }
                }
            }

            if (state.requiredDiyDraftDeletions > 0) {
                DeviceSection(
                    title = "Bản vẽ DIY · ${state.diyDrafts.size}/${state.diyDesignPlan.limit}"
                ) {
                    QuotaStatusPill(
                        requiredDeletions = state.requiredDiyDraftDeletions,
                        selectedCount = state.selectedDiyDraftIds.size,
                        remainingAfterDelete = state.remainingDiyDraftsAfterDelete,
                        limit = state.diyDesignPlan.limit,
                        unitLabel = "bản vẽ"
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.diyDrafts.forEach { draft ->
                            SelectableDiyDraftCard(
                                draft = draft,
                                markedForDeletion = draft.id in state.selectedDiyDraftIds,
                                enabled = !state.isDeleting && !state.isChecking,
                                onToggle = { onToggleDiyDraft(draft.id) }
                            )
                        }
                    }
                }
            }

            state.error?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (confirmDeleteDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.isDeleting) confirmDeleteDialog = false },
            title = { Text("Xác nhận xóa vĩnh viễn?", color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    buildConfirmDeleteMessage(state),
                    color = Ink
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !state.isDeleting,
                    onClick = {
                        confirmDeleteDialog = false
                        onConfirmDelete()
                    }
                ) {
                    Text("Xác nhận xóa", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.isDeleting,
                    onClick = { confirmDeleteDialog = false }
                ) {
                    Text("Quay lại")
                }
            }
        )
    }

    if (confirmLogoutDialog) {
        AlertDialog(
            onDismissRequest = { confirmLogoutDialog = false },
            title = { Text("Đăng xuất?", color = Ink, fontWeight = FontWeight.Bold) },
            text = { Text("Các bản vẽ và mẫu chữ vẫn được giữ nguyên trên điện thoại.", color = Ink) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLogoutDialog = false
                        onLogout()
                    }
                ) {
                    Text("Đăng xuất", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogoutDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun QuotaStatusPill(
    requiredDeletions: Int,
    selectedCount: Int,
    remainingAfterDelete: Int,
    limit: Int,
    unitLabel: String
) {
    val satisfied = selectedCount >= requiredDeletions
    val bgColor = if (satisfied) GreenLight else ErrorRed
    val textColor = if (satisfied) Ink else Cream
    val message = if (satisfied) {
        "Đủ điều kiện · Sẽ còn $remainingAfterDelete/$limit $unitLabel (đã chọn xóa $selectedCount)"
    } else {
        "Cần chọn xóa thêm ${requiredDeletions - selectedCount} mục (đã chọn $selectedCount/$requiredDeletions)"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .border(1.5.dp, Ink)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = message,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SelectableTextProfileCard(
    profile: TextProfile,
    markedForDeletion: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val cardBg = if (markedForDeletion) Cream else GreenLight.copy(alpha = 0.25f)
    val borderColor = if (markedForDeletion) ErrorRed else Ink

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(cardBg)
            .border(if (markedForDeletion) 2.dp else 1.5.dp, borderColor)
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SelectionCheckboxSquare(checked = markedForDeletion)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = profile.name,
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = profile.text,
                color = Ink,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${if (profile.size == 2) "10×14" else "5×7"} · ${modeLabel(profile.mode)}",
                color = MirageMuted,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusBadge(markedForDeletion = markedForDeletion)
    }
}

@Composable
private fun SelectableDiyDraftCard(
    draft: PixelDraft,
    markedForDeletion: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val cardBg = if (markedForDeletion) Cream else GreenLight.copy(alpha = 0.25f)
    val borderColor = if (markedForDeletion) ErrorRed else Ink

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(cardBg)
            .border(if (markedForDeletion) 2.dp else 1.5.dp, borderColor)
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SelectionCheckboxSquare(checked = markedForDeletion)
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(56.dp)
                .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            PixelPreview(
                document = draft.document,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = draft.name,
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${draft.document.width}×${draft.document.height} · Bản vẽ DIY",
                color = MirageMuted,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusBadge(markedForDeletion = markedForDeletion)
    }
}

@Composable
private fun SelectionCheckboxSquare(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .background(if (checked) ErrorRed else FieldGrey)
            .border(1.5.dp, Ink),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Đã chọn xóa",
                tint = Cream,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun StatusBadge(markedForDeletion: Boolean) {
    Box(
        modifier = Modifier
            .background(if (markedForDeletion) ErrorRed else GreenLight)
            .border(1.dp, Ink)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (markedForDeletion) "SẼ XÓA" else "GIỮ LẠI",
            color = if (markedForDeletion) Cream else Ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

private fun modeLabel(mode: String): String = when (mode) {
    "static" -> "Đứng yên"
    "blink" -> "Nhấp nháy"
    else -> "Cuộn trái"
}

private fun buildFooterSummary(state: SubscriptionQuotaUiState): String {
    val parts = mutableListOf<String>()
    if (state.requiredTextProfileDeletions > 0) {
        parts += "Mẫu chữ: chọn xóa ${state.selectedTextProfileIds.size}/${state.requiredTextProfileDeletions}"
    }
    if (state.requiredDiyDraftDeletions > 0) {
        parts += "Bản vẽ DIY: chọn xóa ${state.selectedDiyDraftIds.size}/${state.requiredDiyDraftDeletions}"
    }
    return if (parts.isEmpty()) "Đã đạt giới hạn hợp lệ." else parts.joinToString(" · ")
}

private fun buildConfirmDeleteMessage(state: SubscriptionQuotaUiState): String {
    val parts = mutableListOf<String>()
    if (state.selectedTextProfileIds.isNotEmpty()) {
        parts += "${state.selectedTextProfileIds.size} mẫu chữ (Text Profile)"
    }
    if (state.selectedDiyDraftIds.isNotEmpty()) {
        parts += "${state.selectedDiyDraftIds.size} bản vẽ DIY"
    }
    val targets = parts.joinToString(" và ")
    return "Bạn sắp xóa vĩnh viễn $targets khỏi điện thoại để phù hợp với giới hạn gói hiện tại. Hành động này không thể hoàn tác."
}

