package com.carled.app.presentation.guide

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.Ink

private val SpotlightBracketColor = Color(0xFFD6FF47)
private val GuideCardDarkBg = Color(0xFF151916)
private val GuideCardBorder = Color(0xFF89C89B)

/**
 * Container bọc màn hình (Activity hoặc Dialog) hỗ trợ chế độ Hướng dẫn tương tác thật:
 * - Chạm vào BẤT KỲ nút nào đang được khoét sáng (hoặc nút X đóng / thẻ hướng dẫn) sẽ truyền thẳng
 *   sự kiện chạm xuống nút thật bên dưới — người dùng tự do chọn nút nào họ muốn, không bị ép luồng.
 * - Chạm vào vùng tối ngoài phạm vi khoét sáng sẽ bị chặn ở PointerEventPass.Initial để tránh bấm nhầm.
 * - Lớp vẽ Canvas hoàn toàn không chặn pointer input.
 */
@Composable
fun UserGuideHostContainer(
    controller: UserGuideController?,
    host: GuideOverlayHost,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val activeSpec = controller?.activeSpecFor(host)
    val density = LocalDensity.current
    val paddingPx = with(density) { 6.dp.toPx() }

    val rawTargetRects = if (activeSpec != null) {
        controller.getTargetRects(activeSpec)
    } else {
        emptyList()
    }
    val paddedTargets = rawTargetRects.map { rect ->
        Rect(
            left = (rect.left - paddingPx).coerceAtLeast(0f),
            top = (rect.top - paddingPx).coerceAtLeast(0f),
            right = rect.right + paddingPx,
            bottom = rect.bottom + paddingPx
        )
    }
    val passthroughRects = if (activeSpec != null) {
        controller.getPassthroughRects(host)
    } else {
        emptyList()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(activeSpec?.id, paddedTargets, passthroughRects) {
                if (activeSpec == null || paddedTargets.isEmpty()) return@pointerInput
                awaitPointerEventScope {
                    var blockingGesture = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val newlyPressed = event.changes.firstOrNull { !it.previousPressed && it.pressed }
                        if (newlyPressed != null) {
                            val pos = newlyPressed.position
                            val isAllowed = paddedTargets.any { it.contains(pos) } ||
                                passthroughRects.any { it.contains(pos) }
                            blockingGesture = !isAllowed
                        }
                        if (blockingGesture) {
                            event.changes.forEach { it.consume() }
                        }
                        if (event.changes.none { it.pressed }) {
                            blockingGesture = false
                        }
                    }
                }
            }
    ) {
        content()

        if (activeSpec != null && paddedTargets.isNotEmpty()) {
            UserGuideSpotlightLayer(
                spec = activeSpec,
                paddedRects = paddedTargets,
                host = host,
                controller = controller
            )
        }
    }
}

@Composable
private fun UserGuideSpotlightLayer(
    spec: ContextGuideSpec,
    paddedRects: List<Rect>,
    host: GuideOverlayHost,
    controller: UserGuideController
) {
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { 10.dp.toPx() }
    val bracketLenPx = with(density) { 14.dp.toPx() }
    val bracketStrokePx = with(density) { 3.5.dp.toPx() }

    val pulseTransition = rememberInfiniteTransition(label = "guideSpotlightPulse")
    val pulseOffsetPx by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = with(density) { 3.5.dp.toPx() },
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bracketPulse"
    )

    DisposableEffect(controller, host) {
        onDispose {
            controller.unregisterPassthroughBounds(host, GuidePassthroughId.GUIDE_CARD)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val systemInsets = WindowInsets.systemBars
        val topSafePx = systemInsets.getTop(density) + with(density) { 10.dp.toPx() }
        val bottomSafePx = systemInsets.getBottom(density) + with(density) { 10.dp.toPx() }
        val horizontalPadPx = with(density) { 12.dp.toPx() }
        val gapPadPx = with(density) { 8.dp.toPx() }

        var measuredCardHeightPx by remember(spec.id) {
            mutableIntStateOf(with(density) { 160.dp.toPx() }.roundToInt())
        }

        // Purely visual Canvas (NO pointerInput!) so real clicks pass right through into highlighted buttons!
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.74f))

            paddedRects.forEach { rect ->
                val rectSize = Size(
                    width = (rect.right - rect.left).coerceAtLeast(0f),
                    height = (rect.bottom - rect.top).coerceAtLeast(0f)
                )
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(rect.left, rect.top),
                    size = rectSize,
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                    blendMode = BlendMode.Clear
                )

                val expandedLeft = rect.left - pulseOffsetPx
                val expandedTop = rect.top - pulseOffsetPx
                val expandedRight = rect.right + pulseOffsetPx
                val expandedBottom = rect.bottom + pulseOffsetPx
                val len = bracketLenPx.coerceAtMost(minOf(rectSize.width, rectSize.height) / 3f)

                // Top-left
                drawLine(SpotlightBracketColor, Offset(expandedLeft, expandedTop + len), Offset(expandedLeft, expandedTop), bracketStrokePx, StrokeCap.Square)
                drawLine(SpotlightBracketColor, Offset(expandedLeft, expandedTop), Offset(expandedLeft + len, expandedTop), bracketStrokePx, StrokeCap.Square)
                // Top-right
                drawLine(SpotlightBracketColor, Offset(expandedRight - len, expandedTop), Offset(expandedRight, expandedTop), bracketStrokePx, StrokeCap.Square)
                drawLine(SpotlightBracketColor, Offset(expandedRight, expandedTop), Offset(expandedRight, expandedTop + len), bracketStrokePx, StrokeCap.Square)
                // Bottom-left
                drawLine(SpotlightBracketColor, Offset(expandedLeft, expandedBottom - len), Offset(expandedLeft, expandedBottom), bracketStrokePx, StrokeCap.Square)
                drawLine(SpotlightBracketColor, Offset(expandedLeft, expandedBottom), Offset(expandedLeft + len, expandedBottom), bracketStrokePx, StrokeCap.Square)
                // Bottom-right
                drawLine(SpotlightBracketColor, Offset(expandedRight - len, expandedBottom), Offset(expandedRight, expandedBottom), bracketStrokePx, StrokeCap.Square)
                drawLine(SpotlightBracketColor, Offset(expandedRight, expandedBottom), Offset(expandedRight, expandedBottom - len), bracketStrokePx, StrokeCap.Square)
            }
        }

        val placement = computeSmartCardPlacement(
            rects = paddedRects,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            cardHeightPx = measuredCardHeightPx.toFloat(),
            topSafePx = topSafePx,
            bottomSafePx = bottomSafePx,
            horizontalPadPx = horizontalPadPx,
            gapPadPx = gapPadPx
        )

        val cardWidthDp = with(density) { (placement.rightPx - placement.leftPx).coerceAtLeast(180f).toDp() }

        ContextGuideCard(
            spec = spec,
            onClose = controller::stop,
            modifier = Modifier
                .offset { IntOffset(placement.leftPx.roundToInt(), placement.topPx.roundToInt()) }
                .width(cardWidthDp)
                .onSizeChanged { size ->
                    if (size.height > 0) measuredCardHeightPx = size.height
                }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        controller.registerPassthroughBounds(host, GuidePassthroughId.GUIDE_CARD, coords.boundsInRoot())
                    }
                }
        )
    }
}

private data class CardPlacement(
    val leftPx: Float,
    val rightPx: Float,
    val topPx: Float
)

/**
 * Tự động chọn vị trí đặt thẻ hướng dẫn (Trên, Dưới, Khoảng trống giữa 2 mục tiêu, hoặc né thanh công cụ dọc bên trái)
 * sao cho diện tích đè lên các vùng đang khoét sáng là nhỏ nhất (ưu tiên 0 đè; nếu màn hình quá chật thì chọn chỗ ít đè nhất).
 */
private fun computeSmartCardPlacement(
    rects: List<Rect>,
    screenWidthPx: Float,
    screenHeightPx: Float,
    cardHeightPx: Float,
    topSafePx: Float,
    bottomSafePx: Float,
    horizontalPadPx: Float,
    gapPadPx: Float
): CardPlacement {
    val maxCardWidth = (screenWidthPx - horizontalPadPx * 2f).coerceAtLeast(180f)
    val leftSidebar = rects.firstOrNull { r ->
        r.left < screenWidthPx * 0.15f &&
            r.width < screenWidthPx * 0.35f &&
            r.height > screenHeightPx * 0.45f
    }

    val cardLeft = if (leftSidebar != null) {
        (leftSidebar.right + gapPadPx).coerceAtMost(screenWidthPx * 0.35f)
    } else {
        horizontalPadPx
    }
    val cardRight = (screenWidthPx - horizontalPadPx).coerceAtLeast(cardLeft + 180f)
        .coerceAtMost(cardLeft + maxCardWidth)

    val minTop = topSafePx
    val maxTop = (screenHeightPx - bottomSafePx - cardHeightPx).coerceAtLeast(minTop)

    if (rects.isEmpty()) {
        return CardPlacement(cardLeft, cardRight, maxTop)
    }

    // Các vị trí ứng viên: trên cùng, dưới cùng, và khoảng trống giữa các mục tiêu không phải sidebar.
    val nonSidebarRects = rects.filter { it != leftSidebar }.sortedBy { it.top }
    val candidates = mutableListOf(minTop, maxTop)

    // Ngay phía trên mục tiêu cao nhất (nếu đủ sát đẹp) và ngay phía dưới mục tiêu thấp nhất
    nonSidebarRects.firstOrNull()?.let { first ->
        val aboveFirst = (first.top - gapPadPx - cardHeightPx).coerceIn(minTop, maxTop)
        candidates += aboveFirst
    }
    nonSidebarRects.lastOrNull()?.let { last ->
        val belowLast = (last.bottom + gapPadPx).coerceIn(minTop, maxTop)
        candidates += belowLast
    }

    // Khoảng trống giữa 2 mục tiêu liên tiếp theo chiều dọc
    for (i in 0 until nonSidebarRects.size - 1) {
        val upper = nonSidebarRects[i]
        val lower = nonSidebarRects[i + 1]
        val gap = lower.top - upper.bottom
        if (gap > gapPadPx * 2f) {
            val midTop = (upper.bottom + (gap - cardHeightPx) / 2f).coerceIn(minTop, maxTop)
            candidates += midTop
        }
    }

    fun overlapArea(candidateTop: Float): Float {
        val cardRect = Rect(cardLeft, candidateTop, cardRight, candidateTop + cardHeightPx)
        var total = 0f
        for (target in rects) {
            val interLeft = maxOf(cardRect.left, target.left)
            val interTop = maxOf(cardRect.top, target.top)
            val interRight = minOf(cardRect.right, target.right)
            val interBottom = minOf(cardRect.bottom, target.bottom)
            if (interRight > interLeft && interBottom > interTop) {
                total += (interRight - interLeft) * (interBottom - interTop)
            }
        }
        return total
    }

    // Chọn vị trí ít đè nhất; nếu cùng bằng 0 thì ưu tiên vị trí có nhiều khoảng thoáng dọc hơn (trên hoặc dưới).
    val bestTop = candidates.minWith(
        compareBy<Float> { overlapArea(it) }
            .thenBy { candidate ->
                // Khi cùng không đè, ưu tiên đặt gần mép trên/dưới gọn gàng thay vì lơ lửng giữa màn hình
                minOf(candidate - minTop, maxTop - candidate)
            }
    )

    return CardPlacement(cardLeft, cardRight, bestTop)
}

@Composable
private fun ContextGuideCard(
    spec: ContextGuideSpec,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(max = 420.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(GuideCardDarkBg)
            .border(2.dp, GuideCardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SpotlightBracketColor)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "HƯỚNG DẪN",
                        color = Ink,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Text(
                    text = spec.title,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Thoát hướng dẫn",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        spec.summary?.let { text ->
            Text(
                text = text,
                color = Cream.copy(alpha = 0.94f),
                fontSize = 12.5.sp,
                lineHeight = 16.5.sp
            )
        }

        if (spec.bullets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                spec.bullets.forEach { item ->
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = SpotlightBracketColor,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            ) {
                                append("• ${item.label}: ")
                            }
                            withStyle(SpanStyle(color = Cream.copy(alpha = 0.92f))) {
                                append(item.description)
                            }
                        },
                        fontSize = 12.sp,
                        lineHeight = 15.5.sp
                    )
                }
            }
        }

        Text(
            text = spec.hint,
            color = GuideCardBorder.copy(alpha = 0.95f),
            fontSize = 11.sp,
            fontStyle = FontStyle.Italic
        )
    }
}
