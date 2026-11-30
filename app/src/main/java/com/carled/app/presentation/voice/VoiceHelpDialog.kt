package com.carled.app.presentation.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageCard
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Ink

private data class VoiceGuideItem(
    val command: String,
    val description: String
)

private val OPEN_SCREEN_GUIDE_ITEMS = listOf(
    VoiceGuideItem("\"Mở trang chủ\"", "Về màn hình chính của ứng dụng."),
    VoiceGuideItem("\"Mở kho ảnh\" / \"Vào thư viện\"", "Mở danh sách hình ảnh đã mua."),
    VoiceGuideItem("\"Mở hình <tên ảnh>\"", "Mở chi tiết ảnh tương ứng trong Kho ảnh."),
    VoiceGuideItem("\"Mở profile\" / \"Mở profile chữ\"", "Mở màn hình quản lý Profile chữ."),
    VoiceGuideItem("\"Mở profile số <số>\"", "Mở màn hình Profile chữ và chọn sẵn profile theo số."),
    VoiceGuideItem("\"Mở thiết bị\"", "Mở màn hình kết nối & điều khiển bảng LED."),
    VoiceGuideItem("\"Mở tải ảnh\"", "Mở màn hình tải ảnh cá nhân lên LED."),
    VoiceGuideItem("\"Mở studio\"", "Mở Studio vẽ Pixel.")
)

private val PROJECT_LED_GUIDE_ITEMS = listOf(
    VoiceGuideItem("\"Chiếu profile số <số>\"", "Chiếu Profile chữ theo số thứ tự lên LED (VD: \"Chiếu profile số 3\", \"Đổi profile chữ số ba\")."),
    VoiceGuideItem("\"Chiếu profile <tên>\"", "Tìm Profile chữ theo tên và chiếu lên LED (VD: \"Chiếu profile xin đường\")."),
    VoiceGuideItem("\"Chiếu ảnh <tên ảnh>\"", "Tìm ảnh đã mua trong Kho ảnh và chiếu trực tiếp lên LED (VD: \"Chiếu ảnh Capybara lên LED\")."),
    VoiceGuideItem("\"Chiếu hình <tên ảnh>\"", "Tương tự \"Chiếu ảnh\", hỗ trợ nhận diện gần đúng tên tiếng Việt."),
    VoiceGuideItem("\"Mở <profile / ảnh> lên LED\"", "Thêm đuôi \"lên LED\" để chiếu trực tiếp thay vì chỉ mở màn hình.")
)

private val LED_CONTROL_GUIDE_ITEMS = listOf(
    VoiceGuideItem("\"Bật LED\" / \"Tắt LED\"", "Bật hoặc tắt nguồn bảng LED trực tiếp."),
    VoiceGuideItem("\"Độ sáng <số>%\"", "Đặt độ sáng LED theo phần trăm (VD: \"Độ sáng 50%\", \"Độ sáng tối đa\", \"Độ sáng tối thiểu\")."),
    VoiceGuideItem("\"Tăng độ sáng\" / \"Giảm độ sáng\"", "Tăng hoặc giảm độ sáng LED thêm 20%."),
    VoiceGuideItem("\"Xóa màn hình\"", "Xóa sạch nội dung đang hiển thị trên bảng LED.")
)

@Composable
fun VoiceHelpDialog(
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
                .padding(horizontal = 18.dp, vertical = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hướng dẫn lệnh giọng nói",
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = Ink
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Ink)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .border(1.5.dp, MirageInk, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Cách thao tác",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Ink
                        )
                        Text(
                            text = "• Nhấn giữ nút Micro để nói, thả tay ra để thực hiện lệnh.",
                            fontSize = 12.sp,
                            color = Ink
                        )
                        Text(
                            text = "• Muốn hủy khi đang nói: trượt ngón tay ra khỏi vòng Micro rồi thả ra.",
                            fontSize = 12.sp,
                            color = Ink
                        )
                        Text(
                            text = "• Câu nói phải bắt đầu bằng từ khóa hợp lệ. Nếu sai cú pháp, app báo \"Lệnh không hợp lệ\" (rung 2 nhịp).",
                            fontSize = 12.sp,
                            color = MirageMuted
                        )
                    }
                }

                GuideSection(
                    badge = "MỞ",
                    title = "Mở màn hình (không chiếu lên LED)",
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
                    title = "Điều khiển bảng LED trực tiếp",
                    items = LED_CONTROL_GUIDE_ITEMS
                )
            }

            Spacer(Modifier.height(4.dp))

            MirageButton(
                text = "Đã hiểu",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    fontSize = 13.sp,
                    color = Ink
                )
                Text(
                    text = item.description,
                    fontSize = 12.sp,
                    color = MirageMuted
                )
            }
        }
    }
}
