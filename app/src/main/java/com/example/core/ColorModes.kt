package com.example.core

import kotlin.math.roundToInt

/**
 * Port of scripts/color_modes.gd and scripts/indexed.gd (median-cut auto-palette).
 */
object ColorModes {

    fun toGray(argb: Int): Int {
        val a = argb and 0xFF000000.toInt()
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val v = (0.299f * r + 0.587f * g + 0.114f * b + 0.5f).toInt().coerceIn(0, 255)
        return a or (v shl 16) or (v shl 8) or v
    }

    fun toCmykSimulated(argb: Int): Int {
        val a = argb and 0xFF000000.toInt()
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val k = 1f - maxOf(r, g, b)
        val d = maxOf(0.0001f, 1f - k)
        val amounts = floatArrayOf((1f - r - k) / d, (1f - g - k) / d, (1f - b - k) / d, k)
        val inks = arrayOf(
            floatArrayOf(0.0f, 0.68f, 0.94f),
            floatArrayOf(0.93f, 0.0f, 0.55f),
            floatArrayOf(1.0f, 0.95f, 0.0f),
            floatArrayOf(0.14f, 0.12f, 0.13f)
        )
        var outR = 1f
        var outG = 1f
        var outB = 1f
        for (i in 0 until 4) {
            val t = amounts[i].coerceIn(0f, 1f)
            outR *= 1f + (inks[i][0] - 1f) * t
            outG *= 1f + (inks[i][1] - 1f) * t
            outB *= 1f + (inks[i][2] - 1f) * t
        }
        val ri = (outR * 255f + 0.5f).toInt().coerceIn(0, 255)
        val gi = (outG * 255f + 0.5f).toInt().coerceIn(0, 255)
        val bi = (outB * 255f + 0.5f).toInt().coerceIn(0, 255)
        return a or (ri shl 16) or (gi shl 8) or bi
    }

    fun nearestInPalette(argb: Int, palette: List<Int>): Int {
        if (palette.isEmpty()) return argb
        val a = argb and 0xFF000000.toInt()
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        var best = Int.MAX_VALUE
        var found = palette[0]
        for (p in palette) {
            val dr = r - ((p ushr 16) and 0xFF)
            val dg = g - ((p ushr 8) and 0xFF)
            val db = b - (p and 0xFF)
            val dist = 2 * dr * dr + 4 * dg * dg + 3 * db * db
            if (dist < best) {
                best = dist
                found = p
            }
        }
        return a or (found and 0x00FFFFFF)
    }

    fun applyModeToPixels(pixels: IntArray, mode: ColorMode, palette: List<Int>, cache: HashMap<Int, Int>) {
        if (mode == ColorMode.RGB) return
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = c and 0xFF000000.toInt()
            if (a == 0) continue
            val rgb = c and 0x00FFFFFF
            val mapped = cache.getOrPut(rgb) {
                when (mode) {
                    ColorMode.GRAY -> toGray(0xFF000000.toInt() or rgb) and 0x00FFFFFF
                    ColorMode.CMYK -> toCmykSimulated(0xFF000000.toInt() or rgb) and 0x00FFFFFF
                    ColorMode.INDEXED -> nearestInPalette(0xFF000000.toInt() or rgb, palette) and 0x00FFFFFF
                    ColorMode.RGB -> rgb
                }
            }
            pixels[i] = a or mapped
        }
    }

    fun medianCutPalette(images: List<IntArray>, count: Int): List<Int> {
        val hist = HashMap<Int, Int>()
        for (img in images) {
            for (c in img) {
                if ((c ushr 24) > 0) {
                    val rgb = c and 0x00FFFFFF
                    hist[rgb] = (hist[rgb] ?: 0) + 1
                }
            }
        }
        if (hist.isEmpty()) return emptyList()
        val boxes = mutableListOf(hist.keys.toMutableList())
        while (boxes.size < count) {
            var bestIdx = -1
            var bestRange = 0
            var bestShift = 0
            for (bi in boxes.indices) {
                val box = boxes[bi]
                if (box.size <= 1) continue
                for (shift in intArrayOf(16, 8, 0)) {
                    var lo = 255
                    var hi = 0
                    for (k in box) {
                        val v = (k ushr shift) and 0xFF
                        if (v < lo) lo = v
                        if (v > hi) hi = v
                    }
                    if (hi - lo > bestRange) {
                        bestRange = hi - lo
                        bestIdx = bi
                        bestShift = shift
                    }
                }
            }
            if (bestIdx < 0) break
            val box = boxes[bestIdx]
            box.sortBy { (it ushr bestShift) and 0xFF }
            val mid = box.size / 2
            boxes[bestIdx] = box.subList(0, mid).toMutableList()
            boxes.add(box.subList(mid, box.size).toMutableList())
        }
        return boxes.map { box ->
            var sumR = 0.0
            var sumG = 0.0
            var sumB = 0.0
            var total = 0.0
            for (k in box) {
                val w = (hist[k] ?: 1).toDouble()
                sumR += ((k ushr 16) and 0xFF) * w
                sumG += ((k ushr 8) and 0xFF) * w
                sumB += (k and 0xFF) * w
                total += w
            }
            val r = (sumR / total).roundToInt().coerceIn(0, 255)
            val g = (sumG / total).roundToInt().coerceIn(0, 255)
            val b = (sumB / total).roundToInt().coerceIn(0, 255)
            0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
        }
    }
}
