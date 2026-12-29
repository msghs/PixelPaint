package com.example.core

/** Direct port of scripts/layer_manager.gd for folder hierarchy and visibility. */
object LayerManager {

    fun isLayerEffectivelyVisible(layers: List<PixelLayer>, layer: PixelLayer): Boolean {
        if (!layer.visible) return false
        var pid = layer.parentId
        var guard = 0
        while (pid != -1 && guard < 32) {
            guard++
            val parent = layers.firstOrNull { it.id == pid } ?: break
            if (!parent.visible) return false
            pid = parent.parentId
        }
        return true
    }

    fun isLayerInFolder(layers: List<PixelLayer>, layerIdx: Int, folderId: Int): Boolean {
        if (layerIdx < 0 || layerIdx >= layers.size || folderId == -1) return false
        var pid = layers[layerIdx].parentId
        var guard = 0
        while (pid != -1 && guard < 32) {
            guard++
            if (pid == folderId) return true
            val parent = layers.firstOrNull { it.id == pid } ?: break
            pid = parent.parentId
        }
        return false
    }

    fun getFolderDescendantIndices(layers: List<PixelLayer>, folderIdx: Int): List<Int> {
        if (folderIdx < 0 || folderIdx >= layers.size) return emptyList()
        val fid = layers[folderIdx].id
        if (fid == -1) return emptyList()
        return layers.indices.filter { it != folderIdx && isLayerInFolder(layers, it, fid) }
    }

    fun isHiddenByCollapsedFolder(layers: List<PixelLayer>, layer: PixelLayer): Boolean {
        var pid = layer.parentId
        var guard = 0
        while (pid != -1 && guard < 32) {
            guard++
            val parent = layers.firstOrNull { it.id == pid } ?: break
            if (!parent.expanded) return true
            pid = parent.parentId
        }
        return false
    }

    fun getLayerDepth(layers: List<PixelLayer>, layer: PixelLayer): Int {
        var depth = 0
        var pid = layer.parentId
        while (pid != -1 && depth < 6) {
            val parent = layers.firstOrNull { it.id == pid } ?: break
            depth++
            pid = parent.parentId
        }
        return depth
    }
}
