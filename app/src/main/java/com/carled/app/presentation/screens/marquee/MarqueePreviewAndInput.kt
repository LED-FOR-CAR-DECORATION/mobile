package com.carled.app.presentation.screens.marquee

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.MarqueeLayout
import com.carled.app.domain.model.TextProfilePlan
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.upload.PixelDocument
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
internal fun MarqueePreviewSection(
    previewDoc: PixelDocument,
    previewAspect: Float,
    layout: MarqueeLayout,
    staticMode: Boolean,
    scrollMode: String,
    size: Int,
    connected: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF050706))
            .border(1.5.dp, Color(0xFF3A4134))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CrispMatrixCanvas(
            document = previewDoc,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(previewAspect)
                .testTag("marqueeLivePreview")
        )
        Text(
            text = if (staticMode) {
                if (!layout.fits) "Không đủ chỗ trên màn LED. Rút ngắn nội dung hoặc chọn kiểu Chữ chạy."
                else "Vừa màn hình · ${layout.glyphLabel} · ${layout.lines.size} dòng · căn giữa${if (scrollMode == "blink") " · nhấp nháy" else ""}"
            } else "Xem trước · ${if (size == 2) "chữ lớn 10×14" else "chữ nhỏ 5×7"} · chữ chạy liên tục trên LED.",
            color = if (staticMode && !layout.fits) ErrorRed else Cream.copy(alpha = 0.75f),
            fontSize = 12.sp
        )
        if (!connected) {
            Text(
                text = "Chưa kết nối LED — bạn vẫn có thể lưu mẫu và chiếu sau.",
                color = Cream.copy(alpha = 0.65f),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun CrispMatrixCanvas(
    document: PixelDocument,
    modifier: Modifier = Modifier
) {
    val pixels = remember(document) { document.composite() }
    val bitmap = remember(document.width, document.height) {
        Bitmap.createBitmap(document.width, document.height, Bitmap.Config.ARGB_8888)
    }
    remember(pixels, document.width, document.height) {
        val argb = IntArray(pixels.size) { idx ->
            val p = pixels[idx]
            if (p == 0 || (p ushr 24) == 0) 0xFF0A0E0C.toInt() else p
        }
        bitmap.setPixels(argb, 0, document.width, 0, 0, document.width, document.height)
        true
    }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    Canvas(modifier = modifier) {
        val aspect = document.width.toFloat() / max(1, document.height).toFloat()
        val drawW: Float
        val drawH: Float
        if (size.width / max(1f, size.height) > aspect) {
            drawH = size.height
            drawW = drawH * aspect
        } else {
            drawW = size.width
            drawH = drawW / aspect
        }
        val left = ((size.width - drawW) / 2f).roundToInt()
        val top = ((size.height - drawH) / 2f).roundToInt()

        drawImage(
            image = imageBitmap,
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
            filterQuality = FilterQuality.None
        )
    }
}