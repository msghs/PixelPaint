package com.example.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

/**
 * Port of scripts/palette_panel.gd presets and scripts/palette_io.gd formats:
 * PAL (JASC), GPL (GIMP), HEX, ASE (Adobe), ASE (Aseprite).
 */
object PaletteCatalog {
    val PRESETS: LinkedHashMap<String, List<Int>> = linkedMapOf(
        "PICO-8" to parseHexList("000000 1d2b53 7e2553 008751 ab5236 5f574f c2c3c7 fff1e8 ff004d ffa300 ffec27 00e436 29adff 83769c ff77a8 ffccaa"),
        "Sweetie 16" to parseHexList("1a1c2c 5d275d b13e53 ef7d57 ffcd75 a7f070 38b764 257179 29366f 3b5dc9 41a6f6 73eff7 f4f4f4 94b0c2 566c86 333c57"),
        "DawnBringer 16" to parseHexList("140c1c 442434 30346d 4e4a4e 854c30 346524 d04648 757161 597dce d27d2c 8595a1 6daa2c d2aa99 6dc2ca dad45e deeed6"),
        "DawnBringer 32" to parseHexList("000000 222034 45283c 663931 8f563b df7126 d9a066 eec39a fbf236 99e550 6abe30 37946e 4b692f 524b24 323c39 3f3f74 306082 5b6ee1 639bff 5fcde4 cbdbfc ffffff 9badb7 847e87 696a6a 595652 76428a ac3232 d95763 d77bba 8f974a 8a6f30"),
        "Apollo" to parseHexList("172038 253a5e 3c5e8b 4f8fba 73bed3 a4dddb 19332d 25562e 468232 75a743 a8ca58 d0da91 4d2b32 7a4841 ad7757 c09473 d7b594 e7d5b3 341c27 602c2c 884b2b be772b de9e41 e8c170 241527 411d31 752438 a53030 cf573c da863e 1e1d39 402751 7a367b a23e8c c65197 df84a5 090a14 10141f 151d28 202e37 394a50 577277 819796 a8b5b2 c7cfcc ebede9"),
        "Game Boy" to parseHexList("0f380f 306230 8bac0f 9bbc0f"),
        "CGA" to parseHexList("000000 0000aa 00aa00 00aaaa aa0000 aa00aa aa5500 aaaaaa 555555 5555ff 55ff55 55ffff ff5555 ff55ff ffff55 ffffff")
    )

    val FORMAT_NAMES = listOf("PAL (JASC)", "GPL (GIMP)", "HEX", "ASE (Adobe)", "ASE (Aseprite)")
    val FORMAT_EXT = listOf("pal", "gpl", "hex", "ase", "ase")

    private fun parseHexList(spec: String): List<Int> =
        spec.split(" ").filter { it.isNotBlank() }.map { parseHexColor(it) }

    fun parseHexColor(raw: String): Int {
        val h = raw.trim().removePrefix("#")
        return when (h.length) {
            6 -> 0xFF000000.toInt() or h.toInt(16)
            8 -> h.toLong(16).toInt()
            else -> 0xFF000000.toInt()
        }
    }

    fun encode(colors: List<Int>, fmt: Int): ByteArray = when (fmt) {
        0 -> buildString {
            append("JASC-PAL\n0100\n${colors.size}\n")
            val hasAlpha = colors.any { ((it ushr 24) and 0xFF) < 255 }
            for (c in colors) {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val a = (c ushr 24) and 0xFF
                append(if (hasAlpha) "$r $g $b $a\n" else "$r $g $b\n")
            }
        }.toByteArray(Charsets.UTF_8)

        1 -> buildString {
            val hasAlpha = colors.any { ((it ushr 24) and 0xFF) < 255 }
            append("GIMP Palette\n")
            if (hasAlpha) append("Channels: RGBA\n")
            append("#\n")
            for (c in colors) {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val a = (c ushr 24) and 0xFF
                append(if (hasAlpha) "$r $g $b $a\n" else "$r $g $b\n")
            }
        }.toByteArray(Charsets.UTF_8)

        2 -> buildString {
            for (c in colors) {
                val hasAlpha = ((c ushr 24) and 0xFF) < 255
                append(argbHex(c, hasAlpha)).append('\n')
            }
        }.toByteArray(Charsets.UTF_8)

        3 -> { // Adobe Swatch Exchange (big endian)
            val buf = ByteBuffer.allocate(12 + colors.size * 28).order(ByteOrder.BIG_ENDIAN)
            buf.put("ASEF".toByteArray(Charsets.US_ASCII))
            buf.putShort(1)
            buf.putShort(0)
            buf.putInt(colors.size)
            for (c in colors) {
                buf.putShort(1)
                buf.putInt(22)
                buf.putShort(1)
                buf.putShort(0)
                buf.put("RGB ".toByteArray(Charsets.US_ASCII))
                buf.putFloat(((c ushr 16) and 0xFF) / 255f)
                buf.putFloat(((c ushr 8) and 0xFF) / 255f)
                buf.putFloat((c and 0xFF) / 255f)
                buf.putShort(2)
            }
            buf.array()
        }

        4 -> { // Aseprite 1x1 file with palette chunk 0x2019
            val chunk = 26 + 6 * colors.size
            val total = 128 + 16 + chunk
            val buf = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(total)
            buf.putShort(0xA5E0.toShort())
            buf.putShort(1); buf.putShort(1); buf.putShort(1); buf.putShort(32)
            buf.putInt(1)
            buf.position(128)
            buf.putInt(16 + chunk)
            buf.putShort(0xF1FA.toShort())
            buf.putShort(1); buf.putShort(100); buf.putShort(0)
            buf.putInt(1)
            buf.putInt(chunk)
            buf.putShort(0x2019)
            buf.putInt(colors.size)
            buf.putInt(0)
            buf.putInt(max(0, colors.size - 1))
            buf.putLong(0L)
            for (c in colors) {
                buf.putShort(0)
                buf.put(((c ushr 16) and 0xFF).toByte())
                buf.put(((c ushr 8) and 0xFF).toByte())
                buf.put((c and 0xFF).toByte())
                buf.put(((c ushr 24) and 0xFF).toByte())
            }
            buf.array()
        }

        else -> ByteArray(0)
    }

    fun decode(data: ByteArray): List<Int> {
        if (data.size < 6) return emptyList()
        val out = mutableListOf<Int>()
        // ASE (Adobe)
        if (String(data, 0, 4, Charsets.US_ASCII) == "ASEF") {
            val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
            buf.position(8)
            val count = buf.int
            repeat(count) {
                if (buf.remaining() < 6) return out
                val kind = buf.short.toInt() and 0xFFFF
                val len = buf.int
                val next = buf.position() + len
                if (kind == 1 && buf.remaining() >= 6) {
                    val nameLen = buf.short.toInt() and 0xFFFF
                    buf.position((buf.position() + nameLen * 2).coerceAtMost(data.size))
                    if (buf.remaining() >= 4) {
                        val modelBytes = ByteArray(4)
                        buf.get(modelBytes)
                        val model = String(modelBytes, Charsets.US_ASCII)
                        if (model == "RGB " && buf.remaining() >= 12) {
                            val r = (buf.float * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val g = (buf.float * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val b = (buf.float * 255f + 0.5f).toInt().coerceIn(0, 255)
                            out.add(0xFF000000.toInt() or (r shl 16) or (g shl 8) or b)
                        } else if (model == "Gray" && buf.remaining() >= 4) {
                            val gv = (buf.float * 255f + 0.5f).toInt().coerceIn(0, 255)
                            out.add(0xFF000000.toInt() or (gv shl 16) or (gv shl 8) or gv)
                        }
                    }
                }
                buf.position(next.coerceIn(0, data.size))
            }
            return out
        }
        // ASE (Aseprite)
        if (data.size > 144) {
            val le = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            if ((le.getShort(4).toInt() and 0xFFFF) == 0xA5E0) {
                val frameEnd = minOf(data.size, 128 + le.getInt(128))
                var pos = 144
                while (pos + 26 <= frameEnd) {
                    val chunkSize = le.getInt(pos)
                    val type = le.getShort(pos + 4).toInt() and 0xFFFF
                    if (type == 0x2019) {
                        val first = le.getInt(pos + 10)
                        val last = le.getInt(pos + 14)
                        le.position(pos + 26)
                        for (i in first..last) {
                            if (le.remaining() < 6) break
                            val flags = le.short.toInt() and 0xFFFF
                            val r = le.get().toInt() and 0xFF
                            val g = le.get().toInt() and 0xFF
                            val b = le.get().toInt() and 0xFF
                            val a = le.get().toInt() and 0xFF
                            out.add((a shl 24) or (r shl 16) or (g shl 8) or b)
                            if (flags and 1 != 0 && le.remaining() >= 2) {
                                val skip = le.short.toInt() and 0xFFFF
                                le.position((le.position() + skip).coerceAtMost(data.size))
                            }
                        }
                        break
                    }
                    if (chunkSize < 6) break
                    pos += chunkSize
                }
                return out
            }
        }
        // Text formats: JASC-PAL, GIMP Palette, HEX
        val lines = String(data, Charsets.UTF_8).replace("\r", "").split("\n")
        val header = lines.firstOrNull()?.trim() ?: ""
        if (header == "JASC-PAL" || header == "GIMP Palette") {
            val hasRgba = header == "JASC-PAL" || lines.any { it.contains("Channels: RGBA") }
            val start = if (header == "JASC-PAL") 3 else 1
            for (i in start until lines.size) {
                val p = lines[i].replace('\t', ' ').trim().split(Regex("\\s+"))
                if (p.size < 3) continue
                val r = p[0].toIntOrNull() ?: continue
                val g = p[1].toIntOrNull() ?: continue
                val b = p[2].toIntOrNull() ?: continue
                val a = if (p.size > 3 && hasRgba) p[3].toIntOrNull() ?: 255 else 255
                out.add((a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255))
            }
            return out
        }
        for (line in lines) {
            val h = line.trim().removePrefix("#")
            if ((h.length == 6 || h.length == 8) && h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                out.add(parseHexColor(h))
            }
        }
        return out
    }
}
