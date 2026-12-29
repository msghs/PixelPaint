package com.example.core

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min

data class IntPoint(val x: Int, val y: Int)

data class IntRect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h
    val hasArea: Boolean get() = w > 0 && h > 0

    fun contains(px: Int, py: Int): Boolean = px >= x && py >= y && px < right && py < bottom

    fun intersect(other: IntRect): IntRect {
        val nx = max(x, other.x)
        val ny = max(y, other.y)
        val nr = min(right, other.right)
        val nb = min(bottom, other.bottom)
        return if (nr > nx && nb > ny) IntRect(nx, ny, nr - nx, nb - ny) else IntRect(0, 0, 0, 0)
    }

    fun merge(other: IntRect): IntRect {
        if (!hasArea) return other
        if (!other.hasArea) return this
        val nx = min(x, other.x)
        val ny = min(y, other.y)
        val nr = max(right, other.right)
        val nb = max(bottom, other.bottom)
        return IntRect(nx, ny, nr - nx, nb - ny)
    }
}

enum class ToolType {
    PENCIL,
    DITHER,
    GRADIENT_DITHER,
    RANDOM_SPRAY,
    ERASER,
    FILL,
    MAGIC_WAND,
    EYEDROPPER,
    LINE,
    CURVE,
    SELECT_RECT,
    SELECT_LINE,
    MOVE,
    SPRAY_ERASER,
    LASSO,
    BLUR,
    SHARPEN,
    SMUDGE,
    DODGE,
    BURN,
    SPONGE;

    val isFxTool: Boolean
        get() = this == BLUR || this == SHARPEN || this == SMUDGE ||
                this == DODGE || this == BURN || this == SPONGE

    val isSelectionTool: Boolean
        get() = this == SELECT_RECT || this == LASSO || this == SELECT_LINE || this == MAGIC_WAND
}

enum class BgMode { WHITE, LIGHT_CHECK, DARK_CHECK, TRANSPARENT }

enum class ColorMode(val label: String) {
    RGB("RGB Color"),
    CMYK("CMYK Color"),
    GRAY("Grayscale"),
    INDEXED("Indexed Color")
}

object BlendModes {
    val NAMES: List<String> = listOf(
        "Normal", "Darken", "Multiply", "Color Burn", "Linear Burn", "Darker Color",
        "Lighten", "Screen", "Color Dodge", "Linear Dodge", "Add", "Lighter Color",
        "Overlay", "Soft Light", "Hard Light", "Vivid Light", "Linear Light", "Pin Light", "Hard Mix",
        "Invert", "Difference", "Exclusion", "Subtract", "Divide",
        "Hue", "Saturation", "Color", "Luminosity"
    )
}

data class CanvasPreset(val label: String, val w: Int, val h: Int)

val CANVAS_PRESETS = listOf(
    CanvasPreset("Custom", 0, 0),
    CanvasPreset("16×16 (Icon)", 16, 16),
    CanvasPreset("32×32 (Sprite)", 32, 32),
    CanvasPreset("64×64 (Tile)", 64, 64),
    CanvasPreset("128×128 (Avatar)", 128, 128),
    CanvasPreset("256×256", 256, 256),
    CanvasPreset("512×512", 512, 512),
    CanvasPreset("1080×1080 (Square)", 1080, 1080),
    CanvasPreset("1920×1080 (HD)", 1920, 1080),
    CanvasPreset("1080×1920 (Portrait)", 1080, 1920)
)

val TWO_TONE_PRESETS = listOf(
    "1:1 (AB)" to "AB",
    "2:1 (AAB)" to "AAB",
    "1:2 (ABB)" to "ABB",
    "2:2 (AABB)" to "AABB",
    "3:1 (AAAB)" to "AAAB",
    "Custom" to ""
)

val COLOR_PROFILES = listOf("sRGB", "Display P3", "Adobe RGB")

val DEFAULT_PALETTE_COLORS: List<Int> = listOf(
    0xFF0D0F14.toInt(), 0xFFFFFFFF.toInt(), 0xFF9EA3AD.toInt(), 0xFFEB2929.toInt(),
    0xFFFA7317.toInt(), 0xFFFACC14.toInt(), 0xFF4ADE80.toInt(), 0xFF21C45E.toInt(),
    0xFF38BDF7.toInt(), 0xFF3B82F5.toInt(), 0xFFA854F7.toInt(), 0xFFED4799.toInt(),
    0xFF91400D.toInt(), 0xFFFCE0AB.toInt()
)

data class PixelLayer(
    val id: Int,
    var name: String,
    var width: Int,
    var height: Int,
    /** Premultiplied? No: straight ARGB_8888 matching Godot RGBA8 semantics. */
    var pixels: IntArray,
    var visible: Boolean = true,
    var opacity: Float = 1f,
    var blend: Int = 0,
    var locked: Boolean = false,
    var clipped: Boolean = false,
    var isFolder: Boolean = false,
    var expanded: Boolean = true,
    var parentId: Int = -1
) {
    fun deepCopy(): PixelLayer = copy(pixels = pixels.copyOf())
}

data class CanvasSnapshot(
    val w: Int,
    val h: Int,
    val layers: List<PixelLayer>,
    val activeLayerIdx: Int,
    val nextLayerId: Int
) {
    fun deepCopy(): CanvasSnapshot = copy(layers = layers.map { it.deepCopy() })
    fun byteSize(): Long = layers.sumOf { it.pixels.size.toLong() * 4L }
}

data class AnimFrame(
    val id: Long,
    var snapshot: CanvasSnapshot,
    var hold: Int = 1,
    val undoStack: MutableList<CanvasSnapshot> = mutableListOf(),
    val redoStack: MutableList<CanvasSnapshot> = mutableListOf()
)

data class EditorSettings(
    val iconSize: Int = 24,
    val textSize: Int = 8,
    val toolSide: Int = 0,          // 0 = Left, 1 = Right
    val toolWidth: Float = 72f,
    val toolHeight: Float = 392f,
    val layerWidth: Float = 340f,
    val layerHeight: Float = 266f,
    val toolVAlign: Int = 0,        // 0 = Top, 1 = Center, 2 = Bottom
    val layerIconSize: Int = 22,
    val layerTextSize: Int = 11,
    val fontSize: Int = 11,
    val lang: String = "en",        // "en" or "id"
    val enableUndo2F: Boolean = true,
    val enableRedo3F: Boolean = true,
    val enableQuickPipet: Boolean = true,
    val showBrushCursor: Boolean = true,
    val refVisible: Boolean = false,
    val refLiveCanvas: Boolean = true,
    val brushShapeCircle: Boolean = true,
    val twoToneLine: Boolean = false,
    val twoTonePattern: String = "AB"
)

data class RecentItem(
    val id: String,
    val title: String,
    val w: Int,
    val h: Int,
    val savedAtMs: Long,
    val thumbPath: String,
    val filePath: String
)

data class CustomBrushTip(
    val path: String,
    val name: String,
    val w: Int,
    val h: Int,
    val pixels: IntArray
)

data class TipSample(val dx: Int, val dy: Int, val argb: Int)

fun colorToArgb(c: Color): Int {
    val a = (c.alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val r = (c.red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val g = (c.green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val b = (c.blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

fun argbToColor(argb: Int): Color = Color(argb)

fun argbHex(argb: Int, withAlpha: Boolean = false): String {
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return if (withAlpha) {
        val a = (argb ushr 24) and 0xFF
        "%02X%02X%02X%02X".format(r, g, b, a)
    } else {
        "%02X%02X%02X".format(r, g, b)
    }
}

fun argbLuminance(argb: Int): Float {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    return 0.299f * r + 0.587f * g + 0.114f * b
}

fun rgbToHsv(argb: Int): FloatArray {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val delta = mx - mn
    var h = 0f
    if (delta > 0.00001f) {
        h = when (mx) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        h /= 6f
        if (h < 0f) h += 1f
    }
    val s = if (mx <= 0.00001f) 0f else delta / mx
    return floatArrayOf(h, s, mx)
}

fun hsvToArgb(h: Float, s: Float, v: Float, a: Float = 1f): Int {
    val hh = ((h % 1f) + 1f) % 1f
    val ss = s.coerceIn(0f, 1f)
    val vv = v.coerceIn(0f, 1f)
    val aa = (a.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
    val sector = hh * 6f
    val i = sector.toInt() % 6
    val f = sector - kotlin.math.floor(sector)
    val p = vv * (1f - ss)
    val q = vv * (1f - f * ss)
    val t = vv * (1f - (1f - f) * ss)
    val (r, g, b) = when (i) {
        0 -> Triple(vv, t, p)
        1 -> Triple(q, vv, p)
        2 -> Triple(p, vv, t)
        3 -> Triple(p, q, vv)
        4 -> Triple(t, p, vv)
        else -> Triple(vv, p, q)
    }
    val ri = (r * 255f + 0.5f).toInt().coerceIn(0, 255)
    val gi = (g * 255f + 0.5f).toInt().coerceIn(0, 255)
    val bi = (b * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (aa shl 24) or (ri shl 16) or (gi shl 8) or bi
}
