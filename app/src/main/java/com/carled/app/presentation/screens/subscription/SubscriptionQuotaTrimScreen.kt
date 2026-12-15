package com.carled.app.presentation.screens.subscription

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.domain.model.SubscriptionQuotaUiState
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.components.DeviceSection
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.PixelPreview
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.main.PixelDraft
import com.carled.app.presentation.screens.main.TextProfileLedPreview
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
    var confirmDeleteDialog by remember { mutableStateOf(false) }
    var confirmLogoutDialog by remember { mutableStateOf(false) }
    var manualRecheckPending by remember { mutableStateOf(false) }
    var recheckNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.isChecking, state.requiresTrim, state.error) {
        if (!state.isChecking && manualRecheckPending) {
            manualRecheckPending = false
            recheckNotice = if (state.requiresTrim && state.error == null) {
                "Đã tải lại gói (${state.textProfilePlan.title}): số lượng hiện tại vẫn vượt giới hạn."
            } else {
                null
            }
        }
    }

    Dialog(
        onDismissRequest = {
            // Bắt buộc xóa đủ số lượng vượt giới hạn hoặc nâng cấp gói rồi nhấn "Tải lại".
        },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        WindowFrame(
            title = "Vượt giới hạn gói đăng ký",
            onClose = null,
            compact = true,
            fillContent = true,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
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
                    recheckNotice?.let { notice ->
                        Text(
                            text = notice,
                            color = ErrorRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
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
                            text = if (state.isChecking) "Đang tải lại…" else "Tải lại",
                            onClick = {
                                manualRecheckPending = true
                                recheckNotice = null
                                onRecheckPlan()
                            },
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hardSurface(color = Cream, offset = HardStyle.SmallOffset, borderWidth = 2.dp)
                    .padding(12.dp),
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
                    text = "Dữ liệu vượt giới hạn gói hiện tại",
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            if (state.requiredTextProfileDeletions > 0) {
                DeviceSection(
                    title = "Mẫu chữ · ${state.textProfiles.size}/${state.textProfilePlan.limit}"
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
                                onToggle = {
                                    recheckNotice = null
                                    onToggleTextProfile(profile.id)
                                }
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
                                onToggle = {
                                    recheckNotice = null
                                    onToggleDiyDraft(draft.id)
                                }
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
        Dialog(
            onDismissRequest = { if (!state.isDeleting) confirmDeleteDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Xác nhận xóa",
                onClose = { if (!state.isDeleting) confirmDeleteDialog = false },
                compact = true,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .widthIn(max = 360.dp),
                footer = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HardButton(
                            text = "Hủy",
                            onClick = { confirmDeleteDialog = false },
                            enabled = !state.isDeleting,
                            filled = false,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        )
                        HardButton(
                            text = "Xóa",
                            onClick = {
                                confirmDeleteDialog = false
                                onConfirmDelete()
                            },
                            enabled = !state.isDeleting,
                            filled = true,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        )
                    }
                }
            ) {
                Text(
                    text = buildConfirmDeleteMessage(state),
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (confirmLogoutDialog) {
        Dialog(
            onDismissRequest = { confirmLogoutDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WindowFrame(
                title = "Đăng xuất",
                onClose = { confirmLogoutDialog = false },
                compact = true,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .widthIn(max = 360.dp),
                footer = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HardButton(
                            text = "Hủy",
                            onClick = { confirmLogoutDialog = false },
                            filled = false,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        )
                        HardButton(
                            text = "Đăng xuất",
                            onClick = {
                                confirmLogoutDialog = false
                                onLogout()
                            },
                            filled = true,
                            shadowOffset = HardStyle.SmallOffset,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        )
                    }
                }
            ) {
                Text(
                    text = "Đăng xuất khỏi tài khoản hiện tại?",
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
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
    val cardBg = if (markedForDeletion) Color(0xFFFFEFEF) else Cream

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = cardBg, borderWidth = if (markedForDeletion) 2.dp else 1.5.dp)
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectionCheckboxSquare(checked = markedForDeletion)
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = profile.name,
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 128.dp)
                )
                Text(
                    text = "· ${profile.text.ifBlank { "(Trống)" }}",
                    color = Ink.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        TextProfileLedPreview(profile = profile)
    }
}

@Composable
private fun SelectableDiyDraftCard(
    draft: PixelDraft,
    markedForDeletion: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val cardBg = if (markedForDeletion) Color(0xFFFFEFEF) else Cream

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .flatSurface(color = cardBg, borderWidth = if (markedForDeletion) 2.dp else 1.5.dp)
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectionCheckboxSquare(checked = markedForDeletion)
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = draft.name,
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 160.dp)
                )
                Text(
                    text = "· ${draft.document.width}×${draft.document.height}",
                    color = Ink.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .background(Color(0xFF050706))
                .border(1.5.dp, Ink)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            PixelPreview(
                document = draft.document,
                modifier = Modifier.fillMaxSize()
            )
        }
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
        parts += "${state.selectedTextProfileIds.size} mẫu chữ"
    }
    if (state.selectedDiyDraftIds.isNotEmpty()) {
        parts += "${state.selectedDiyDraftIds.size} bản vẽ DIY"
    }
    return "Xóa vĩnh viễn ${parts.joinToString(" và ")} đã chọn?"
}

