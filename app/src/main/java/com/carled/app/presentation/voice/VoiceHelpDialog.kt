package com.carled.app.presentation.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.theme.Ink

private data class VoiceGuideItem(
    val command: String,
    val description: String
)

private val OPEN_SCREEN_GUIDE_ITEMS = listOf(
    VoiceGuideItem("\"Mở trang chủ\"", "Về màn hình chính."),
    VoiceGuideItem("\"Mở kho ảnh\"", "Mở Kho ảnh (Tự thiết kế & Kho ảnh Web)."),
    VoiceGuideItem("\"Mở mẫu chữ\" / \"Mở mẫu chữ số <số>\"", "Mở danh sách Mẫu chữ."),
    VoiceGuideItem("\"Mở chiếu ảnh\"", "Mở màn hình Chiếu ảnh lên LED."),
    VoiceGuideItem("\"Mở thiết kế\"", "Mở màn hình vẽ Pixel DIY."),
    VoiceGuideItem("\"Mở cuộn ảnh\"", "Mở danh sách Cuộn ảnh."),
    VoiceGuideItem("\"Mở đơn sắc\"", "Mở màn hình màu Đơn sắc."),
    VoiceGuideItem("\"Mở tín hiệu xe\"", "Mở cài đặt Ảnh tín hiệu xe."),
    VoiceGuideItem("\"Mở thiết bị\"", "Mở màn hình Quản lý thiết bị LED."),
    VoiceGuideItem("\"Mở đặt vẽ\" / \"Mở hồ sơ\"", "Mở mục Đặt vẽ (Commission) hoặc Hồ sơ cá nhân.")
)

private val PROJECT_LED_GUIDE_ITEMS = listOf(
    VoiceGuideItem("\"Chiếu mẫu chữ số <số> [trong <số> giây]\"", "Chiếu Mẫu chữ theo số thứ tự, có thể hẹn giờ hoặc không giới hạn (VD: \"Chiếu mẫu chữ số 1 trong 15 giây\", \"Chiếu mẫu chữ số 2\")."),
    VoiceGuideItem("\"Chiếu mẫu chữ <tên> [trong <số> giây]\"", "Tìm Mẫu chữ theo tên và chiếu lên LED (VD: \"Chiếu mẫu chữ xin đường trong 10 giây\", \"Chiếu mẫu chữ cảm ơn 1 phút\")."),
    VoiceGuideItem("\"Chiếu cuộn ảnh số <số>\" / \"Chiếu cuộn ảnh <tên>\"", "Chiếu Cuộn ảnh lặp liên tục lên LED (VD: \"Chiếu cuộn ảnh số 1\", \"Chiếu cuộn ảnh đi chơi\")."),
    VoiceGuideItem("\"Chiếu ảnh <tên ảnh>\"", "Tìm ảnh trong Kho ảnh mua hoặc Kho DIY và chiếu lên LED."),
    VoiceGuideItem("\"Mở <mẫu chữ / cuộn ảnh / ảnh> lên LED\"", "Thêm đuôi \"lên LED\" để chiếu trực tiếp.")
)

private val LED_CONTROL_GUIDE_ITEMS = listOf(
    VoiceGuideItem("\"Bật LED\" / \"Tắt LED\"", "Bật hoặc tắt nguồn bảng LED trực tiếp."),
    VoiceGuideItem("\"Độ sáng <số>%\"", "Đặt độ sáng LED (VD: \"Độ sáng 50%\", \"Độ sáng tối đa\")."),
    VoiceGuideItem("\"Tăng độ sáng\" / \"Giảm độ sáng\"", "Tăng hoặc giảm độ sáng LED thêm 20%."),
    VoiceGuideItem("\"Xóa màn hình\"", "Xóa nội dung đang chiếu trên bảng LED.")
)

@Composable
fun VoiceHelpDialog(
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WindowFrame(
            title = "Hướng dẫn giọng nói",
            onClose = onDismiss,
            compact = true,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp)
                .heightIn(max = 580.dp),
            footer = {
                HardButton(
                    text = "Đã hiểu",
                    onClick = onDismiss,
                    filled = true,
                    shadowOffset = HardStyle.SmallOffset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(6.dp))
                    .border(1.5.dp, MirageInk, RoundedCornerShape(6.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Cách thao tác",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = Ink
                )
                Text(
                    text = "• Nhấn giữ nút Micro để nói, thả tay ra để thực hiện lệnh.",
                    fontSize = 12.sp,
                    color = Ink
                )
                Text(
                    text = "• Trượt ngón tay ra khỏi vòng Micro rồi thả để hủy.",
                    fontSize = 12.sp,
                    color = Ink
                )
                Text(
                    text = "• Bắt đầu bằng từ khóa hợp lệ (Mở, Chiếu, Bật, Tắt, Độ sáng...).",
                    fontSize = 12.sp,
                    color = MirageMuted
                )
            }

            GuideSection(
                badge = "MỞ",
                title = "Mở màn hình",
                items = OPEN_SCREEN_GUIDE_ITEMS
            )

            HorizontalDivider(color = MirageInk.copy(alpha = 0.2f))

            GuideSection(
                badge = "CHIẾU",
                title = "Chiếu trực tiếp lên bảng LED",
                items = PROJECT_LED_GUIDE_ITEMS
            )

            HorizontalDivider(color = MirageInk.copy(alpha = 0.2f))

            GuideSection(
                badge = "LED",
                title = "Điều khiển LED trực tiếp",
                items = LED_CONTROL_GUIDE_ITEMS
            )
        }
    }
}

@Composable
private fun GuideSection(
    badge: String,
    title: String,
    items: List<VoiceGuideItem>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = badge,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = MirageInk,
                modifier = Modifier
                    .background(MirageSage, RoundedCornerShape(4.dp))
                    .border(1.dp, MirageInk, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        }

        items.forEach { item ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(6.dp))
                    .border(1.dp, MirageInk.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.command,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Ink
                )
                Text(
                    text = item.description,
                    fontSize = 11.sp,
                    color = MirageMuted
                )
            }
        }
    }
}
