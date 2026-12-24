package com.carled.app.presentation.guide

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/** Định danh các nút / vùng UI có thể khoét sáng trong chế độ Hướng dẫn tương tác. */
enum class GuideTargetId {
    HOME_ADD_DEVICE,
    HOME_PHOTO_PROJECTION,
    PHOTO_SELECT_IMAGE,
    PHOTO_SOURCE_GRID,
    PHOTO_FIT_MODES,
    PHOTO_PROJECT_BUTTON
}

/** Các vùng phụ trợ luôn được phép bấm khi đang bật Hướng dẫn (vd: nút Đóng X trên thanh tiêu đề). */
enum class GuidePassthroughId {
    WINDOW_CLOSE_BUTTON,
    GUIDE_CARD
}

/** Cửa sổ Compose chứa overlay: Activity chính hoặc Dialog chọn nguồn ảnh. */
enum class GuideOverlayHost {
    ACTIVITY,
    SOURCE_DIALOG
}

/** Ngữ cảnh màn hình thực tế người dùng đang mở — hướng dẫn tự động thay đổi theo ngữ cảnh này, không ép luồng. */
enum class GuideScreenContext {
    NONE,
    HOME,
    PHOTO_EMPTY,
    PHOTO_SOURCE_MENU,
    PHOTO_SOURCE_PICKING,
    PHOTO_READY_TO_PROJECT
}

data class GuideBullet(
    val label: String,
    val description: String
)

data class ContextGuideSpec(
    val id: String,
    val title: String,
    val summary: String? = null,
    val bullets: List<GuideBullet> = emptyList(),
    val hint: String = "Bấm trực tiếp vào nút đang sáng để thực hiện.",
    val host: GuideOverlayHost,
    val targets: List<GuideTargetId>
)

/** Nội dung hướng dẫn tương ứng cho từng ngữ cảnh màn hình thực tế. */
object ContextGuideCatalog {
    fun specFor(context: GuideScreenContext): ContextGuideSpec? = when (context) {
        GuideScreenContext.HOME -> ContextGuideSpec(
            id = "ctx_home",
            title = "Trang chủ — Bắt đầu nhanh",
            bullets = listOf(
                GuideBullet(
                    label = "+ Thêm thiết bị",
                    description = "Quét mã QR trên bảng LED Lumintra để liên kết thiết bị với tài khoản."
                ),
                GuideBullet(
                    label = "Chiếu ảnh",
                    description = "Mở giao diện chọn ảnh, mẫu chữ hoặc bản vẽ DIY để chiếu lên LED."
                )
            ),
            hint = "Bạn có thể bấm vào bất kỳ nút nào đang sáng.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(
                GuideTargetId.HOME_ADD_DEVICE,
                GuideTargetId.HOME_PHOTO_PROJECTION
            )
        )

        GuideScreenContext.PHOTO_EMPTY -> ContextGuideSpec(
            id = "ctx_photo_empty",
            title = "Chiếu ảnh — Chọn nguồn ảnh",
            summary = "Nhấn nút Chọn ảnh để mở danh sách 4 nguồn nội dung chiếu lên bảng LED.",
            hint = "Bấm vào nút Chọn ảnh đang sáng để mở danh sách nguồn.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(GuideTargetId.PHOTO_SELECT_IMAGE)
        )

        GuideScreenContext.PHOTO_SOURCE_MENU -> ContextGuideSpec(
            id = "ctx_photo_sources",
            title = "Chọn 1 trong 4 nguồn ảnh",
            bullets = listOf(
                GuideBullet("Kho DIY", "Bản vẽ pixel bạn tự thiết kế trên điện thoại."),
                GuideBullet("Kho ảnh mua", "Nhân vật đã mua từ cửa hàng hoặc đặt vẽ riêng."),
                GuideBullet("Thư viện điện thoại", "Chọn ảnh bất kỳ có sẵn trên máy."),
                GuideBullet("Mẫu chữ", "Các mẫu chữ chạy hoặc đứng yên đã lưu.")
            ),
            hint = "Bấm chọn một nguồn bất kỳ (vd: Kho ảnh mua) để chọn ảnh.",
            host = GuideOverlayHost.SOURCE_DIALOG,
            targets = listOf(GuideTargetId.PHOTO_SOURCE_GRID)
        )

        GuideScreenContext.PHOTO_READY_TO_PROJECT -> ContextGuideSpec(
            id = "ctx_photo_ready",
            title = "Chọn khung hình & Chiếu lên LED",
            bullets = listOf(
                GuideBullet("Kéo dãn", "Phóng đầy toàn bộ ma trận LED."),
                GuideBullet("Vừa khung", "Cắt vừa khít khung, kéo ảnh để chỉnh vùng hiển thị."),
                GuideBullet("Giữ tỉ lệ", "Giữ nguyên tỉ lệ gốc của ảnh."),
                GuideBullet("Chiếu lên LED", "Gửi nội dung đang xem trước lên bảng LED ngay lập tức.")
            ),
            hint = "Chọn kiểu khung hình mong muốn rồi bấm Chiếu lên LED.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(
                GuideTargetId.PHOTO_FIT_MODES,
                GuideTargetId.PHOTO_PROJECT_BUTTON
            )
        )

        // Các màn hình thao tác tự do (Quét QR, Chọn ảnh trong kho mua/DIY...): không phủ tối, để khách thao tác bình thường.
        GuideScreenContext.PHOTO_SOURCE_PICKING,
        GuideScreenContext.NONE -> null
    }
}

@Stable
class UserGuideController {
    var isActive by mutableStateOf(false)
        private set

    /** Ngữ cảnh màn hình chính (Activity) hiện tại do màn hình đang hiển thị báo về. */
    var activityContext by mutableStateOf(GuideScreenContext.NONE)
        private set

    /** Ngữ cảnh hộp thoại Chọn nguồn ảnh (nếu đang mở). */
    var sourceDialogContext by mutableStateOf<GuideScreenContext?>(null)
        private set

    private val activityTargets = mutableStateMapOf<GuideTargetId, Rect>()
    private val dialogTargets = mutableStateMapOf<GuideTargetId, Rect>()
    private val activityPassthrough = mutableStateMapOf<GuidePassthroughId, Rect>()
    private val dialogPassthrough = mutableStateMapOf<GuidePassthroughId, Rect>()

    fun start() {
        isActive = true
    }

    fun stop() {
        isActive = false
    }

    fun setActivityScreenContext(context: GuideScreenContext) {
        activityContext = context
    }

    fun setSourceDialogScreenContext(context: GuideScreenContext?) {
        sourceDialogContext = context
    }

    /** Trả về cấu hình Spotlight cho [host] hiện tại (null nếu không cần phủ tối ở màn hình này). */
    fun activeSpecFor(host: GuideOverlayHost): ContextGuideSpec? {
        if (!isActive) return null
        val effectiveContext = sourceDialogContext ?: activityContext
        val spec = ContextGuideCatalog.specFor(effectiveContext) ?: return null
        return if (spec.host == host) spec else null
    }

    fun registerTargetBounds(host: GuideOverlayHost, id: GuideTargetId, rect: Rect) {
        if (rect.width <= 0f || rect.height <= 0f) return
        targetsMap(host)[id] = rect
    }

    fun unregisterTargetBounds(host: GuideOverlayHost, id: GuideTargetId) {
        targetsMap(host).remove(id)
    }

    fun registerPassthroughBounds(host: GuideOverlayHost, id: GuidePassthroughId, rect: Rect) {
        if (rect.width <= 0f || rect.height <= 0f) return
        passthroughMap(host)[id] = rect
    }

    fun unregisterPassthroughBounds(host: GuideOverlayHost, id: GuidePassthroughId) {
        passthroughMap(host).remove(id)
    }

    fun getTargetRects(spec: ContextGuideSpec): List<Rect> {
        val map = targetsMap(spec.host)
        return spec.targets.mapNotNull { map[it] }
    }

    fun getPassthroughRects(host: GuideOverlayHost): List<Rect> =
        passthroughMap(host).values.toList()

    private fun targetsMap(host: GuideOverlayHost) = when (host) {
        GuideOverlayHost.ACTIVITY -> activityTargets
        GuideOverlayHost.SOURCE_DIALOG -> dialogTargets
    }

    private fun passthroughMap(host: GuideOverlayHost) = when (host) {
        GuideOverlayHost.ACTIVITY -> activityPassthrough
        GuideOverlayHost.SOURCE_DIALOG -> dialogPassthrough
    }
}

val LocalUserGuideController = staticCompositionLocalOf<UserGuideController?> { null }

/** Đánh dấu một nút/vùng UI sẽ được khoét sáng và cho phép bấm trực tiếp trong chế độ Hướng dẫn. */
fun Modifier.guideTarget(
    id: GuideTargetId,
    host: GuideOverlayHost = GuideOverlayHost.ACTIVITY
): Modifier = composed {
    val controller = LocalUserGuideController.current ?: return@composed this

    DisposableEffect(controller, host, id) {
        onDispose { controller.unregisterTargetBounds(host, id) }
    }

    this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            controller.registerTargetBounds(host, id, coordinates.boundsInRoot())
        }
    }
}

/** Đánh dấu vùng phụ trợ (như nút X đóng màn hình) luôn bấm được khi đang bật Hướng dẫn. */
fun Modifier.guidePassthrough(
    id: GuidePassthroughId,
    host: GuideOverlayHost = GuideOverlayHost.ACTIVITY
): Modifier = composed {
    val controller = LocalUserGuideController.current ?: return@composed this

    DisposableEffect(controller, host, id) {
        onDispose { controller.unregisterPassthroughBounds(host, id) }
    }

    this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            controller.registerPassthroughBounds(host, id, coordinates.boundsInRoot())
        }
    }
}
