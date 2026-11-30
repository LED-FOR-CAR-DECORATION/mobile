package com.carled.app.presentation.screens.upload

import kotlin.math.*

enum class PhotoFit { STRETCH, COVER, CONTAIN }

object PhotoRasterizer {
    fun process(
        source: IntArray,
        sourceWidth: Int,
        sourceHeight: Int,
        fit: PhotoFit = PhotoFit.STRETCH,
        brightness: Int = 100,
        contrast: Int = 100,
        targetWidth: Int = 64,
        targetHeight: Int = 32,
        horizontalBias: Float = 0.5f,
        verticalBias: Float = 0.5f
    ): PixelDocument {
        require(sourceWidth > 0 && sourceHeight > 0 && source.size == sourceWidth * sourceHeight)
        require(targetWidth > 0 && targetHeight > 0)

        val w = targetWidth
        val h = targetHeight
        val hBias = horizontalBias.coerceIn(0f, 1f)
        val vBias = verticalBias.coerceIn(0f, 1f)

        val scale = if (fit == PhotoFit.COVER) {
            max(w.toFloat() / sourceWidth, h.toFloat() / sourceHeight)
        } else {
            min(w.toFloat() / sourceWidth, h.toFloat() / sourceHeight)
        }
        val dw = if (fit == PhotoFit.STRETCH) w.toFloat() else sourceWidth * scale
        val dh = if (fit == PhotoFit.STRETCH) h.toFloat() else sourceHeight * scale

        val ox = if (fit == PhotoFit.COVER) -(dw - w) * hBias else (w - dw) / 2f
        val oy = if (fit == PhotoFit.COVER) -(dh - h) * vBias else (h - dh) / 2f

        val output = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val sx = floor((x + .5f - ox) * sourceWidth / dw).toInt()
                val sy = floor((y + .5f - oy) * sourceHeight / dh).toInt()
                if (sx !in 0 until sourceWidth || sy !in 0 until sourceHeight) continue
                val pixel = source[sy * sourceWidth + sx]
                val alpha = (pixel ushr 24) / 255f
                if (alpha == 0f) continue

                var outPixel = 0xff000000.toInt()
                for (c in 0..2) {
                    val raw = ((pixel ushr ((2 - c) * 8)) and 255) * alpha
                    val adjusted = (
                            ((raw - 128) * contrast.coerceIn(40, 220) / 100f + 128) *
                                    brightness.coerceIn(40, 220) / 100f
                            ).coerceIn(0f, 255f)
                    val levels = if (c == 1) 63 else 31
                    val value = ((adjusted / 255f) * levels).roundToInt().coerceIn(0, levels)
                    val channel8 = ((value * 255f) / levels).roundToInt().coerceIn(0, 255)
                    outPixel = outPixel or (channel8 shl ((2 - c) * 8))
                }
                output[y * w + x] = outPixel
            }
        }
        return PixelDocument(w, h, output.toList())
    }
}