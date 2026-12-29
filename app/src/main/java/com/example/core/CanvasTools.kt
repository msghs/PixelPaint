package com.example.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Direct port of scripts/canvas_tools.gd:
 * Flood fill O(W*H), Bayer 4x4 dither matrix, shape outlines, Bresenham lines,
 * Pixel-Perfect L-corner filter, De Casteljau Bezier curves, polygon hit test, Aseprite line snap.
 */
object CanvasTools {

    private val BAYER_4X4 = arrayOf(
        floatArrayOf(0f / 16f, 8f / 16f, 2f / 16f, 10f / 16f),
        floatArrayOf(12f / 16f, 4f / 16f, 14f / 16f, 6f / 16f),
        floatArrayOf(3f / 16f, 11f / 16f, 1f / 16f, 9f / 16f),
        floatArrayOf(15f / 16f, 7f / 16f, 13f / 16f, 5f / 16f)
    )

    fun bayerThreshold(x: Int, y: Int): Float =
        BAYER_4X4[((y % 4) + 4) % 4][((x % 4) + 4) % 4]

    fun colorsClose(c1: Int, c2: Int, tolerance: Float): Boolean {
        if (tolerance <= 0.001f) return c1 == c2
        val a1 = ((c1 ushr 24) and 0xFF) / 255f
        val a2 = ((c2 ushr 24) and 0xFF) / 255f
        val r1 = ((c1 ushr 16) and 0xFF) / 255f
        val r2 = ((c2 ushr 16) and 0xFF) / 255f
        val g1 = ((c1 ushr 8) and 0xFF) / 255f
        val g2 = ((c2 ushr 8) and 0xFF) / 255f
        val b1 = (c1 and 0xFF) / 255f
        val b2 = (c2 and 0xFF) / 255f
        val diff = maxOf(abs(r1 - r2), abs(g1 - g2), abs(b1 - b2), abs(a1 - a2))
        return diff <= tolerance + 0.002f
    }

    fun floodFill(
        pixels: IntArray,
        w: Int,
        h: Int,
        sx: Int,
        sy: Int,
        replacement: Int,
        isSelected: (Int, Int) -> Boolean
    ): Boolean {
        if (sx < 0 || sy < 0 || sx >= w || sy >= h) return false
        if (!isSelected(sx, sy)) return false
        val target = pixels[sy * w + sx]
        if (target == replacement) return false

        val total = w * h
        val visited = BooleanArray(total)
        val qx = IntArray(total)
        val qy = IntArray(total)
        var head = 0
        var tail = 0
        qx[tail] = sx
        qy[tail] = sy
        tail++
        visited[sy * w + sx] = true

        while (head < tail) {
            val cx = qx[head]
            val cy = qy[head]
            head++
            pixels[cy * w + cx] = replacement

            if (cx + 1 < w) {
                val idx = cy * w + (cx + 1)
                if (!visited[idx] && isSelected(cx + 1, cy) && pixels[idx] == target) {
                    visited[idx] = true; qx[tail] = cx + 1; qy[tail] = cy; tail++
                }
            }
            if (cx - 1 >= 0) {
                val idx = cy * w + (cx - 1)
                if (!visited[idx] && isSelected(cx - 1, cy) && pixels[idx] == target) {
                    visited[idx] = true; qx[tail] = cx - 1; qy[tail] = cy; tail++
                }
            }
            if (cy + 1 < h) {
                val idx = (cy + 1) * w + cx
                if (!visited[idx] && isSelected(cx, cy + 1) && pixels[idx] == target) {
                    visited[idx] = true; qx[tail] = cx; qy[tail] = cy + 1; tail++
                }
            }
            if (cy - 1 >= 0) {
                val idx = (cy - 1) * w + cx
                if (!visited[idx] && isSelected(cx, cy - 1) && pixels[idx] == target) {
                    visited[idx] = true; qx[tail] = cx; qy[tail] = cy - 1; tail++
                }
            }
        }
        return true
    }

    fun magicWand(
        pixels: IntArray,
        w: Int,
        h: Int,
        sx: Int,
        sy: Int,
        tolerance: Float,
        contiguous: Boolean
    ): Set<IntPoint> {
        if (sx < 0 || sy < 0 || sx >= w || sy >= h) return emptySet()
        val target = pixels[sy * w + sx]
        val out = HashSet<IntPoint>()
        if (!contiguous) {
            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (colorsClose(pixels[y * w + x], target, tolerance)) {
                        out.add(IntPoint(x, y))
                    }
                }
            }
            return out
        }
        val total = w * h
        val visited = BooleanArray(total)
        val qx = IntArray(total)
        val qy = IntArray(total)
        var head = 0
        var tail = 0
        qx[tail] = sx; qy[tail] = sy; tail++
        visited[sy * w + sx] = true
        while (head < tail) {
            val cx = qx[head]; val cy = qy[head]; head++
            out.add(IntPoint(cx, cy))
            val dirs = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
            for ((dx, dy) in dirs) {
                val nx = cx + dx; val ny = cy + dy
                if (nx in 0 until w && ny in 0 until h) {
                    val idx = ny * w + nx
                    if (!visited[idx] && colorsClose(pixels[idx], target, tolerance)) {
                        visited[idx] = true; qx[tail] = nx; qy[tail] = ny; tail++
                    }
                }
            }
        }
        return out
    }

    fun shapeOutline(a: IntPoint, b: IntPoint, shapeKind: Int, shapeSides: Int): List<Pair<Float, Float>> {
        val loX = min(a.x, b.x).toFloat()
        val loY = min(a.y, b.y).toFloat()
        val hiX = (max(a.x, b.x) + 1).toFloat()
        val hiY = (max(a.y, b.y) + 1).toFloat()
        return when (shapeKind) {
            1 -> listOf(loX to loY, hiX to loY, hiX to hiY, loX to hiY)
            2 -> {
                val cx = (loX + hiX) * 0.5f
                val cy = (loY + hiY) * 0.5f
                val rx = (hiX - loX) * 0.5f
                val ry = (hiY - loY) * 0.5f
                (0 until 64).map { i ->
                    val ang = 2.0 * PI * i / 64.0
                    (cx + cos(ang).toFloat() * rx) to (cy + sin(ang).toFloat() * ry)
                }
            }
            else -> {
                val ox = a.x + 0.5f
                val oy = a.y + 0.5f
                val vx = (b.x - a.x).toFloat()
                val vy = (b.y - a.y).toFloat()
                val sides = max(3, shapeSides)
                (0 until sides).map { i ->
                    val ang = 2.0 * PI * i / sides.toDouble()
                    val ca = cos(ang).toFloat()
                    val sa = sin(ang).toFloat()
                    (ox + vx * ca - vy * sa) to (oy + vx * sa + vy * ca)
                }
            }
        }
    }

    fun inShape(px: Float, py: Float, a: IntPoint, b: IntPoint, poly: List<Pair<Float, Float>>, shapeKind: Int): Boolean {
        val loX = min(a.x, b.x).toFloat()
        val loY = min(a.y, b.y).toFloat()
        val hiX = (max(a.x, b.x) + 1).toFloat()
        val hiY = (max(a.y, b.y) + 1).toFloat()
        return when (shapeKind) {
            1 -> px >= loX && py >= loY && px < hiX && py < hiY
            2 -> {
                val rx = max(0.001f, (hiX - loX) * 0.5f)
                val ry = max(0.001f, (hiY - loY) * 0.5f)
                val dx = (px - (loX + hiX) * 0.5f) / rx
                val dy = (py - (loY + hiY) * 0.5f) / ry
                dx * dx + dy * dy <= 1f
            }
            else -> pointInPolyFloat(px, py, poly)
        }
    }

    fun lineCells(pts: List<IntPoint>): List<IntPoint> {
        val out = mutableListOf<IntPoint>()
        if (pts.isEmpty()) return out
        out.add(pts[0])
        for (i in 1 until pts.size) {
            var cx = pts[i - 1].x
            var cy = pts[i - 1].y
            val gx = pts[i].x
            val gy = pts[i].y
            val dx = abs(gx - cx)
            val dy = abs(gy - cy)
            val sx = if (cx < gx) 1 else -1
            val sy = if (cy < gy) 1 else -1
            var err = dx - dy
            while (cx != gx || cy != gy) {
                val e2 = 2 * err
                if (e2 > -dy) { err -= dy; cx += sx }
                if (e2 < dx) { err += dx; cy += sy }
                val pt = IntPoint(cx, cy)
                if (pt != out.last()) out.add(pt)
            }
        }
        return out
    }

    fun ppFilter(cells: List<IntPoint>, pixelPerfect: Boolean, brushSize: Int): List<IntPoint> {
        if (!pixelPerfect || brushSize != 1 || cells.size < 3) return cells
        val out = mutableListOf(cells[0])
        for (i in 1 until cells.size - 1) {
            val a = out.last()
            val b = cells[i]
            val c = cells[i + 1]
            val diagonal = abs(a.x - c.x) == 1 && abs(a.y - c.y) == 1
            val corner = (b.x == a.x && b.y == c.y) || (b.y == a.y && b.x == c.x)
            if (!(diagonal && corner)) out.add(b)
        }
        out.add(cells.last())
        return out
    }

    fun ppFilterClosed(cells: List<IntPoint>, pixelPerfect: Boolean, brushSize: Int): List<IntPoint> {
        if (!pixelPerfect || brushSize != 1 || cells.size < 4) return cells
        val work = cells.toMutableList()
        if (work.size > 1 && work.last() == work.first()) work.removeAt(work.lastIndex)
        if (work.size < 4) return work
        val out = mutableListOf<IntPoint>()
        val n = work.size
        for (i in 0 until n) {
            val a = if (out.isNotEmpty()) out.last() else work[(i - 1 + n) % n]
            val b = work[i]
            val c = work[(i + 1) % n]
            val diagonal = abs(a.x - c.x) == 1 && abs(a.y - c.y) == 1
            val corner = (b.x == a.x && b.y == c.y) || (b.y == a.y && b.x == c.x)
            if (!(diagonal && corner)) out.add(b)
        }
        return out
    }

    fun evalBezier(pts: List<IntPoint>, t: Float): Pair<Float, Float> {
        var work = pts.map { it.x.toFloat() to it.y.toFloat() }
        while (work.size > 1) {
            work = List(work.size - 1) { i ->
                val (ax, ay) = work[i]
                val (bx, by) = work[i + 1]
                (ax + (bx - ax) * t) to (ay + (by - ay) * t)
            }
        }
        return work[0]
    }

    fun bezierCells(pts: List<IntPoint>, pixelPerfect: Boolean, brushSize: Int): List<IntPoint> {
        if (pts.isEmpty()) return emptyList()
        val steps = max(24, pts.size * 24)
        val samples = mutableListOf(pts[0])
        for (i in 1..steps) {
            val (fx, fy) = evalBezier(pts, i.toFloat() / steps.toFloat())
            samples.add(IntPoint(fx.roundToInt(), fy.roundToInt()))
        }
        return ppFilter(lineCells(samples), pixelPerfect, brushSize)
    }

    fun pointInPoly(px: Float, py: Float, poly: List<IntPoint>): Boolean {
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val xi = poly[i].x.toFloat()
            val yi = poly[i].y.toFloat()
            val xj = poly[j].x.toFloat()
            val yj = poly[j].y.toFloat()
            val intersect = ((yi > py) != (yj > py)) &&
                (px < (xj - xi) * (py - yi) / ((yj - yi) + 0.00001f) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    fun pointInPolyFloat(px: Float, py: Float, poly: List<Pair<Float, Float>>): Boolean {
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val (xi, yi) = poly[i]
            val (xj, yj) = poly[j]
            val intersect = ((yi > py) != (yj > py)) &&
                (px < (xj - xi) * (py - yi) / ((yj - yi) + 0.00001f) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    fun snapLineAseprite(startP: IntPoint, endP: IntPoint): IntPoint {
        val dx = endP.x - startP.x
        val dy = endP.y - startP.y
        if (dx == 0 && dy == 0) return endP
        val adx = abs(dx).toFloat()
        val ady = abs(dy).toFloat()
        val sx = if (dx >= 0) 1 else -1
        val sy = if (dy >= 0) 1 else -1
        val angle = Math.toDegrees(atan2(ady.toDouble(), adx.toDouble())).toFloat()
        return when {
            angle < 13f -> IntPoint(endP.x, startP.y)
            angle < 35f -> {
                val steps = max(adx * 0.5f, ady).roundToInt()
                IntPoint(startP.x + sx * steps * 2, startP.y + sy * steps)
            }
            angle < 55f -> {
                val steps = max(adx, ady).roundToInt()
                IntPoint(startP.x + sx * steps, startP.y + sy * steps)
            }
            angle < 77f -> {
                val steps = max(adx, ady * 0.5f).roundToInt()
                IntPoint(startP.x + sx * steps, startP.y + sy * steps * 2)
            }
            else -> IntPoint(startP.x, endP.y)
        }
    }

    fun shapeOutlineCells(
        a: IntPoint,
        b: IntPoint,
        shapeKind: Int,
        shapeSides: Int,
        pixelPerfect: Boolean,
        brushSize: Int
    ): List<IntPoint> {
        val x0 = min(a.x, b.x)
        val x1 = max(a.x, b.x)
        val y0 = min(a.y, b.y)
        val y1 = max(a.y, b.y)
        if (shapeKind == 1) {
            val cells = mutableListOf<IntPoint>()
            for (x in x0..x1) cells.add(IntPoint(x, y0))
            for (y in y0 + 1..y1) cells.add(IntPoint(x1, y))
            if (y1 > y0) for (x in x1 - 1 downTo x0) cells.add(IntPoint(x, y1))
            if (x1 > x0) for (y in y1 - 1 downTo y0 + 1) cells.add(IntPoint(x0, y))
            return cells
        }
        if (shapeKind == 2) {
            val cx = (x0 + x1) * 0.5f
            val cy = (y0 + y1) * 0.5f
            val rx = (x1 - x0) * 0.5f
            val ry = (y1 - y0) * 0.5f
            if (rx < 0.5f && ry < 0.5f) return listOf(IntPoint(x0, y0))
            val segs = max(32, ceil(2.0 * PI * max(rx, ry) * 1.5).toInt())
            val ring = mutableListOf<IntPoint>()
            for (i in 0 until segs) {
                val ang = 2.0 * PI * i / segs
                val pt = IntPoint((cx + cos(ang).toFloat() * rx).roundToInt(), (cy + sin(ang).toFloat() * ry).roundToInt())
                if (ring.isEmpty() || ring.last() != pt) ring.add(pt)
            }
            if (ring.isNotEmpty() && ring.first() != ring.last()) ring.add(ring.first())
            return ppFilterClosed(lineCells(ring), pixelPerfect, brushSize)
        }
        val poly = shapeOutline(a, b, shapeKind, shapeSides)
        val pRing = mutableListOf<IntPoint>()
        for (i in 0..poly.size) {
            val (fx, fy) = poly[i % poly.size]
            val v = IntPoint(floor(fx).toInt(), floor(fy).toInt())
            if (pRing.isEmpty() || pRing.last() != v) pRing.add(v)
        }
        return ppFilterClosed(lineCells(pRing), pixelPerfect, brushSize)
    }

    fun secondToneIndices(cellsSize: Int, enabled: Boolean, pattern: String): Set<Int> {
        if (!enabled || cellsSize == 0) return emptySet()
        val pat = pattern.trim().uppercase().ifEmpty { "AB" }
        val out = HashSet<Int>()
        for (i in 0 until cellsSize) {
            val ch = pat[i % pat.length]
            if (ch == 'B' || ch == '2') out.add(i)
        }
        return out
    }
}
