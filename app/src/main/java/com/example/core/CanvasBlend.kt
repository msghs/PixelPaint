package com.example.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Direct port of scripts/canvas_blend.gd:
 * All 28 ibisPaint X blend modes + fast IntArray ARGB compositing with clipping masks.
 */
object CanvasBlend {

    private fun lum(r: Float, g: Float, b: Float): Float = 0.299f * r + 0.587f * g + 0.114f * b

    private fun clipColor(r: Float, g: Float, b: Float): FloatArray {
        val l = lum(r, g, b)
        val n = min(r, min(g, b))
        val x = max(r, max(g, b))
        var rr = r
        var gg = g
        var bb = b
        if (n < 0f && l != n) {
            rr = l + ((rr - l) * l) / (l - n)
            gg = l + ((gg - l) * l) / (l - n)
            bb = l + ((bb - l) * l) / (l - n)
        }
        if (x > 1f && x != l) {
            rr = l + ((rr - l) * (1f - l)) / (x - l)
            gg = l + ((gg - l) * (1f - l)) / (x - l)
            bb = l + ((bb - l) * (1f - l)) / (x - l)
        }
        return floatArrayOf(rr.coerceIn(0f, 1f), gg.coerceIn(0f, 1f), bb.coerceIn(0f, 1f))
    }

    private fun setLum(r: Float, g: Float, b: Float, l: Float): FloatArray {
        val d = l - lum(r, g, b)
        return clipColor(r + d, g + d, b + d)
    }

    private fun sat(r: Float, g: Float, b: Float): Float =
        max(r, max(g, b)) - min(r, min(g, b))

    private fun setSat(r: Float, g: Float, b: Float, s: Float): FloatArray {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        if (mx == mn) return floatArrayOf(0f, 0f, 0f)
        val inv = s / (mx - mn)
        return floatArrayOf((r - mn) * inv, (g - mn) * inv, (b - mn) * inv)
    }

    fun blendChannel(d: Float, s: Float, mode: Int): Float = when (mode) {
        1 -> min(d, s)
        2 -> d * s
        3 -> if (s <= 0.001f) 0f else (1f - (1f - d) / s).coerceIn(0f, 1f)
        4 -> (d + s - 1f).coerceIn(0f, 1f)
        6 -> max(d, s)
        7 -> 1f - (1f - d) * (1f - s)
        8 -> if (s >= 0.999f) 1f else (d / (1f - s)).coerceIn(0f, 1f)
        9, 10 -> (d + s).coerceIn(0f, 1f)
        12 -> if (d < 0.5f) 2f * d * s else 1f - 2f * (1f - d) * (1f - s)
        13 -> if (s < 0.5f) {
            2f * d * s + d * d * (1f - 2f * s)
        } else {
            sqrt(max(0f, d)) * (2f * s - 1f) + 2f * d * (1f - s)
        }
        14 -> if (s < 0.5f) 2f * d * s else 1f - 2f * (1f - d) * (1f - s)
        15 -> if (s < 0.5f) {
            if (s <= 0.001f) 0f else (1f - (1f - d) / (2f * s)).coerceIn(0f, 1f)
        } else {
            if (s >= 0.999f) 1f else (d / (2f * (1f - s))).coerceIn(0f, 1f)
        }
        16 -> (d + 2f * s - 1f).coerceIn(0f, 1f)
        17 -> if (s < 0.5f) min(d, 2f * s) else max(d, 2f * (s - 0.5f))
        18 -> if (d + s < 1f) 0f else 1f
        19 -> 1f - d
        20 -> abs(d - s)
        21 -> d + s - 2f * d * s
        22 -> (d - s).coerceIn(0f, 1f)
        23 -> if (s <= 0.001f) 1f else (d / s).coerceIn(0f, 1f)
        else -> s
    }

    fun blendPixel(dstArgb: Int, srcArgb: Int, blendMode: Int, opacity: Float): Int {
        val rawSa = (srcArgb ushr 24) and 0xFF
        if (rawSa == 0 || opacity <= 0f) return dstArgb
        val sa = (rawSa / 255f) * opacity
        if (sa <= 0f) return dstArgb

        val da = ((dstArgb ushr 24) and 0xFF) / 255f
        val sr = ((srcArgb ushr 16) and 0xFF) / 255f
        val sg = ((srcArgb ushr 8) and 0xFF) / 255f
        val sb = (srcArgb and 0xFF) / 255f
        val dr = ((dstArgb ushr 16) and 0xFF) / 255f
        val dg = ((dstArgb ushr 8) and 0xFF) / 255f
        val db = (dstArgb and 0xFF) / 255f

        var br = sr
        var bg = sg
        var bb = sb
        when (blendMode) {
            0 -> Unit
            5 -> if (lum(sr, sg, sb) >= lum(dr, dg, db)) { br = dr; bg = dg; bb = db }
            11 -> if (lum(sr, sg, sb) <= lum(dr, dg, db)) { br = dr; bg = dg; bb = db }
            24 -> {
                val s = setSat(sr, sg, sb, sat(dr, dg, db))
                val c = setLum(s[0], s[1], s[2], lum(dr, dg, db))
                br = c[0]; bg = c[1]; bb = c[2]
            }
            25 -> {
                val s = setSat(dr, dg, db, sat(sr, sg, sb))
                val c = setLum(s[0], s[1], s[2], lum(dr, dg, db))
                br = c[0]; bg = c[1]; bb = c[2]
            }
            26 -> {
                val c = setLum(sr, sg, sb, lum(dr, dg, db))
                br = c[0]; bg = c[1]; bb = c[2]
            }
            27 -> {
                val c = setLum(dr, dg, db, lum(sr, sg, sb))
                br = c[0]; bg = c[1]; bb = c[2]
            }
            else -> {
                br = blendChannel(dr, sr, blendMode)
                bg = blendChannel(dg, sg, blendMode)
                bb = blendChannel(db, sb, blendMode)
            }
        }

        val invA = 1f - sa
        val outA = sa + da * invA
        if (outA <= 0f) return 0
        val invOut = 1f / outA
        val dstW = da * invA
        val outR = (((br * sa + dr * dstW) * invOut) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val outG = (((bg * sa + dg * dstW) * invOut) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val outB = (((bb * sa + db * dstW) * invOut) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val outAi = (outA * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (outAi shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    fun compositeLayers(
        layers: List<PixelLayer>,
        w: Int,
        h: Int,
        whiteBg: Boolean,
        outBuffer: IntArray = IntArray(w * h)
    ): IntArray {
        val count = w * h
        outBuffer.fill(if (whiteBg) 0xFFFFFFFF.toInt() else 0x00000000)
        val visible = layers.filter { !it.isFolder && LayerManager.isLayerEffectivelyVisible(layers, it) }
        for (li in visible.indices) {
            val layer = visible[li]
            val src = layer.pixels
            val mode = layer.blend
            val op = layer.opacity
            if (op <= 0f) continue
            val isClipped = layer.clipped
            var baseLayer: PixelLayer? = null
            if (isClipped) {
                for (bi in li - 1 downTo 0) {
                    if (!visible[bi].clipped) {
                        baseLayer = visible[bi]
                        break
                    }
                }
                if (baseLayer == null) continue
            }
            val basePixels = baseLayer?.pixels
            val baseOp = baseLayer?.opacity ?: 1f
            val limit = min(count, src.size)
            for (i in 0 until limit) {
                val sp = src[i]
                if ((sp ushr 24) == 0) continue
                val effOp = if (isClipped && basePixels != null) {
                    op * (((basePixels[i] ushr 24) and 0xFF) / 255f) * baseOp
                } else op
                if (effOp <= 0f) continue
                outBuffer[i] = blendPixel(outBuffer[i], sp, mode, effOp)
            }
        }
        return outBuffer
    }
}
