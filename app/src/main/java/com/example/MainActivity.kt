package com.example

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.example.core.PaletteCatalog
import com.example.ui.PixelPaintScreen
import com.example.ui.theme.PixelPaintXTheme
import com.example.ui.viewmodel.PixelEditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: PixelEditorViewModel by viewModels()

    private var pendingExportFormatIdx = 0
    private var pendingSpriteCols = 4
    private var pendingSpriteScale = 1
    private var pendingSpriteWithBg = false
    private var pendingPaletteFormatIdx = 0

    private val openDocLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vm.openDocumentUri(uri, queryDisplayName(uri) ?: "image.png")
        }
    }

    private val importLayerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes != null) {
                    vm.importImageAsLayer(bytes, queryDisplayName(uri)?.substringBeforeLast('.') ?: "Imported")
                } else {
                    vm.showStatus("Could not load image")
                }
            }
        }
    }

    private val pickRefLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes != null) vm.loadReferenceImage(bytes)
            }
        }
    }

    private val importPaletteLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes != null) vm.importPaletteBytes(bytes)
            }
        }
    }

    private val saveExportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            vm.saveExportToUri(uri, pendingExportFormatIdx)
        }
    }

    private val saveSpriteSheetLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) {
            vm.exportSpriteSheetToUri(uri, pendingSpriteCols, pendingSpriteScale, pendingSpriteWithBg)
        }
    }

    private val savePaletteLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            val bytes = PaletteCatalog.encode(vm.currentPaletteColors(), pendingPaletteFormatIdx)
            lifecycleScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }.isSuccess
                }
                vm.showStatus(if (ok) "Palette exported" else "Export failed")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PixelPaintXTheme {
                PixelPaintScreen(
                    vm = vm,
                    onOpenFile = {
                        openDocLauncher.launch(arrayOf("image/*", "application/octet-stream"))
                    },
                    onImportImageLayer = {
                        importLayerLauncher.launch(arrayOf("image/*"))
                    },
                    onPickReferenceImage = {
                        pickRefLauncher.launch(arrayOf("image/*"))
                    },
                    onExportConfirmed = { fmtIdx, baseName ->
                        pendingExportFormatIdx = fmtIdx
                        val ext = when (fmtIdx) {
                            0 -> "png"
                            1 -> "jpg"
                            2 -> "jpeg"
                            3 -> "webp"
                            4 -> "svg"
                            5 -> "ora"
                            else -> "png"
                        }
                        saveExportLauncher.launch("$baseName.$ext")
                    },
                    onExportSpriteSheetConfirmed = { cols, scale, withBg ->
                        pendingSpriteCols = cols
                        pendingSpriteScale = scale
                        pendingSpriteWithBg = withBg
                        saveSpriteSheetLauncher.launch("spritesheet.png")
                    },
                    onImportPalette = {
                        importPaletteLauncher.launch(arrayOf("*/*"))
                    },
                    onExportPalette = { fmtIdx ->
                        pendingPaletteFormatIdx = fmtIdx
                        val ext = PaletteCatalog.FORMAT_EXT.getOrElse(fmtIdx) { "hex" }
                        val safeName = vm.currentPaletteName.replace(" ", "_").lowercase()
                        savePaletteLauncher.launch("$safeName.$ext")
                    }
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }
}
