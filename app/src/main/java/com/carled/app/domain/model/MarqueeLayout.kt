package com.carled.app.domain.model

import com.carled.app.presentation.screens.upload.PixelDocument

/**
 * Dynamic matrix layout supporting arbitrary canvas dimensions (e.g., 64×32, 32×64, 32×32, 64×64).
 * Never discards text to force a fit.
 */
data class MarqueeLayout(
    val lines: List<String>,
    val scale: Int,
    val fits: Boolean,
    val width: Int = 64,
    val height: Int = 32
) {
    val glyphLabel: String get() = "${scale * 5}×${scale * 7}"

    fun render(color: Int): PixelDocument {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        if (!fits) return PixelDocument(safeW, safeH)

        val pixels = MutableList(safeW * safeH) { 0xff000000.toInt() }
        val stepX = 6 * scale
        val stepY = 8 * scale
        val glyphW = 5 * scale
        val glyphH = 7 * scale

        val totalH = if (lines.isEmpty()) 0 else lines.size * stepY - scale
        val top = (safeH - totalH) / 2

        lines.forEachIndexed { row, line ->
            val lineW = ((line.length * stepX) - scale).coerceAtLeast(0)
            val left = (safeW - lineW) / 2
            line.forEachIndexed { index, char ->
                for (x in 0..4) {
                    val colMask = MarqueeFont.column(char, x)
                    for (y in 0..6) {
                        if ((colMask and (1 shl y)) != 0) {
                            for (dy in 0 until scale) {
                                for (dx in 0 until scale) {
                                    val px = left + index * stepX + x * scale + dx
                                    val py = top + row * stepY + y * scale + dy
                                    if (px in 0 until safeW && py in 0 until safeH && dx < glyphW && dy < glyphH) {
                                        pixels[py * safeW + px] = color
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return PixelDocument(safeW, safeH, pixels)
    }

    /** Same fitted lit frame for static and blink; RGB565 zero is an all-black off frame. */
    fun projection(blink: Boolean, color: Int): ByteArray {
        require(fits) { "Text does not fit the LED canvas" }
        val lit = render(color).rgb565()
        return if (blink) lit + ByteArray(lit.size) else lit
    }

    companion object {
        const val BLINK_FRAME_DELAY_MS = 400
        val SCALE_RANGE = 1..4

        fun clean(text: String): String = text.trim().replace(Regex("\\s+"), " ")

        fun fit(
            text: String,
            preferredSize: Int,
            width: Int = 64,
            height: Int = 32
        ): MarqueeLayout {
            val safeW = width.coerceAtLeast(1)
            val safeH = height.coerceAtLeast(1)
            val cleanText = clean(text)
            val scale = preferredSize.coerceIn(SCALE_RANGE)

            if (cleanText.isEmpty()) {
                return MarqueeLayout(emptyList(), scale, fits = true, width = safeW, height = safeH)
            }

            val stepX = 6 * scale
            val stepY = 8 * scale
            val columns = ((safeW + scale) / stepX).coerceAtLeast(1)
            val rows = ((safeH + scale) / stepY).coerceAtLeast(1)

            val wrapped = mutableListOf<String>()
            var remaining = cleanText
            while (remaining.length > columns) {
                val space = remaining.lastIndexOf(' ', columns)
                val split = if (space > 0) space else columns
                wrapped.add(remaining.substring(0, split))
                remaining = remaining.substring(split).trimStart()
            }
            if (remaining.isNotEmpty()) wrapped.add(remaining)

            if (wrapped.size <= rows) {
                return MarqueeLayout(wrapped, scale, fits = true, width = safeW, height = safeH)
            }
            if (cleanText.length <= columns * rows) {
                return MarqueeLayout(
                    lines = cleanText.chunked(columns),
                    scale = scale,
                    fits = true,
                    width = safeW,
                    height = safeH
                )
            }

            return MarqueeLayout(wrapped, scale, fits = false, width = safeW, height = safeH)
        }

        fun movingPreview(
            text: String,
            size: Int,
            color: Int,
            width: Int = 64,
            height: Int = 32
        ): PixelDocument {
            val safeW = width.coerceAtLeast(1)
            val safeH = height.coerceAtLeast(1)
            val scale = size.coerceIn(SCALE_RANGE)
            val columns = ((safeW + scale) / (6 * scale)).coerceAtLeast(1)
            return fit(clean(text).take(columns), scale, safeW, safeH).render(color)
        }

        /**
         * Dynamic scrolling preview across [width] × [height].
         * When [height] > [width] (vertical canvas like 32×64), scrolls top-to-bottom across lines/rows;
         * otherwise scrolls horizontally left across the matrix width.
         */
        fun scrollingPreview(
            text: String,
            size: Int,
            color: Int,
            offsetColumns: Int,
            width: Int = 64,
            height: Int = 32
        ): PixelDocument {
            val safeW = width.coerceAtLeast(1)
            val safeH = height.coerceAtLeast(1)
            val scale = size.coerceIn(SCALE_RANGE)
            val cleanText = clean(text).ifEmpty { " " }
            val stepX = 6 * scale
            val stepY = 8 * scale
            val pixels = MutableList(safeW * safeH) { 0xff000000.toInt() }

            if (safeH > safeW) {
                val columns = ((safeW + scale) / stepX).coerceAtLeast(1)
                val lines = buildList {
                    var rem = cleanText
                    while (rem.length > columns) {
                        val space = rem.lastIndexOf(' ', columns)
                        val split = if (space > 0) space else columns
                        add(rem.substring(0, split))
                        rem = rem.substring(split).trimStart()
                    }
                    if (rem.isNotEmpty()) add(rem)
                }.ifEmpty { listOf(" ") }

                val blockHeightPx = (lines.size * stepY + stepY).coerceAtLeast(1)
                val scrollY = ((offsetColumns % blockHeightPx) + blockHeightPx) % blockHeightPx

                for (repeat in 0..1) {
                    val baseTop = safeH - scrollY + repeat * blockHeightPx
                    lines.forEachIndexed { rowIdx, line ->
                        val lineW = ((line.length * stepX) - scale).coerceAtLeast(0)
                        val left = (safeW - lineW) / 2
                        val rowTop = baseTop + rowIdx * stepY
                        if (rowTop + stepY < 0 || rowTop >= safeH) return@forEachIndexed
                        line.forEachIndexed { charIdx, char ->
                            val charLeft = left + charIdx * stepX
                            for (x in 0..4) {
                                val colMask = MarqueeFont.column(char, x)
                                for (y in 0..6) {
                                    if ((colMask and (1 shl y)) != 0) {
                                        for (dy in 0 until scale) {
                                            for (dx in 0 until scale) {
                                                val px = charLeft + x * scale + dx
                                                val py = rowTop + y * scale + dy
                                                if (px in 0 until safeW && py in 0 until safeH) {
                                                    pixels[py * safeW + px] = color
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                return PixelDocument(safeW, safeH, pixels)
            }

            val belt = "$cleanText     "
            val beltWidthPx = (stepX * belt.length).coerceAtLeast(1)
            val top = ((safeH - 7 * scale) / 2).coerceAtLeast(0)
            val start = ((offsetColumns % beltWidthPx) + beltWidthPx) % beltWidthPx

            for (repeat in 0..1) {
                val baseX = -start + repeat * beltWidthPx
                belt.forEachIndexed { index, char ->
                    val left = baseX + index * stepX
                    if (left + stepX < 0 || left >= safeW) return@forEachIndexed
                    for (x in 0..4) {
                        val colMask = MarqueeFont.column(char, x)
                        for (y in 0..6) {
                            if ((colMask and (1 shl y)) != 0) {
                                for (dy in 0 until scale) {
                                    for (dx in 0 until scale) {
                                        val px = left + x * scale + dx
                                        val py = top + y * scale + dy
                                        if (px in 0 until safeW && py in 0 until safeH) {
                                            pixels[py * safeW + px] = color
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            return PixelDocument(safeW, safeH, pixels)
        }
    }
}