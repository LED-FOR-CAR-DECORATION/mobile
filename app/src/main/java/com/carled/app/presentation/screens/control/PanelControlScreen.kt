package com.carled.app.presentation.screens.control

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.*

@Composable
fun PanelControlScreen(vm: ControlViewModel, panelId: String?, back: () -> Unit, scanner: () -> Unit) {
    val connectionState by vm.connectionState.collectAsState()
    val ledState by vm.ledState.collectAsState()
    val feedbackMessage by vm.feedbackMessage.collectAsState()
    val connected = connectionState is ConnectionState.Connected
    val led = ledState

    Scaffold(topBar = { MirageBar("Điều khiển LED", back) }, containerColor = MirageBackground) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = (connectionState as? ConnectionState.Connected)?.deviceName ?: "Thiết bị LED",
                    color = Ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (connected) "● Đã kết nối Bluetooth" else "Chưa kết nối LED",
                    color = if (connected) GreenDark else MirageMuted,
                    fontSize = 13.sp,
                    fontWeight = if (connected) FontWeight.Bold else FontWeight.Normal
                )
            }

            if (!connected) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .hardSurface(
                            color = GreenLight,
                            offset = HardStyle.CardOffset,
                            borderWidth = HardStyle.Border,
                            shadowColor = GreenDark
                        )
                        .clickable(onClick = scanner),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Kết nối LED",
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Nguồn LED", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (led.isPowerOn) "Đang bật" else "Đang tắt", color = MirageMuted, fontSize = 13.sp)
                    }
                    Switch(
                        checked = led.isPowerOn,
                        onCheckedChange = { vm.togglePower() },
                        enabled = connected,
                        modifier = Modifier.testTag("ledPower")
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Độ sáng đèn · ${(led.brightness * 100f / 255).roundToInt()}%",
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Slider(
                    value = led.brightness * 100f / 255,
                    onValueChange = { vm.setBrightness((it * 255 / 100).roundToInt()) },
                    valueRange = 0f..100f,
                    enabled = connected,
                    modifier = Modifier.testTag("ledBrightness")
                )
            }

            feedbackMessage?.let {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                        .padding(12.dp)
                ) {
                    Text(it, color = MirageMuted, fontSize = 13.sp)
                }
            }
        }
    }
}