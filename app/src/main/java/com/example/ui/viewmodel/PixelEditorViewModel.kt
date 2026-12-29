package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AnimFrame
import com.example.core.BgMode
import com.example.core.CanvasBlend
import com.example.core.CanvasSnapshot
import com.example.core.CanvasTools
import com.example.core.ColorMode
import com.example.core.ColorModes
import com.example.core.CustomBrushTip
import com.example.core.DEFAULT_PALETTE_COLORS
import com.example.core.EditorSettings
import com.example.core.FileFormats
import com.example.core.I18n
import com.example.core.ImageFilters
import com.example.core.IntPoint
import com.example.core.IntRect
import com.example.core.LayerManager
import com.example.core.PaletteCatalog
import com.example.core.PixelLayer
import com.example.core.RecentItem
import com.example.core.TipSample
import com.example.core.ToolType
import com.example.core.hsvToArgb
import com.example.core.rgbToHsv
import com.example.data.AppStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class EditorTabState(
    val id: Long,
    var title: String,
    var filePath: String = "",
    var canvasW: Int = 32,
    var canvasH: Int = 32,
    var dpi: Int = 72,
    var colorProfile: Int = 0,
    var colorMode: ColorMode = ColorMode.RGB,
    var indexPalette: List<Int> = emptyList(),
    var bgMode: BgMode = BgMode.WHITE,
    var layers: MutableList<PixelLayer> = mutableListOf(),
    var activeLayerIdx: Int = 0,
    var nextLayerId: Int = 10,
    var undoStack: MutableList<CanvasSnapshot> = mutableListOf(),
    var redoStack: MutableList<CanvasSnapshot> = mutableListOf(),
    var frames: MutableList<AnimFrame> = mutableListOf(),
    var activeFrameIdx: Int = 0,
    var fps: Int = 8,
    var pingPong: Boolean = false,
    var onionSkin: Boolean = false,
    var dirty: Boolean = false,
    var zoom: Float = 1f,
    var panX: Float = 0f,
    var panY: Float = 0f,
    var rotationRad: Float = 0f
)

enum class ActiveDialog {
    NONE,
    NEW_CANVAS,
    RENAME_LAYER,
    RESIZE_CANVAS,
    RESIZE_IMAGE,
    GRID_SETTINGS,
    TEXT_INPUT,
    FILTER,
    INDEXED_CONVERT,
    COLOR_POPUP,
    BRUSH_SIZE,
    SETTINGS,
    IMAGE_INFO,
    ABOUT,
    SAVE_AS,
    SPRITE_SHEET_EXPORT,
    CLOSE_TAB_CONFIRM
}

class PixelEditorViewModel(application: Application) : AndroidViewModel(application) {

    val storage = AppStorage(application.applicationContext)

    private var nextTabId = 1L
    private var nextFrameId = 1L
    private var tabCounter = 1
    private var pendingStrokeSnapshot: CanvasSnapshot? = null
    private var ppStrokePts = mutableListOf<IntPoint>()
    private var strokeBackupPixels: IntArray? = null
    private val brushDoneCells = HashSet<IntPoint>()
    private var lastDrawnCell: IntPoint? = null
    private var wandSeed: IntPoint? = null
    private var wandPrevMask: Set<IntPoint> = emptySet()

    // Workspace tabs
    val tabs = mutableStateListOf<EditorTabState>()
    var activeTabIdx by mutableIntStateOf(0)
    var workspaceMinimized by mutableStateOf(false)
    val recentItems = mutableStateListOf<RecentItem>()

    // Active canvas mirror state for Compose reactivity
    var canvasW by mutableIntStateOf(32)
    var canvasH by mutableIntStateOf(32)
    var canvasDpi by mutableIntStateOf(72)
    var colorProfile by mutableIntStateOf(0)
    var colorMode by mutableStateOf(ColorMode.RGB)
        private set
    var indexPalette by mutableStateOf<List<Int>>(emptyList())
    var bgMode by mutableStateOf(BgMode.WHITE)
    val layers = mutableStateListOf<PixelLayer>()
    var activeLayerIdx by mutableIntStateOf(1)
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    var compositeRevision by mutableIntStateOf(0)
    var compositeBitmap by mutableStateOf<Bitmap?>(null)
    var onionBitmap by mutableStateOf<Bitmap?>(null)
    var playbackBitmap by mutableStateOf<Bitmap?>(null)

    // Viewport transform
    var zoom by mutableFloatStateOf(1f)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var canvasRotation by mutableFloatStateOf(0f)

    // Tools & brush state
    var activeTool by mutableStateOf(ToolType.PENCIL)
    private var lastEraserTool = ToolType.ERASER
    var primaryColor by mutableIntStateOf(0xFFEB2929.toInt())
    var secondaryColor by mutableIntStateOf(0xFF1F408C.toInt())
    var colorTarget by mutableIntStateOf(0) // 0=normal, 1=color1, 2=color2
    var brushSize by mutableIntStateOf(1)
    var brushOpacity by mutableFloatStateOf(1f)
    var ditherDensity by mutableFloatStateOf(0.5f)
    var pixelPerfect by mutableStateOf(true)
    var lineSnapToggle by mutableStateOf(false)
    var showGrid by mutableStateOf(false)
    var gridStepX by mutableIntStateOf(1)
    var gridStepY by mutableIntStateOf(1)
    var mirrorCount by mutableIntStateOf(1)
    var mirrorAxisY by mutableStateOf(false)
    var mirrorOffsetX by mutableFloatStateOf(0f)
    var mirrorOffsetY by mutableFloatStateOf(0f)
    var shapeKind by mutableIntStateOf(0) // 0=line, 1=rect, 2=circle, 3=polygon
    var shapeFill by mutableStateOf(false)
    var shapeSides by mutableIntStateOf(6)
    var selMode by mutableIntStateOf(0) // 0=new, 1=add, 2=sub
    var wandTolerance by mutableFloatStateOf(0.08f)
    var wandContiguous by mutableStateOf(true)
    var spongeSaturate by mutableStateOf(false)
    var tipOriginalColor by mutableStateOf(true)
    var customBrushPresets = mutableStateListOf<CustomBrushTip>()
    var activeBrushPresetPath by mutableStateOf("")
    var activeBrushScale by mutableFloatStateOf(1f)
    private var activeTipSamples: List<TipSample> = emptyList()

    // Selection & point-based overlays
    var hasSelection by mutableStateOf(false)
    var selectionMask by mutableStateOf<Set<IntPoint>>(emptySet())
    var selectionRect by mutableStateOf<IntRect?>(null)
    val curvePoints = mutableStateListOf<IntPoint>()
    val linePoints = mutableStateListOf<IntPoint>()
    val selPolyPoints = mutableStateListOf<IntPoint>()
    val lassoPoints = mutableStateListOf<IntPoint>()
    var selectedPointIdx by mutableIntStateOf(-1)
    var hoverCell by mutableStateOf<IntPoint?>(null)

    // Paste / Move / Transform state
    var pasteActive by mutableStateOf(false)
    var pastePixels by mutableStateOf<IntArray?>(null)
    var pasteW by mutableIntStateOf(0)
    var pasteH by mutableIntStateOf(0)
    var pasteBitmap by mutableStateOf<Bitmap?>(null)
    var pasteX by mutableIntStateOf(0)
    var pasteY by mutableIntStateOf(0)
    var pasteScale by mutableFloatStateOf(1f)
    var moveBackupPixels by mutableStateOf<IntArray?>(null)
    var moveOffsetX by mutableFloatStateOf(0f)
    var moveOffsetY by mutableFloatStateOf(0f)
    var moveFlipH by mutableStateOf(false)
    private var canvasClipboard: Triple<Int, Int, IntArray>? = null

    // Panels & overlays
    var showLayerPanel by mutableStateOf(false)
    var showShadingPanel by mutableStateOf(false)
    var showAnimPanel by mutableStateOf(false)
    var showRefWindow by mutableStateOf(false)
    var refImageBitmap by mutableStateOf<Bitmap?>(null)
    var activeDialog by mutableStateOf(ActiveDialog.NONE)
    var renameTargetLayerIdx by mutableIntStateOf(-1)
    var pendingCloseTabIdx by mutableIntStateOf(-1)
    var pendingSaveFormatIdx by mutableIntStateOf(0)
    var pendingSaveFileName by mutableStateOf("pixelart")

    // Filter live preview state
    var activeFilterId by mutableStateOf("blur")
    private var filterOriginalPixels: IntArray? = null
    private var filterLayerIdx: Int = -1
    var filterParams by mutableStateOf<Map<String, Float>>(emptyMap())
    var filterCurvePoints = mutableStateListOf(0f to 0f, 1f to 1f)
    var filterReplaceFrom by mutableIntStateOf(0xFFEB2929.toInt())
    var filterReplaceTo by mutableIntStateOf(0xFF1F408C.toInt())
    var filterNoiseMono by mutableStateOf(true)
    var filterMixerAdjust = mutableStateListOf<FloatArray>().apply { repeat(8) { add(FloatArray(3)) } }
    private var filterPreviewJob: Job? = null

    // Palettes
    var currentPaletteName by mutableStateOf("PICO-8")
    val customPalettes = mutableStateListOf<Pair<String, List<Int>>>()
    var selectedPaletteSwatchIdx by mutableIntStateOf(-1)

    // Animation timeline
    val animFrames = mutableStateListOf<AnimFrame>()
    var activeFrameIdx by mutableIntStateOf(0)
    var animFps by mutableIntStateOf(8)
    var animPingPong by mutableStateOf(false)
    var animOnion by mutableStateOf(false)
    var animPlaying by mutableStateOf(false)
    var animRevision by mutableIntStateOf(0)
    private var animPlayJob: Job? = null

    // Settings & status toast
    var settings by mutableStateOf(EditorSettings())
    var statusMessage by mutableStateOf("")
    var statusSeq by mutableLongStateOf(0L)
    private var statusJob: Job? = null

    private var compositeBuffer: IntArray = IntArray(32 * 32)
    private val maxHistory = 30

    init {
        createInitialCanvas()
        viewModelScope.launch {
            val loaded = storage.loadSettings()
            settings = loaded
            I18n.lang = loaded.lang
            showRefWindow = loaded.refVisible
            val pals = storage.loadCustomPalettes()
            customPalettes.clear()
            pals.forEach { (k, v) -> customPalettes.add(k to v) }
            recentItems.clear()
            recentItems.addAll(storage.loadRecentItems())
            customBrushPresets.clear()
            customBrushPresets.addAll(storage.loadBrushPresets())
        }
    }

    private fun createInitialCanvas() {
        val tab = makeNewTab("Canvas 1", 64, 64, 72, 0, ColorMode.RGB)
        tabs.add(tab)
        activeTabIdx = 0
        workspaceMinimized = false
        applyTab(tab)
    }

    private fun makeNewTab(
        title: String,
        w: Int,
        h: Int,
        dpi: Int,
        profile: Int,
        mode: ColorMode
    ): EditorTabState {
        val cw = w.coerceIn(8, 2048)
        val ch = h.coerceIn(8, 2048)
        val l1 = PixelLayer(10, "Layer 1", cw, ch, IntArray(cw * ch))
        val l2 = PixelLayer(11, "Layer 2", cw, ch, IntArray(cw * ch))
        val tab = EditorTabState(
            id = nextTabId++,
            title = title,
            canvasW = cw,
            canvasH = ch,
            dpi = dpi,
            colorProfile = profile,
            colorMode = mode,
            layers = mutableListOf(l1, l2),
            activeLayerIdx = 1,
            nextLayerId = 12
        )
        return tab
    }

    fun hasActiveTab(): Boolean = !workspaceMinimized && activeTabIdx in tabs.indices

    private fun currentTab(): EditorTabState? = tabs.getOrNull(activeTabIdx)

    fun showStatus(msg: String) {
        statusMessage = I18n.tr(msg)
        statusSeq++
        statusJob?.cancel()
        statusJob = viewModelScope.launch {
            delay(2200)
            statusMessage = ""
        }
    }

    private fun saveActiveToTab() {
        val tab = currentTab() ?: return
        tab.canvasW = canvasW
        tab.canvasH = canvasH
        tab.dpi = canvasDpi
        tab.colorProfile = colorProfile
        tab.colorMode = colorMode
        tab.indexPalette = indexPalette
        tab.bgMode = bgMode
        tab.layers = layers.map { it.deepCopy() }.toMutableList()
        tab.activeLayerIdx = activeLayerIdx
        tab.frames = animFrames.toMutableList()
        tab.activeFrameIdx = activeFrameIdx
        tab.fps = animFps
        tab.pingPong = animPingPong
        tab.onionSkin = animOnion
        tab.zoom = zoom
        tab.panX = panX
        tab.panY = panY
        tab.rotationRad = canvasRotation
    }

    private fun applyTab(tab: EditorTabState) {
        stopAnimation()
        cancelPendingPoints()
        cancelPaste()
        canvasW = tab.canvasW
        canvasH = tab.canvasH
        canvasDpi = tab.dpi
        colorProfile = tab.colorProfile
        colorMode = tab.colorMode
        indexPalette = tab.indexPalette
        bgMode = tab.bgMode
        layers.clear()
        layers.addAll(tab.layers.map { it.deepCopy() })
        activeLayerIdx = tab.activeLayerIdx.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
        animFrames.clear()
        animFrames.addAll(tab.frames)
        activeFrameIdx = tab.activeFrameIdx.coerceIn(0, (animFrames.size - 1).coerceAtLeast(0))
        animFps = tab.fps
        animPingPong = tab.pingPong
        animOnion = tab.onionSkin
        zoom = tab.zoom
        panX = tab.panX
        panY = tab.panY
        canvasRotation = tab.rotationRad
        clearSelection(silent = true)
        compositeBuffer = IntArray(canvasW * canvasH)
        syncUndoRedoFlags()
        rebuildComposite()
    }

    fun addNewTab(w: Int, h: Int, dpi: Int = 72, profile: Int = 0, title: String? = null) {
        saveActiveToTab()
        tabCounter++
        val name = title?.takeIf { it.isNotBlank() } ?: "Canvas $tabCounter"
        val tab = makeNewTab(name, w, h, dpi, profile, ColorMode.RGB)
        tabs.add(tab)
        activeTabIdx = tabs.lastIndex
        workspaceMinimized = false
        applyTab(tab)
        showStatus("New tab: $name (${w}x${h})")
    }

    fun switchToTab(idx: Int) {
        if (idx !in tabs.indices) return
        if (workspaceMinimized || idx != activeTabIdx) {
            if (!workspaceMinimized) saveActiveToTab()
            activeTabIdx = idx
            workspaceMinimized = false
            applyTab(tabs[idx])
        }
    }

    fun minimizeActiveTab() {
        if (!hasActiveTab()) return
        saveActiveToTab()
        workspaceMinimized = true
        showStatus("Canvas minimized")
    }

    fun requestCloseTab(idx: Int) {
        if (idx !in tabs.indices) return
        if (tabs[idx].dirty) {
            pendingCloseTabIdx = idx
            activeDialog = ActiveDialog.CLOSE_TAB_CONFIRM
        } else {
            closeTabConfirmed(idx)
        }
    }

    fun closeTabConfirmed(idx: Int = pendingCloseTabIdx) {
        activeDialog = ActiveDialog.NONE
        if (idx !in tabs.indices) return
        tabs.removeAt(idx)
        if (tabs.isEmpty()) {
            workspaceMinimized = true
            activeTabIdx = -1
            layers.clear()
            compositeBitmap = null
            showStatus("All tabs closed")
        } else {
            activeTabIdx = idx.coerceIn(0, tabs.lastIndex)
            workspaceMinimized = false
            applyTab(tabs[activeTabIdx])
        }
    }

    private fun markDirty() {
        currentTab()?.dirty = true
    }

    // --- Undo / Redo ---
    fun captureSnapshot(): CanvasSnapshot {
        val nextId = currentTab()?.nextLayerId ?: (layers.maxOfOrNull { it.id }?.plus(1) ?: 10)
        return CanvasSnapshot(
            w = canvasW,
            h = canvasH,
            layers = layers.map { it.deepCopy() },
            activeLayerIdx = activeLayerIdx,
            nextLayerId = nextId
        )
    }

    private fun pushUndoSnapshot(snap: CanvasSnapshot) {
        val tab = currentTab() ?: return
        tab.undoStack.add(snap)
        while (tab.undoStack.size > maxHistory) tab.undoStack.removeAt(0)
        tab.redoStack.clear()
        tab.dirty = true
        syncUndoRedoFlags()
    }

    fun pushUndo() {
        pushUndoSnapshot(captureSnapshot())
    }

    private fun restoreSnapshot(snap: CanvasSnapshot) {
        if (snap.w != canvasW || snap.h != canvasH) {
            canvasW = snap.w
            canvasH = snap.h
            compositeBuffer = IntArray(canvasW * canvasH)
            clearSelection(silent = true)
        }
        layers.clear()
        layers.addAll(snap.layers.map { it.deepCopy() })
        activeLayerIdx = snap.activeLayerIdx.coerceIn(0, (layers.size - 1).coerceAtLeast(0))
        currentTab()?.nextLayerId = max(currentTab()?.nextLayerId ?: 10, snap.nextLayerId)
        rebuildComposite()
    }

    fun undo() {
        val tab = currentTab() ?: return
        if (tab.undoStack.isEmpty()) {
            showStatus("Nothing to undo")
            return
        }
        val current = captureSnapshot()
        val prev = tab.undoStack.removeAt(tab.undoStack.lastIndex)
        tab.redoStack.add(current)
        restoreSnapshot(prev)
        syncUndoRedoFlags()
    }

    fun redo() {
        val tab = currentTab() ?: return
        if (tab.redoStack.isEmpty()) {
            showStatus("Nothing to redo")
            return
        }
        val current = captureSnapshot()
        val next = tab.redoStack.removeAt(tab.redoStack.lastIndex)
        tab.undoStack.add(current)
        restoreSnapshot(next)
        syncUndoRedoFlags()
    }

    private fun syncUndoRedoFlags() {
        val tab = currentTab()
        canUndo = tab?.undoStack?.isNotEmpty() == true
        canRedo = tab?.redoStack?.isNotEmpty() == true
    }

    // --- Compositing ---
    fun rebuildComposite() {
        if (canvasW <= 0 || canvasH <= 0) return
        if (compositeBuffer.size != canvasW * canvasH) {
            compositeBuffer = IntArray(canvasW * canvasH)
        }
        CanvasBlend.compositeLayers(
            layers = layers,
            w = canvasW,
            h = canvasH,
            whiteBg = bgMode == BgMode.WHITE,
            outBuffer = compositeBuffer
        )
        val bmp = FileFormats.pixelsToBitmap(compositeBuffer, canvasW, canvasH)
        compositeBitmap = bmp
        compositeRevision++
        if (showAnimPanel && animFrames.isNotEmpty()) {
            animRevision++
        }
    }

    fun getFlatImage(withWhiteBg: Boolean): IntArray =
        CanvasBlend.compositeLayers(layers, canvasW, canvasH, withWhiteBg)

    // --- Selection helpers ---
    fun isCellSelected(x: Int, y: Int): Boolean {
        if (!hasSelection) return true
        val mask = selectionMask
        if (mask.isNotEmpty()) return mask.contains(IntPoint(x, y))
        val r = selectionRect
        return r != null && r.contains(x, y)
    }

    private fun currentSelectionAsSet(): Set<IntPoint> {
        if (!hasSelection) return emptySet()
        if (selectionMask.isNotEmpty()) return selectionMask
        val r = selectionRect ?: return emptySet()
        val set = HashSet<IntPoint>()
        for (y in r.y until r.bottom) for (x in r.x until r.right) set.add(IntPoint(x, y))
        return set
    }

    private fun combineSelection(newArea: Set<IntPoint>, prev: Set<IntPoint>) {
        val combined = when (selMode) {
            1 -> prev + newArea
            2 -> prev - newArea
            else -> newArea
        }
        if (combined.isEmpty()) {
            clearSelection(silent = true)
        } else {
            selectionRect = null
            selectionMask = combined
            hasSelection = true
        }
    }

    fun clearSelection(silent: Boolean = false) {
        wandSeed = null
        wandPrevMask = emptySet()
        hasSelection = false
        selectionMask = emptySet()
        selectionRect = null
        if (!silent) showStatus("Selection cleared")
    }

    fun invertSelection() {
        if (!hasSelection) {
            showStatus("Make a selection first!")
            return
        }
        val inv = HashSet<IntPoint>()
        for (y in 0 until canvasH) {
            for (x in 0 until canvasW) {
                if (!isCellSelected(x, y)) inv.add(IntPoint(x, y))
            }
        }
        selectionRect = null
        selectionMask = inv
        hasSelection = inv.isNotEmpty()
        showStatus("Selection inverted")
    }

    fun selectFromActiveLayer() {
        val layer = layers.getOrNull(activeLayerIdx) ?: return
        if (layer.isFolder) return
        val out = HashSet<IntPoint>()
        for (y in 0 until canvasH) {
            for (x in 0 until canvasW) {
                if (((layer.pixels[y * canvasW + x] ushr 24) and 0xFF) > 12) out.add(IntPoint(x, y))
            }
        }
        if (out.isEmpty()) {
            showStatus("Layer is empty!")
            return
        }
        selectionRect = null
        selectionMask = out
        hasSelection = true
        showStatus("Selection from image")
    }

    fun refreshWand() {
        val seed = wandSeed ?: return
        val layer = layers.getOrNull(activeLayerIdx) ?: return
        val found = CanvasTools.magicWand(layer.pixels, canvasW, canvasH, seed.x, seed.y, wandTolerance, wandContiguous)
        combineSelection(found, wandPrevMask)
    }

    // --- Color & Brush Helpers ---
    private fun modeColor(argb: Int): Int {
        if ((argb ushr 24) == 0) return argb
        return when (colorMode) {
            ColorMode.GRAY -> ColorModes.toGray(argb)
            ColorMode.INDEXED -> if (indexPalette.isNotEmpty()) ColorModes.nearestInPalette(argb, indexPalette) else argb
            else -> argb
        }
    }

    fun swapPrimarySecondary() {
        val tmp = primaryColor
        primaryColor = secondaryColor
        secondaryColor = tmp
        showStatus("Color 1 and 2 swapped")
    }

    fun toggleBrushEraser() {
        activeTool = if (activeTool == ToolType.ERASER || activeTool == ToolType.SPRAY_ERASER) {
            ToolType.PENCIL
        } else {
            lastEraserTool
        }
    }

    fun selectTool(tool: ToolType) {
        if (tool == ToolType.ERASER || tool == ToolType.SPRAY_ERASER) lastEraserTool = tool
        if (activeTool != tool && (linePoints.isNotEmpty() || curvePoints.isNotEmpty() || selPolyPoints.isNotEmpty())) {
            cancelPendingPoints()
        }
        if (activeTool == ToolType.MOVE && tool != ToolType.MOVE) {
            commitMoveOffset()
        }
        activeTool = tool
    }

    fun cycleMirror() {
        mirrorCount = when (mirrorCount) {
            1 -> 2
            2 -> if (!mirrorAxisY) { mirrorAxisY = true; 2 } else { mirrorAxisY = false; 4 }
            4 -> 6
            else -> 1
        }
    }

    // --- Symmetry ---
    private fun symPoint(px: Float, py: Float, k: Int): Pair<Float, Float> {
        if (k == 0) return px to py
        val ox = canvasW * 0.5f + mirrorOffsetX
        val oy = canvasH * 0.5f + mirrorOffsetY
        if (mirrorCount == 2 || mirrorCount == 4) {
            var rx = px
            var ry = py
            if (mirrorCount == 2 && mirrorAxisY) {
                if ((k and 1) != 0) ry = 2f * oy - ry
                return rx to ry
            }
            if ((k and 1) != 0) rx = 2f * ox - rx
            if ((k and 2) != 0) ry = 2f * oy - ry
            return rx to ry
        }
        val ang = 2.0 * PI * k / mirrorCount.toDouble()
        val ca = cos(ang).toFloat()
        val sa = sin(ang).toFloat()
        val dx = px - ox
        val dy = py - oy
        return (ox + dx * ca - dy * sa) to (oy + dx * sa + dy * ca)
    }

    private fun activeLayerEditable(): PixelLayer? {
        val layer = layers.getOrNull(activeLayerIdx) ?: return null
        if (layer.locked || layer.isFolder) {
            showStatus("Layer is locked!")
            return null
        }
        if (!layer.visible) return null
        return layer
    }

    private fun paintPixel(layer: PixelLayer, x: Int, y: Int, rawArgb: Int) {
        if (x !in 0 until canvasW || y !in 0 until canvasH || !isCellSelected(x, y)) return
        val idx = y * canvasW + x
        val col = modeColor(rawArgb)
        val sa = (col ushr 24) and 0xFF
        if (sa == 0) {
            // Erase
            if (brushOpacity >= 0.999f) {
                layer.pixels[idx] = 0
            } else {
                val base = strokeBackupPixels?.get(idx) ?: layer.pixels[idx]
                val ba = ((base ushr 24) and 0xFF) * (1f - brushOpacity)
                layer.pixels[idx] = ((ba.roundToInt().coerceIn(0, 255)) shl 24) or (base and 0x00FFFFFF)
            }
        } else if (brushOpacity >= 0.999f && sa == 255) {
            layer.pixels[idx] = col
        } else {
            val base = strokeBackupPixels?.get(idx) ?: layer.pixels[idx]
            layer.pixels[idx] = modeColor(CanvasBlend.blendPixel(base, col, 0, brushOpacity))
        }
    }

    private fun applyDot(layer: PixelLayer, x: Int, y: Int, col: Int, ditherOnly: Boolean = false, spray: Boolean = false) {
        if (spray) {
            val rad = max(2f, brushSize.toFloat())
            val count = max(1, (rad * 0.6f).toInt())
            repeat(count) {
                val ang = Random.nextFloat() * 2f * PI.toFloat()
                val dist = sqrt(Random.nextFloat()) * rad
                val px = x + (cos(ang) * dist).roundToInt()
                val py = y + (sin(ang) * dist).roundToInt()
                for (k in 0 until max(1, mirrorCount)) {
                    val (sx, sy) = symPoint(px + 0.5f, py + 0.5f, k)
                    val q = IntPoint(floor(sx).toInt(), floor(sy).toInt())
                    if (brushDoneCells.add(q)) paintPixel(layer, q.x, q.y, col)
                }
            }
            return
        }
        if (activeTipSamples.isNotEmpty() && !ditherOnly && (activeTool == ToolType.PENCIL || activeTool == ToolType.ERASER)) {
            for (k in 0 until max(1, mirrorCount)) {
                val (cx, cy) = symPoint(x + 0.5f, y + 0.5f, k)
                val baseX = floor(cx).toInt()
                val baseY = floor(cy).toInt()
                for (sample in activeTipSamples) {
                    val p = IntPoint(baseX + sample.dx, baseY + sample.dy)
                    val outCol = if (activeTool == ToolType.ERASER) 0
                    else if (tipOriginalColor) sample.argb
                    else ((sample.argb and 0xFF000000.toInt()) or (col and 0x00FFFFFF))
                    paintPixel(layer, p.x, p.y, outCol)
                }
            }
            return
        }
        val half = (brushSize - 1) / 2
        val radius = brushSize * 0.5f
        val mirrored = mirrorCount == 2 || mirrorCount == 4
        for (k in 0 until max(1, mirrorCount)) {
            val (cx, cy) = symPoint(x + 0.5f, y + 0.5f, k)
            val centerX = floor(cx).toInt()
            val centerY = floor(cy).toInt()
            for (dy in 0 until brushSize) {
                for (dx in 0 until brushSize) {
                    if (settings.brushShapeCircle && brushSize > 2) {
                        val odx = dx + 0.5f - radius
                        val ody = dy + 0.5f - radius
                        if (sqrt(odx * odx + ody * ody) > radius) continue
                    }
                    val (px, py) = if (mirrored) {
                        val (mx, my) = symPoint(x + dx - half + 0.5f, y + dy - half + 0.5f, k)
                        floor(mx).toInt() to floor(my).toInt()
                    } else {
                        (centerX + dx - half) to (centerY + dy - half)
                    }
                    if (ditherOnly && ditherDensity <= CanvasTools.bayerThreshold(px, py)) continue
                    paintPixel(layer, px, py, col)
                }
            }
        }
    }

    private fun recordPixelPerfect(layer: PixelLayer, p: IntPoint) {
        if (!pixelPerfect || brushSize != 1 || activeTipSamples.isNotEmpty()) return
        if (activeTool != ToolType.PENCIL && activeTool != ToolType.ERASER) return
        val backup = strokeBackupPixels ?: return
        if (ppStrokePts.isNotEmpty() && ppStrokePts.last() == p) return
        ppStrokePts.add(p)
        if (ppStrokePts.size >= 3) {
            val a = ppStrokePts[ppStrokePts.size - 3]
            val b = ppStrokePts[ppStrokePts.size - 2]
            val c = ppStrokePts[ppStrokePts.size - 1]
            val isDiag = abs(a.x - c.x) == 1 && abs(a.y - c.y) == 1
            val isCorner = (b.x == a.x && b.y == c.y) || (b.y == a.y && b.x == c.x)
            if (isDiag && isCorner && b.x in 0 until canvasW && b.y in 0 until canvasH && isCellSelected(b.x, b.y)) {
                for (k in 0 until max(1, mirrorCount)) {
                    val (sx, sy) = symPoint(b.x + 0.5f, b.y + 0.5f, k)
                    val qx = floor(sx).toInt()
                    val qy = floor(sy).toInt()
                    if (qx in 0 until canvasW && qy in 0 until canvasH && isCellSelected(qx, qy)) {
                        layer.pixels[qy * canvasW + qx] = backup[qy * canvasW + qx]
                    }
                }
                ppStrokePts.removeAt(ppStrokePts.size - 2)
            }
        }
    }

    private fun applyFxDot(layer: PixelLayer, cell: IntPoint, dxMove: Int, dyMove: Int) {
        val half = (brushSize - 1) / 2
        val radius = brushSize * 0.5f
        val writes = HashMap<IntPoint, Int>()
        for (k in 0 until max(1, mirrorCount)) {
            val (cx, cy) = symPoint(cell.x + 0.5f, cell.y + 0.5f, k)
            val base = IntPoint(floor(cx).toInt(), floor(cy).toInt())
            for (dy in 0 until brushSize) {
                for (dx in 0 until brushSize) {
                    if (brushSize > 2) {
                        val ox = dx + 0.5f - radius
                        val oy = dy + 0.5f - radius
                        if (sqrt(ox * ox + oy * oy) > radius + 0.1f) continue
                    }
                    val p = IntPoint(base.x + dx - half, base.y + dy - half)
                    if (p.x !in 0 until canvasW || p.y !in 0 until canvasH || !isCellSelected(p.x, p.y)) continue
                    if (writes.containsKey(p)) continue
                    if (activeTool != ToolType.SMUDGE && !brushDoneCells.add(p)) continue
                    writes[p] = computeFxColor(layer.pixels, p, dxMove, dyMove)
                }
            }
        }
        writes.forEach { (p, col) ->
            layer.pixels[p.y * canvasW + p.x] = modeColor(col)
        }
    }

    private fun computeFxColor(pixels: IntArray, p: IntPoint, dxMove: Int, dyMove: Int): Int {
        val c = pixels[p.y * canvasW + p.x]
        val s = brushOpacity
        val ca = ((c ushr 24) and 0xFF) / 255f
        val cr = ((c ushr 16) and 0xFF) / 255f
        val cg = ((c ushr 8) and 0xFF) / 255f
        val cb = (c and 0xFF) / 255f
        if (activeTool == ToolType.SMUDGE) {
            val qx = (p.x - dxMove).coerceIn(0, canvasW - 1)
            val qy = (p.y - dyMove).coerceIn(0, canvasH - 1)
            val q = pixels[qy * canvasW + qx]
            val t = (s * 0.85f).coerceIn(0f, 1f)
            return lerpArgb(c, q, t)
        }
        if (activeTool == ToolType.BLUR || activeTool == ToolType.SHARPEN) {
            var sr = 0f; var sg = 0f; var sb = 0f; var sa = 0f
            for (dy in -1..1) for (dx in -1..1) {
                val n = pixels[(p.y + dy).coerceIn(0, canvasH - 1) * canvasW + (p.x + dx).coerceIn(0, canvasW - 1)]
                val na = ((n ushr 24) and 0xFF) / 255f
                sr += (((n ushr 16) and 0xFF) / 255f) * na
                sg += (((n ushr 8) and 0xFF) / 255f) * na
                sb += ((n and 0xFF) / 255f) * na
                sa += na
            }
            if (sa <= 0f) return c
            val ar = sr / sa; val ag = sg / sa; val ab = sb / sa; val aa = sa / 9f
            return if (activeTool == ToolType.BLUR) {
                if (ca <= 0f) packArgb(ar, ag, ab, aa * s)
                else packArgb(cr + (ar - cr) * s, cg + (ag - cg) * s, cb + (ab - cb) * s, ca + (aa - ca) * s)
            } else {
                if (ca <= 0f) return c
                val k = s * 1.2f
                packArgb(cr + (cr - ar) * k, cg + (cg - ag) * k, cb + (cb - ab) * k, ca)
            }
        }
        if (ca <= 0f) return c
        return when (activeTool) {
            ToolType.DODGE -> packArgb(cr + (1f - cr) * s * 0.35f, cg + (1f - cg) * s * 0.35f, cb + (1f - cb) * s * 0.35f, ca)
            ToolType.BURN -> packArgb(cr * (1f - s * 0.35f), cg * (1f - s * 0.35f), cb * (1f - s * 0.35f), ca)
            ToolType.SPONGE -> {
                val hsv = rgbToHsv(c)
                val sat = if (spongeSaturate) hsv[1] * (1f + s * 0.5f) else hsv[1] * (1f - s * 0.5f)
                hsvToArgb(hsv[0], sat.coerceIn(0f, 1f), hsv[2], ca)
            }
            else -> c
        }
    }

    private fun packArgb(r: Float, g: Float, b: Float, a: Float): Int =
        ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24) or
            ((r.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 16) or
            ((g.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 8) or
            (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

    private fun lerpArgb(c1: Int, c2: Int, t: Float): Int {
        val a = (((c1 ushr 24) and 0xFF) + (((c2 ushr 24) and 0xFF) - ((c1 ushr 24) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val r = (((c1 ushr 16) and 0xFF) + (((c2 ushr 16) and 0xFF) - ((c1 ushr 16) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val g = (((c1 ushr 8) and 0xFF) + (((c2 ushr 8) and 0xFF) - ((c1 ushr 8) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val b = ((c1 and 0xFF) + ((c2 and 0xFF) - (c1 and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    // --- Touch / Stroke Lifecycle ---
    fun onCanvasTap(cell: IntPoint) {
        if (!hasActiveTab()) return
        if (pasteActive) return
        when (activeTool) {
            ToolType.EYEDROPPER -> pickColorAt(cell)
            ToolType.FILL -> {
                val layer = activeLayerEditable() ?: return
                pushUndo()
                val ok = CanvasTools.floodFill(layer.pixels, canvasW, canvasH, cell.x, cell.y, modeColor(primaryColor)) { x, y -> isCellSelected(x, y) }
                if (ok) rebuildComposite()
            }
            ToolType.MAGIC_WAND -> {
                val layer = layers.getOrNull(activeLayerIdx) ?: return
                wandSeed = cell
                wandPrevMask = currentSelectionAsSet()
                val found = CanvasTools.magicWand(layer.pixels, canvasW, canvasH, cell.x, cell.y, wandTolerance, wandContiguous)
                combineSelection(found, wandPrevMask)
            }
            ToolType.CURVE -> {
                curvePoints.add(cell)
                selectedPointIdx = curvePoints.lastIndex
            }
            ToolType.SELECT_LINE -> {
                selPolyPoints.add(cell)
                selectedPointIdx = selPolyPoints.lastIndex
            }
            ToolType.LINE -> {
                if (shapeKind > 0) {
                    if (linePoints.size >= 2) linePoints.clear()
                    linePoints.add(cell)
                    if (linePoints.size == 1) linePoints.add(cell)
                    selectedPointIdx = 1
                } else {
                    if (linePoints.isEmpty()) linePoints.add(cell)
                    linePoints.add(cell)
                    selectedPointIdx = linePoints.lastIndex
                }
            }
            else -> {
                beginStroke(cell)
                endStroke()
            }
        }
    }

    fun beginStroke(cell: IntPoint) {
        if (!hasActiveTab()) return
        stopAnimation()
        if (pasteActive) return
        when (activeTool) {
            ToolType.EYEDROPPER -> { pickColorAt(cell); return }
            ToolType.FILL -> { onCanvasTap(cell); return }
            ToolType.MAGIC_WAND -> { onCanvasTap(cell); return }
            ToolType.SELECT_RECT -> {
                lassoPoints.clear()
                lassoPoints.add(cell)
                lassoPoints.add(cell)
                return
            }
            ToolType.LASSO -> {
                lassoPoints.clear()
                lassoPoints.add(cell)
                return
            }
            ToolType.LINE -> {
                if (shapeKind > 0) {
                    linePoints.clear()
                    linePoints.add(cell)
                    linePoints.add(cell)
                } else {
                    if (linePoints.isEmpty()) linePoints.add(cell)
                    linePoints.add(cell)
                }
                selectedPointIdx = linePoints.lastIndex
                return
            }
            ToolType.CURVE -> {
                curvePoints.add(cell)
                selectedPointIdx = curvePoints.lastIndex
                return
            }
            ToolType.SELECT_LINE -> {
                selPolyPoints.add(cell)
                selectedPointIdx = selPolyPoints.lastIndex
                return
            }
            ToolType.MOVE -> {
                val layer = activeLayerEditable() ?: return
                if (moveBackupPixels == null) {
                    pendingStrokeSnapshot = captureSnapshot()
                    moveBackupPixels = layer.pixels.copyOf()
                    moveOffsetX = 0f
                    moveOffsetY = 0f
                    moveFlipH = false
                }
                return
            }
            else -> Unit
        }
        val layer = activeLayerEditable() ?: return
        pendingStrokeSnapshot = captureSnapshot()
        strokeBackupPixels = layer.pixels.copyOf()
        ppStrokePts.clear()
        brushDoneCells.clear()
        lastDrawnCell = cell
        when (activeTool) {
            ToolType.PENCIL -> {
                applyDot(layer, cell.x, cell.y, primaryColor)
                recordPixelPerfect(layer, cell)
            }
            ToolType.ERASER -> {
                applyDot(layer, cell.x, cell.y, 0)
                recordPixelPerfect(layer, cell)
            }
            ToolType.DITHER -> applyDot(layer, cell.x, cell.y, primaryColor, ditherOnly = true)
            ToolType.RANDOM_SPRAY -> applyDot(layer, cell.x, cell.y, primaryColor, spray = true)
            ToolType.SPRAY_ERASER -> applyDot(layer, cell.x, cell.y, 0, spray = true)
            ToolType.GRADIENT_DITHER -> {
                lassoPoints.clear()
                lassoPoints.add(cell)
                lassoPoints.add(cell)
            }
            else -> if (activeTool.isFxTool) applyFxDot(layer, cell, 0, 0)
        }
        rebuildComposite()
    }

    fun moveStroke(cell: IntPoint, dxPixels: Float = 0f, dyPixels: Float = 0f) {
        hoverCell = cell
        if (!hasActiveTab()) return
        when (activeTool) {
            ToolType.EYEDROPPER -> { pickColorAt(cell); return }
            ToolType.SELECT_RECT -> {
                if (lassoPoints.size >= 2) lassoPoints[1] = cell
                return
            }
            ToolType.LASSO -> {
                if (lassoPoints.isEmpty() || lassoPoints.last() != cell) lassoPoints.add(cell)
                return
            }
            ToolType.GRADIENT_DITHER -> {
                if (lassoPoints.size >= 2) lassoPoints[1] = cell
                return
            }
            ToolType.LINE -> {
                if (selectedPointIdx in linePoints.indices) {
                    val target = if (lineSnapToggle && shapeKind == 0 && selectedPointIdx > 0) {
                        CanvasTools.snapLineAseprite(linePoints[selectedPointIdx - 1], cell)
                    } else cell
                    linePoints[selectedPointIdx] = target
                }
                return
            }
            ToolType.CURVE -> {
                if (selectedPointIdx in curvePoints.indices) curvePoints[selectedPointIdx] = cell
                return
            }
            ToolType.SELECT_LINE -> {
                if (selectedPointIdx in selPolyPoints.indices) selPolyPoints[selectedPointIdx] = cell
                return
            }
            ToolType.MOVE -> {
                moveOffsetX += dxPixels
                moveOffsetY += dyPixels
                previewMoveTransform()
                return
            }
            else -> Unit
        }
        val layer = layers.getOrNull(activeLayerIdx) ?: return
        val prev = lastDrawnCell ?: cell
        if (prev == cell && activeTool != ToolType.RANDOM_SPRAY && activeTool != ToolType.SPRAY_ERASER) return
        val line = CanvasTools.lineCells(listOf(prev, cell))
        when (activeTool) {
            ToolType.PENCIL -> line.forEach {
                applyDot(layer, it.x, it.y, primaryColor)
                recordPixelPerfect(layer, it)
            }
            ToolType.ERASER -> line.forEach {
                applyDot(layer, it.x, it.y, 0)
                recordPixelPerfect(layer, it)
            }
            ToolType.DITHER -> line.forEach { applyDot(layer, it.x, it.y, primaryColor, ditherOnly = true) }
            ToolType.RANDOM_SPRAY -> applyDot(layer, cell.x, cell.y, primaryColor, spray = true)
            ToolType.SPRAY_ERASER -> applyDot(layer, cell.x, cell.y, 0, spray = true)
            else -> if (activeTool.isFxTool) {
                var p = prev
                for (pt in line.drop(1)) {
                    applyFxDot(layer, pt, pt.x - p.x, pt.y - p.y)
                    p = pt
                }
            }
        }
        lastDrawnCell = cell
        rebuildComposite()
    }

    fun endStroke() {
        when (activeTool) {
            ToolType.SELECT_RECT -> {
                if (lassoPoints.size >= 2) {
                    val a = lassoPoints[0]
                    val b = lassoPoints[1]
                    val x0 = min(a.x, b.x).coerceIn(0, canvasW - 1)
                    val y0 = min(a.y, b.y).coerceIn(0, canvasH - 1)
                    val x1 = max(a.x, b.x).coerceIn(0, canvasW - 1)
                    val y1 = max(a.y, b.y).coerceIn(0, canvasH - 1)
                    val set = HashSet<IntPoint>()
                    for (y in y0..y1) for (x in x0..x1) set.add(IntPoint(x, y))
                    combineSelection(set, currentSelectionAsSet())
                }
                lassoPoints.clear()
                return
            }
            ToolType.LASSO -> {
                if (lassoPoints.size >= 3) {
                    val poly = lassoPoints.toList()
                    val set = HashSet<IntPoint>()
                    for (y in 0 until canvasH) for (x in 0 until canvasW) {
                        if (CanvasTools.pointInPoly(x.toFloat(), y.toFloat(), poly)) set.add(IntPoint(x, y))
                    }
                    combineSelection(set, currentSelectionAsSet())
                }
                lassoPoints.clear()
                return
            }
            ToolType.GRADIENT_DITHER -> {
                if (lassoPoints.size >= 2) {
                    val layer = layers.getOrNull(activeLayerIdx)
                    if (layer != null && !layer.locked && !layer.isFolder) {
                        val a = lassoPoints[0]
                        val b = lassoPoints[1]
                        val dx = (b.x - a.x).toFloat()
                        val dy = (b.y - a.y).toFloat()
                        val lenSq = max(1f, dx * dx + dy * dy)
                        for (y in 0 until canvasH) {
                            for (x in 0 until canvasW) {
                                if (!isCellSelected(x, y)) continue
                                val t = (((x - a.x) * dx + (y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
                                val useSecond = t > CanvasTools.bayerThreshold(x, y)
                                paintPixel(layer, x, y, if (useSecond) secondaryColor else primaryColor)
                            }
                        }
                        rebuildComposite()
                    }
                }
                lassoPoints.clear()
            }
            ToolType.LINE, ToolType.CURVE, ToolType.SELECT_LINE, ToolType.MOVE -> return
            else -> Unit
        }
        pendingStrokeSnapshot?.let { pushUndoSnapshot(it) }
        pendingStrokeSnapshot = null
        strokeBackupPixels = null
        ppStrokePts.clear()
        brushDoneCells.clear()
        lastDrawnCell = null
    }

    fun cancelActiveStroke() {
        val snap = pendingStrokeSnapshot
        if (snap != null) {
            restoreSnapshot(snap)
            pendingStrokeSnapshot = null
            strokeBackupPixels = null
            ppStrokePts.clear()
            brushDoneCells.clear()
            lastDrawnCell = null
        }
    }

    fun pickColorAt(cell: IntPoint) {
        if (cell.x !in 0 until canvasW || cell.y !in 0 until canvasH) return
        val argb = compositeBuffer.getOrNull(cell.y * canvasW + cell.x) ?: return
        if (colorTarget == 2) secondaryColor = argb else primaryColor = argb
        if (activeTool == ToolType.EYEDROPPER) activeTool = ToolType.PENCIL
    }

    // --- Move Transform ---
    private fun previewMoveTransform() {
        val backup = moveBackupPixels ?: return
        val layer = layers.getOrNull(activeLayerIdx) ?: return
        val ox = moveOffsetX.roundToInt()
        val oy = moveOffsetY.roundToInt()
        val out = IntArray(canvasW * canvasH)
        for (y in 0 until canvasH) {
            for (x in 0 until canvasW) {
                val sx = if (moveFlipH) (canvasW - 1 - (x - ox)) else (x - ox)
                val sy = y - oy
                if (sx in 0 until canvasW && sy in 0 until canvasH) {
                    out[y * canvasW + x] = backup[sy * canvasW + sx]
                }
            }
        }
        layer.pixels = out
        rebuildComposite()
    }

    fun flipMoveHorizontal() {
        moveFlipH = !moveFlipH
        previewMoveTransform()
    }

    fun commitMoveOffset() {
        val snap = pendingStrokeSnapshot
        if (snap != null && moveBackupPixels != null) {
            pushUndoSnapshot(snap)
            showStatus("Transform applied!")
        }
        pendingStrokeSnapshot = null
        moveBackupPixels = null
        moveOffsetX = 0f
        moveOffsetY = 0f
        moveFlipH = false
    }

    fun cancelMoveOffset() {
        pendingStrokeSnapshot?.let { restoreSnapshot(it) }
        pendingStrokeSnapshot = null
        moveBackupPixels = null
        moveOffsetX = 0f
        moveOffsetY = 0f
        moveFlipH = false
    }

    // --- Point-Based Tools ---
    fun applyPendingPoints() {
        if (linePoints.isNotEmpty()) {
            val layer = activeLayerEditable() ?: return
            pushUndo()
            if (shapeKind > 0 && linePoints.size >= 2) {
                val a = linePoints[0]; val b = linePoints[1]
                val poly = CanvasTools.shapeOutline(a, b, shapeKind, shapeSides)
                if (shapeFill) {
                    for (y in 0 until canvasH) for (x in 0 until canvasW) {
                        if (CanvasTools.inShape(x + 0.5f, y + 0.5f, a, b, poly, shapeKind)) {
                            for (k in 0 until max(1, mirrorCount)) {
                                val (sx, sy) = symPoint(x + 0.5f, y + 0.5f, k)
                                paintPixel(layer, floor(sx).toInt(), floor(sy).toInt(), primaryColor)
                            }
                        }
                    }
                }
                val cells = CanvasTools.shapeOutlineCells(a, b, shapeKind, shapeSides, pixelPerfect, brushSize)
                stampCells(layer, cells)
            } else {
                val cells = CanvasTools.ppFilter(CanvasTools.lineCells(linePoints.toList()), pixelPerfect, brushSize)
                stampCells(layer, cells)
            }
            linePoints.clear()
            selectedPointIdx = -1
            rebuildComposite()
            showStatus("Points applied!")
        } else if (curvePoints.size >= 2) {
            val layer = activeLayerEditable() ?: return
            pushUndo()
            val cells = CanvasTools.bezierCells(curvePoints.toList(), pixelPerfect, brushSize)
            stampCells(layer, cells)
            curvePoints.clear()
            selectedPointIdx = -1
            rebuildComposite()
            showStatus("Points applied!")
        } else if (selPolyPoints.size >= 2) {
            val pts = selPolyPoints.toList()
            val newMask = HashSet<IntPoint>()
            if (pts.size == 2) {
                newMask.addAll(CanvasTools.lineCells(pts))
            } else {
                for (y in 0 until canvasH) for (x in 0 until canvasW) {
                    if (CanvasTools.pointInPoly(x.toFloat(), y.toFloat(), pts)) newMask.add(IntPoint(x, y))
                }
                for (i in pts.indices) {
                    newMask.addAll(CanvasTools.lineCells(listOf(pts[i], pts[(i + 1) % pts.size])))
                }
            }
            combineSelection(newMask, currentSelectionAsSet())
            selPolyPoints.clear()
            selectedPointIdx = -1
            showStatus("Points applied!")
        } else {
            cancelPendingPoints()
        }
    }

    private fun stampCells(layer: PixelLayer, cells: List<IntPoint>) {
        val secondSet = CanvasTools.secondToneIndices(cells.size, settings.twoToneLine, settings.twoTonePattern)
        cells.forEachIndexed { idx, p ->
            val col = if (secondSet.contains(idx)) secondaryColor else primaryColor
            applyDot(layer, p.x, p.y, col)
        }
    }

    fun cancelPendingPoints() {
        linePoints.clear()
        curvePoints.clear()
        selPolyPoints.clear()
        lassoPoints.clear()
        selectedPointIdx = -1
    }

    fun resetView() {
        zoom = 1f
        panX = 0f
        panY = 0f
        canvasRotation = 0f
        showStatus("Zoom & rotation reset")
    }

    // --- Layer Operations ---
    fun addLayer() {
        if (!hasActiveTab()) return
        pushUndo()
        val tab = currentTab() ?: return
        val id = tab.nextLayerId++
        val newLayer = PixelLayer(id, "Layer ${layers.size + 1}", canvasW, canvasH, IntArray(canvasW * canvasH))
        val insertAt = (activeLayerIdx + 1).coerceIn(0, layers.size)
        layers.add(insertAt, newLayer)
        activeLayerIdx = insertAt
        rebuildComposite()
    }

    fun addFolder() {
        if (!hasActiveTab()) return
        pushUndo()
        val tab = currentTab() ?: return
        val id = tab.nextLayerId++
        val folder = PixelLayer(id, "Group $id", canvasW, canvasH, IntArray(0), isFolder = true, expanded = true)
        val insertAt = (activeLayerIdx + 1).coerceIn(0, layers.size)
        layers.add(insertAt, folder)
        activeLayerIdx = insertAt
        rebuildComposite()
        showStatus("Folder Group $id created")
    }

    fun toggleLayerVisibility(idx: Int) {
        val l = layers.getOrNull(idx) ?: return
        pushUndo()
        layers[idx] = l.copy(visible = !l.visible)
        rebuildComposite()
    }

    fun toggleFolderExpanded(idx: Int) {
        val l = layers.getOrNull(idx) ?: return
        if (!l.isFolder) return
        layers[idx] = l.copy(expanded = !l.expanded)
    }

    fun toggleActiveLock() {
        val l = layers.getOrNull(activeLayerIdx) ?: return
        pushUndo()
        layers[activeLayerIdx] = l.copy(locked = !l.locked)
        showStatus(if (layers[activeLayerIdx].locked) "Layer locked" else "Layer unlocked")
    }

    fun toggleActiveClip() {
        if (activeLayerIdx <= 0) {
            showStatus("Clipping needs a base layer below!")
            return
        }
        val l = layers.getOrNull(activeLayerIdx) ?: return
        if (l.isFolder) return
        pushUndo()
        layers[activeLayerIdx] = l.copy(clipped = !l.clipped)
        rebuildComposite()
    }

    fun setActiveLayerOpacity(opacity: Float) {
        val l = layers.getOrNull(activeLayerIdx) ?: return
        layers[activeLayerIdx] = l.copy(opacity = opacity.coerceIn(0f, 1f))
        markDirty()
        rebuildComposite()
    }

    fun setActiveLayerBlend(blendIdx: Int) {
        val l = layers.getOrNull(activeLayerIdx) ?: return
        pushUndo()
        layers[activeLayerIdx] = l.copy(blend = blendIdx.coerceIn(0, 27))
        rebuildComposite()
    }

    fun moveLayerOrder(idx: Int, delta: Int) {
        val target = idx + delta
        if (idx !in layers.indices || target !in layers.indices) return
        pushUndo()
        val item = layers.removeAt(idx)
        layers.add(target, item)
        if (activeLayerIdx == idx) activeLayerIdx = target
        else if (activeLayerIdx == target) activeLayerIdx = idx
        rebuildComposite()
    }

    fun toggleLayerInFolder(idx: Int) {
        val l = layers.getOrNull(idx) ?: return
        if (l.isFolder) return
        pushUndo()
        if (l.parentId != -1) {
            layers[idx] = l.copy(parentId = -1)
            showStatus("Layer moved out of folder")
        } else {
            val folder = layers.firstOrNull { it.isFolder }
            if (folder != null) {
                layers[idx] = l.copy(parentId = folder.id)
                showStatus("Moved into ${folder.name}")
            } else {
                showStatus("Add a folder first")
            }
        }
        rebuildComposite()
    }

    fun mergeDown() {
        if (activeLayerIdx <= 0 || activeLayerIdx >= layers.size) {
            showStatus("No layer below")
            return
        }
        val upper = layers[activeLayerIdx]
        val lower = layers[activeLayerIdx - 1]
        if (upper.isFolder || lower.isFolder) return
        if (lower.locked) { showStatus("Layer is locked!"); return }
        pushUndo()
        val out = lower.pixels.copyOf()
        for (i in out.indices) {
            val src = upper.pixels[i]
            val effOp = if (upper.clipped) upper.opacity * (((out[i] ushr 24) and 0xFF) / 255f) else upper.opacity
            out[i] = CanvasBlend.blendPixel(out[i], src, upper.blend, effOp)
        }
        layers[activeLayerIdx - 1] = lower.copy(pixels = out)
        layers.removeAt(activeLayerIdx)
        activeLayerIdx--
        rebuildComposite()
        showStatus("Layer merged down")
    }

    fun stampVisible() {
        if (!hasActiveTab()) return
        pushUndo()
        val flat = getFlatImage(false)
        val tab = currentTab() ?: return
        val id = tab.nextLayerId++
        layers.add(PixelLayer(id, "Stamp $id", canvasW, canvasH, flat))
        activeLayerIdx = layers.lastIndex
        rebuildComposite()
        showStatus("Layer cloned!")
    }

    fun clearActiveLayer() {
        val l = activeLayerEditable() ?: return
        pushUndo()
        l.pixels = IntArray(canvasW * canvasH)
        rebuildComposite()
    }

    fun flipActiveLayer(horizontal: Boolean) {
        val l = activeLayerEditable() ?: return
        pushUndo()
        val out = IntArray(canvasW * canvasH)
        for (y in 0 until canvasH) for (x in 0 until canvasW) {
            val nx = if (horizontal) canvasW - 1 - x else x
            val ny = if (horizontal) y else canvasH - 1 - y
            out[ny * canvasW + nx] = l.pixels[y * canvasW + x]
        }
        layers[activeLayerIdx] = l.copy(pixels = out)
        rebuildComposite()
    }

    fun invertActiveLayerColors() {
        val l = activeLayerEditable() ?: return
        pushUndo()
        val px = l.pixels.copyOf()
        for (y in 0 until canvasH) for (x in 0 until canvasW) {
            if (!isCellSelected(x, y)) continue
            val idx = y * canvasW + x
            val c = px[idx]
            val a = c and 0xFF000000.toInt()
            if (a != 0) {
                val r = 255 - ((c ushr 16) and 0xFF)
                val g = 255 - ((c ushr 8) and 0xFF)
                val b = 255 - (c and 0xFF)
                px[idx] = a or (r shl 16) or (g shl 8) or b
            }
        }
        layers[activeLayerIdx] = l.copy(pixels = px)
        rebuildComposite()
        showStatus("Layer colors inverted")
    }

    fun deleteActiveLayer() {
        if (layers.size <= 1) {
            showStatus("At least 1 layer required")
            return
        }
        val target = layers.getOrNull(activeLayerIdx) ?: return
        pushUndo()
        if (target.isFolder) {
            for (i in layers.indices) {
                if (layers[i].parentId == target.id) layers[i] = layers[i].copy(parentId = -1)
            }
        }
        layers.removeAt(activeLayerIdx)
        activeLayerIdx = activeLayerIdx.coerceIn(0, layers.lastIndex)
        rebuildComposite()
    }

    fun renameLayer(idx: Int, newName: String) {
        val l = layers.getOrNull(idx) ?: return
        if (newName.isBlank()) return
        pushUndo()
        layers[idx] = l.copy(name = newName.trim())
    }

    fun importImageAsLayer(bytes: ByteArray, name: String = "Imported") {
        val decoded = FileFormats.decodeImageBytes(bytes)
        if (decoded == null) {
            showStatus("Could not load image")
            return
        }
        if (!hasActiveTab()) addNewTab(decoded.first.first.coerceAtMost(512), decoded.first.second.coerceAtMost(512))
        pushUndo()
        val (dims, px) = decoded
        val scaled = if (dims.first == canvasW && dims.second == canvasH) px
        else FileFormats.resizeNearest(px, dims.first, dims.second, canvasW, canvasH)
        val tab = currentTab() ?: return
        val id = tab.nextLayerId++
        layers.add(PixelLayer(id, name, canvasW, canvasH, scaled))
        activeLayerIdx = layers.lastIndex
        rebuildComposite()
        showStatus("Image imported to layer!")
    }

    fun cropToSelection() {
        if (!hasSelection) {
            showStatus("Drag a selection box, then tap Crop")
            return
        }
        val pts = currentSelectionAsSet()
        if (pts.isEmpty()) return
        val minX = pts.minOf { it.x }.coerceIn(0, canvasW - 1)
        val maxX = pts.maxOf { it.x }.coerceIn(0, canvasW - 1)
        val minY = pts.minOf { it.y }.coerceIn(0, canvasH - 1)
        val maxY = pts.maxOf { it.y }.coerceIn(0, canvasH - 1)
        val nw = (maxX - minX + 1).coerceAtLeast(8)
        val nh = (maxY - minY + 1).coerceAtLeast(8)
        pushUndo()
        for (i in layers.indices) {
            val l = layers[i]
            if (l.isFolder) continue
            val out = IntArray(nw * nh)
            for (y in 0 until min(nh, canvasH - minY)) {
                for (x in 0 until min(nw, canvasW - minX)) {
                    out[y * nw + x] = l.pixels[(y + minY) * canvasW + (x + minX)]
                }
            }
            layers[i] = l.copy(width = nw, height = nh, pixels = out)
        }
        canvasW = nw
        canvasH = nh
        compositeBuffer = IntArray(nw * nh)
        clearSelection(silent = true)
        rebuildComposite()
        showStatus("Canvas cropped ${nw}x${nh}")
    }

    // --- Copy / Cut / Paste / Text ---
    fun copyImage() {
        val l = layers.getOrNull(activeLayerIdx) ?: return
        if (l.isFolder) return
        val out = if (hasSelection) {
            val pts = currentSelectionAsSet()
            if (pts.isEmpty()) { showStatus("Layer/selection is empty"); return }
            val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
            val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
            val bw = maxX - minX + 1; val bh = maxY - minY + 1
            val buf = IntArray(bw * bh)
            pts.forEach { p ->
                if (p.x in 0 until canvasW && p.y in 0 until canvasH) {
                    buf[(p.y - minY) * bw + (p.x - minX)] = l.pixels[p.y * canvasW + p.x]
                }
            }
            Triple(bw, bh, buf)
        } else {
            Triple(canvasW, canvasH, l.pixels.copyOf())
        }
        canvasClipboard = out
        showStatus("Image copied")
    }

    fun cutImage() {
        val l = activeLayerEditable() ?: return
        copyImage()
        pushUndo()
        val px = l.pixels.copyOf()
        if (hasSelection) {
            currentSelectionAsSet().forEach { p ->
                if (p.x in 0 until canvasW && p.y in 0 until canvasH) px[p.y * canvasW + p.x] = 0
            }
        } else {
            px.fill(0)
        }
        layers[activeLayerIdx] = l.copy(pixels = px)
        rebuildComposite()
        showStatus("Image cut")
    }

    fun pasteImage() {
        val clip = canvasClipboard
        if (clip == null) {
            showStatus("Clipboard is empty")
            return
        }
        startPaste(clip.first, clip.second, clip.third)
    }

    fun startPaste(pw: Int, ph: Int, px: IntArray) {
        pasteW = pw
        pasteH = ph
        pastePixels = px
        pasteX = ((canvasW - pw) / 2).coerceAtLeast(0)
        pasteY = ((canvasH - ph) / 2).coerceAtLeast(0)
        pasteScale = 1f
        pasteBitmap = FileFormats.pixelsToBitmap(px, pw, ph)
        pasteActive = true
    }

    fun adjustPasteScale(factor: Float) {
        pasteScale = (pasteScale * factor).coerceIn(0.1f, 8f)
    }

    fun fitPasteToCanvas() {
        if (pasteW <= 0 || pasteH <= 0) return
        val sx = canvasW.toFloat() / pasteW
        val sy = canvasH.toFloat() / pasteH
        pasteScale = min(sx, sy)
        pasteX = ((canvasW - pasteW * pasteScale) * 0.5f).roundToInt()
        pasteY = ((canvasH - pasteH * pasteScale) * 0.5f).roundToInt()
    }

    fun applyPaste() {
        val src = pastePixels ?: return
        val tab = currentTab() ?: return
        pushUndo()
        val out = IntArray(canvasW * canvasH)
        val tw = max(1, (pasteW * pasteScale).roundToInt())
        val th = max(1, (pasteH * pasteScale).roundToInt())
        val scaled = FileFormats.resizeNearest(src, pasteW, pasteH, tw, th)
        for (y in 0 until th) {
            val dy = pasteY + y
            if (dy !in 0 until canvasH) continue
            for (x in 0 until tw) {
                val dx = pasteX + x
                if (dx !in 0 until canvasW) continue
                val c = scaled[y * tw + x]
                if ((c ushr 24) > 0) out[dy * canvasW + dx] = c
            }
        }
        val id = tab.nextLayerId++
        layers.add(PixelLayer(id, "Pasted $id", canvasW, canvasH, out))
        activeLayerIdx = layers.lastIndex
        cancelPaste()
        rebuildComposite()
        showStatus("Pasted to a new layer!")
    }

    fun cancelPaste() {
        pasteActive = false
        pastePixels = null
        pasteBitmap = null
    }

    fun addTextOverlay(text: String, sizePx: Float) {
        val rendered = FileFormats.drawTextOnPixels(canvasW, canvasH, text, sizePx, primaryColor)
        if (rendered == null) {
            showStatus("Text is unreadable, increase its size")
            return
        }
        startPaste(rendered.first.first, rendered.first.second, rendered.second)
        showStatus("Move the text, then tap Apply")
    }

    // --- Resize Canvas & Image ---
    fun resizeCanvas(newW: Int, newH: Int, anchorX: Int = 1, anchorY: Int = 1) {
        val nw = newW.coerceIn(8, 2048)
        val nh = newH.coerceIn(8, 2048)
        pushUndo()
        val offX = when (anchorX) { 0 -> 0; 2 -> nw - canvasW; else -> (nw - canvasW) / 2 }
        val offY = when (anchorY) { 0 -> 0; 2 -> nh - canvasH; else -> (nh - canvasH) / 2 }
        for (i in layers.indices) {
            val l = layers[i]
            if (l.isFolder) continue
            val out = IntArray(nw * nh)
            for (y in 0 until canvasH) {
                val dy = y + offY
                if (dy !in 0 until nh) continue
                for (x in 0 until canvasW) {
                    val dx = x + offX
                    if (dx !in 0 until nw) continue
                    out[dy * nw + dx] = l.pixels[y * canvasW + x]
                }
            }
            layers[i] = l.copy(width = nw, height = nh, pixels = out)
        }
        canvasW = nw; canvasH = nh
        compositeBuffer = IntArray(nw * nh)
        clearSelection(silent = true)
        rebuildComposite()
        showStatus("Canvas resized ${nw}x${nh}")
    }

    fun resizeImage(newW: Int, newH: Int, smooth: Boolean) {
        val nw = newW.coerceIn(8, 2048)
        val nh = newH.coerceIn(8, 2048)
        pushUndo()
        for (i in layers.indices) {
            val l = layers[i]
            if (l.isFolder) continue
            val out = FileFormats.resizeFiltered(l.pixels, canvasW, canvasH, nw, nh, smooth)
            layers[i] = l.copy(width = nw, height = nh, pixels = out)
        }
        canvasW = nw; canvasH = nh
        compositeBuffer = IntArray(nw * nh)
        clearSelection(silent = true)
        rebuildComposite()
        showStatus("Image resized ${nw}x${nh}")
    }

    // --- Color Modes & Indexed ---
    fun changeColorMode(mode: ColorMode) {
        if (mode == ColorMode.INDEXED) {
            activeDialog = ActiveDialog.INDEXED_CONVERT
            return
        }
        if (mode == colorMode) return
        if (mode != ColorMode.RGB) {
            pushUndo()
            val cache = HashMap<Int, Int>()
            layers.indices.forEach { i ->
                val l = layers[i]
                if (!l.isFolder && !l.locked) {
                    val px = l.pixels.copyOf()
                    ColorModes.applyModeToPixels(px, mode, indexPalette, cache)
                    layers[i] = l.copy(pixels = px)
                }
            }
            rebuildComposite()
        }
        colorMode = mode
        markDirty()
        showStatus("Color mode: ${mode.label}")
    }

    fun convertToIndexed(autoCount: Int) {
        val editable = layers.filter { !it.isFolder && !it.locked }
        if (editable.isEmpty()) { showStatus("Nothing to convert"); return }
        val pal = if (autoCount == 0) currentPaletteColors()
        else ColorModes.medianCutPalette(editable.map { it.pixels }, autoCount)
        if (pal.isEmpty()) { showStatus("Nothing to convert"); return }
        pushUndo()
        val cache = HashMap<Int, Int>()
        layers.indices.forEach { i ->
            val l = layers[i]
            if (!l.isFolder && !l.locked) {
                val px = l.pixels.copyOf()
                ColorModes.applyModeToPixels(px, ColorMode.INDEXED, pal, cache)
                layers[i] = l.copy(pixels = px)
            }
        }
        indexPalette = pal
        colorMode = ColorMode.INDEXED
        activeDialog = ActiveDialog.NONE
        rebuildComposite()
        showStatus("Converted to ${pal.size} colors")
    }

    // --- Brush Presets ---
    fun defineBrushPresetFromSelection() {
        if (!hasSelection) {
            showStatus("Select a non-empty area (max 128x128) first")
            return
        }
        val layer = layers.getOrNull(activeLayerIdx) ?: return
        val pts = currentSelectionAsSet().filter {
            it.x in 0 until canvasW && it.y in 0 until canvasH && ((layer.pixels[it.y * canvasW + it.x] ushr 24) and 0xFF) > 0
        }
        if (pts.isEmpty()) { showStatus("Select a non-empty area (max 128x128) first"); return }
        val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
        val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
        val bw = maxX - minX + 1; val bh = maxY - minY + 1
        if (bw > 128 || bh > 128) { showStatus("Select a non-empty area (max 128x128) first"); return }
        val out = IntArray(bw * bh)
        pts.forEach { p -> out[(p.y - minY) * bw + (p.x - minX)] = layer.pixels[p.y * canvasW + p.x] }
        val saved = storage.saveBrushPreset(out, bw, bh)
        customBrushPresets.add(saved)
        useBrushPreset(saved.path)
        showStatus("Brush preset saved. Pick Brush or Eraser to use it")
    }

    fun useBrushPreset(path: String) {
        activeBrushPresetPath = path
        activeBrushScale = 1f
        rebuildActiveTipSamples()
    }

    fun adjustBrushPresetScale(delta: Float) {
        activeBrushScale = (activeBrushScale + delta).coerceIn(0.25f, 4f)
        rebuildActiveTipSamples()
    }

    fun deleteBrushPreset(path: String) {
        storage.deleteBrushPreset(path)
        customBrushPresets.removeAll { it.path == path }
        if (activeBrushPresetPath == path) useBrushPreset("")
    }

    private fun rebuildActiveTipSamples() {
        val preset = customBrushPresets.firstOrNull { it.path == activeBrushPresetPath }
        if (preset == null) {
            activeTipSamples = emptyList()
            return
        }
        val tw = (preset.w * activeBrushScale).roundToInt().coerceIn(1, 128)
        val th = (preset.h * activeBrushScale).roundToInt().coerceIn(1, 128)
        val px = if (tw == preset.w && th == preset.h) preset.pixels
        else FileFormats.resizeNearest(preset.pixels, preset.w, preset.h, tw, th)
        val hx = (tw - 1) / 2
        val hy = (th - 1) / 2
        val list = mutableListOf<TipSample>()
        for (y in 0 until th) for (x in 0 until tw) {
            val c = px[y * tw + x]
            if ((c ushr 24) > 0) list.add(TipSample(x - hx, y - hy, c))
        }
        activeTipSamples = list
    }

    // --- Live Filter Dialog ---
    fun openFilter(id: String) {
        val layer = layers.getOrNull(activeLayerIdx)
        if (layer == null || layer.locked || layer.isFolder || !layer.visible) {
            showStatus("Choose a visible, unlocked layer")
            return
        }
        activeFilterId = id
        filterLayerIdx = activeLayerIdx
        filterOriginalPixels = layer.pixels.copyOf()
        val def = ImageFilters.ALL.firstOrNull { it.id == id } ?: return
        filterParams = def.sliders.associate { it.key to it.default }
        filterCurvePoints.clear()
        filterCurvePoints.add(0f to 0f)
        filterCurvePoints.add(1f to 1f)
        filterReplaceFrom = primaryColor
        filterReplaceTo = secondaryColor
        filterNoiseMono = true
        for (i in 0 until 8) filterMixerAdjust[i] = FloatArray(3)
        activeDialog = ActiveDialog.FILTER
        scheduleFilterPreview()
    }

    fun updateFilterParam(key: String, value: Float) {
        filterParams = filterParams.toMutableMap().apply { put(key, value) }
        scheduleFilterPreview()
    }

    fun scheduleFilterPreview() {
        filterPreviewJob?.cancel()
        val orig = filterOriginalPixels ?: return
        val lidx = filterLayerIdx
        val w = canvasW; val h = canvasH
        val id = activeFilterId
        val params = filterParams.toMap()
        val curve = filterCurvePoints.toList()
        val from = filterReplaceFrom; val to = filterReplaceTo
        val mono = filterNoiseMono
        val mix = filterMixerAdjust.map { it.copyOf() }
        val sel = if (hasSelection) currentSelectionAsSet() else null
        filterPreviewJob = viewModelScope.launch {
            delay(if (w * h > 65536) 240L else 60L)
            val result = withContext(Dispatchers.Default) {
                val filtered = ImageFilters.apply(orig, w, h, id, params, curve, from, to, mono, mix)
                if (sel == null) filtered
                else {
                    val mixed = orig.copyOf()
                    sel.forEach { p ->
                        if (p.x in 0 until w && p.y in 0 until h) {
                            mixed[p.y * w + p.x] = filtered[p.y * w + p.x]
                        }
                    }
                    mixed
                }
            }
            if (lidx in layers.indices && activeDialog == ActiveDialog.FILTER) {
                layers[lidx] = layers[lidx].copy(pixels = result)
                rebuildComposite()
            }
        }
    }

    fun applyFilter() {
        filterPreviewJob?.cancel()
        val orig = filterOriginalPixels ?: return
        val lidx = filterLayerIdx
        if (lidx in layers.indices) {
            val finalPx = layers[lidx].pixels.copyOf()
            layers[lidx] = layers[lidx].copy(pixels = orig)
            pushUndo()
            layers[lidx] = layers[lidx].copy(pixels = finalPx)
            rebuildComposite()
        }
        filterOriginalPixels = null
        activeDialog = ActiveDialog.NONE
        showStatus("Filter applied")
    }

    fun cancelFilter() {
        filterPreviewJob?.cancel()
        val orig = filterOriginalPixels
        val lidx = filterLayerIdx
        if (orig != null && lidx in layers.indices) {
            layers[lidx] = layers[lidx].copy(pixels = orig)
            rebuildComposite()
        }
        filterOriginalPixels = null
        activeDialog = ActiveDialog.NONE
    }

    // --- Palettes ---
    fun allPaletteNames(): List<String> = PaletteCatalog.PRESETS.keys.toList() + customPalettes.map { it.first }

    fun currentPaletteColors(): List<Int> {
        PaletteCatalog.PRESETS[currentPaletteName]?.let { return it }
        return customPalettes.firstOrNull { it.first == currentPaletteName }?.second ?: DEFAULT_PALETTE_COLORS
    }

    private fun ensureEditablePalette(): Int {
        val idx = customPalettes.indexOfFirst { it.first == currentPaletteName }
        if (idx >= 0) return idx
        val base = currentPaletteName
        var n = 1
        while (customPalettes.any { it.first == "$base $n" }) n++
        val newName = "$base $n"
        customPalettes.add(newName to currentPaletteColors())
        currentPaletteName = newName
        return customPalettes.lastIndex
    }

    fun addColorToPalette(argb: Int) {
        val idx = ensureEditablePalette()
        val (name, cols) = customPalettes[idx]
        customPalettes[idx] = name to (cols + argb)
        persistPalettes()
    }

    fun removeSelectedColorFromPalette() {
        val sel = selectedPaletteSwatchIdx
        if (sel < 0 || sel >= currentPaletteColors().size) return
        val idx = ensureEditablePalette()
        val (name, cols) = customPalettes[idx]
        customPalettes[idx] = name to cols.filterIndexed { i, _ -> i != sel }
        selectedPaletteSwatchIdx = -1
        persistPalettes()
    }

    fun createNewPalette() {
        var n = 1
        while (customPalettes.any { it.first == "Custom $n" }) n++
        val name = "Custom $n"
        customPalettes.add(name to emptyList())
        currentPaletteName = name
        selectedPaletteSwatchIdx = -1
        persistPalettes()
    }

    fun deleteCurrentPalette() {
        val removed = customPalettes.removeAll { it.first == currentPaletteName }
        if (removed) {
            currentPaletteName = "PICO-8"
            selectedPaletteSwatchIdx = -1
            persistPalettes()
        }
    }

    fun importPaletteBytes(bytes: ByteArray) {
        val cols = PaletteCatalog.decode(bytes)
        if (cols.isEmpty()) { showStatus("No colors found in file"); return }
        var n = 1
        while (customPalettes.any { it.first == "Import $n" }) n++
        val name = "Import $n"
        customPalettes.add(name to cols)
        currentPaletteName = name
        persistPalettes()
        showStatus("Palette imported")
    }

    private fun persistPalettes() {
        viewModelScope.launch {
            storage.saveCustomPalettes(linkedMapOf(*customPalettes.toTypedArray()))
        }
    }

    // --- Animation Timeline ---
    fun toggleAnimPanel() {
        if (!hasActiveTab()) return
        if (showAnimPanel) {
            stopAnimation()
            showAnimPanel = false
            onionBitmap = null
        } else {
            if (animFrames.isEmpty()) {
                animFrames.add(AnimFrame(nextFrameId++, captureSnapshot(), hold = 1))
                activeFrameIdx = 0
            } else {
                animFrames[activeFrameIdx].snapshot = captureSnapshot()
            }
            showAnimPanel = true
            updateOnionBitmap()
            animRevision++
        }
    }

    fun selectAnimFrame(idx: Int) {
        stopAnimation()
        if (animFrames.isEmpty()) return
        val target = ((idx % animFrames.size) + animFrames.size) % animFrames.size
        if (target == activeFrameIdx) return
        animFrames[activeFrameIdx].snapshot = captureSnapshot()
        activeFrameIdx = target
        restoreSnapshot(animFrames[target].snapshot)
        updateOnionBitmap()
        animRevision++
    }

    fun addAnimFrame(duplicate: Boolean) {
        stopAnimation()
        if (animFrames.isEmpty()) animFrames.add(AnimFrame(nextFrameId++, captureSnapshot(), 1))
        else animFrames[activeFrameIdx].snapshot = captureSnapshot()
        val base = animFrames[activeFrameIdx].snapshot
        val copy = if (duplicate) base.deepCopy()
        else base.copy(layers = base.layers.map { it.copy(pixels = if (it.isFolder) IntArray(0) else IntArray(canvasW * canvasH)) })
        val ins = (activeFrameIdx + 1).coerceIn(0, animFrames.size)
        animFrames.add(ins, AnimFrame(nextFrameId++, copy, if (duplicate) animFrames[activeFrameIdx].hold else 1))
        activeFrameIdx = ins
        restoreSnapshot(copy)
        updateOnionBitmap()
        animRevision++
    }

    fun deleteAnimFrame() {
        stopAnimation()
        if (animFrames.size <= 1) { showStatus("At least 1 frame is required"); return }
        animFrames.removeAt(activeFrameIdx)
        activeFrameIdx = activeFrameIdx.coerceIn(0, animFrames.lastIndex)
        restoreSnapshot(animFrames[activeFrameIdx].snapshot)
        updateOnionBitmap()
        animRevision++
    }

    fun moveAnimFrame(dir: Int) {
        stopAnimation()
        val j = activeFrameIdx + dir
        if (j !in animFrames.indices) return
        animFrames[activeFrameIdx].snapshot = captureSnapshot()
        val f = animFrames.removeAt(activeFrameIdx)
        animFrames.add(j, f)
        activeFrameIdx = j
        updateOnionBitmap()
        animRevision++
    }

    fun changeAnimFps(delta: Int) { animFps = (animFps + delta).coerceIn(1, 30) }
    fun changeFrameHold(delta: Int) {
        val f = animFrames.getOrNull(activeFrameIdx) ?: return
        f.hold = (f.hold + delta).coerceIn(1, 16)
        animRevision++
    }

    fun toggleOnionSkin() {
        animOnion = !animOnion
        updateOnionBitmap()
    }

    private fun updateOnionBitmap() {
        onionBitmap = if (animOnion && showAnimPanel && activeFrameIdx > 0 && activeFrameIdx < animFrames.size) {
            val prev = animFrames[activeFrameIdx - 1].snapshot
            val flat = CanvasBlend.compositeLayers(prev.layers, prev.w, prev.h, false)
            FileFormats.pixelsToBitmap(flat, prev.w, prev.h)
        } else null
    }

    fun togglePlayAnimation() {
        if (animPlaying) { stopAnimation(); return }
        if (animFrames.size < 2) { showStatus("Add at least 2 frames first"); return }
        animFrames[activeFrameIdx].snapshot = captureSnapshot()
        val order = mutableListOf<Int>()
        animFrames.forEachIndexed { idx, f -> repeat(f.hold) { order.add(idx) } }
        if (animPingPong && animFrames.size > 2) {
            val back = mutableListOf<Int>()
            for (idx in animFrames.lastIndex - 1 downTo 1) repeat(animFrames[idx].hold) { back.add(idx) }
            order.addAll(back)
        }
        val bitmaps = animFrames.map { f ->
            FileFormats.pixelsToBitmap(CanvasBlend.compositeLayers(f.snapshot.layers, f.snapshot.w, f.snapshot.h, true), f.snapshot.w, f.snapshot.h)
        }
        animPlaying = true
        animPlayJob = viewModelScope.launch {
            var pos = 0
            while (animPlaying) {
                val frameIdx = order[pos % order.size]
                playbackBitmap = bitmaps[frameIdx]
                delay((1000L / animFps).coerceAtLeast(33L))
                pos++
            }
        }
    }

    fun stopAnimation() {
        animPlaying = false
        animPlayJob?.cancel()
        animPlayJob = null
        playbackBitmap = null
    }

    // --- File Open / Save / Recent Workspace ---
    fun openDocumentUri(uri: Uri, displayName: String) {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } ?: run { showStatus("Could not open image"); return@launch }
            val ext = displayName.substringAfterLast('.', "").lowercase()
            if (ext == "ora") {
                val ora = FileFormats.decodeOra(bytes) ?: run { showStatus("Could not open .ora file"); return@launch }
                addNewTab(ora.first.first, ora.first.second, title = displayName.substringBeforeLast('.'))
                layers.clear()
                layers.addAll(ora.second)
                activeLayerIdx = layers.lastIndex
                rebuildComposite()
                recordRecent(displayName.substringBeforeLast('.'))
                showStatus("Opened: $displayName (${ora.second.size} layers)")
            } else {
                val decoded = FileFormats.decodeImageBytes(bytes) ?: run { showStatus("Could not open image"); return@launch }
                val (dims, px) = decoded
                addNewTab(dims.first, dims.second, title = displayName.substringBeforeLast('.'))
                layers.clear()
                layers.add(PixelLayer(10, displayName.substringBeforeLast('.'), dims.first, dims.second, px))
                activeLayerIdx = 0
                rebuildComposite()
                recordRecent(displayName.substringBeforeLast('.'))
                showStatus("Opened: $displayName")
            }
        }
    }

    fun saveExportToUri(uri: Uri, formatIdx: Int) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = when (formatIdx) {
                        0 -> FileFormats.encodePng(getFlatImage(bgMode == BgMode.WHITE), canvasW, canvasH, colorProfile)
                        1, 2 -> FileFormats.encodeJpeg(getFlatImage(true), canvasW, canvasH)
                        3 -> FileFormats.encodeWebp(getFlatImage(bgMode == BgMode.WHITE), canvasW, canvasH)
                        4 -> FileFormats.encodeSvg(getFlatImage(false), canvasW, canvasH)
                        5 -> FileFormats.encodeOra(layers, canvasW, canvasH)
                        else -> FileFormats.encodePng(getFlatImage(false), canvasW, canvasH, colorProfile)
                    }
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }.isSuccess
            }
            if (ok) {
                currentTab()?.dirty = false
                recordRecent(currentTab()?.title ?: "PixelArt")
                showStatus("Saved!")
            } else {
                showStatus("Export failed")
            }
        }
    }

    fun exportSpriteSheetToUri(uri: Uri, cols: Int, scale: Int, withBg: Boolean) {
        viewModelScope.launch {
            val framesPx = if (animFrames.isEmpty()) listOf(getFlatImage(withBg))
            else {
                animFrames[activeFrameIdx].snapshot = captureSnapshot()
                animFrames.map { CanvasBlend.compositeLayers(it.snapshot.layers, it.snapshot.w, it.snapshot.h, withBg) }
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val (dims, sheet) = FileFormats.packSpriteSheet(framesPx, canvasW, canvasH, cols, scale)
                    val png = FileFormats.encodePng(sheet, dims.first, dims.second, colorProfile)
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(png) }
                }.isSuccess
            }
            showStatus(if (ok) "Saved!" else "Export failed")
        }
    }

    private fun recordRecent(title: String) {
        val flat = getFlatImage(bgMode == BgMode.WHITE)
        val id = "rec_${System.currentTimeMillis()}"
        val (filePath, thumbPath) = storage.writeRecentSnapshot(id, flat, canvasW, canvasH)
        val item = RecentItem(id, title, canvasW, canvasH, System.currentTimeMillis(), thumbPath, filePath)
        recentItems.add(0, item)
        while (recentItems.size > 12) {
            storage.deleteRecentFiles(recentItems.removeAt(recentItems.lastIndex))
        }
        viewModelScope.launch { storage.saveRecentItems(recentItems) }
    }

    fun openRecentItem(item: RecentItem) {
        val file = File(item.filePath)
        if (!file.exists()) { removeRecentItem(item); return }
        val decoded = FileFormats.decodeImageBytes(file.readBytes()) ?: return
        val (dims, px) = decoded
        addNewTab(dims.first, dims.second, title = item.title)
        layers.clear()
        layers.add(PixelLayer(10, item.title, dims.first, dims.second, px))
        activeLayerIdx = 0
        rebuildComposite()
    }

    fun removeRecentItem(item: RecentItem) {
        storage.deleteRecentFiles(item)
        recentItems.remove(item)
        viewModelScope.launch { storage.saveRecentItems(recentItems) }
    }

    fun clearAllRecent() {
        storage.clearAllRecentFiles(recentItems)
        recentItems.clear()
        viewModelScope.launch { storage.saveRecentItems(recentItems) }
    }

    // --- Settings ---
    fun updateSettings(transform: (EditorSettings) -> EditorSettings) {
        val updated = transform(settings)
        settings = updated
        I18n.lang = updated.lang
        showRefWindow = updated.refVisible
        viewModelScope.launch { storage.saveSettings(updated) }
    }

    fun resetSettings() {
        val def = EditorSettings()
        settings = def
        I18n.lang = def.lang
        showRefWindow = def.refVisible
        viewModelScope.launch { storage.saveSettings(def) }
        showStatus("Settings reset")
    }

    fun loadReferenceImage(bytes: ByteArray) {
        val decoded = FileFormats.decodeImageBytes(bytes) ?: run { showStatus("Could not load image"); return }
        refImageBitmap = FileFormats.pixelsToBitmap(decoded.second, decoded.first.first, decoded.first.second)
        updateSettings { it.copy(refVisible = true, refLiveCanvas = false) }
        showStatus("Reference image loaded")
    }
}
