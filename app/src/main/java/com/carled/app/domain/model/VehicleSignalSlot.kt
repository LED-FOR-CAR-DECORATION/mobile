package com.carled.app.domain.model

/**
 * Configurable CAN vehicle-signal LED slots (priority order: Hazard > Reverse > Left > Right > Normal).
 * Matches firmware VehicleCan::Display & VehicleSlots slot indices (1..4).
 */
enum class VehicleSignalSlot(
    val slotId: Int,
    val wireName: String,
    val label: String,
    val subtitle: String,
    val priorityRank: Int
) {
    HAZARD(
        slotId = 3,
        wireName = "hazard",
        label = "Dừng xe (Hazard)",
        subtitle = "Ưu tiên #1 · Cảnh báo khẩn cấp 2 bên",
        priorityRank = 1
    ),
    REVERSE(
        slotId = 4,
        wireName = "reverse",
        label = "Lùi xe (Reverse)",
        subtitle = "Ưu tiên #2 · Khi xe vào số lùi",
        priorityRank = 2
    ),
    LEFT(
        slotId = 1,
        wireName = "left",
        label = "Rẽ trái (Left)",
        subtitle = "Ưu tiên #3 · Khi bật xi-nhan trái",
        priorityRank = 3
    ),
    RIGHT(
        slotId = 2,
        wireName = "right",
        label = "Rẽ phải (Right)",
        subtitle = "Ưu tiên #4 · Khi bật xi-nhan phải",
        priorityRank = 4
    );

    companion object {
        const val MAX_FRAMES: Int = 4
        const val PANEL_WIDTH: Int = 64
        const val PANEL_HEIGHT: Int = 32

        fun fromWireName(name: String?): VehicleSignalSlot? =
            entries.firstOrNull { it.wireName.equals(name?.trim(), ignoreCase = true) }
    }
}

enum class VehicleSlotSourceType {
    GALLERY,
    PHONE
}

data class SavedVehicleSlotConfig(
    val slot: VehicleSignalSlot,
    val sourceType: VehicleSlotSourceType,
    val displayName: String,
    val frameCount: Int,
    val frameDelayMs: Int,
    val previewFilePath: String?,
    val updatedAtMs: Long
)

/**
 * Pure-Kotlin helper that caps animated GIF frames to [VehicleSignalSlot.MAX_FRAMES] (4 frames)
 * while preserving natural visual animation cadence by scaling per-frame delay proportionally.
 */
object VehicleSlotMediaSampler {
    fun <T> downsampleFrames(
        frames: List<T>,
        originalDelayMs: Int,
        maxFrames: Int = VehicleSignalSlot.MAX_FRAMES
    ): Pair<List<T>, Int> {
        require(maxFrames >= 1) { "maxFrames must be >= 1" }
        if (frames.isEmpty()) return emptyList<T>() to originalDelayMs.coerceIn(40, 2000)

        val safeDelay = originalDelayMs.coerceIn(40, 2000)
        if (frames.size <= maxFrames) {
            return frames to safeDelay
        }

        val sampled = List(maxFrames) { idx ->
            val srcIndex = (idx * frames.size) / maxFrames
            frames[srcIndex.coerceIn(0, frames.lastIndex)]
        }
        val scaledDelay = ((safeDelay.toLong() * frames.size) / maxFrames)
            .toInt()
            .coerceIn(60, 2000)
        return sampled to scaledDelay
    }
}
