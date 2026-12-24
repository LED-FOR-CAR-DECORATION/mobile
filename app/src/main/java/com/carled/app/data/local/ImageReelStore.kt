package com.carled.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.carled.app.core.di.ServiceLocator
import com.carled.app.presentation.screens.upload.PixelDocument
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Base64

data class ImageReelSlide(
    val id: String,
    val name: String,
    val document: PixelDocument
)

data class ImageReel(
    val id: String,
    val name: String,
    val intervalSeconds: Int = ImageReelStore.DEFAULT_INTERVAL_SECONDS,
    val slides: List<ImageReelSlide>
)

private data class StoredReelSlide(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val rgb565: String
)

private data class StoredReel(
    val id: String,
    val name: String,
    val intervalSeconds: Int,
    val slides: List<StoredReelSlide>
)

interface ImageReelBacking {
    fun getString(key: String): String?
    fun putString(key: String, value: String): Boolean
}

private class SharedPrefsReelBacking(
    private val prefs: SharedPreferences
) : ImageReelBacking {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String): Boolean =
        prefs.edit().putString(key, value).commit()
}

class ImageReelStore internal constructor(
    private val backing: ImageReelBacking,
    private val accountIdProvider: () -> String?
) {
    constructor(
        context: Context,
        accountId: String? = null
    ) : this(
        backing = SharedPrefsReelBacking(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ),
        accountIdProvider = {
            accountId?.takeIf { it.isNotBlank() }
                ?: try {
                    ServiceLocator.userPreferences.getUserId()?.takeIf { it.isNotBlank() }
                } catch (_: Exception) {
                    null
                }
        }
    )

    private fun reelsKey(): String =
        accountIdProvider()?.let { "reels:account:$it" } ?: "reels"

    fun reels(): List<ImageReel> = synchronized(lock) {
        readReels()
    }

    fun reelById(id: String): ImageReel? = synchronized(lock) {
        readReels().firstOrNull { it.id == id }
    }

    fun save(reel: ImageReel) = synchronized(lock) {
        require(reel.name.isNotBlank()) { "Vui lòng nhập tên cuộn ảnh." }
        require(reel.slides.isNotEmpty()) { "Cuộn ảnh cần ít nhất 1 ảnh." }
        require(reel.slides.size <= MAX_SLIDES_PER_REEL) {
            "Mỗi cuộn ảnh tối đa $MAX_SLIDES_PER_REEL ảnh."
        }
        val existing = readReels()
        require(existing.any { it.id == reel.id } || existing.size < MAX_REELS) {
            "Đã đạt tối đa $MAX_REELS cuộn ảnh. Xóa bớt cuộn cũ để tạo mới."
        }
        val normalized = reel.copy(
            name = reel.name.trim(),
            intervalSeconds = reel.intervalSeconds.coerceIn(MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS)
        )
        val entries = listOf(normalized) + existing.filterNot { it.id == normalized.id }
        writeReels(entries)
    }

    fun delete(id: String) = synchronized(lock) {
        writeReels(readReels().filterNot { it.id == id })
    }

    private fun readReels(): List<ImageReel> {
        val raw = backing.getString(reelsKey()) ?: return emptyList()
        val stored: List<StoredReel> = gson.fromJson(raw, storedReelListType) ?: return emptyList()
        return stored.map { reel ->
            ImageReel(
                id = reel.id,
                name = reel.name,
                intervalSeconds = reel.intervalSeconds.coerceIn(MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS),
                slides = reel.slides.take(MAX_SLIDES_PER_REEL).map { s ->
                    val rgb565Bytes = Base64.getDecoder().decode(s.rgb565)
                    ImageReelSlide(
                        id = s.id,
                        name = s.name,
                        document = decodeRgb565Document(s.width, s.height, rgb565Bytes)
                    )
                }
            )
        }
    }

    private fun writeReels(reels: List<ImageReel>) {
        val stored = reels.map { reel ->
            StoredReel(
                id = reel.id,
                name = reel.name,
                intervalSeconds = reel.intervalSeconds,
                slides = reel.slides.map { slide ->
                    StoredReelSlide(
                        id = slide.id,
                        name = slide.name,
                        width = slide.document.width,
                        height = slide.document.height,
                        rgb565 = Base64.getEncoder().encodeToString(slide.document.rgb565())
                    )
                }
            )
        }
        check(backing.putString(reelsKey(), gson.toJson(stored))) { "Không thể lưu cuộn ảnh." }
    }

    companion object {
        const val MAX_REELS = 5
        const val MAX_SLIDES_PER_REEL = 3
        const val MIN_INTERVAL_SECONDS = 1
        const val MAX_INTERVAL_SECONDS = 60
        const val DEFAULT_INTERVAL_SECONDS = 3
        val PRESET_INTERVAL_SECONDS = listOf(1, 2, 3)

        private const val PREFS_NAME = "mirage_image_reels"
        private val lock = Any()
        private val gson = Gson()
        private val storedReelListType = object : TypeToken<List<StoredReel>>() {}.type

        internal fun decodeRgb565Document(width: Int, height: Int, rgb565: ByteArray): PixelDocument {
            val count = width * height
            require(rgb565.size == count * 2) { "Kích thước dữ liệu ảnh không hợp lệ." }
            val pixels = List(count) { index ->
                val lo = rgb565[index * 2].toInt() and 0xFF
                val hi = rgb565[index * 2 + 1].toInt() and 0xFF
                val c = lo or (hi shl 8)
                if (c == 0) {
                    0
                } else {
                    val r5 = (c ushr 11) and 0x1F
                    val g6 = (c ushr 5) and 0x3F
                    val b5 = c and 0x1F
                    val r8 = (r5 shl 3) or (r5 ushr 2)
                    val g8 = (g6 shl 2) or (g6 ushr 4)
                    val b8 = (b5 shl 3) or (b5 ushr 2)
                    (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
                }
            }
            return PixelDocument(width, height, pixels)
        }
    }
}
