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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    val rawTargetRects = if (activeSpec != null && controller != null) {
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
    val passthroughRects = if (activeSpec != null && controller != null) {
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

        if (activeSpec != null && controller != null && paddedTargets.isNotEmpty()) {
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
        val screenHeightPx = with(density) { maxHeight.toPx() }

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

        val placeAtTop = shouldPlaceCardAtTop(paddedRects, screenHeightPx)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = if (placeAtTop) Alignment.TopCenter else Alignment.BottomCenter
        ) {
            ContextGuideCard(
                spec = spec,
                onClose = controller::stop,
                modifier = Modifier.onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        controller.registerPassthroughBounds(host, GuidePassthroughId.GUIDE_CARD, coords.boundsInRoot())
                    }
                }
            )
        }
    }
}

private fun shouldPlaceCardAtTop(rects: List<Rect>, screenHeightPx: Float): Boolean {
    if (rects.isEmpty() || screenHeightPx <= 0f) return false
    val minTop = rects.minOf { it.top }
    val maxBottom = rects.maxOf { it.bottom }
    val spaceAbove = minTop.coerceAtLeast(0f)
    val spaceBelow = (screenHeightPx - maxBottom).coerceAtLeast(0f)
    return spaceAbove > spaceBelow
}

@Composable
private fun ContextGuideCard(
    spec: ContextGuideSpec,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(GuideCardDarkBg)
            .border(2.dp, GuideCardBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }

        if (spec.bullets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        Text(
            text = spec.hint,
            color = GuideCardBorder.copy(alpha = 0.95f),
            fontSize = 11.5.sp,
            fontStyle = FontStyle.Italic
        )
    }
}
