package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.core.BgMode
import com.example.core.CanvasTools
import com.example.core.IntPoint
import com.example.core.ToolType
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.PixelEditorViewModel
import kotlinx.coroutines.coroutineScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive pixel-art canvas supporting:
 * - Nearest-neighbor crisp rendering with cached checkerboard modes (White / Light / Dark / Transparent)
 * - Single-finger draw/drag, long-press color picker loupe
 * - Two-finger pinch zoom, pan, and rotation + two-finger tap Undo
 * - Three-finger tap Redo
 * - Grid overlay, mirror symmetry axes, marching-ants selection outline
 * - Live curve/line/shape/lasso previews, paste overlay, onion skinning, animation playback
 */
@Composable
fun PixelCanvasView(
    vm: PixelEditorViewModel,
    modifier: Modifier = Modifier
) {
    var viewSize by remember { mutableStateOf(IntSize(1, 1)) }
    var loupeScreenPos by remember { mutableStateOf<Offset?>(null) }
    var loupeColor by remember { mutableStateOf(Color.White) }
    var loupeCell by remember { mutableStateOf<IntPoint?>(null) }

    val pulseTransition = rememberInfiniteTransition(label = "sel_pulse")
    val selAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(550, easing = LinearEasing), RepeatMode.Reverse),
        label = "sel_alpha"
    )

    // Keep revision read inside draw scope so Compose redraws on every pixel change
    val rev = vm.compositeRevision
    val activeBmp = vm.playbackBitmap ?: vm.compositeBitmap
    val onionBmp = vm.onionBitmap
    val pasteBmp = vm.pasteBitmap

    fun canvasDrawSize(): Size {
        val maxDim = max(1, max(vm.canvasW, vm.canvasH)).toFloat()
        val basePx = (min(viewSize.width, viewSize.height).toFloat() * 0.80f * vm.zoom) / maxDim
        return Size(basePx * vm.canvasW, basePx * vm.canvasH)
    }

    fun canvasCenter(): Offset =
        Offset(viewSize.width * 0.5f + vm.panX, viewSize.height * 0.5f + vm.panY - viewSize.height * 0.05f)

    fun screenToCell(pos: Offset, clamp: Boolean = false): IntPoint? {
        val dsize = canvasDrawSize()
        val center = canvasCenter()
        val rel = pos - center
        val cosR = cos(-vm.canvasRotation)
        val sinR = sin(-vm.canvasRotation)
        val lx = rel.x * cosR - rel.y * sinR
        val ly = rel.x * sinR + rel.y * cosR
        val hw = dsize.width * 0.5f
        val hh = dsize.height * 0.5f
        if (!clamp && (abs(lx) > hw || abs(ly) > hh)) return null
        val cx = floor((lx + hw) / max(1f, dsize.width) * vm.canvasW).toInt()
        val cy = floor((ly + hh) / max(1f, dsize.height) * vm.canvasH).toInt()
        return if (clamp) {
            IntPoint(cx.coerceIn(0, vm.canvasW - 1), cy.coerceIn(0, vm.canvasH - 1))
        } else {
            if (cx in 0 until vm.canvasW && cy in 0 until vm.canvasH) IntPoint(cx, cy) else null
        }
    }

    var lastTapDownMs by remember { mutableLongStateOf(0L) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(PxColors.CanvasVoid)
            .onSizeChanged { viewSize = it }
            .pointerInput(vm.activeTabIdx, vm.canvasW, vm.canvasH, vm.activeTool, vm.pasteActive) {
                coroutineScope {
                    awaitPointerEventScope {
                        var maxPointers = 0
                        var gestureStartMs = 0L
                        var startPos = Offset.Zero
                        var lastPos = Offset.Zero
                        var lastPinchDist = 0f
                        var lastPinchAngle = 0f
                        var lastPinchCenter = Offset.Zero
                        var drewSingle = false
                        var dragStartedPaste = false
                        var holdPicked = false
                        var totalMove = 0f
                        var isMultiTransforming = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val activeChanges = event.changes.filter { it.pressed }
                            val now = System.currentTimeMillis()

                            if (activeChanges.isEmpty()) {
                                // Gesture ended
                                val dur = now - gestureStartMs
                                if (maxPointers == 2 && vm.settings.enableUndo2F && dur < 320 && totalMove < 36f) {
                                    vm.undo()
                                } else if (maxPointers == 3 && vm.settings.enableRedo3F && dur < 360 && totalMove < 40f) {
                                    vm.redo()
                                } else if (maxPointers == 1 && !holdPicked && drewSingle) {
                                    vm.endStroke()
                                }
                                loupeScreenPos = null
                                loupeCell = null
                                maxPointers = 0
                                drewSingle = false
                                dragStartedPaste = false
                                holdPicked = false
                                isMultiTransforming = false
                                totalMove = 0f
                                continue
                            }

                            if (maxPointers == 0) {
                                gestureStartMs = now
                                lastTapDownMs = now
                                startPos = activeChanges[0].position
                                lastPos = startPos
                                totalMove = 0f
                                holdPicked = false
                                drewSingle = false
                                dragStartedPaste = false
                            }

                            if (activeChanges.size > maxPointers) {
                                if (drewSingle && maxPointers == 1) {
                                    vm.cancelActiveStroke()
                                    drewSingle = false
                                }
                                maxPointers = activeChanges.size
                            }

                            if (activeChanges.size >= 2) {
                                val p0 = activeChanges[0].position
                                val p1 = activeChanges[1].position
                                val dist = hypot(p1.x - p0.x, p1.y - p0.y)
                                val angle = atan2(p1.y - p0.y, p1.x - p0.x)
                                val center = Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f)
                                if (!isMultiTransforming) {
                                    isMultiTransforming = true
                                    lastPinchDist = dist
                                    lastPinchAngle = angle
                                    lastPinchCenter = center
                                } else {
                                    val deltaCenter = center - lastPinchCenter
                                    totalMove += hypot(deltaCenter.x, deltaCenter.y) + abs(dist - lastPinchDist)
                                    if (totalMove > 14f) {
                                        val zoomRatio = if (lastPinchDist > 1f) dist / lastPinchDist else 1f
                                        vm.zoom = (vm.zoom * zoomRatio).coerceIn(0.1f, 40f)
                                        vm.panX += deltaCenter.x
                                        vm.panY += deltaCenter.y
                                        var dAng = angle - lastPinchAngle
                                        while (dAng > PI) dAng -= (2.0 * PI).toFloat()
                                        while (dAng < -PI) dAng += (2.0 * PI).toFloat()
                                        vm.canvasRotation += dAng
                                    }
                                    lastPinchDist = dist
                                    lastPinchAngle = angle
                                    lastPinchCenter = center
                                }
                                activeChanges.forEach { it.consume() }
                                continue
                            }

                            // Single finger interaction
                            val ch = activeChanges[0]
                            val pos = ch.position
                            val move = pos - lastPos
                            totalMove += hypot(move.x, move.y)
                            lastPos = pos

                            if (vm.pasteActive) {
                                val dsize = canvasDrawSize()
                                val cellPx = max(1f, dsize.width / vm.canvasW)
                                if (!dragStartedPaste) {
                                    dragStartedPaste = true
                                } else {
                                    vm.pasteX += (move.x / cellPx).roundToInt()
                                    vm.pasteY += (move.y / cellPx).roundToInt()
                                }
                                ch.consume()
                                continue
                            }

                            // Long press color pick loupe
                            if (!holdPicked && vm.settings.enableQuickPipet && !drewSingle &&
                                (now - gestureStartMs) >= 420L && totalMove < 18f
                            ) {
                                val cell = screenToCell(pos)
                                if (cell != null) {
                                    holdPicked = true
                                    vm.pickColorAt(cell)
                                    loupeScreenPos = pos
                                    loupeCell = cell
                                    loupeColor = Color(vm.primaryColor)
                                }
                                ch.consume()
                                continue
                            }

                            if (holdPicked) {
                                val cell = screenToCell(pos)
                                if (cell != null) {
                                    vm.pickColorAt(cell)
                                    loupeScreenPos = pos
                                    loupeCell = cell
                                    loupeColor = Color(vm.primaryColor)
                                }
                                ch.consume()
                                continue
                            }

                            val cell = screenToCell(pos, clamp = drewSingle)
                            if (cell != null) {
                                if (!drewSingle) {
                                    drewSingle = true
                                    vm.beginStroke(cell)
                                } else {
                                    val dsize = canvasDrawSize()
                                    val cellPx = max(1f, dsize.width / vm.canvasW)
                                    vm.moveStroke(cell, move.x / cellPx, move.y / cellPx)
                                }
                            }
                            ch.consume()
                        }
                    }
                }
            }
    ) {
        // Trigger redraw when composite updates
        @Suppress("UNUSED_VARIABLE")
        val _r = rev
        val dsize = canvasDrawSize()
        val center = canvasCenter()
        val halfW = dsize.width * 0.5f
        val halfH = dsize.height * 0.5f
        val cellW = dsize.width / vm.canvasW
        val cellH = dsize.height / vm.canvasH
        val deg = Math.toDegrees(vm.canvasRotation.toDouble()).toFloat()

        translate(center.x, center.y) {
            rotate(deg, pivot = Offset.Zero) {
                val topLeft = Offset(-halfW, -halfH)

                // Subtle drop shadow around canvas sheet
                drawRect(
                    color = Color(0x33000000),
                    topLeft = Offset(-halfW + 4f, -halfH + 6f),
                    size = dsize
                )

                // Background mode
                when (vm.bgMode) {
                    BgMode.WHITE -> drawRect(Color.White, topLeft, dsize)
                    BgMode.LIGHT_CHECK -> drawChecker(topLeft, vm.canvasW, vm.canvasH, cellW, cellH, Color(0xFFEBEBEB), Color(0xFFCCCCCC))
                    BgMode.DARK_CHECK -> drawChecker(topLeft, vm.canvasW, vm.canvasH, cellW, cellH, Color(0xFF525252), Color(0xFF383838))
                    BgMode.TRANSPARENT -> drawChecker(topLeft, vm.canvasW, vm.canvasH, cellW, cellH, Color(0x66FFFFFF), Color(0x66AAAAAA))
                }

                // Onion skin frame
                if (onionBmp != null && vm.playbackBitmap == null) {
                    drawImage(
                        image = onionBmp.asImageBitmap(),
                        dstOffset = IntOffset((-halfW).roundToInt(), (-halfH).roundToInt()),
                        dstSize = IntSize(dsize.width.roundToInt(), dsize.height.roundToInt()),
                        alpha = 0.35f,
                        filterQuality = FilterQuality.None
                    )
                }

                // Composited pixel buffer (nearest-neighbor crisp)
                if (activeBmp != null) {
                    drawImage(
                        image = activeBmp.asImageBitmap(),
                        dstOffset = IntOffset((-halfW).roundToInt(), (-halfH).roundToInt()),
                        dstSize = IntSize(dsize.width.roundToInt(), dsize.height.roundToInt()),
                        filterQuality = FilterQuality.None
                    )
                }

                // Paste / Text preview overlay
                if (vm.pasteActive && pasteBmp != null) {
                    val pw = (vm.pasteW * vm.pasteScale * cellW).roundToInt().coerceAtLeast(1)
                    val ph = (vm.pasteH * vm.pasteScale * cellH).roundToInt().coerceAtLeast(1)
                    val px = (-halfW + vm.pasteX * cellW).roundToInt()
                    val py = (-halfH + vm.pasteY * cellH).roundToInt()
                    drawImage(
                        image = pasteBmp.asImageBitmap(),
                        dstOffset = IntOffset(px, py),
                        dstSize = IntSize(pw, ph),
                        filterQuality = FilterQuality.None
                    )
                    drawRect(
                        color = PxColors.Accent,
                        topLeft = Offset(px.toFloat(), py.toFloat()),
                        size = Size(pw.toFloat(), ph.toFloat()),
                        style = Stroke(width = 2f)
                    )
                }

                // Pixel grid overlay
                if (vm.showGrid && cellW >= 3f && cellH >= 3f) {
                    val gc = if (vm.bgMode == BgMode.WHITE) Color(0x28000000) else Color(0x30FFFFFF)
                    val stepX = max(1, vm.gridStepX)
                    val stepY = max(1, vm.gridStepY)
                    for (i in 0..vm.canvasW step stepX) {
                        val x = -halfW + i * cellW
                        drawLine(gc, Offset(x, -halfH), Offset(x, halfH), strokeWidth = 1f)
                    }
                    for (j in 0..vm.canvasH step stepY) {
                        val y = -halfH + j * cellH
                        drawLine(gc, Offset(-halfW, y), Offset(halfW, y), strokeWidth = 1f)
                    }
                }

                // Mirror symmetry axes
                if (vm.mirrorCount > 1) {
                    val mcX = -halfW + (vm.canvasW * 0.5f + vm.mirrorOffsetX) * cellW
                    val mcY = -halfH + (vm.canvasH * 0.5f + vm.mirrorOffsetY) * cellH
                    val axisColor = Color(0xD9338CFF)
                    val maxR = max(halfW, halfH)
                    when {
                        vm.mirrorCount == 2 && vm.mirrorAxisY -> {
                            drawLine(axisColor, Offset(mcX - maxR, mcY), Offset(mcX + maxR, mcY), strokeWidth = 2.5f)
                        }
                        vm.mirrorCount == 2 -> {
                            drawLine(axisColor, Offset(mcX, mcY - maxR), Offset(mcX, mcY + maxR), strokeWidth = 2.5f)
                        }
                        vm.mirrorCount == 4 -> {
                            drawLine(axisColor, Offset(mcX, mcY - maxR), Offset(mcX, mcY + maxR), strokeWidth = 2.5f)
                            drawLine(axisColor, Offset(mcX - maxR, mcY), Offset(mcX + maxR, mcY), strokeWidth = 2.5f)
                        }
                        else -> {
                            for (k in 0 until vm.mirrorCount) {
                                val ang = (2.0 * PI * k / vm.mirrorCount) - PI / 2.0
                                drawLine(
                                    axisColor,
                                    Offset(mcX, mcY),
                                    Offset(mcX + cos(ang).toFloat() * maxR, mcY + sin(ang).toFloat() * maxR),
                                    strokeWidth = 2f
                                )
                            }
                        }
                    }
                }

                // Selection outline
                if (vm.hasSelection) {
                    val outlineCol = Color(0xFF2E8CFF).copy(alpha = selAlpha)
                    val mask = vm.selectionMask
                    if (mask.isNotEmpty()) {
                        for (p in mask) {
                            val x0 = -halfW + p.x * cellW
                            val y0 = -halfH + p.y * cellH
                            val x1 = x0 + cellW
                            val y1 = y0 + cellH
                            if (!mask.contains(IntPoint(p.x, p.y - 1))) drawLine(outlineCol, Offset(x0, y0), Offset(x1, y0), 2f)
                            if (!mask.contains(IntPoint(p.x, p.y + 1))) drawLine(outlineCol, Offset(x0, y1), Offset(x1, y1), 2f)
                            if (!mask.contains(IntPoint(p.x - 1, p.y))) drawLine(outlineCol, Offset(x0, y0), Offset(x0, y1), 2f)
                            if (!mask.contains(IntPoint(p.x + 1, p.y))) drawLine(outlineCol, Offset(x1, y0), Offset(x1, y1), 2f)
                        }
                    } else {
                        vm.selectionRect?.let { r ->
                            drawRect(
                                outlineCol,
                                Offset(-halfW + r.x * cellW, -halfH + r.y * cellH),
                                Size(r.w * cellW, r.h * cellH),
                                style = Stroke(2f)
                            )
                        }
                    }
                }

                // Live Select Rect / Gradient Dither / Lasso preview
                if (vm.lassoPoints.size >= 2) {
                    when (vm.activeTool) {
                        ToolType.SELECT_RECT -> {
                            val a = vm.lassoPoints[0]; val b = vm.lassoPoints[1]
                            val x0 = min(a.x, b.x); val y0 = min(a.y, b.y)
                            val w = abs(b.x - a.x) + 1; val h = abs(b.y - a.y) + 1
                            drawRect(
                                color = PxColors.Accent.copy(alpha = 0.25f),
                                topLeft = Offset(-halfW + x0 * cellW, -halfH + y0 * cellH),
                                size = Size(w * cellW, h * cellH)
                            )
                            drawRect(
                                color = PxColors.Accent,
                                topLeft = Offset(-halfW + x0 * cellW, -halfH + y0 * cellH),
                                size = Size(w * cellW, h * cellH),
                                style = Stroke(2f)
                            )
                        }
                        ToolType.GRADIENT_DITHER -> {
                            val a = vm.lassoPoints[0]; val b = vm.lassoPoints[1]
                            drawLine(
                                Color(vm.primaryColor),
                                Offset(-halfW + (a.x + 0.5f) * cellW, -halfH + (a.y + 0.5f) * cellH),
                                Offset(-halfW + (b.x + 0.5f) * cellW, -halfH + (b.y + 0.5f) * cellH),
                                strokeWidth = 3f,
                                cap = StrokeCap.Round
                            )
                        }
                        ToolType.LASSO -> {
                            val path = Path()
                            vm.lassoPoints.forEachIndexed { idx, p ->
                                val px = -halfW + (p.x + 0.5f) * cellW
                                val py = -halfH + (p.y + 0.5f) * cellH
                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, PxColors.AccentHighlight, style = Stroke(2f))
                        }
                        else -> Unit
                    }
                }

                // Point-based Line / Shape / Curve / Polygon Selection previews
                if (vm.linePoints.isNotEmpty()) {
                    val cells = if (vm.shapeKind > 0 && vm.linePoints.size >= 2) {
                        CanvasTools.shapeOutlineCells(vm.linePoints[0], vm.linePoints[1], vm.shapeKind, vm.shapeSides, vm.pixelPerfect, vm.brushSize)
                    } else {
                        CanvasTools.ppFilter(CanvasTools.lineCells(vm.linePoints.toList()), vm.pixelPerfect, vm.brushSize)
                    }
                    cells.forEach { p ->
                        drawRect(Color(vm.primaryColor).copy(alpha = 0.75f), Offset(-halfW + p.x * cellW, -halfH + p.y * cellH), Size(cellW, cellH))
                    }
                    drawHandles(vm.linePoints, halfW, halfH, cellW, cellH)
                }

                if (vm.curvePoints.isNotEmpty()) {
                    if (vm.curvePoints.size >= 2) {
                        val cells = CanvasTools.bezierCells(vm.curvePoints.toList(), vm.pixelPerfect, vm.brushSize)
                        cells.forEach { p ->
                            drawRect(Color(vm.primaryColor).copy(alpha = 0.75f), Offset(-halfW + p.x * cellW, -halfH + p.y * cellH), Size(cellW, cellH))
                        }
                    }
                    drawHandles(vm.curvePoints, halfW, halfH, cellW, cellH)
                }

                if (vm.selPolyPoints.isNotEmpty()) {
                    val path = Path()
                    vm.selPolyPoints.forEachIndexed { idx, p ->
                        val px = -halfW + (p.x + 0.5f) * cellW
                        val py = -halfH + (p.y + 0.5f) * cellH
                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    if (vm.selPolyPoints.size >= 3) path.close()
                    drawPath(path, PxColors.AccentHighlight, style = Stroke(2f))
                    drawHandles(vm.selPolyPoints, halfW, halfH, cellW, cellH)
                }

                // Brush cursor indicator
                if (vm.settings.showBrushCursor) {
                    vm.hoverCell?.let { hc ->
                        val half = (vm.brushSize - 1) / 2
                        val x0 = -halfW + (hc.x - half) * cellW
                        val y0 = -halfH + (hc.y - half) * cellH
                        drawRect(
                            color = Color.White.copy(alpha = 0.85f),
                            topLeft = Offset(x0, y0),
                            size = Size(vm.brushSize * cellW, vm.brushSize * cellH),
                            style = Stroke(1.5f)
                        )
                        drawCircle(
                            color = Color(vm.primaryColor),
                            radius = max(2f, min(cellW, cellH) * 0.28f),
                            center = Offset(-halfW + (hc.x + 0.5f) * cellW, -halfH + (hc.y + 0.5f) * cellH)
                        )
                    }
                }

                // Thin border around canvas sheet
                drawRect(Color(0x66000000), topLeft, dsize, style = Stroke(1.5f))
            }
        }

        // Long-press color picker loupe
        val lp = loupeScreenPos
        if (lp != null && loupeCell != null) {
            val lCenter = Offset(lp.x.coerceIn(50f, viewSize.width - 50f), (lp.y - 90f).coerceAtLeast(60f))
            drawCircle(Color.Black.copy(alpha = 0.7f), radius = 38f, center = lCenter)
            drawCircle(loupeColor, radius = 30f, center = lCenter)
            drawCircle(Color.White, radius = 32f, center = lCenter, style = Stroke(3f))
        }
    }
}

private fun DrawScope.drawChecker(
    topLeft: Offset,
    w: Int,
    h: Int,
    cellW: Float,
    cellH: Float,
    c1: Color,
    c2: Color
) {
    // Coarsen checker tiles on huge canvases to stay fast
    val step = max(1, max(w, h) / 48)
    for (y in 0 until h step step) {
        val th = min(step, h - y) * cellH
        for (x in 0 until w step step) {
            val tw = min(step, w - x) * cellW
            val col = if (((x / step) + (y / step)) % 2 == 0) c1 else c2
            drawRect(col, Offset(topLeft.x + x * cellW, topLeft.y + y * cellH), Size(tw, th))
        }
    }
}

private fun DrawScope.drawHandles(
    pts: List<IntPoint>,
    halfW: Float,
    halfH: Float,
    cellW: Float,
    cellH: Float
) {
    pts.forEach { p ->
        val cx = -halfW + (p.x + 0.5f) * cellW
        val cy = -halfH + (p.y + 0.5f) * cellH
        drawCircle(Color.Black, radius = 8f, center = Offset(cx, cy))
        drawCircle(Color.White, radius = 6f, center = Offset(cx, cy))
        drawCircle(PxColors.Accent, radius = 3.5f, center = Offset(cx, cy))
    }
}
