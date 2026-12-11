package com.carled.app.presentation.screens.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import com.carled.app.R
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.User
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.Cream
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

            HardMenuList(
                items = listOf(
                    HardMenuItem("Bảo mật tài khoản") { onOpenAccountSecurity() },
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
