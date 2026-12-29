package com.example.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Multi-format import/export helpers covering PNG (with ColorProfile chunk tags),
 * JPG/WebP, pixel-rectangle SVG export, and OpenRaster (.ora) layered ZIP export/import,
 * plus sprite-sheet packing and nearest/bilinear resizing.
 */
object FileFormats {

    fun pixelsToBitmap(pixels: IntArray, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    }

    fun bitmapToPixels(bmp: Bitmap): IntArray {
        val argb = if (bmp.config == Bitmap.Config.ARGB_8888) bmp else bmp.copy(Bitmap.Config.ARGB_8888, false)
        val out = IntArray(argb.width * argb.height)
        argb.getPixels(out, 0, argb.width, 0, 0, argb.width, argb.height)
        if (argb !== bmp) argb.recycle()
        return out
    }

    fun decodeImageBytes(bytes: ByteArray): Pair<Pair<Int, Int>, IntArray>? {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val w = bmp.width
        val h = bmp.height
        val px = bitmapToPixels(bmp)
        bmp.recycle()
        return (w to h) to px
    }

    fun encodePng(pixels: IntArray, w: Int, h: Int, colorProfileIdx: Int = 0): ByteArray {
        val bmp = pixelsToBitmap(pixels, w, h)
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
        bmp.recycle()
        return tagPngColorProfile(baos.toByteArray(), colorProfileIdx)
    }

    fun encodeJpeg(pixels: IntArray, w: Int, h: Int, quality: Int = 92): ByteArray {
        val bmp = pixelsToBitmap(pixels, w, h)
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    @Suppress("DEPRECATION")
    fun encodeWebp(pixels: IntArray, w: Int, h: Int): ByteArray {
        val bmp = pixelsToBitmap(pixels, w, h)
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.WEBP, 100, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    /** Exact port of scripts/color_profile.gd PNG chunk injector (sRGB / Display P3 cICP / Adobe RGB gAMA+cHRM). */
    fun tagPngColorProfile(png: ByteArray, profile: Int): ByteArray {
        if (png.size < 33) return png
        val extra = ByteArrayOutputStream()
        when (profile) {
            1 -> extra.write(pngChunk("cICP", byteArrayOf(12, 13, 0, 1)))
            2 -> {
                extra.write(pngChunk("gAMA", u32Bytes(45471)))
                extra.write(pngChunk("cHRM", u32Bytes(31270, 32900, 64000, 33000, 21000, 71000, 15000, 6000)))
            }
            else -> extra.write(pngChunk("sRGB", byteArrayOf(0)))
        }
        val out = ByteArrayOutputStream(png.size + extra.size())
        out.write(png, 0, 33)
        out.write(extra.toByteArray())
        out.write(png, 33, png.size - 33)
        return out.toByteArray()
    }

    private fun u32Bytes(vararg values: Int): ByteArray {
        val bb = ByteBuffer.allocate(values.size * 4)
        for (v in values) bb.putInt(v)
        return bb.array()
    }

    private fun pngChunk(type: String, data: ByteArray): ByteArray {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        val bb = ByteBuffer.allocate(12 + data.size)
        bb.putInt(data.size)
        bb.put(typeBytes)
        bb.put(data)
        bb.putInt(crc)
        return bb.array()
    }

    /** Pixel-rectangle SVG export preserving exact PixelPaint X behavior. */
    fun encodeSvg(pixels: IntArray, w: Int, h: Int): ByteArray = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""")
        append('\n')
        append("""<svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $w $h" shape-rendering="crispEdges">""")
        append('\n')
        for (y in 0 until h) {
            var x = 0
            while (x < w) {
                val c = pixels[y * w + x]
                val a = (c ushr 24) and 0xFF
                if (a == 0) { x++; continue }
                var run = 1
                while (x + run < w && pixels[y * w + x + run] == c) run++
                val hex = "#%02X%02X%02X".format((c ushr 16) and 0xFF, (c ushr 8) and 0xFF, c and 0xFF)
                val opAttr = if (a < 255) """ fill-opacity="${"%.3f".format(a / 255f)}"""" else ""
                append("""<rect x="$x" y="$y" width="$run" height="1" fill="$hex"$opAttr/>""")
                append('\n')
                x += run
            }
        }
        append("</svg>\n")
    }.toByteArray(Charsets.UTF_8)

    /** OpenRaster (.ora) layered ZIP export. */
    fun encodeOra(layers: List<PixelLayer>, w: Int, h: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("mimetype"))
            zos.write("image/openraster".toByteArray(Charsets.US_ASCII))
            zos.closeEntry()

            val stackXml = StringBuilder()
            stackXml.append("""<?xml version='1.0' encoding='UTF-8'?>""").append('\n')
            stackXml.append("""<image version="0.0.3" w="$w" h="$h">""").append('\n')
            stackXml.append("""<stack>""").append('\n')
            val rasterLayers = layers.filter { !it.isFolder }.reversed()
            rasterLayers.forEachIndexed { idx, layer ->
                val src = "data/layer_$idx.png"
                val vis = if (layer.visible) "visible" else "hidden"
                val safeName = layer.name.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
                stackXml.append("""<layer name="$safeName" src="$src" opacity="${layer.opacity}" visibility="$vis" />""").append('\n')
                zos.putNextEntry(ZipEntry(src))
                zos.write(encodePng(layer.pixels, w, h, 0))
                zos.closeEntry()
            }
            stackXml.append("</stack></image>\n")
            zos.putNextEntry(ZipEntry("stack.xml"))
            zos.write(stackXml.toString().toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val merged = CanvasBlend.compositeLayers(layers, w, h, false)
            zos.putNextEntry(ZipEntry("mergedimage.png"))
            zos.write(encodePng(merged, w, h, 0))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    /** Basic OpenRaster (.ora) importer reading mergedimage.png or data/layer_*.png entries. */
    fun decodeOra(bytes: ByteArray): Pair<Pair<Int, Int>, List<PixelLayer>>? {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    files[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val layerEntries = files.keys.filter { it.startsWith("data/") && it.endsWith(".png") }.sorted()
        if (layerEntries.isNotEmpty()) {
            val layers = mutableListOf<PixelLayer>()
            var w = 0
            var h = 0
            layerEntries.reversed().forEachIndexed { idx, name ->
                val decoded = decodeImageBytes(files[name]!!) ?: return@forEachIndexed
                if (w == 0) { w = decoded.first.first; h = decoded.first.second }
                val px = if (decoded.first.first == w && decoded.first.second == h) decoded.second
                else resizeNearest(decoded.second, decoded.first.first, decoded.first.second, w, h)
                layers.add(PixelLayer(id = 10 + idx, name = "Layer ${idx + 1}", width = w, height = h, pixels = px))
            }
            if (layers.isNotEmpty()) return (w to h) to layers
        }
        val merged = files["mergedimage.png"]?.let { decodeImageBytes(it) } ?: return null
        val (dims, px) = merged
        return dims to listOf(PixelLayer(id = 10, name = "Layer 1", width = dims.first, height = dims.second, pixels = px))
    }

    fun resizeNearest(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        val out = IntArray(dw * dh)
        for (y in 0 until dh) {
            val sy = (y * sh / max(1, dh)).coerceIn(0, sh - 1)
            for (x in 0 until dw) {
                val sx = (x * sw / max(1, dw)).coerceIn(0, sw - 1)
                out[y * dw + x] = src[sy * sw + sx]
            }
        }
        return out
    }

    fun resizeFiltered(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int, smooth: Boolean): IntArray {
        if (!smooth) return resizeNearest(src, sw, sh, dw, dh)
        val bmp = pixelsToBitmap(src, sw, sh)
        val scaled = Bitmap.createScaledBitmap(bmp, dw, dh, true)
        val out = bitmapToPixels(scaled)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return out
    }

    fun packSpriteSheet(frames: List<IntArray>, fw: Int, fh: Int, colsRaw: Int, scale: Int): Pair<Pair<Int, Int>, IntArray> {
        val cols = colsRaw.coerceIn(1, max(1, frames.size))
        val rows = ceil(frames.size.toFloat() / cols).toInt().coerceAtLeast(1)
        val sw = fw * scale
        val sh = fh * scale
        val sheetW = sw * cols
        val sheetH = sh * rows
        val bmp = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { isFilterBitmap = false }
        frames.forEachIndexed { idx, px ->
            val fb = pixelsToBitmap(px, fw, fh)
            val dx = (idx % cols) * sw
            val dy = (idx / cols) * sh
            canvas.drawBitmap(fb, Rect(0, 0, fw, fh), Rect(dx, dy, dx + sw, dy + sh), paint)
            fb.recycle()
        }
        val out = bitmapToPixels(bmp)
        bmp.recycle()
        return (sheetW to sheetH) to out
    }

    fun drawTextOnPixels(
        w: Int,
        h: Int,
        text: String,
        fontSizePx: Float,
        argb: Int
    ): Pair<Pair<Int, Int>, IntArray>? {
        if (text.isBlank()) return null
        val paint = Paint().apply {
            isAntiAlias = false
            color = argb
            textSize = fontSizePx.coerceIn(6f, 256f)
        }
        val lines = text.split("\n")
        val maxW = lines.maxOfOrNull { paint.measureText(it) }?.roundToInt()?.coerceAtLeast(1) ?: 1
        val fm = paint.fontMetrics
        val lineH = (fm.descent - fm.ascent).roundToInt().coerceAtLeast(1)
        val tw = maxW.coerceAtMost(w * 2).coerceAtLeast(1)
        val th = (lineH * lines.size).coerceAtMost(h * 2).coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        lines.forEachIndexed { idx, line ->
            canvas.drawText(line, 0f, -fm.ascent + idx * lineH, paint)
        }
        val px = bitmapToPixels(bmp)
        bmp.recycle()
        return (tw to th) to px
    }
}
