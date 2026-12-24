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
    // Trang chủ & Kết nối thiết bị
    HOME_DEVICE_ACTIONS,
    HOME_FEATURE_GRID,
    DEVICE_DRAWER_LIST,

    // Chiếu ảnh
    PHOTO_CONNECT_LED,
    PHOTO_SELECT_IMAGE,
    PHOTO_SOURCE_GRID,
    PHOTO_FIT_MODES,
    PHOTO_PROJECT_BUTTON,

    // Thiết kế (DIY Studio)
    DESIGN_CREATE_NEW,
    STUDIO_RESOLUTION_PICKER,
    STUDIO_SIDEBAR,
    STUDIO_BOTTOM_BAR,

    // Mẫu chữ
    TEXT_PROFILE_CREATE_NEW,
    MARQUEE_INPUT_AREA,
    MARQUEE_BOTTOM_BAR,

    // Đơn sắc & Hiệu ứng
    EFFECT_CONNECT_LED,
    EFFECT_MODES,

    // Cuộn ảnh
    REEL_CREATE_NEW,
    REEL_ADD_IMAGES,
    REEL_SAVE_BUTTON,

    // Tín hiệu xe
    VEHICLE_FIRST_SLOT,

    // Giọng nói
    VOICE_MIC_BUTTON,
    VOICE_HELP_BUTTON
}

/** Các vùng phụ trợ luôn được phép bấm khi đang bật Hướng dẫn. */
enum class GuidePassthroughId {
    WINDOW_CLOSE_BUTTON,
    GUIDE_CARD,
    FREE_INTERACTION_ZONE
}

/** Cửa sổ Compose chứa overlay: Activity chính hoặc các Dialog nằm trên Android Window riêng. */
enum class GuideOverlayHost {
    ACTIVITY,
    SOURCE_DIALOG,
    DESIGN_DIALOG,
    RESOLUTION_DIALOG,
    REEL_DIALOG
}

/** Ngữ cảnh màn hình thực tế người dùng đang mở — hướng dẫn tự động thích ứng, không ép luồng. */
enum class GuideScreenContext {
    NONE,
    HOME,
    DEVICE_CONNECT_DRAWER,
    // Chiếu ảnh
    PHOTO_NEED_CONNECT,
    PHOTO_EMPTY,
    PHOTO_SOURCE_MENU,
    PHOTO_SOURCE_PICKING,
    PHOTO_READY_TO_PROJECT,
    // Thiết kế
    DESIGN_DRAFTS_MODAL,
    STUDIO_RESOLUTION_DIALOG,
    STUDIO_EDITOR,
    // Mẫu chữ
    TEXT_PROFILES_LIST,
    MARQUEE_EDITOR,
    // Đơn sắc
    EFFECT_NEED_CONNECT,
    EFFECT_SCREEN,
    // Cuộn ảnh
    REELS_MODAL,
    REEL_EDITOR,
    // Tín hiệu xe
    VEHICLE_SLOTS_SCREEN,
    // Giọng nói
    VOICE_OVERLAY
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

/** Nội dung hướng dẫn tương ứng cho từng màn hình thực tế trên Mobile. */
object ContextGuideCatalog {
    fun specFor(context: GuideScreenContext): ContextGuideSpec? = when (context) {
        GuideScreenContext.HOME -> ContextGuideSpec(
            id = "ctx_home",
            title = "Trang chủ",
            summary = "Bấm vào bất kỳ nút đang sáng nào bên dưới để xem hướng dẫn chi tiết cho chức năng đó (Thêm thiết bị, Danh sách LED, Chiếu ảnh, Thiết kế, Mẫu chữ, Đơn sắc, Tín hiệu xe, Giọng nói, Cuộn ảnh).",
            hint = "Chọn nút muốn dùng hoặc bấm ✕ để tắt hướng dẫn.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(
                GuideTargetId.HOME_DEVICE_ACTIONS,
                GuideTargetId.HOME_FEATURE_GRID
            )
        )

        GuideScreenContext.DEVICE_CONNECT_DRAWER -> ContextGuideSpec(
            id = "ctx_device_connect_drawer",
            title = "Kết nối LED trước khi dùng",
            summary = "Chức năng này cần kết nối với bảng LED trước. Hãy bấm nút Kết nối bên cạnh thiết bị của bạn (hoặc Lumintra LED Demo) để tiếp tục.",
            hint = "Bấm nút Kết nối trong danh sách đang sáng, hoặc + Thêm thiết bị nếu chưa có LED.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(GuideTargetId.DEVICE_DRAWER_LIST)
        )

        // --- Chiếu ảnh ---
        GuideScreenContext.PHOTO_NEED_CONNECT -> ContextGuideSpec(
            id = "ctx_photo_need_connect",
            title = "Kết nối LED để Chiếu ảnh",
            summary = "Bạn chưa kết nối bảng LED nên chưa thể chiếu hình lên thiết bị. Hãy nhấn Kết nối LED để chọn thiết bị trước.",
            hint = "Bấm nút Kết nối LED đang sáng để kết nối thiết bị.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(GuideTargetId.PHOTO_CONNECT_LED)
        )

        GuideScreenContext.PHOTO_EMPTY -> ContextGuideSpec(
            id = "ctx_photo_empty",
            title = "Chiếu ảnh — Chọn nguồn ảnh",
            summary = "Nhấn nút Chọn ảnh để mở danh sách 4 nguồn nội dung chiếu lên bảng LED.",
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
            hint = "Bấm chọn một nguồn bất kỳ để chọn ảnh.",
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

        // --- Thiết kế (DIY Studio) ---
        GuideScreenContext.DESIGN_DRAFTS_MODAL -> ContextGuideSpec(
            id = "ctx_design_modal",
            title = "Thiết kế ảnh pixel DIY",
            summary = "Nhấn + Tạo mới để tạo bản vẽ mới, hoặc chạm vào ảnh đã vẽ để tiếp tục chỉnh sửa.",
            hint = "Bấm + Tạo mới để chọn kích thước khung vẽ.",
            host = GuideOverlayHost.DESIGN_DIALOG,
            targets = listOf(GuideTargetId.DESIGN_CREATE_NEW)
        )

        GuideScreenContext.STUDIO_RESOLUTION_DIALOG -> ContextGuideSpec(
            id = "ctx_studio_resolution",
            title = "Chọn độ phân giải khung vẽ",
            summary = "Chọn kích thước ma trận khớp với bảng LED của bạn (phổ biến nhất là 64×32).",
            hint = "Bấm chọn một kích thước để mở Art Studio.",
            host = GuideOverlayHost.RESOLUTION_DIALOG,
            targets = listOf(GuideTargetId.STUDIO_RESOLUTION_PICKER)
        )

        GuideScreenContext.STUDIO_EDITOR -> ContextGuideSpec(
            id = "ctx_studio_editor",
            title = "Xưởng vẽ Pixel (Art Studio)",
            bullets = listOf(
                GuideBullet("Thanh trái", "Chọn Bút/Tẩy, Chèn chữ, Di chuyển, Đổ màu, Hình khối, Cỡ nét và Màu sắc."),
                GuideBullet("Thanh dưới", "Hoàn tác/Làm lại, Nhập ảnh từ máy, bấm Lưu bản vẽ DIY hoặc Xuất ảnh.")
            ),
            hint = "Bạn có thể vẽ thử trực tiếp lên khung lưới, hoặc bấm ✕ để ẩn hướng dẫn.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(
                GuideTargetId.STUDIO_SIDEBAR,
                GuideTargetId.STUDIO_BOTTOM_BAR
            )
        )

        // --- Mẫu chữ ---
        GuideScreenContext.TEXT_PROFILES_LIST -> ContextGuideSpec(
            id = "ctx_text_profiles",
            title = "Mẫu chữ cá nhân",
            summary = "Nhấn nút + ở góc phải để tạo mẫu chữ chạy mới, hoặc chạm vào mẫu chữ đã lưu để chiếu/chỉnh sửa.",
            hint = "Bấm nút + đang sáng để tạo mẫu chữ mới.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(GuideTargetId.TEXT_PROFILE_CREATE_NEW)
        )

        GuideScreenContext.MARQUEE_EDITOR -> ContextGuideSpec(
            id = "ctx_marquee_editor",
            title = "Soạn & chạy mẫu chữ",
            bullets = listOf(
                GuideBullet("Cỡ chữ & Nội dung", "Chọn cỡ chữ (5×7 hoặc 10×14) và nhập chữ tiếng Anh không dấu."),
                GuideBullet("Thanh điều khiển dưới", "Đổi màu, chọn Cuộn trái / Đứng yên / Nhấp nháy, chỉnh tốc độ, bấm Lưu profile mới hoặc gửi lên LED.")
            ),
            hint = "Nhập nội dung và tùy chỉnh hiệu ứng, hoặc bấm ✕ để ẩn hướng dẫn.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(
                GuideTargetId.MARQUEE_INPUT_AREA,
                GuideTargetId.MARQUEE_BOTTOM_BAR
            )
        )

        // --- Đơn sắc & Hiệu ứng ---
        GuideScreenContext.EFFECT_NEED_CONNECT -> ContextGuideSpec(
            id = "ctx_effect_need_connect",
            title = "Kết nối LED để dùng Đơn sắc",
            summary = "Bạn chưa kết nối bảng LED nên chưa thể bật màu đơn sắc và hiệu ứng. Hãy nhấn Kết nối LED để chọn thiết bị trước.",
            hint = "Bấm nút Kết nối LED đang sáng để kết nối thiết bị.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(GuideTargetId.EFFECT_CONNECT_LED)
        )

        GuideScreenContext.EFFECT_SCREEN -> ContextGuideSpec(
            id = "ctx_effect_screen",
            title = "Màu đơn sắc & Hiệu ứng",
            summary = "Chọn 1 trong 4 chế độ (Màu đơn sắc, Nhịp thở, Cầu vồng, Đuổi màu), sau đó xoay bánh xe màu và chỉnh độ sáng bên dưới.",
            hint = "Chọn chế độ hiệu ứng mong muốn hoặc bấm ✕ để ẩn hướng dẫn.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(GuideTargetId.EFFECT_MODES)
        )

        // --- Cuộn ảnh ---
        GuideScreenContext.REELS_MODAL -> ContextGuideSpec(
            id = "ctx_reels_modal",
            title = "Cuộn ảnh (Trình chiếu nhiều ảnh)",
            summary = "Nhấn + Tạo mới để ghép tối đa 10 ảnh phát luân phiên tự động trên bảng LED.",
            hint = "Bấm + Tạo mới để tạo cuộn ảnh.",
            host = GuideOverlayHost.REEL_DIALOG,
            targets = listOf(GuideTargetId.REEL_CREATE_NEW)
        )

        GuideScreenContext.REEL_EDITOR -> ContextGuideSpec(
            id = "ctx_reel_editor",
            title = "Thêm ảnh & Lưu cuộn ảnh",
            bullets = listOf(
                GuideBullet("+ Thêm ảnh", "Chọn nhiều ảnh từ Kho DIY, Kho ảnh mua hoặc Thư viện điện thoại (tối đa 10 ảnh)."),
                GuideBullet("Đổi ảnh sau", "Chọn khoảng thời gian chuyển ảnh (1s, 2s, 3s, 5s)."),
                GuideBullet("Lưu cuộn ảnh", "Lưu cuộn ảnh để phát lặp trên bảng LED.")
            ),
            hint = "Bấm + Thêm ảnh để chọn ảnh, sau đó bấm Lưu cuộn ảnh.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(
                GuideTargetId.REEL_ADD_IMAGES,
                GuideTargetId.REEL_SAVE_BUTTON
            )
        )

        // --- Tín hiệu xe ---
        GuideScreenContext.VEHICLE_SLOTS_SCREEN -> ContextGuideSpec(
            id = "ctx_vehicle_slots",
            title = "Ảnh tín hiệu xe",
            bullets = listOf(
                GuideBullet("Chọn ảnh", "Gán ảnh hiển thị riêng cho từng tín hiệu: Dừng xe, Lùi xe, Rẽ trái, Rẽ phải."),
                GuideBullet("Mặc định", "Khôi phục biểu tượng gốc của hệ thống cho tín hiệu đó.")
            ),
            hint = "Bấm Chọn ảnh ở bất kỳ tín hiệu nào bạn muốn thay đổi.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(GuideTargetId.VEHICLE_FIRST_SLOT)
        )

        // --- Giọng nói ---
        GuideScreenContext.VOICE_OVERLAY -> ContextGuideSpec(
            id = "ctx_voice_overlay",
            title = "Điều khiển bằng giọng nói",
            bullets = listOf(
                GuideBullet("Nút Micro", "Nhấn giữ và nói lệnh tiếng Việt (vd: \"Bật đèn\", \"Đổi màu xanh\", \"Chiếu ảnh...\"), sau đó thả tay."),
                GuideBullet("Nút ?", "Xem danh sách đầy đủ các câu lệnh giọng nói được hỗ trợ.")
            ),
            hint = "Nhấn giữ Micro để thử lệnh hoặc bấm ? để xem gợi ý câu lệnh.",
            host = GuideOverlayHost.ACTIVITY,
            targets = listOf(
                GuideTargetId.VOICE_MIC_BUTTON,
                GuideTargetId.VOICE_HELP_BUTTON
            )
        )

        // Các màn hình thao tác tự do (Quét QR, Chọn ảnh trong kho mua/DIY...): không phủ tối.
        GuideScreenContext.PHOTO_SOURCE_PICKING,
        GuideScreenContext.NONE -> null
    }
}

@Stable
class UserGuideController(initialActive: Boolean = false) {
    var isActive by mutableStateOf(initialActive)
        private set

    var activityContext by mutableStateOf(GuideScreenContext.NONE)
        private set

    /** Ngữ cảnh của Dialog đang mở (ưu tiên hơn activityContext khi có giá trị). */
    var dialogContext by mutableStateOf<GuideScreenContext?>(null)
        private set

    private val targetsByHost = mutableMapOf<GuideOverlayHost, MutableMap<GuideTargetId, Rect>>()
    private val passthroughByHost = mutableMapOf<GuideOverlayHost, MutableMap<GuidePassthroughId, Rect>>()

    // Tick để kích hoạt recomposition khi map tọa độ thay đổi
    private var boundsVersion by mutableStateOf(0)

    fun start() {
        isActive = true
    }

    fun stop() {
        isActive = false
    }

    fun setActivityScreenContext(context: GuideScreenContext) {
        activityContext = context
    }

    fun setDialogScreenContext(context: GuideScreenContext?) {
        dialogContext = context
    }

    /** Alias giữ tương thích cho hộp thoại Chọn nguồn ảnh. */
    fun setSourceDialogScreenContext(context: GuideScreenContext?) {
        dialogContext = context
    }

    fun activeSpecFor(host: GuideOverlayHost): ContextGuideSpec? {
        if (!isActive) return null
        val effectiveContext = dialogContext ?: activityContext
        val spec = ContextGuideCatalog.specFor(effectiveContext) ?: return null
        return if (spec.host == host) spec else null
    }

    fun registerTargetBounds(host: GuideOverlayHost, id: GuideTargetId, rect: Rect) {
        if (rect.width <= 0f || rect.height <= 0f) return
        val map = targetsByHost.getOrPut(host) { mutableStateMapOf() }
        if (map[id] != rect) {
            map[id] = rect
            boundsVersion++
        }
    }

    fun unregisterTargetBounds(host: GuideOverlayHost, id: GuideTargetId) {
        val removed = targetsByHost[host]?.remove(id)
        if (removed != null) boundsVersion++
    }

    fun registerPassthroughBounds(host: GuideOverlayHost, id: GuidePassthroughId, rect: Rect) {
        if (rect.width <= 0f || rect.height <= 0f) return
        val map = passthroughByHost.getOrPut(host) { mutableStateMapOf() }
        if (map[id] != rect) {
            map[id] = rect
            boundsVersion++
        }
    }

    fun unregisterPassthroughBounds(host: GuideOverlayHost, id: GuidePassthroughId) {
        val removed = passthroughByHost[host]?.remove(id)
        if (removed != null) boundsVersion++
    }

    fun getTargetRects(spec: ContextGuideSpec): List<Rect> {
        @Suppress("UNUSED_VARIABLE")
        val tick = boundsVersion
        val map = targetsByHost[spec.host] ?: return emptyList()
        return spec.targets.mapNotNull { map[it] }
    }

    fun getPassthroughRects(host: GuideOverlayHost): List<Rect> {
        @Suppress("UNUSED_VARIABLE")
        val tick = boundsVersion
        return passthroughByHost[host]?.values?.toList().orEmpty()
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

/** Đánh dấu vùng phụ trợ (nút X đóng, vùng vẽ canvas, danh sách cuộn...) luôn thao tác được khi bật Hướng dẫn. */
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
