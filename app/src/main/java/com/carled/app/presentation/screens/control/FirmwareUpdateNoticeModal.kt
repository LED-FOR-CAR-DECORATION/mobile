package com.carled.app.presentation.screens.control

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

@Composable
fun FirmwareUpdateNoticeModal(
    notice: FirmwareUpdateNotice,
    totalUpdates: Int,
    onUpdateNow: () -> Unit,
    onDismissLater: () -> Unit
) {
    val heading = if (notice.isRollback) {
        "Cần cập nhật bản ổn định v${notice.targetVersion} cho thiết bị ${notice.deviceName}"
    } else {
        "Có firmware mới v${notice.targetVersion} cho thiết bị ${notice.deviceName}"
    }

    Dialog(
        onDismissRequest = onDismissLater,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = "Cập nhật Firmware",
            onClose = onDismissLater,
            compact = true,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp),
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HardButton(
                        text = "Để sau",
                        onClick = onDismissLater,
                        filled = false,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    )
                    HardButton(
                        text = "Cập nhật ngay",
                        onClick = onUpdateNow,
                        filled = true,
                        shadowOffset = HardStyle.SmallOffset,
                        modifier = Modifier
                            .weight(1.35f)
                            .height(44.dp)
                    )
                }
            }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .flatSurface(color = GreenLight, borderWidth = 1.5.dp)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(Color.White, CircleShape)
                        .border(1.5.dp, Ink, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = if (notice.isRollback) ErrorRed else Ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = heading,
                        color = Ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 19.sp
                    )
                    notice.currentVersion?.takeIf { it.isNotBlank() }?.let { current ->
                        Text(
                            text = "Hiện tại: v$current → v${notice.targetVersion}",
                            color = MirageMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            notice.changelog?.takeIf { it.isNotBlank() }?.let { notes ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = 1.5.dp)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Nội dung bản cập nhật",
                        color = Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = notes,
                        color = Ink,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            if (totalUpdates > 1) {
                Text(
                    text = "Ngoài ra còn ${totalUpdates - 1} thiết bị khác đang có firmware mới.",
                    color = MirageMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
