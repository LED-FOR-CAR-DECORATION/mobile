package com.carled.app.presentation.screens.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.R
import com.carled.app.core.common.Resource
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.remote.dto.CustomerActiveSubscriptionResponse
import com.carled.app.domain.model.User
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

@Composable
fun MirageProfileScreen(
    user: User?,
    back: () -> Unit,
    onOpenLibraryTab: () -> Unit,
    onOpenAccountSecurity: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onLogout: () -> Unit
) {
    var confirmLogout by remember { mutableStateOf(false) }
    var subscriptionsState by remember(user?.id) {
        mutableStateOf<Resource<List<CustomerActiveSubscriptionResponse>>>(Resource.Loading)
    }

    LaunchedEffect(user?.id) {
        if (user == null) {
            subscriptionsState = Resource.Success(emptyList())
        } else {
            subscriptionsState = Resource.Loading
            subscriptionsState = ServiceLocator.subscriptionRepository.getActiveSubscriptions()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(
            title = "Hồ sơ của tôi",
            onClose = back,
            modifier = Modifier.fillMaxSize()
        ) {
            DeviceSection(title = "Thông tin tài khoản cá nhân") {
                AccountInfoRow(user)
            }

            DeviceSection(title = "Gói đăng ký đã mua") {
                SubscriptionStatusCard(subscriptionsState)
            }

            HardMenuList(
                items = listOf(
                    HardMenuItem("Đổi mật khẩu") { onOpenAccountSecurity() },
                    HardMenuItem("Chỉnh sửa thông tin cá nhân") { onOpenEditProfile() },
                    HardMenuItem("Đăng xuất") { confirmLogout = true }
                )
            )
        }

        if (confirmLogout) AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Đăng xuất?") },
            text = { Text("Bản vẽ đã lưu vẫn ở trên điện thoại này.") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Đăng xuất") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun SubscriptionStatusCard(
    state: Resource<List<CustomerActiveSubscriptionResponse>>
) {
    when (state) {
        is Resource.Loading -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = Cream, borderWidth = 3.dp)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Ink, strokeWidth = 2.dp)
            Text("Đang tải thông tin gói đăng ký…", color = MirageMuted, fontSize = 13.sp)
        }

        is Resource.Error -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = Cream, borderWidth = 3.dp)
                .padding(14.dp)
        ) {
            Text(
                text = "Gói Cơ bản (Miễn phí)",
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        is Resource.Success -> {
            if (state.data.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = 3.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Gói Cơ bản (Miễn phí)",
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Chưa có gói nâng cấp đang hoạt động.",
                        color = MirageMuted,
                        fontSize = 12.sp
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.data.forEach { sub ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .flatSurface(color = Cream, borderWidth = 3.dp)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = sub.planName.ifBlank { sub.planCode },
                                    color = Ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .flatSurface(color = GreenLight, borderWidth = 1.5.dp)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (sub.isLifetime) "Trọn đời" else "Đang hoạt động",
                                        color = GreenDark,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            if (!sub.isLifetime && !sub.expiresAt.isNullOrBlank()) {
                                Text(
                                    text = "Hết hạn: ${sub.expiresAt.take(10)}",
                                    color = MirageMuted,
                                    fontSize = 12.sp
                                )
                            }
                            val perks = buildList {
                                add("${sub.maxMobileProfiles} mẫu chữ")
                                add("${sub.maxDiyDesigns} bản vẽ DIY")
                                if (sub.allAccessCharacters) add("Mở khóa kho ảnh")
                            }
                            Text(
                                text = "Quyền lợi: ${perks.joinToString(" · ")}",
                                color = Ink,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountInfoRow(user: User?) {
    Row(
        Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream, borderWidth = 3.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(72.dp)
                .flatSurface(color = GreenLight, borderWidth = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_user),
                contentDescription = null,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                user?.fullName?.ifBlank { "Nickname" } ?: "Nickname",
                color = Ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(user?.email?.ifBlank { "Email" } ?: "Email", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
