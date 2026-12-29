package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.CustomBrushTip
import com.example.core.EditorSettings
import com.example.core.FileFormats
import com.example.core.RecentItem
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.pixelPaintStore by preferencesDataStore(name = "pixelpaint_settings")

/**
 * Local DataStore + internal app-directory storage for settings, custom palettes,
 * brush presets, and recent workspace thumbnails (zero broad storage permissions).
 */
class AppStorage(private val context: Context) {

    private val recentDir = File(context.filesDir, "recent").apply { mkdirs() }
    private val thumbDir = File(context.filesDir, "recent_thumbs").apply { mkdirs() }
    private val brushDir = File(context.filesDir, "brushes").apply { mkdirs() }

    private object Keys {
        val ICON_SIZE = intPreferencesKey("icon_size")
        val TEXT_SIZE = intPreferencesKey("text_size")
        val TOOL_SIDE = intPreferencesKey("tool_side")
        val TOOL_W = floatPreferencesKey("tool_w")
        val TOOL_H = floatPreferencesKey("tool_h")
        val LAYER_W = floatPreferencesKey("layer_w")
        val LAYER_H = floatPreferencesKey("layer_h")
        val TOOL_VALIGN = intPreferencesKey("tool_valign")
        val LAYER_ICON_SIZE = intPreferencesKey("layer_icon_size")
        val LAYER_TEXT_SIZE = intPreferencesKey("layer_text_size")
        val FONT_SIZE = intPreferencesKey("font_size")
        val LANG = stringPreferencesKey("lang")
        val UNDO_2F = booleanPreferencesKey("undo_2f")
        val REDO_3F = booleanPreferencesKey("redo_3f")
        val QUICK_PIPET = booleanPreferencesKey("quick_pipet")
        val SHOW_CURSOR = booleanPreferencesKey("show_cursor")
        val REF_VISIBLE = booleanPreferencesKey("ref_visible")
        val REF_LIVE = booleanPreferencesKey("ref_live")
        val BRUSH_CIRCLE = booleanPreferencesKey("brush_circle")
        val TWO_TONE = booleanPreferencesKey("two_tone")
        val TWO_TONE_PAT = stringPreferencesKey("two_tone_pat")
        val CUSTOM_PALETTES = stringPreferencesKey("custom_palettes")
        val RECENT_ITEMS = stringPreferencesKey("recent_items")
    }

    suspend fun loadSettings(): EditorSettings {
        val p = context.pixelPaintStore.data.first()
        return EditorSettings(
            iconSize = p[Keys.ICON_SIZE] ?: 24,
            textSize = p[Keys.TEXT_SIZE] ?: 8,
            toolSide = p[Keys.TOOL_SIDE] ?: 0,
            toolWidth = p[Keys.TOOL_W] ?: 62f,
            toolHeight = p[Keys.TOOL_H] ?: 400f,
            layerWidth = p[Keys.LAYER_W] ?: 320f,
            layerHeight = p[Keys.LAYER_H] ?: 266f,
            toolVAlign = p[Keys.TOOL_VALIGN] ?: 0,
            layerIconSize = p[Keys.LAYER_ICON_SIZE] ?: 22,
            layerTextSize = p[Keys.LAYER_TEXT_SIZE] ?: 11,
            fontSize = p[Keys.FONT_SIZE] ?: 11,
            lang = p[Keys.LANG] ?: "en",
            enableUndo2F = p[Keys.UNDO_2F] ?: true,
            enableRedo3F = p[Keys.REDO_3F] ?: true,
            enableQuickPipet = p[Keys.QUICK_PIPET] ?: true,
            showBrushCursor = p[Keys.SHOW_CURSOR] ?: true,
            refVisible = p[Keys.REF_VISIBLE] ?: false,
            refLiveCanvas = p[Keys.REF_LIVE] ?: true,
            brushShapeCircle = p[Keys.BRUSH_CIRCLE] ?: true,
            twoToneLine = p[Keys.TWO_TONE] ?: false,
            twoTonePattern = p[Keys.TWO_TONE_PAT] ?: "AB"
        )
    }

    suspend fun saveSettings(s: EditorSettings) {
        context.pixelPaintStore.edit { p ->
            p[Keys.ICON_SIZE] = s.iconSize
            p[Keys.TEXT_SIZE] = s.textSize
            p[Keys.TOOL_SIDE] = s.toolSide
            p[Keys.TOOL_W] = s.toolWidth
            p[Keys.TOOL_H] = s.toolHeight
            p[Keys.LAYER_W] = s.layerWidth
            p[Keys.LAYER_H] = s.layerHeight
            p[Keys.TOOL_VALIGN] = s.toolVAlign
            p[Keys.LAYER_ICON_SIZE] = s.layerIconSize
            p[Keys.LAYER_TEXT_SIZE] = s.layerTextSize
            p[Keys.FONT_SIZE] = s.fontSize
            p[Keys.LANG] = s.lang
            p[Keys.UNDO_2F] = s.enableUndo2F
            p[Keys.REDO_3F] = s.enableRedo3F
            p[Keys.QUICK_PIPET] = s.enableQuickPipet
            p[Keys.SHOW_CURSOR] = s.showBrushCursor
            p[Keys.REF_VISIBLE] = s.refVisible
            p[Keys.REF_LIVE] = s.refLiveCanvas
            p[Keys.BRUSH_CIRCLE] = s.brushShapeCircle
            p[Keys.TWO_TONE] = s.twoToneLine
            p[Keys.TWO_TONE_PAT] = s.twoTonePattern
        }
    }

    suspend fun loadCustomPalettes(): LinkedHashMap<String, List<Int>> {
        val raw = context.pixelPaintStore.data.first()[Keys.CUSTOM_PALETTES] ?: return linkedMapOf()
        val map = linkedMapOf<String, List<Int>>()
        runCatching {
            val obj = JSONObject(raw)
            obj.keys().forEach { k ->
                val arr = obj.getJSONArray(k)
                map[k] = List(arr.length()) { arr.getInt(it) }
            }
        }
        return map
    }

    suspend fun saveCustomPalettes(palettes: Map<String, List<Int>>) {
        val obj = JSONObject()
        palettes.forEach { (k, cols) ->
            val arr = JSONArray()
            cols.forEach { arr.put(it) }
            obj.put(k, arr)
        }
        context.pixelPaintStore.edit { it[Keys.CUSTOM_PALETTES] = obj.toString() }
    }

    suspend fun loadRecentItems(): List<RecentItem> {
        val raw = context.pixelPaintStore.data.first()[Keys.RECENT_ITEMS] ?: return emptyList()
        val list = mutableListOf<RecentItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    RecentItem(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        w = o.getInt("w"),
                        h = o.getInt("h"),
                        savedAtMs = o.getLong("savedAtMs"),
                        thumbPath = o.getString("thumbPath"),
                        filePath = o.getString("filePath")
                    )
                )
            }
        }
        return list.filter { File(it.filePath).exists() }
    }

    suspend fun saveRecentItems(items: List<RecentItem>) {
        val arr = JSONArray()
        items.take(12).forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("w", r.w)
                    put("h", r.h)
                    put("savedAtMs", r.savedAtMs)
                    put("thumbPath", r.thumbPath)
                    put("filePath", r.filePath)
                }
            )
        }
        context.pixelPaintStore.edit { it[Keys.RECENT_ITEMS] = arr.toString() }
    }

    fun writeRecentSnapshot(id: String, pixels: IntArray, w: Int, h: Int): Pair<String, String> {
        val png = FileFormats.encodePng(pixels, w, h, 0)
        val file = File(recentDir, "$id.png")
        file.writeBytes(png)
        val thumbSize = 96
        val tw: Int
        val th: Int
        if (w >= h) { tw = thumbSize; th = (h * thumbSize / w.coerceAtLeast(1)).coerceAtLeast(1) }
        else { th = thumbSize; tw = (w * thumbSize / h.coerceAtLeast(1)).coerceAtLeast(1) }
        val thumbPx = FileFormats.resizeNearest(pixels, w, h, tw, th)
        val thumbFile = File(thumbDir, "$id.png")
        thumbFile.writeBytes(FileFormats.encodePng(thumbPx, tw, th, 0))
        return file.absolutePath to thumbFile.absolutePath
    }

    fun deleteRecentFiles(item: RecentItem) {
        runCatching { File(item.filePath).delete() }
        runCatching { File(item.thumbPath).delete() }
    }

    fun clearAllRecentFiles(items: List<RecentItem>) {
        items.forEach { deleteRecentFiles(it) }
    }

    fun saveBrushPreset(pixels: IntArray, w: Int, h: Int): CustomBrushTip {
        val ts = System.currentTimeMillis()
        val f = File(brushDir, "brush_$ts.png")
        f.writeBytes(FileFormats.encodePng(pixels, w, h, 0))
        return CustomBrushTip(f.absolutePath, "Preset", w, h, pixels.copyOf())
    }

    fun loadBrushPresets(): List<CustomBrushTip> {
        return brushDir.listFiles { f -> f.extension == "png" }
            ?.sortedBy { it.name }
            ?.mapNotNull { file ->
                val decoded = FileFormats.decodeImageBytes(file.readBytes()) ?: return@mapNotNull null
                val (dims, px) = decoded
                CustomBrushTip(file.absolutePath, file.nameWithoutExtension, dims.first, dims.second, px)
            } ?: emptyList()
    }

    fun deleteBrushPreset(path: String) {
        runCatching { File(path).delete() }
    }
}
