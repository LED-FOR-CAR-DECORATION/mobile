package com.carled.app.presentation.screens.commission

import com.carled.app.core.common.userText
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.commission.CommissionSummaryResponse
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.sectionSurface
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import java.text.NumberFormat
import java.util.Locale

internal const val MAX_REFERENCES = 5
internal val CardShape = RoundedCornerShape(3.dp)
internal const val ImagePreviewAspectRatio = 4f / 3f
internal val ImagePickerRequest = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

internal fun formatVnd(amount: Double): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " VND"

internal fun formatVndAmount(amount: Long): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " VND"

internal fun commissionStatusLabel(status: String): String = when (status.uppercase()) {
    "PENDING_REVIEW", "PENDING_STAFF_REVIEW" -> "Chờ duyệt"
    "PENDING_PAYMENT" -> "Chờ thanh toán"
    "PAID" -> "Đã thanh toán · Chờ phân công"
    "IN_PROGRESS" -> "Đang thiết kế"
    "INTERNAL_REVIEW" -> "Đang duyệt nội bộ"
    "INTERNAL_REVISION_REQUIRED" -> "Đang chỉnh sửa nội bộ"
    "PREVIEW_DELIVERED" -> "Đã gửi bản xem trước"
    "AWAITING_EXTRA_PAYMENT" -> "Chờ thanh toán bổ sung"
    "AWAITING_ESTIMATE" -> "Chờ họa sĩ báo thời gian sửa"
    "COMPLETED" -> "Hoàn thành"
    "CANCELLED" -> "Đã hủy"
    "EXPIRED" -> "Hết hạn"
    "REJECTED" -> "Bị từ chối"
    else -> userText("Chưa xác định", status)
}

internal fun previewStatusLabel(status: String): String = when (status.uppercase()) {
    "PENDING_STAFF_REVIEW", "PENDING_REVIEW" -> "Chờ nhân viên duyệt"
    "STAFF_APPROVED", "APPROVED_INTERNAL" -> "Nhân viên đã duyệt"
    "STAFF_REJECTED" -> "Nhân viên từ chối"
    "DELIVERED" -> "Đã gửi khách hàng"
    "ACCEPTED", "CUSTOMER_APPROVED", "APPROVED" -> "Đã chấp nhận"
    "REVISION_REQUESTED", "REJECTED" -> "Yêu cầu chỉnh sửa"
    else -> userText("Chưa xác định", status)
}

internal fun extraFeeStatusLabel(status: String): String = when (status.uppercase()) {
    "PENDING" -> "Chờ xác nhận"
    "CONFIRMED", "PAID" -> "Đã xác nhận"
    "CANCELLED" -> "Đã hủy"
    "EXPIRED" -> "Hết hạn"
    else -> userText("Chưa xác định", status)
}

/**
 * Green outer frame with a clean white interior for the Commission request form.
 */
@Composable
internal fun CommissionWizardPanel(
    title: String,
    priceBadge: String? = null,
    onHelp: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    refreshEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .sectionSurface(color = Green, borderWidth = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (onHelp != null) {
                    HelpBadgeButton(onClick = onHelp)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!priceBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .background(Color.White, CardShape)
                            .border(1.dp, Ink, CardShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = priceBadge,
                            color = Ink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                if (onRefresh != null) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = refreshEnabled,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.Refresh, "Làm mới", tint = Ink, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                .background(Color.White, CardShape)
                .border(1.dp, Ink, CardShape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
internal fun HelpBadgeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(20.dp)
            .background(Color.White, CircleShape)
            .border(1.dp, Ink, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "?",
            color = Ink,
            fontSize = 12.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            )
        )
    }
}

@Composable
internal fun CommissionPanel(
    title: String,
    onRefresh: (() -> Unit)? = null,
    refreshEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .sectionSurface(color = Green, borderWidth = 2.dp)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(title)
            if (onRefresh != null) {
                IconButton(
                    onClick = onRefresh,
                    enabled = refreshEnabled,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Refresh, "Làm mới", tint = Ink, modifier = Modifier.size(20.dp))
                }
            }
        }
        content()
    }
}

@Composable
internal fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        modifier,
        color = Ink,
        fontSize = 16.sp,
        fontWeight = FontWeight.ExtraBold
    )
}

@Composable
internal fun CommissionField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    multiline: Boolean = false,
    numeric: Boolean = false,
    readOnly: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label, color = Ink, fontSize = 12.sp) },
        readOnly = readOnly,
        singleLine = !multiline,
        minLines = if (multiline) 2 else 1,
        maxLines = if (multiline) 4 else 1,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        shape = CardShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedTextColor = Ink,
            unfocusedTextColor = Ink,
            focusedBorderColor = Ink,
            unfocusedBorderColor = Ink
        )
    )
}

// Statuses reported by the backend after a successful payment. Adjust this set if the
// server's commission status enum uses different literals for "paid".
private val PaidCommissionStatuses = setOf("PAID")

private fun isPaidStatus(status: String): Boolean = status.uppercase() in PaidCommissionStatuses

@Composable
internal fun RequestCard(commission: CommissionSummaryResponse, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Cream)
            .border(1.dp, Ink)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "#${commission.commissionId} · ${commission.title}",
            color = Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatVnd(commission.totalPrice),
                modifier = Modifier.weight(1f),
                color = Ink,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .flatSurface(
                        color = if (isPaidStatus(commission.status)) Green else Cream,
                        borderWidth = HardStyle.Border
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = commissionStatusLabel(commission.status),
                    color = Ink,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}