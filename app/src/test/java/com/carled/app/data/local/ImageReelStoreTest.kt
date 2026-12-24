package com.carled.app.data.local

import com.carled.app.presentation.screens.upload.PixelDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ImageReelStoreTest {

    private class InMemoryReelBacking : ImageReelBacking {
        private val data = mutableMapOf<String, String>()
        override fun getString(key: String): String? = data[key]
        override fun putString(key: String, value: String): Boolean {
            data[key] = value
            return true
        }
    }

    private fun sampleDoc(color: Int): PixelDocument {
        val pixels = MutableList(64 * 32) { 0 }
        pixels[0] = color
        pixels[64 * 32 - 1] = color
        return PixelDocument(64, 32, pixels)
    }

    private fun sampleSlide(id: String, color: Int = 0xFF00FF00.toInt()) = ImageReelSlide(
        id = id,
        name = "Slide $id",
        document = sampleDoc(color)
    )

    @Test
    fun enforcesMaxFiveReelsAndMaxThreeSlidesPerReel() {
        val backing = InMemoryReelBacking()
        val store = ImageReelStore(backing) { "user-1" }

        // Reject > 3 slides
        assertThrows(IllegalArgumentException::class.java) {
            store.save(
                ImageReel(
                    id = "too-many-slides",
                    name = "Quá 3 ảnh",
                    slides = (1..4).map { sampleSlide("s$it") }
                )
            )
        }

        // Save 5 valid reels (3 slides on reel 1)
        store.save(
            ImageReel(
                id = "r1",
                name = "Cuộn 1",
                intervalSeconds = 2,
                slides = (1..3).map { sampleSlide("s$it") }
            )
        )
        for (i in 2..5) {
            store.save(
                ImageReel(
                    id = "r$i",
                    name = "Cuộn $i",
                    slides = listOf(sampleSlide("s$i"))
                )
            )
        }
        assertEquals(5, store.reels().size)

        // Reject 6th reel
        assertThrows(IllegalArgumentException::class.java) {
            store.save(
                ImageReel(
                    id = "r6",
                    name = "Cuộn 6",
                    slides = listOf(sampleSlide("s6"))
                )
            )
        }

        // Updating an existing reel when at limit of 5 still works (including custom interval seconds)
        store.save(
            ImageReel(
                id = "r1",
                name = "Cuộn 1 (đã sửa)",
                intervalSeconds = 15,
                slides = listOf(sampleSlide("s-updated"))
            )
        )
        assertEquals(5, store.reels().size)
        assertEquals("Cuộn 1 (đã sửa)", store.reelById("r1")?.name)
        assertEquals(15, store.reelById("r1")?.intervalSeconds)
    }

    @Test
    fun isolatesReelsPerAccountAndPreservesRgb565Pixels() {
        val backing = InMemoryReelBacking()
        var currentUser = "acc-1"
        val store = ImageReelStore(backing) { currentUser }

        val green = 0xFF00FF00.toInt()
        store.save(
            ImageReel(
                id = "r-acc1",
                name = "Cuộn Acc 1",
                intervalSeconds = 3,
                slides = listOf(sampleSlide("s1", green))
            )
        )
        assertEquals(1, store.reels().size)
        val restored = store.reelById("r-acc1")!!
        assertEquals(green, restored.slides.first().document.pixels.first())

        currentUser = "acc-2"
        assertEquals(0, store.reels().size)
    }
}
