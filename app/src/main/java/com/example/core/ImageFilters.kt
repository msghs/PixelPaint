package com.example.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Direct port of all 13 image filters from scripts/image_filters.gd and curve LUT from curve_editor.gd.
 */
object ImageFilters {

    data class FilterSliderDef(
        val key: String,
        val label: String,
        val min: Float,
        val max: Float,
        val default: Float,
        val step: Float
    )

    data class FilterDef(
        val id: String,
        val title: String,
        val sliders: List<FilterSliderDef>
    )

    val ALL: List<FilterDef> = listOf(
        FilterDef("blur", "Blur", listOf(FilterSliderDef("radius", "Radius", 1f, 12f, 2f, 1f))),
        FilterDef("lens", "Lens Blur", listOf(
            FilterSliderDef("radius", "Radius", 1f, 10f, 3f, 1f),
            FilterSliderDef("highlight", "Highlights", 0f, 100f, 30f, 1f)
        )),
        FilterDef("tilt", "Tilt-Shift", listOf(
            FilterSliderDef("radius", "Radius", 1f, 12f, 3f, 1f),
            FilterSliderDef("pos", "Focus Position", 0f, 100f, 50f, 1f),
            FilterSliderDef("width", "Focus Width", 0f, 100f, 25f, 1f)
        )),
        FilterDef("gauss", "Gaussian Blur", listOf(FilterSliderDef("radius", "Radius", 1f, 16f, 3f, 1f))),
        FilterDef("motion", "Motion Blur", listOf(
            FilterSliderDef("distance", "Distance", 1f, 32f, 6f, 1f),
            FilterSliderDef("angle", "Angle", 0f, 180f, 0f, 1f)
        )),
        FilterDef("contrast", "Contrast", listOf(
            FilterSliderDef("bright", "Brightness", -100f, 100f, 0f, 1f),
            FilterSliderDef("contrast", "Contrast", -100f, 100f, 25f, 1f)
        )),
        FilterDef("curves", "Curves", emptyList()),
        FilterDef("levels", "Levels", listOf(
            FilterSliderDef("black", "Black", 0f, 254f, 0f, 1f),
            FilterSliderDef("gamma", "Gamma", 0.1f, 3.0f, 1.0f, 0.05f),
            FilterSliderDef("white", "White", 1f, 255f, 255f, 1f),
            FilterSliderDef("out_black", "Output Min", 0f, 255f, 0f, 1f),
            FilterSliderDef("out_white", "Output Max", 0f, 255f, 255f, 1f)
        )),
        FilterDef("hue", "Hue / Saturation", listOf(
            FilterSliderDef("hue", "Hue", -180f, 180f, 0f, 1f),
            FilterSliderDef("sat", "Saturation", -100f, 100f, 0f, 1f),
            FilterSliderDef("light", "Lightness", -100f, 100f, 0f, 1f)
        )),
        FilterDef("replace", "Replace Color", listOf(FilterSliderDef("tol", "Tolerance", 0f, 100f, 15f, 1f))),
        FilterDef("grey", "Greyscale", listOf(FilterSliderDef("amount", "Strength", 0f, 100f, 100f, 1f))),
        FilterDef("noise", "Noise", listOf(
            FilterSliderDef("amount", "Amount", 0f, 100f, 20f, 1f),
            FilterSliderDef("size", "Grain Size", 1f, 8f, 1f, 1f)
        )),
        FilterDef("mixer", "Camera Raw - Color Mixer", emptyList())
    )

    val MIX_NAMES = listOf("Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple", "Magenta")
    val MIX_COLORS = listOf(
        0xFFE5484D.toInt(), 0xFFF7821B.toInt(), 0xFFF5D90A.toInt(), 0xFF46A758.toInt(),
        0xFF12C2C2.toInt(), 0xFF3B72F0.toInt(), 0xFF8E4EC6.toInt(), 0xFFD6409F.toInt()
    )
    private val MIX_CENTERS = floatArrayOf(0f, 30f, 60f, 120f, 180f, 240f, 270f, 300f, 360f)

    fun apply(
        src: IntArray,
        w: Int,
        h: Int,
        id: String,
        params: Map<String, Float>,
        curvePoints: List<Pair<Float, Float>> = listOf(0f to 0f, 1f to 1f),
        replaceFrom: Int = 0xFFFF0000.toInt(),
        replaceTo: Int = 0xFF0000FF.toInt(),
        noiseMono: Boolean = true,
        mixerAdjust: List<FloatArray> = List(8) { FloatArray(3) }
    ): IntArray = when (id) {
        "blur" -> blur(src, w, h, (params["radius"] ?: 2f).toInt(), 1)
        "gauss" -> blur(src, w, h, (params["radius"] ?: 3f).toInt(), 3)
        "lens" -> lensBlur(src, w, h, (params["radius"] ?: 3f).toInt(), (params["highlight"] ?: 30f) / 100f)
        "tilt" -> tiltShift(src, w, h, (params["radius"] ?: 3f).toInt(), (params["pos"] ?: 50f) / 100f, (params["width"] ?: 25f) / 100f)
        "motion" -> motionBlur(src, w, h, (params["distance"] ?: 6f).toInt(), Math.toRadians((params["angle"] ?: 0f).toDouble()).toFloat())
        "contrast" -> contrast(src, (params["bright"] ?: 0f) / 100f, (params["contrast"] ?: 25f) / 100f)
        "curves" -> applyLut(src, buildCurveLut(curvePoints))
        "levels" -> levels(src, params)
        "hue" -> hsv(src, (params["hue"] ?: 0f) / 360f, (params["sat"] ?: 0f) / 100f, (params["light"] ?: 0f) / 100f)
        "replace" -> replaceColor(src, replaceFrom, replaceTo, (params["tol"] ?: 15f) / 100f)
        "grey" -> greyscale(src, (params["amount"] ?: 100f) / 100f)
        "noise" -> noise(src, w, h, (params["amount"] ?: 20f) / 100f, (params["size"] ?: 1f).toInt(), noiseMono)
        "mixer" -> mixer(src, mixerAdjust)
        else -> src.copyOf()
    }

    fun sampleCurve(points: List<Pair<Float, Float>>, x: Float): Float {
        if (points.isEmpty()) return x
        if (x <= points.first().first) return points.first().second
        if (x >= points.last().first) return points.last().second
        var i = 0
        while (i < points.lastIndex - 1 && x > points[i + 1].first) i++
        val a = points[i]
        val b = points[i + 1]
        val h = max(0.0001f, b.first - a.first)
        val d = (b.second - a.second) / h
        val ma = curveSlope(points, i, d)
        val mb = curveSlope(points, i + 1, d)
        val t = (x - a.first) / h
        val t2 = t * t
        val t3 = t2 * t
        return ((2 * t3 - 3 * t2 + 1) * a.second +
            (t3 - 2 * t2 + t) * h * ma +
            (-2 * t3 + 3 * t2) * b.second +
            (t3 - t2) * h * mb).coerceIn(0f, 1f)
    }

    private fun curveSlope(pts: List<Pair<Float, Float>>, i: Int, fallback: Float): Float {
        if (i <= 0 || i >= pts.lastIndex) return fallback
        val d0 = (pts[i].second - pts[i - 1].second) / max(0.0001f, pts[i].first - pts[i - 1].first)
        val d1 = (pts[i + 1].second - pts[i].second) / max(0.0001f, pts[i + 1].first - pts[i].first)
        return if (d0 * d1 <= 0f) 0f else 2f * d0 * d1 / (d0 + d1)
    }

    fun buildCurveLut(points: List<Pair<Float, Float>>): IntArray =
        IntArray(256) { i -> (sampleCurve(points, i / 255f) * 255f).roundToInt().coerceIn(0, 255) }

    private fun premul(src: IntArray): FloatArray {
        val f = FloatArray(src.size * 4)
        for (i in src.indices) {
            val c = src[i]
            val ai = (c ushr 24) and 0xFF
            val a = ai / 255f
            val o = i * 4
            f[o] = ((c ushr 16) and 0xFF) * a
            f[o + 1] = ((c ushr 8) and 0xFF) * a
            f[o + 2] = (c and 0xFF) * a
            f[o + 3] = ai.toFloat()
        }
        return f
    }

    private fun unpremul(f: FloatArray): IntArray {
        val count = f.size / 4
        val out = IntArray(count)
        for (i in 0 until count) {
            val o = i * 4
            val a = f[o + 3]
            if (a >= 0.5f) {
                val k = 255f / a
                val r = (f[o] * k).roundToInt().coerceIn(0, 255)
                val g = (f[o + 1] * k).roundToInt().coerceIn(0, 255)
                val b = (f[o + 2] * k).roundToInt().coerceIn(0, 255)
                val ai = a.roundToInt().coerceIn(0, 255)
                out[i] = (ai shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun boxPass(f: FloatArray, lines: Int, length: Int, lineStep: Int, step: Int, r: Int): FloatArray {
        val out = f.copyOf()
        val norm = 1f / (2 * r + 1)
        for (l in 0 until lines) {
            val base = l * lineStep
            for (c in 0 until 4) {
                var sum = 0f
                for (k in -r..r) {
                    sum += f[base + k.coerceIn(0, length - 1) * step + c]
                }
                for (x in 0 until length) {
                    out[base + x * step + c] = sum * norm
                    val addIdx = (x + r + 1).coerceIn(0, length - 1) * step + c
                    val subIdx = (x - r).coerceIn(0, length - 1) * step + c
                    sum += f[base + addIdx] - f[base + subIdx]
                }
            }
        }
        return out
    }

    private fun blur(src: IntArray, w: Int, h: Int, r: Int, passes: Int): IntArray {
        var f = premul(src)
        val rr = if (passes == 1) max(1, r) else max(1, (r * 0.6f).roundToInt())
        repeat(passes) {
            f = boxPass(f, h, w, w * 4, 4, rr)
            f = boxPass(f, w, h, 4, w * 4, rr)
        }
        return unpremul(f)
    }

    private fun lensBlur(src: IntArray, w: Int, h: Int, radius: Int, highlight: Float): IntArray {
        val r = max(1, radius)
        val f = premul(src)
        val pre = FloatArray((w + 1) * h * 5)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = (y * w + x) * 4
                val lum = (f[i] * 0.299f + f[i + 1] * 0.587f + f[i + 2] * 0.114f) / 255f
                val wg = 1f + highlight * 12f * lum.pow(4f)
                val p = (y * (w + 1) + x) * 5
                for (c in 0 until 4) pre[p + 5 + c] = pre[p + c] + f[i + c] * wg
                pre[p + 9] = pre[p + 4] + wg
            }
        }
        val span = IntArray(2 * r + 1) { idx ->
            val dy = idx - r
            sqrt((r * r - dy * dy).toFloat() + r * 0.8f).toInt()
        }
        val out = f.copyOf()
        for (y in 0 until h) {
            for (x in 0 until w) {
                var s0 = 0f; var s1 = 0f; var s2 = 0f; var s3 = 0f; var sw = 0f
                for (dy in -r..r) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) continue
                    val sp = span[dy + r]
                    val a = (yy * (w + 1) + max(0, x - sp)) * 5
                    val b = (yy * (w + 1) + min(w, x + sp + 1)) * 5
                    s0 += pre[b] - pre[a]
                    s1 += pre[b + 1] - pre[a + 1]
                    s2 += pre[b + 2] - pre[a + 2]
                    s3 += pre[b + 3] - pre[a + 3]
                    sw += pre[b + 4] - pre[a + 4]
                }
                if (sw > 0f) {
                    val o = (y * w + x) * 4
                    out[o] = s0 / sw; out[o + 1] = s1 / sw; out[o + 2] = s2 / sw; out[o + 3] = s3 / sw
                }
            }
        }
        return unpremul(out)
    }

    private fun tiltShift(src: IntArray, w: Int, h: Int, r: Int, pos: Float, width: Float): IntArray {
        val soft = blur(src, w, h, r, 3)
        val out = src.copyOf()
        val half = max(0f, width * h * 0.5f)
        val denom = max(1f, h * 0.25f)
        for (y in 0 until h) {
            val t = ((abs(y + 0.5f - pos * h) - half) / denom).coerceIn(0f, 1f)
            val rowOff = y * w
            for (x in 0 until w) {
                val c1 = src[rowOff + x]
                val c2 = soft[rowOff + x]
                val a = lerpInt((c1 ushr 24) and 0xFF, (c2 ushr 24) and 0xFF, t)
                val rr = lerpInt((c1 ushr 16) and 0xFF, (c2 ushr 16) and 0xFF, t)
                val gg = lerpInt((c1 ushr 8) and 0xFF, (c2 ushr 8) and 0xFF, t)
                val bb = lerpInt(c1 and 0xFF, c2 and 0xFF, t)
                out[rowOff + x] = (a shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
        }
        return out
    }

    private fun motionBlur(src: IntArray, w: Int, h: Int, dist: Int, angle: Float): IntArray {
        val d = max(1, dist)
        val f = premul(src)
        val out = f.copyOf()
        val dxBase = cos(angle.toDouble()).toFloat()
        val dyBase = sin(angle.toDouble()).toFloat()
        val offs = (0..d).map { k ->
            val t = k - d * 0.5f
            (dxBase * t).roundToInt() to (dyBase * t).roundToInt()
        }
        val n = offs.size.toFloat()
        for (y in 0 until h) {
            for (x in 0 until w) {
                var s0 = 0f; var s1 = 0f; var s2 = 0f; var s3 = 0f
                for ((ox, oy) in offs) {
                    val i = ((y + oy).coerceIn(0, h - 1) * w + (x + ox).coerceIn(0, w - 1)) * 4
                    s0 += f[i]; s1 += f[i + 1]; s2 += f[i + 2]; s3 += f[i + 3]
                }
                val o = (y * w + x) * 4
                out[o] = s0 / n; out[o + 1] = s1 / n; out[o + 2] = s2 / n; out[o + 3] = s3 / n
            }
        }
        return unpremul(out)
    }

    private fun applyLut(src: IntArray, lut: IntArray): IntArray = IntArray(src.size) { i ->
        val c = src[i]
        val a = c and 0xFF000000.toInt()
        val r = lut[(c ushr 16) and 0xFF]
        val g = lut[(c ushr 8) and 0xFF]
        val b = lut[c and 0xFF]
        a or (r shl 16) or (g shl 8) or b
    }

    private fun contrast(src: IntArray, bright: Float, contrast: Float): IntArray {
        val k = if (contrast <= 0f) 1f + contrast else 1f / max(0.02f, 1f - contrast)
        val lut = IntArray(256) { i ->
            ((i - 127.5f) * k + 127.5f + bright * 255f).roundToInt().coerceIn(0, 255)
        }
        return applyLut(src, lut)
    }

    private fun levels(src: IntArray, p: Map<String, Float>): IntArray {
        val lo = p["black"] ?: 0f
        val hi = max(lo + 1f, p["white"] ?: 255f)
        val gamma = max(0.1f, p["gamma"] ?: 1f)
        val ob = p["out_black"] ?: 0f
        val ow = p["out_white"] ?: 255f
        val lut = IntArray(256) { i ->
            val t = ((i - lo) / (hi - lo)).coerceIn(0f, 1f).pow(1f / gamma)
            (ob + (ow - ob) * t).roundToInt().coerceIn(0, 255)
        }
        return applyLut(src, lut)
    }

    private fun hsv(src: IntArray, hueShift: Float, satDelta: Float, light: Float): IntArray {
        val out = src.copyOf()
        val absL = abs(light)
        val goal = if (light > 0f) 1f else 0f
        val satMul = 1f + satDelta
        for (i in out.indices) {
            val c = out[i]
            val ai = (c ushr 24) and 0xFF
            if (ai == 0) continue
            val hsv = rgbToHsv(c)
            val n = hsvToArgb(hsv[0] + hueShift, (hsv[1] * satMul).coerceIn(0f, 1f), hsv[2], 1f)
            val nr = ((n ushr 16) and 0xFF) / 255f
            val ng = ((n ushr 8) and 0xFF) / 255f
            val nb = (n and 0xFF) / 255f
            val r = ((nr + (goal - nr) * absL) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = ((ng + (goal - ng) * absL) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val b = ((nb + (goal - nb) * absL) * 255f + 0.5f).toInt().coerceIn(0, 255)
            out[i] = (ai shl 24) or (r shl 16) or (g shl 8) or b
        }
        return out
    }

    private fun replaceColor(src: IntArray, from: Int, to: Int, tol: Float): IntArray {
        val out = src.copyOf()
        val fr = ((from ushr 16) and 0xFF) / 255f
        val fg = ((from ushr 8) and 0xFF) / 255f
        val fb = (from and 0xFF) / 255f
        val dr = ((to ushr 16) and 0xFF) / 255f - fr
        val dg = ((to ushr 8) and 0xFF) / 255f - fg
        val db = (to and 0xFF) / 255f - fb
        val thresh = tol + 0.002f
        for (i in out.indices) {
            val c = out[i]
            val ai = (c ushr 24) and 0xFF
            if (ai == 0) continue
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val diff = maxOf(abs(r - fr), abs(g - fg), abs(b - fb))
            if (diff <= thresh) {
                val rr = ((r + dr).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val gg = ((g + dg).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val bb = ((b + db).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                out[i] = (ai shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
        }
        return out
    }

    private fun greyscale(src: IntArray, amount: Float): IntArray = IntArray(src.size) { i ->
        val c = src[i]
        val a = c and 0xFF000000.toInt()
        val r = (c ushr 16) and 0xFF
        val g = (c ushr 8) and 0xFF
        val b = c and 0xFF
        val l = 0.299f * r + 0.587f * g + 0.114f * b
        val rr = (r + (l - r) * amount).roundToInt().coerceIn(0, 255)
        val gg = (g + (l - g) * amount).roundToInt().coerceIn(0, 255)
        val bb = (b + (l - b) * amount).roundToInt().coerceIn(0, 255)
        a or (rr shl 16) or (gg shl 8) or bb
    }

    private fun noise(src: IntArray, w: Int, h: Int, amount: Float, grainRaw: Int, mono: Boolean): IntArray {
        val grain = max(1, grainRaw)
        val rng = Random(1234)
        val gw = ceil(w.toFloat() / grain).toInt()
        val gh = ceil(h.toFloat() / grain).toInt()
        val table = FloatArray(gw * gh * 3)
        for (i in table.indices step 3) {
            val v = rng.nextFloat() * 2f - 1f
            table[i] = v
            table[i + 1] = if (mono) v else rng.nextFloat() * 2f - 1f
            table[i + 2] = if (mono) v else rng.nextFloat() * 2f - 1f
        }
        val power = amount * 128f
        val out = src.copyOf()
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = out[idx]
                val a = c and 0xFF000000.toInt()
                if (a == 0) continue
                val n = ((y / grain) * gw + (x / grain)) * 3
                val r = (((c ushr 16) and 0xFF) + table[n] * power).roundToInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) + table[n + 1] * power).roundToInt().coerceIn(0, 255)
                val b = ((c and 0xFF) + table[n + 2] * power).roundToInt().coerceIn(0, 255)
                out[idx] = a or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun mixer(src: IntArray, mix: List<FloatArray>): IntArray {
        val out = src.copyOf()
        val cache = HashMap<Int, Int>()
        for (i in out.indices) {
            val c = out[i]
            val a = c and 0xFF000000.toInt()
            if (a == 0) continue
            val rgb = c and 0x00FFFFFF
            val mapped = cache.getOrPut(rgb) { mixColor(rgb, mix) }
            out[i] = a or mapped
        }
        return out
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun mixColor(rgb: Int, mix: List<FloatArray>): Int {
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val hi = maxOf(r, g, b)
        val lo = minOf(r, g, b)
        val strength = smoothstep(0.04f, 0.20f, hi - lo)
        if (strength <= 0f) return rgb
        val hsv = rgbToHsv(0xFF000000.toInt() or rgb)
        val deg = hsv[0] * 360f
        var a = 0
        while (a < 7 && deg >= MIX_CENTERS[a + 1]) a++
        val t = (deg - MIX_CENTERS[a]) / (MIX_CENTERS[a + 1] - MIX_CENTERS[a])
        val ma = mix[a]
        val mb = mix[(a + 1) % 8]
        val ax = (ma[0] + (mb[0] - ma[0]) * t) * (strength / 100f)
        val ay = (ma[1] + (mb[1] - ma[1]) * t) * (strength / 100f)
        val az = (ma[2] + (mb[2] - ma[2]) * t) * (strength / 100f)
        if (ax == 0f && ay == 0f && az == 0f) return rgb
        var light = (hi + lo) * 0.5f
        var sat = (hi - lo) / max(0.0001f, 1f - abs(2f * light - 1f))
        val hue = hsv[0] + ax * 30f / 360f
        sat = (sat * (1f + ay)).coerceIn(0f, 1f)
        light = (light + az * 0.5f * if (az > 0f) (1f - light) else light).coerceIn(0f, 1f)
        val chroma = (1f - abs(2f * light - 1f)) * sat
        val v = light + chroma * 0.5f
        val sOut = if (v <= 0f) 0f else chroma / v
        return hsvToArgb(hue, sOut, v, 1f) and 0x00FFFFFF
    }

    private fun lerpInt(a: Int, b: Int, t: Float): Int =
        (a + (b - a) * t).roundToInt().coerceIn(0, 255)
}
