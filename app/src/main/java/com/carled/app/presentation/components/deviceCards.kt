package com.carled.app.presentation.components

import com.carled.app.core.common.TechnicalText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.device.FirmwareRelease
import com.carled.app.domain.model.device.FirmwareTag
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.Ink
private val ThickBorder = 2.dp
private val SectionTitleSize = 17.sp

@Composable
fun DeviceSection(
    title: String,
    onAdd: (() -> Unit)? = null,
    onNavigate: (() -> Unit)? = null,
    showRedDot: Boolean = false,
    badgeLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val showHeader = title.isNotBlank() || onAdd != null || onNavigate != null || showRedDot || !badgeLabel.isNullOrBlank()

    Column(
        Modifier
            .fillMaxWidth()
            .sectionSurface(color = Green, borderWidth = ThickBorder)
    ) {
        if (showHeader) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (title.isNotBlank()) {
                        Text(
                            title,
                            color = Ink,
                            fontSize = SectionTitleSize,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    if (showRedDot) {
                        Spacer(Modifier.width(7.dp))
                        Box(
                            Modifier
                                .size(10.dp)
                                .background(ErrorRed, CircleShape)
                                .border(1.5.dp, Ink, CircleShape)
                        )
                    }
                    if (!badgeLabel.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .background(ErrorRed)
                                .border(1.dp, Ink)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                color = Cream,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    if (onNavigate != null) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .flatSurface(color = Cream, borderWidth = 1.5.dp)
                                .clickable(onClick = onNavigate)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (onAdd != null) {
                    Box(
                        Modifier
                            .flatSurface(color = Cream, borderWidth = 1.5.dp)
                            .clickable(onClick = onAdd)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) { PlusGlyph(color = Ink) }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(
                start = 12.dp,
                end = 12.dp,
                top = if (showHeader) 0.dp else 12.dp,
                bottom = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
fun EmptyRow(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream, borderWidth = ThickBorder)
            .padding(16.dp)
    ) { Text(text, color = MirageMuted) }
}

@Composable
fun ConnectedPanelCard(
    name: String,
    address: String,
    powerOn: Boolean,
    mode: String,
    onOpenControl: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream, borderWidth = ThickBorder)
            .clickable(onClick = onOpenControl)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                name,
                color = Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text("Trạng thái: Đã kết nối Bluetooth", color = MirageMuted, fontSize = 13.sp)
            Text(
                "Nguồn: ${if (powerOn) "Bật" else "Tắt"}",
                color = MirageMuted,
                fontSize = 13.sp
            )
            Text("Chế độ: $mode", color = MirageMuted, fontSize = 13.sp)
            if (TechnicalText.enabled) {
                Text("Địa chỉ phần cứng: $address", color = MirageMuted, fontSize = 13.sp)
                Text("Firmware version: Chưa báo cáo", color = MirageMuted, fontSize = 13.sp)
            }
            Text("Nhấn để điều khiển", color = GreenDark, fontSize = 11.sp)
        }
    }
}

@Composable
fun FirmwareReleaseCard(release: FirmwareRelease) {
    val dimmed = release.tag == FirmwareTag.LEGACY_OUTDATED
    Row(
        Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream, borderWidth = ThickBorder)
            .alpha(if (dimmed) 0.55f else 1f)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                release.label,
                color = Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Compatible for: ${release.compatibility}",
                color = MirageMuted,
                fontSize = 13.sp
            )
            Text("Release date: ${release.releaseDate}", color = MirageMuted, fontSize = 13.sp)
            if (release.tag == FirmwareTag.LEGACY_OUTDATED) {
                Text("Out-dated", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
        }
        ChevronGlyph()
    }
}

@Composable
fun GuideRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .flatSurface(color = Cream, borderWidth = ThickBorder)
            .clickable(onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.HelpOutline,
            contentDescription = null,
            tint = GreenDark,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = GreenDark, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    }
}