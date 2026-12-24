package com.carled.app.presentation.screens.main

import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.LedMode
import com.carled.app.domain.model.RgbColor
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.*
import com.carled.app.presentation.guide.GuidePassthroughId
import com.carled.app.presentation.guide.GuideScreenContext
import com.carled.app.presentation.guide.GuideTargetId
import com.carled.app.presentation.guide.LocalUserGuideController
import com.carled.app.presentation.guide.guidePassthrough
import com.carled.app.presentation.guide.guideTarget
import com.carled.app.presentation.screens.canvas.ColorEditor
import com.carled.app.presentation.screens.canvas.ColorSwatch
import com.carled.app.presentation.screens.control.ControlViewModel
import com.carled.app.presentation.theme.*

@Composable
fun MirageEffectScreen(
    vm: ControlViewModel,
    back: () -> Unit,
    scanner: () -> Unit
) {
    val connectionState by vm.connectionState.collectAsState()
    val ledState by vm.ledState.collectAsState()
    val feedbackMessage by vm.feedbackMessage.collectAsState()

    val connected = connectionState is ConnectionState.Connected
    val effectModes = listOf(
        LedMode.STATIC_COLOR,
        LedMode.BREATHING,
        LedMode.RAINBOW_WAVE,
        LedMode.CHASE_FLOW
    )
    val colorSupportedModes = listOf(
        LedMode.STATIC_COLOR,
        LedMode.BREATHING,
        LedMode.CHASE_FLOW
    )

    var desiredEffectMode by remember { mutableStateOf<LedMode?>(null) }
    var picker by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var draftColor by remember { mutableIntStateOf(0xff89c89b.toInt()) }

    val guideController = LocalUserGuideController.current
    LaunchedEffect(guideController, picker, connected) {
        guideController?.setActivityScreenContext(
            when {
                picker -> GuideScreenContext.NONE
                !connected -> GuideScreenContext.EFFECT_NEED_CONNECT
                else -> GuideScreenContext.EFFECT_SCREEN
            }
        )
    }

    LaunchedEffect(ledState.currentMode) {
        if (ledState.currentMode in colorSupportedModes && ledState.currentMode != LedMode.STATIC_COLOR) {
            desiredEffectMode = ledState.currentMode
        } else if (ledState.currentMode == LedMode.RAINBOW_WAVE) {
            desiredEffectMode = null
        }
    }

    fun selectMode(mode: LedMode) {
        if (!connected) return
        desiredEffectMode = if (mode in colorSupportedModes && mode != LedMode.STATIC_COLOR) mode else null
        vm.setMode(mode)
    }

    fun applyColor(argb: Int) {
        if (!connected) return
        val targetEffect = desiredEffectMode?.takeIf {
            it in colorSupportedModes && it != LedMode.STATIC_COLOR
        }
        vm.setColor(
            RgbColor(
                red = (argb ushr 16) and 0xff,
                green = (argb ushr 8) and 0xff,
                blue = argb and 0xff
            )
        )
        if (targetEffect != null && ledState.currentMode != targetEffect) {
            vm.setMode(targetEffect)
        }
    }

    val activeMode = desiredEffectMode?.takeIf {
        it in colorSupportedModes &&
                it != LedMode.STATIC_COLOR &&
                ledState.currentMode in colorSupportedModes
    } ?: ledState.currentMode

    Box(
        Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(
            title = "Màu đơn sắc & hiệu ứng",
            onClose = back,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (connected) "Kết nối LED hoạt động" else "Kết nối LED để áp dụng màu và hiệu ứng",
                        color = if (connected) Ink else MirageMuted,
                        fontWeight = if (connected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier
                            .flatSurface(color = if (connected) GreenLight else Cream)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (connected) "Đã kết nối" else "Chưa kết nối",
                            color = Ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }

                if (!connected) {
                    HardButton(
                        text = "Kết nối LED",
                        onClick = scanner,
                        shadowOffset = HardStyle.CardOffset,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .guideTarget(GuideTargetId.EFFECT_CONNECT_LED)
                    )
                }

                DeviceSection(title = "Chế độ hiển thị") {
                    Column(
                        modifier = Modifier.guideTarget(GuideTargetId.EFFECT_MODES),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        effectModes.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { mode ->
                                    val selected = activeMode == mode
                                    val label = when (mode) {
                                        LedMode.STATIC_COLOR -> "Màu đơn sắc"
                                        LedMode.BREATHING -> "Nhịp thở"
                                        LedMode.RAINBOW_WAVE -> "Cầu vồng"
                                        LedMode.CHASE_FLOW -> "Đuổi màu"
                                        LedMode.CUSTOM_PRESET -> "Character"
                                        else -> "Chạy chữ"
                                    }
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .then(
                                                if (selected) {
                                                    Modifier.hardSurface(
                                                        color = GreenLight,
                                                        offset = 3.dp,
                                                        borderWidth = 2.dp
                                                    )
                                                } else {
                                                    Modifier.flatSurface(color = Cream)
                                                }
                                            )
                                            .clickable(enabled = connected) { selectMode(mode) }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (connected) Ink else MirageMuted,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                if (row.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (activeMode in colorSupportedModes) {
                    DeviceSection(title = "Màu LED") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .flatSurface(color = Cream)
                                .guidePassthrough(GuidePassthroughId.FREE_INTERACTION_ZONE)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val current = Color.rgb(
                                ledState.currentColor.red,
                                ledState.currentColor.green,
                                ledState.currentColor.blue
                            )
                            LedColorWheel(
                                color = current,
                                onColor = { c -> applyColor(c) },
                                enabled = connected
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ColorSwatch(current) {}
                                Box(
                                    Modifier
                                        .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "#%06X".format(current and 0xffffff),
                                        color = Ink,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    0xff89c89b.toInt(),
                                    0xff66bbff.toInt(),
                                    0xffffd966.toInt(),
                                    0xffff6688.toInt()
                                ).forEach { c ->
                                    ColorSwatch(c) { applyColor(c) }
                                }
                            }
                            HardButton(
                                text = "Nhập RGB / HSV",
                                enabled = connected,
                                filled = false,
                                shadowOffset = HardStyle.CardOffset,
                                onClick = {
                                    draftColor = current
                                    tab = 1
                                    picker = true
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            )
                        }
                    }
                }

                if (activeMode in effectModes && activeMode != LedMode.STATIC_COLOR) {
                    DeviceSection(title = "Tốc độ hiệu ứng") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .flatSurface(color = Cream)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Tốc độ", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Box(
                                    Modifier
                                        .hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("${ledState.speed}", color = Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            Slider(
                                value = ledState.speed.toFloat(),
                                onValueChange = { vm.setSpeed(it.toInt()) },
                                valueRange = 1f..100f,
                                enabled = connected,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (activeMode !in effectModes) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .flatSurface(color = Cream)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Chọn màu đơn sắc hoặc một hiệu ứng ở trên để áp dụng lên LED.",
                            color = MirageMuted,
                            fontSize = 13.sp
                        )
                    }
                }

                feedbackMessage?.let { msg ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .flatSurface(color = Cream)
                            .padding(10.dp)
                    ) {
                        Text(text = msg, color = MirageMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (picker) {
        AlertDialog(
            onDismissRequest = { picker = false },
            title = { Text("Chọn màu LED") },
            text = {
                Column {
                    Row {
                        listOf("Bánh xe", "RGB", "HSV").forEachIndexed { i, title ->
                            TextButton(onClick = { tab = i }) { Text(title) }
                        }
                    }
                    ColorEditor(
                        value = draftColor,
                        onChange = { draftColor = it },
                        tab = tab
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    applyColor(draftColor)
                    picker = false
                }) { Text("Áp dụng") }
            },
            dismissButton = {
                TextButton(onClick = { picker = false }) { Text("Hủy") }
            }
        )
    }
}