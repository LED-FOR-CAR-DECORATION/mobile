package com.carled.app.presentation.screens.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.R
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.components.DeviceSection
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.marquee.MarqueeViewModel
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.delay

private val LedBlack = Color(0xFF0A0E0C)

internal fun TextProfile.modeLabel(): String = when (mode) {
    "static" -> "Đứng yên"
    "blink" -> "Nhấp nháy"
    else -> "Chữ chạy"
}

internal fun TextProfile.sizeLabel(): String = if (size >= 2) "Chữ lớn" else "Chữ nhỏ"

/**
 * Khu "Mẫu chữ" ở màn hình chính.
 * - Chạm vào thẻ mẫu chữ → chiếu ngay lên LED.
 * - Nút bút chì → mở trình sửa; nút thùng rác → xoá (có hỏi lại).
 * - Nút "Tạo mẫu chữ mới" luôn nằm cuối danh sách.
 */
@Composable
internal fun HomeTextProfilesSection(
    marquee: MarqueeViewModel?,
    connected: Boolean,
    onCreate: () -> Unit,
    onEdit: (TextProfile) -> Unit,
    onConnect: () -> Unit
) {
    DeviceSection(title = "") {
        Column(
            modifier = Modifier.fillMaxWidth().testTag("homeTextProfiles"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (marquee == null) {
                SectionHeader(count = null, limit = null)
                InfoBox("Đăng nhập để xem và chiếu các mẫu chữ đã lưu.")
                return@Column
            }
            HomeTextProfilesContent(
                vm = marquee,
                connected = connected,
                onCreate = onCreate,
                onEdit = onEdit,
                onConnect = onConnect
            )
        }
    }
}

@Composable
private fun HomeTextProfilesContent(
    vm: MarqueeViewModel,
    connected: Boolean,
    onCreate: () -> Unit,
    onEdit: (TextProfile) -> Unit,
    onConnect: () -> Unit
) {
    val profilesState by vm.profiles.collectAsState()
    val textState by vm.uiState.collectAsState()
    var deleting by remember { mutableStateOf<TextProfile?>(null) }

    val limit = profilesState.plan.limit.coerceAtLeast(0)
    val profiles = remember(profilesState.entries, limit) { profilesState.entries.take(limit) }
    val canCreate = profilesState.loaded && profiles.size < limit
    val liveProfile = profiles.firstOrNull { it.id == textState.liveProfileId }
    val busy = textState.isSending || profilesState.busy

    // Thông báo ngắn (đã chiếu, lỗi, đã lưu…) tự ẩn sau vài giây.
    val feedback = textState.feedbackMessage
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(6000)
            vm.clearFeedback()
        }
    }

    SectionHeader(count = profiles.size, limit = limit)

    Text(
        text = "Chạm vào một mẫu để chiếu ngay lên LED.",
        color = Ink,
        fontSize = 13.sp
    )

    if (!connected) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = Color(0xFFFFF1C2))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Chưa kết nối LED. Kết nối để chiếu chữ.",
                color = Ink,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            SmallActionButton(text = "Kết nối", onClick = onConnect)
        }
    } else if (liveProfile != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = GreenLight)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "● Đang chiếu: ${liveProfile.name}",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            SmallActionButton(text = "Dừng", enabled = !busy, onClick = vm::stopMarquee)
        }
    }

    when {
        !profilesState.loaded && profilesState.busy -> InfoBox("Đang tải mẫu chữ…")
        !profilesState.loaded -> {
            InfoBox(profilesState.error ?: "Không đọc được mẫu chữ đã lưu.")
            SmallActionButton(text = "Thử tải lại", onClick = vm::reloadProfiles)
        }
        profiles.isEmpty() -> InfoBox(
            "Bạn chưa có mẫu chữ nào.\nTạo một mẫu (VD: \"XIN NHUONG DUONG\"), " +
                "sau đó chỉ cần chạm vào mẫu để chiếu lên LED."
        )
        else -> profiles.forEach { profile ->
            ProfileCard(
                profile = profile,
                isLive = profile.id == textState.liveProfileId,
                isSending = profile.id == textState.playingProfileId,
                enabled = !busy,
                onPlay = { vm.playProfile(profile.id) },
                onEdit = { onEdit(profile) },
                onDelete = { vm.clearProfileError(); deleting = profile }
            )
        }
    }

    feedback?.let { message ->
        Text(
            text = message,
            color = Ink,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = Cream)
                .padding(10.dp)
                .testTag("homeProfileFeedback")
        )
    }

    if (canCreate) {
        HardButton(
            text = "+ Tạo mẫu chữ mới",
            onClick = onCreate,
            enabled = !busy,
            shadowOffset = HardStyle.SmallOffset,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("createTextProfileButton")
        )
    } else if (profilesState.loaded) {
        Text(
            text = "Đã dùng hết $limit/$limit mẫu chữ của gói hiện tại. " +
                "Xoá bớt mẫu cũ hoặc nâng cấp gói trên website Lumintra để thêm mẫu.",
            color = MirageMuted,
            fontSize = 12.sp
        )
    }

    deleting?.let { profile ->
        AlertDialog(
            onDismissRequest = { if (!profilesState.busy) deleting = null },
            title = { Text("Xoá mẫu chữ?", color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mẫu \"${profile.name}\" sẽ bị xoá khỏi điện thoại. Không thể hoàn tác.", color = Ink)
                    profilesState.error?.let { Text(it, color = ErrorRed, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.deleteProfile(profile.id) { deleting = null } },
                    enabled = !profilesState.busy
                ) { Text("Xoá", color = ErrorRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }, enabled = !profilesState.busy) { Text("Huỷ") }
            }
        )
    }
}

@Composable
private fun SectionHeader(count: Int?, limit: Int?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Mẫu chữ của bạn",
            color = Ink,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count != null && limit != null) {
            Box(
                Modifier
                    .flatSurface(color = Cream)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("$count/$limit", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProfileCard(
    profile: TextProfile,
    isLive: Boolean,
    isSending: Boolean,
    enabled: Boolean,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val textColor = if (profile.rainbow) Color(0xFFFFD700) else Color(profile.r, profile.g, profile.b)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isLive) Modifier.hardSurface(color = GreenLight, offset = 4.dp, borderWidth = 2.dp)
                else Modifier.flatSurface(color = Cream, borderWidth = 2.dp)
            )
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Chiếu lên LED", onClick = onPlay)
            .padding(10.dp)
            .testTag("homeProfile:${profile.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Dải xem trước giống màn LED: nền đen, chữ đúng màu của mẫu.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(LedBlack)
                .border(1.5.dp, Ink)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = profile.text,
                color = textColor,
                fontSize = if (profile.size >= 2) 18.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .alpha(if (enabled || isSending) 1f else 0.5f)
                    .background(if (isLive) GreenLight else Cream)
                    .border(1.5.dp, Ink),
                contentAlignment = Alignment.Center
            ) {
                if (isSending) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Ink, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        isSending -> "Đang gửi lên LED…"
                        isLive -> "Đang chiếu trên LED"
                        else -> buildString {
                            append(profile.modeLabel()); append(" · "); append(profile.sizeLabel())
                            if (profile.rainbow) append(" · Cầu vồng")
                        }
                    },
                    color = if (isLive || isSending) GreenDark else MirageMuted,
                    fontSize = 12.sp,
                    fontWeight = if (isLive || isSending) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            CardIconButton(enabled = enabled, onClick = onEdit, label = "Sửa ${profile.name}") {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            CardIconButton(enabled = enabled, onClick = onDelete, label = "Xoá ${profile.name}") {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun CardIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
    label: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .flatSurface(color = Cream, borderWidth = HardStyle.Border)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun SmallActionButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .hardSurface(color = Cream, offset = 2.dp, borderWidth = 1.5.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun InfoBox(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream, borderWidth = 2.dp)
            .padding(14.dp)
    ) { Text(text, color = MirageMuted, fontSize = 13.sp) }
}
