package com.carled.app.presentation.screens.main

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.TextProfile
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.screens.marquee.QuickProjection
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val WheelItemHeight = 44.dp
private const val WheelVisibleItems = 5

/**
 * Bảng chọn thời gian chiếu khi chạm vào một mẫu chữ ở màn hình chính.
 * - "Hẹn giờ": lăn bánh xe chọn 1–60 giây (mặc định 10 giây).
 * - "Vĩnh viễn": chữ ở lại trên LED cho tới khi bấm Dừng hoặc chọn hiệu ứng khác.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickProjectSheet(
    profile: TextProfile,
    initialSeconds: Int,
    initialForever: Boolean,
    connected: Boolean,
    onDismiss: () -> Unit,
    onProject: (seconds: Int?) -> Unit
) {
    var forever by remember { mutableStateOf(initialForever) }
    var seconds by remember { mutableIntStateOf(QuickProjection.clampSeconds(initialSeconds)) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Cream) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .testTag("quickProjectSheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Chiếu \"${profile.name}\"", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                profile.text,
                color = Color(profile.r, profile.g, profile.b),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0E0C))
                    .border(1.5.dp, Ink)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )

            Text("Chiếu trong bao lâu?", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DurationChoice(
                    title = "Hẹn giờ",
                    subtitle = "Tự tắt sau ${seconds} giây",
                    selected = !forever,
                    onClick = { forever = false },
                    modifier = Modifier.weight(1f).testTag("quickTimed")
                )
                DurationChoice(
                    title = "Không giới hạn",
                    subtitle = "Đến khi bấm Dừng",
                    selected = forever,
                    onClick = { forever = true },
                    modifier = Modifier.weight(1f).testTag("quickForever")
                )
            }

            if (!forever) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepButton("−", enabled = seconds > QuickProjection.MIN_SECONDS) { seconds -= 1 }
                    Spacer(Modifier.width(12.dp))
                    SecondsWheel(
                        value = seconds,
                        onValueChange = { seconds = it },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    StepButton("+", enabled = seconds < QuickProjection.MAX_SECONDS) { seconds += 1 }
                }
                Text(
                    "Lăn lên/xuống để chọn từ ${QuickProjection.MIN_SECONDS} đến ${QuickProjection.MAX_SECONDS} giây. " +
                        "Hết giờ, LED trở lại hiệu ứng đang chạy trước đó.",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
            } else {
                Text(
                    "Chữ ở lại trên LED đến khi bạn bấm Dừng hoặc chọn hiệu ứng khác.",
                    color = MirageMuted,
                    fontSize = 12.sp
                )
            }

            if (!connected) {
                Text("Chưa kết nối LED. Nhấn Chiếu để chọn thiết bị LED kết nối.", color = Ink, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().flatSurface(color = Color(0xFFFFF1C2)).padding(10.dp))
            }

            HardButton(
                text = if (forever) "Chiếu không giới hạn" else "Chiếu ${seconds} giây",
                onClick = { onProject(if (forever) null else seconds) },
                enabled = true,
                shadowOffset = 3.dp,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("quickProjectButton")
            )
        }
    }
}

/** Bánh xe chọn số giây: lăn lên/xuống, tự dừng đúng vào một số. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SecondsWheel(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val values = remember { QuickProjection.SECONDS_RANGE.toList() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = values.indexOf(value).coerceAtLeast(0))
    val fling = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val itemPx = with(LocalDensity.current) { WheelItemHeight.toPx() }

    // Mục nằm giữa khung = mục đầu tiên thấy được (nhờ đệm 2 mục trên/dưới).
    val centered by remember {
        derivedStateOf {
            val index = listState.firstVisibleItemIndex +
                if (listState.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0
            index.coerceIn(0, values.lastIndex)
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { centered }.distinctUntilChanged().collect { onValueChange(values[it]) }
    }
    // Đồng bộ khi bấm −/+ (giá trị đổi từ bên ngoài).
    LaunchedEffect(value) {
        val target = values.indexOf(value)
        if (target >= 0 && target != centered && !listState.isScrollInProgress) {
            listState.animateScrollToItem(target)
        }
    }

    Box(
        modifier = modifier
            .height(WheelItemHeight * WheelVisibleItems)
            .flatSurface(color = Color.White)
            .semantics { contentDescription = "Thời gian chiếu: $value giây" }
            .testTag("quickSecondsWheel"),
        contentAlignment = Alignment.Center
    ) {
        // Dải đánh dấu mục đang chọn.
        Box(
            Modifier
                .fillMaxWidth()
                .height(WheelItemHeight)
                .background(GreenLight)
                .border(1.5.dp, Ink)
        )
        LazyColumn(
            state = listState,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = WheelItemHeight * (WheelVisibleItems / 2)),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(values.size) { index ->
                val isCenter = index == centered
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WheelItemHeight)
                        .clickable { scope.launch { listState.animateScrollToItem(index) } },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${values[index]} giây",
                        color = if (isCenter) Ink else MirageMuted,
                        fontSize = if (isCenter) 20.sp else 15.sp,
                        fontWeight = if (isCenter) FontWeight.ExtraBold else FontWeight.Normal,
                        modifier = Modifier.alpha(if (isCenter) 1f else 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DurationChoice(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .then(
                if (selected) Modifier.hardSurface(color = GreenLight, offset = 3.dp, borderWidth = 2.dp)
                else Modifier.flatSurface(color = Cream, borderWidth = 1.5.dp)
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(12.dp)
    ) {
        Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = if (selected) Ink else MirageMuted, fontSize = 12.sp)
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .hardSurface(color = Cream, offset = 2.dp, borderWidth = 1.5.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Dòng trạng thái dưới danh sách mẫu chữ: đếm ngược + nút Dừng, hoặc thông báo kết quả. */
@Composable
internal fun QuickProjectionStatus(
    profileName: String?,
    remainingSeconds: Int?,
    feedback: String?,
    busy: Boolean,
    onStop: () -> Unit
) {
    if (profileName != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = GreenLight)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("quickProjectionStatus"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (remainingSeconds != null) "● Đang chiếu \"$profileName\" · còn ${remainingSeconds}s"
                else "● Đang chiếu \"$profileName\" · vĩnh viễn",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .alpha(if (busy) 0.45f else 1f)
                    .hardSurface(color = Cream, offset = 2.dp, borderWidth = 1.5.dp)
                    .clickable(enabled = !busy, role = Role.Button, onClick = onStop)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Dừng", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    } else if (feedback != null) {
        Text(
            feedback,
            color = Ink,
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().flatSurface(color = Cream).padding(10.dp)
        )
    }
}
