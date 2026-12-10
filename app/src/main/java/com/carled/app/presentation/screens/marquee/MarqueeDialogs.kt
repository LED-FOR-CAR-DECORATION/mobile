package com.carled.app.presentation.screens.marquee

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carled.app.R
import com.carled.app.domain.model.RgbColor
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.components.*
import com.carled.app.presentation.screens.canvas.ColorEditor
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlin.math.ceil

internal data class CanvasSizeOption(val width: Int, val height: Int, val label: String)

@Composable
internal fun MarqueeColorWheelDialog(
    r: Int,
    g: Int,
    b: Int,
    rainbow: Boolean,
    onToggleRainbow: () -> Unit,
    onSelectColor: (Int, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var draftColor by remember { mutableIntStateOf(AndroidColor.rgb(r, g, b)) }
    var editorTab by remember { mutableIntStateOf(0) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        WindowFrame(
            title = "Màu sắc & bảng màu",
            onClose = onDismiss,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Cream)
                    .heightIn(max = 700.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ColorPresetRow(
                    selectedColor = RgbColor(
                        red = AndroidColor.red(draftColor),
                        green = AndroidColor.green(draftColor),
                        blue = AndroidColor.blue(draftColor)
                    ),
                    onColorSelected = { rgb -> draftColor = AndroidColor.rgb(rgb.red, rgb.green, rgb.blue) }
                )
                HardTabRow(
                    tabs = listOf("Wheel", "RGB", "HSV"),
                    selectedIndex = editorTab,
                    onSelectTab = { editorTab = it }
                )
                ColorEditor(value = draftColor, onChange = { draftColor = it }, tab = editorTab)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hiệu ứng cầu vồng", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Switch(checked = rainbow, onCheckedChange = { onToggleRainbow() })
                }
                HardButton(
                    text = "Áp dụng màu",
                    onClick = {
                        onSelectColor(
                            AndroidColor.red(draftColor),
                            AndroidColor.green(draftColor),
                            AndroidColor.blue(draftColor)
                        )
                        onDismiss()
                    },
                    shadowOffset = 3.dp,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }
        }
    }
}
