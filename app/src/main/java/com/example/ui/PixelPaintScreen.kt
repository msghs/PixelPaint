package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ColorMode
import com.example.core.I18n
import com.example.core.ImageFilters
import com.example.core.TWO_TONE_PRESETS
import com.example.core.ToolType
import com.example.core.argbToColor
import com.example.ui.components.AnimationPanel
import com.example.ui.components.EditorDialogs
import com.example.ui.components.LayerPanel
import com.example.ui.components.PixelCanvasView
import com.example.ui.components.PxSmallButton
import com.example.ui.components.ShadingPanel
import com.example.ui.components.WorkspaceOverlay
import com.example.ui.theme.MinecraftiaFont
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.ActiveDialog
import com.example.ui.viewmodel.PixelEditorViewModel
import kotlin.math.roundToInt

@Composable
fun PixelPaintScreen(
    vm: PixelEditorViewModel,
    onOpenFile: () -> Unit,
    onImportImageLayer: () -> Unit,
    onPickReferenceImage: () -> Unit,
    onExportConfirmed: (Int, String) -> Unit,
    onExportSpriteSheetConfirmed: (Int, Int, Boolean) -> Unit,
    onImportPalette: () -> Unit,
    onExportPalette: (Int) -> Unit
) {
    val hasPendingPoints = vm.linePoints.isNotEmpty() || vm.curvePoints.isNotEmpty() || vm.selPolyPoints.isNotEmpty()

    BackHandler(
        enabled = vm.activeDialog != ActiveDialog.NONE ||
            vm.showLayerPanel ||
            vm.showShadingPanel ||
            vm.showAnimPanel ||
            vm.pasteActive ||
            vm.moveBackupPixels != null ||
            hasPendingPoints
    ) {
        when {
            vm.activeDialog != ActiveDialog.NONE -> {
                if (vm.activeDialog == ActiveDialog.FILTER) vm.cancelFilter()
                else vm.activeDialog = ActiveDialog.NONE
            }
            vm.pasteActive -> vm.cancelPaste()
            vm.moveBackupPixels != null -> vm.cancelMoveOffset()
            hasPendingPoints -> vm.cancelPendingPoints()
            vm.showLayerPanel -> vm.showLayerPanel = false
            vm.showShadingPanel -> vm.showShadingPanel = false
            vm.showAnimPanel -> vm.toggleAnimPanel()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PxColors.Bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopMenuBar(
                vm = vm,
                onOpenFile = onOpenFile,
                onImportImageLayer = onImportImageLayer
            )
            TabStrip(vm)

            // Main canvas or minimized workspace
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (!vm.hasActiveTab()) {
                    WorkspaceOverlay(vm = vm, onOpenFile = onOpenFile)
                } else {
                    PixelCanvasView(vm = vm, modifier = Modifier.fillMaxSize())

                    // Floating Top-Left Undo/Redo + Deselect + Context Toolbars
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularHudButton(
                                resId = R.drawable.ic_px_undo,
                                desc = I18n.tr("Undo"),
                                enabled = vm.canUndo,
                                tag = "hud_undo_btn"
                            ) { vm.undo() }
                            CircularHudButton(
                                resId = R.drawable.ic_px_redo,
                                desc = I18n.tr("Redo"),
                                enabled = vm.canRedo,
                                tag = "hud_redo_btn"
                            ) { vm.redo() }

                            if (vm.hasSelection) {
                                PxSmallButton(
                                    text = "Deselect",
                                    bgColor = PxColors.PanelDark,
                                    onClick = { vm.clearSelection() },
                                    modifier = Modifier.testTag("hud_deselect_btn")
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${vm.canvasW}×${vm.canvasH}",
                                fontFamily = MinecraftiaFont,
                                fontSize = 8.sp,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PxColors.MenuBar)
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }

                        // Contextual action bars
                        if (hasPendingPoints) {
                            ContextBar {
                                PxSmallButton(text = "Apply", bgColor = PxColors.Accent, onClick = { vm.applyPendingPoints() }, modifier = Modifier.testTag("points_apply_btn"))
                                PxSmallButton(text = "Cancel", bgColor = PxColors.Danger, onClick = { vm.cancelPendingPoints() }, modifier = Modifier.testTag("points_cancel_btn"))
                            }
                        } else if (vm.pasteActive) {
                            ContextBar {
                                PxSmallButton(text = "Scale-", onClick = { vm.adjustPasteScale(0.85f) })
                                PxSmallButton(text = "Scale+", onClick = { vm.adjustPasteScale(1.18f) })
                                PxSmallButton(text = "Fit", onClick = { vm.fitPasteToCanvas() })
                                PxSmallButton(text = "Apply", bgColor = PxColors.Accent, onClick = { vm.applyPaste() }, modifier = Modifier.testTag("paste_apply_btn"))
                                PxSmallButton(text = "Cancel", bgColor = PxColors.Danger, onClick = { vm.cancelPaste() })
                            }
                        } else if (vm.activeTool == ToolType.MOVE && vm.moveBackupPixels != null) {
                            ContextBar {
                                PxSmallButton(text = "Flip H", onClick = { vm.flipMoveHorizontal() })
                                PxSmallButton(text = "Apply", bgColor = PxColors.Accent, onClick = { vm.commitMoveOffset() })
                                PxSmallButton(text = "Cancel", bgColor = PxColors.Danger, onClick = { vm.cancelMoveOffset() })
                            }
                        }

                        ToolOptionBar(vm)
                    }

                    // Reference Window (opposite side of toolbar)
                    if (vm.showRefWindow) {
                        val refBmp = if (vm.settings.refLiveCanvas) vm.compositeBitmap else vm.refImageBitmap
                        val refAlign = if (vm.settings.toolSide == 0) Alignment.TopEnd else Alignment.TopStart
                        Column(
                            modifier = Modifier
                                .align(refAlign)
                                .padding(top = 56.dp, start = 8.dp, end = 8.dp)
                                .width(104.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(PxColors.PanelDark)
                                .border(1.dp, PxColors.Line, RoundedCornerShape(6.dp))
                                .padding(4.dp)
                                .testTag("ref_window")
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Ref", fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextSecondary)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "X",
                                    fontFamily = MinecraftiaFont,
                                    fontSize = 8.sp,
                                    color = PxColors.Danger,
                                    modifier = Modifier.clickable {
                                        vm.updateSettings { it.copy(refVisible = false) }
                                    }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .background(PxColors.Bg)
                                    .clickable { onPickReferenceImage() },
                                contentAlignment = Alignment.Center
                            ) {
                                if (refBmp != null) {
                                    Image(
                                        bitmap = refBmp.asImageBitmap(),
                                        contentDescription = "Reference",
                                        filterQuality = FilterQuality.None,
                                        modifier = Modifier.fillMaxSize().padding(2.dp)
                                    )
                                } else {
                                    Text("Tap to\nload", fontFamily = MinecraftiaFont, fontSize = 7.sp, color = PxColors.TextSecondary)
                                }
                            }
                        }
                    }

                    // Floating ToolPill
                    val vAlign = when (vm.settings.toolVAlign) {
                        1 -> Alignment.CenterVertically
                        2 -> Alignment.Bottom
                        else -> Alignment.Top
                    }
                    val pillAlign = when (vm.settings.toolSide) {
                        1 -> when (vm.settings.toolVAlign) {
                            1 -> Alignment.CenterEnd
                            2 -> Alignment.BottomEnd
                            else -> Alignment.TopEnd
                        }
                        else -> when (vm.settings.toolVAlign) {
                            1 -> Alignment.CenterStart
                            2 -> Alignment.BottomStart
                            else -> Alignment.TopStart
                        }
                    }
                    @Suppress("UNUSED_VARIABLE")
                    val unused = vAlign
                    ToolPill(
                        vm = vm,
                        modifier = Modifier
                            .align(pillAlign)
                            .padding(
                                top = if (vm.settings.toolVAlign == 0) 96.dp else 8.dp,
                                bottom = 8.dp,
                                start = 6.dp,
                                end = 6.dp
                            )
                    )

                    // Floating Shading Panel
                    if (vm.showShadingPanel) {
                        ShadingPanel(
                            vm = vm,
                            onClose = { vm.showShadingPanel = false },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        )
                    }

                    // Floating Layer Panel
                    if (vm.showLayerPanel) {
                        LayerPanel(
                            vm = vm,
                            onImportImageLayer = onImportImageLayer,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }

                    // Animation Panel
                    if (vm.showAnimPanel) {
                        AnimationPanel(
                            vm = vm,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                }

                // Status Toast
                if (vm.statusMessage.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PxColors.MenuBar)
                            .border(1.dp, PxColors.AccentHighlight.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(vm.statusMessage, fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
                    }
                }
            }

            BottomBar(vm)
        }
    }

    EditorDialogs(
        vm = vm,
        onExportConfirmed = onExportConfirmed,
        onExportSpriteSheetConfirmed = onExportSpriteSheetConfirmed,
        onImportPalette = onImportPalette,
        onExportPalette = onExportPalette,
        onPickReferenceImage = onPickReferenceImage
    )
}

@Composable
private fun TopMenuBar(
    vm: PixelEditorViewModel,
    onOpenFile: () -> Unit,
    onImportImageLayer: () -> Unit
) {
    var showLogoMenu by remember { mutableStateOf(false) }
    var showFileMenu by remember { mutableStateOf(false) }
    var showEditMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(PxColors.MenuBar)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Logo Menu
        Box {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { showLogoMenu = true }
                    .testTag("menu_logo_btn"),
                contentAlignment = Alignment.Center
            ) {
                Image(painter = painterResource(R.drawable.ic_px_logo), contentDescription = "PixelPaint X", modifier = Modifier.size(22.dp))
            }
            DropdownMenu(expanded = showLogoMenu, onDismissRequest = { showLogoMenu = false }, modifier = Modifier.background(PxColors.Surface)) {
                PxMenuItem("About") { showLogoMenu = false; vm.activeDialog = ActiveDialog.ABOUT }
                PxMenuItem("Image Info") { showLogoMenu = false; vm.activeDialog = ActiveDialog.IMAGE_INFO }
                PxMenuItem("Settings") { showLogoMenu = false; vm.activeDialog = ActiveDialog.SETTINGS }
            }
        }

        // File Menu
        Box {
            MenuTextBtn(I18n.tr("File"), "menu_file_btn") { showFileMenu = true }
            DropdownMenu(expanded = showFileMenu, onDismissRequest = { showFileMenu = false }, modifier = Modifier.background(PxColors.Surface)) {
                PxMenuItem(I18n.tr("New Canvas")) { showFileMenu = false; vm.activeDialog = ActiveDialog.NEW_CANVAS }
                PxMenuItem(I18n.tr("Open File")) { showFileMenu = false; onOpenFile() }
                PxMenuItem("Import Image Layer") { showFileMenu = false; onImportImageLayer() }
                PxMenuItem("Save As / Export") { showFileMenu = false; vm.activeDialog = ActiveDialog.SAVE_AS }
                PxMenuItem("Export Sprite Sheet") { showFileMenu = false; vm.activeDialog = ActiveDialog.SPRITE_SHEET_EXPORT }
                PxMenuItem("Minimize to Workspace") { showFileMenu = false; vm.minimizeActiveTab() }
            }
        }

        // Edit Menu
        Box {
            MenuTextBtn(I18n.tr("Edit"), "menu_edit_btn") { showEditMenu = true }
            DropdownMenu(expanded = showEditMenu, onDismissRequest = { showEditMenu = false }, modifier = Modifier.background(PxColors.Surface).height(340.dp)) {
                PxMenuItem("Undo") { showEditMenu = false; vm.undo() }
                PxMenuItem("Redo") { showEditMenu = false; vm.redo() }
                PxMenuItem("Copy") { showEditMenu = false; vm.copyImage() }
                PxMenuItem("Cut") { showEditMenu = false; vm.cutImage() }
                PxMenuItem("Paste") { showEditMenu = false; vm.pasteImage() }
                PxMenuItem("Resize Canvas") { showEditMenu = false; vm.activeDialog = ActiveDialog.RESIZE_CANVAS }
                PxMenuItem("Resize Image") { showEditMenu = false; vm.activeDialog = ActiveDialog.RESIZE_IMAGE }
                PxMenuItem("Crop to Selection") { showEditMenu = false; vm.cropToSelection() }
                PxMenuItem("Define Brush From Sel") { showEditMenu = false; vm.defineBrushPresetFromSelection() }
                PxMenuItem("Mode: RGB") { showEditMenu = false; vm.changeColorMode(ColorMode.RGB) }
                PxMenuItem("Mode: CMYK") { showEditMenu = false; vm.changeColorMode(ColorMode.CMYK) }
                PxMenuItem("Mode: Grayscale") { showEditMenu = false; vm.changeColorMode(ColorMode.GRAY) }
                PxMenuItem("Mode: Indexed...") { showEditMenu = false; vm.changeColorMode(ColorMode.INDEXED) }
            }
        }

        MenuTextBtn(I18n.tr("Text"), "menu_text_btn") {
            vm.activeDialog = ActiveDialog.TEXT_INPUT
        }

        // Filter Menu
        Box {
            MenuTextBtn(I18n.tr("Filter"), "menu_filter_btn") { showFilterMenu = true }
            DropdownMenu(expanded = showFilterMenu, onDismissRequest = { showFilterMenu = false }, modifier = Modifier.background(PxColors.Surface).height(320.dp)) {
                ImageFilters.ALL.forEach { def ->
                    PxMenuItem(def.title) {
                        showFilterMenu = false
                        vm.openFilter(def.id)
                    }
                }
            }
        }

        MenuTextBtn("Anim", "menu_anim_btn", active = vm.showAnimPanel) {
            vm.toggleAnimPanel()
        }

        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(4.dp))
                .clickable { vm.activeDialog = ActiveDialog.SETTINGS }
                .testTag("menu_settings_btn"),
            contentAlignment = Alignment.Center
        ) {
            Image(painter = painterResource(R.drawable.ic_px_settings), contentDescription = "Settings", modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun MenuTextBtn(text: String, tag: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) PxColors.Accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextPrimary)
    }
}

@Composable
private fun PxMenuItem(label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextPrimary) },
        onClick = onClick
    )
}

@Composable
private fun TabStrip(vm: PixelEditorViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(PxColors.Bg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        vm.tabs.forEachIndexed { idx, tab ->
            val isActive = !vm.workspaceMinimized && idx == vm.activeTabIdx
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                    .background(if (isActive) PxColors.Surface else PxColors.MenuBar)
                    .border(1.dp, if (isActive) PxColors.Accent else PxColors.Line, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                    .clickable { vm.switchToTab(idx) }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = if (tab.dirty) "${tab.title}*" else tab.title,
                    fontFamily = MinecraftiaFont,
                    fontSize = 8.sp,
                    color = if (isActive) PxColors.TextPrimary else PxColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "×",
                    fontFamily = MinecraftiaFont,
                    fontSize = 9.sp,
                    color = PxColors.TextSecondary,
                    modifier = Modifier.clickable { vm.requestCloseTab(idx) }
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(PxColors.Surface)
                .border(1.dp, PxColors.Line, RoundedCornerShape(4.dp))
                .clickable { vm.activeDialog = ActiveDialog.NEW_CANVAS }
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .testTag("tab_new_btn")
        ) {
            Text("+", fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextPrimary)
        }
        if (vm.hasActiveTab()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(PxColors.Surface)
                    .border(1.dp, PxColors.Line, RoundedCornerShape(4.dp))
                    .clickable { vm.minimizeActiveTab() }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("—", fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun CircularHudButton(
    resId: Int,
    desc: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(CircleShape)
            .background(if (enabled) PxColors.CircleBtn else PxColors.CircleBtn.copy(alpha = 0.35f))
            .border(1.dp, PxColors.Line, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(resId),
            contentDescription = desc,
            alpha = if (enabled) 1f else 0.4f,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ContextBar(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PxColors.PanelDark)
            .border(1.dp, PxColors.Line, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun ToolOptionBar(vm: PixelEditorViewModel) {
    val showBar = vm.activeTool.isSelectionTool ||
        vm.activeTool == ToolType.LINE ||
        vm.activeTool == ToolType.SPONGE ||
        vm.mirrorCount > 1 ||
        vm.customBrushPresets.isNotEmpty()
    if (!showBar) return

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PxColors.PanelDark.copy(alpha = 0.9f))
            .border(1.dp, PxColors.Line, RoundedCornerShape(8.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (vm.activeTool.isSelectionTool) {
            listOf("New", "Add", "Sub").forEachIndexed { idx, lbl ->
                PxSmallButton(
                    text = lbl,
                    bgColor = if (vm.selMode == idx) PxColors.Accent else PxColors.Surface,
                    onClick = { vm.selMode = idx }
                )
            }
        }
        if (vm.activeTool == ToolType.MAGIC_WAND) {
            PxSmallButton(
                text = if (vm.wandContiguous) "Contig" else "Global",
                onClick = { vm.wandContiguous = !vm.wandContiguous; vm.refreshWand() }
            )
            Text("Tol:${(vm.wandTolerance * 100).roundToInt()}", fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextSecondary)
            Slider(
                value = vm.wandTolerance,
                onValueChange = { vm.wandTolerance = it; vm.refreshWand() },
                valueRange = 0f..0.6f,
                colors = SliderDefaults.colors(thumbColor = PxColors.AccentHighlight, activeTrackColor = PxColors.Accent),
                modifier = Modifier.width(80.dp).height(20.dp)
            )
        }
        if (vm.activeTool == ToolType.LINE) {
            listOf("Line", "Rect", "Oval", "Poly").forEachIndexed { idx, lbl ->
                PxSmallButton(
                    text = lbl,
                    bgColor = if (vm.shapeKind == idx) PxColors.Accent else PxColors.Surface,
                    onClick = { vm.shapeKind = idx; vm.cancelPendingPoints() }
                )
            }
            if (vm.shapeKind > 0) {
                PxSmallButton(
                    text = if (vm.shapeFill) "Fill:ON" else "Fill:OFF",
                    onClick = { vm.shapeFill = !vm.shapeFill }
                )
            }
            if (vm.shapeKind == 3) {
                PxSmallButton(text = "-", onClick = { vm.shapeSides = (vm.shapeSides - 1).coerceAtLeast(3) })
                Text("${vm.shapeSides}s", fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextPrimary)
                PxSmallButton(text = "+", onClick = { vm.shapeSides = (vm.shapeSides + 1).coerceAtMost(12) })
            }
            PxSmallButton(
                text = if (vm.settings.twoToneLine) "2T:${vm.settings.twoTonePattern}" else "2T:OFF",
                onClick = {
                    val curIdx = TWO_TONE_PRESETS.indexOfFirst { it.second == vm.settings.twoTonePattern }
                    val next = if (!vm.settings.twoToneLine) TWO_TONE_PRESETS.first()
                    else TWO_TONE_PRESETS.getOrNull((curIdx + 1) % TWO_TONE_PRESETS.size)
                    if (next == null || next.second.isEmpty()) {
                        vm.updateSettings { it.copy(twoToneLine = false) }
                    } else {
                        vm.updateSettings { it.copy(twoToneLine = true, twoTonePattern = next.second) }
                    }
                }
            )
        }
        if (vm.activeTool == ToolType.SPONGE) {
            PxSmallButton(
                text = if (vm.spongeSaturate) "Saturate" else "Desaturate",
                onClick = { vm.spongeSaturate = !vm.spongeSaturate }
            )
        }
        if (vm.mirrorCount > 1) {
            Text(
                if (vm.mirrorCount == 2) (if (vm.mirrorAxisY) "Mirror Y" else "Mirror X") else "Sym ${vm.mirrorCount}x",
                fontFamily = MinecraftiaFont,
                fontSize = 8.sp,
                color = PxColors.AccentHighlight
            )
            PxSmallButton(text = "Off", onClick = { vm.mirrorCount = 1 })
        }
        if (vm.customBrushPresets.isNotEmpty() && (vm.activeTool == ToolType.PENCIL || vm.activeTool == ToolType.ERASER)) {
            PxSmallButton(
                text = "Std",
                bgColor = if (vm.activeBrushPresetPath.isEmpty()) PxColors.Accent else PxColors.Surface,
                onClick = { vm.useBrushPreset("") }
            )
            vm.customBrushPresets.forEachIndexed { idx, tip ->
                PxSmallButton(
                    text = "B${idx + 1}",
                    bgColor = if (vm.activeBrushPresetPath == tip.path) PxColors.Accent else PxColors.Surface,
                    onClick = { vm.useBrushPreset(tip.path) }
                )
            }
        }
    }
}

@Composable
private fun ToolPill(vm: PixelEditorViewModel, modifier: Modifier = Modifier) {
    var showDitherMenu by remember { mutableStateOf(false) }
    var showEraserMenu by remember { mutableStateOf(false) }
    var showLineMenu by remember { mutableStateOf(false) }
    var showSelMenu by remember { mutableStateOf(false) }
    var showFxMenu by remember { mutableStateOf(false) }

    val iconSz = vm.settings.iconSize.dp.coerceIn(18.dp, 30.dp)

    Column(
        modifier = modifier
            .width(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(PxColors.ToolPill)
            .border(1.dp, PxColors.Line, RoundedCornerShape(14.dp))
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ToolIconBtn(R.drawable.ic_px_move, "Move", vm.activeTool == ToolType.MOVE, iconSz, "tool_move") {
            vm.selectTool(ToolType.MOVE)
        }
        ToolIconBtn(R.drawable.ic_px_kuas, "Brush", vm.activeTool == ToolType.PENCIL, iconSz, "tool_brush") {
            vm.selectTool(ToolType.PENCIL)
        }
        Box {
            ToolIconBtn(
                if (vm.activeTool == ToolType.RANDOM_SPRAY) R.drawable.ic_px_acak else R.drawable.ic_px_dither,
                "Dither / Spray",
                vm.activeTool == ToolType.DITHER || vm.activeTool == ToolType.RANDOM_SPRAY,
                iconSz,
                "tool_dither"
            ) { showDitherMenu = true }
            DropdownMenu(expanded = showDitherMenu, onDismissRequest = { showDitherMenu = false }, modifier = Modifier.background(PxColors.Surface)) {
                PxMenuItem("Dither Brush") { showDitherMenu = false; vm.selectTool(ToolType.DITHER) }
                PxMenuItem("Random Spray") { showDitherMenu = false; vm.selectTool(ToolType.RANDOM_SPRAY) }
            }
        }
        Box {
            ToolIconBtn(
                R.drawable.ic_px_hapus,
                "Eraser",
                vm.activeTool == ToolType.ERASER || vm.activeTool == ToolType.SPRAY_ERASER,
                iconSz,
                "tool_eraser"
            ) {
                if (vm.activeTool == ToolType.ERASER || vm.activeTool == ToolType.SPRAY_ERASER) showEraserMenu = true
                else vm.selectTool(ToolType.ERASER)
            }
            DropdownMenu(expanded = showEraserMenu, onDismissRequest = { showEraserMenu = false }, modifier = Modifier.background(PxColors.Surface)) {
                PxMenuItem("Pixel Eraser") { showEraserMenu = false; vm.selectTool(ToolType.ERASER) }
                PxMenuItem("Spray Eraser") { showEraserMenu = false; vm.selectTool(ToolType.SPRAY_ERASER) }
            }
        }
        ToolIconBtn(R.drawable.ic_px_ember, "Fill", vm.activeTool == ToolType.FILL, iconSz, "tool_fill") {
            vm.selectTool(ToolType.FILL)
        }
        ToolIconBtn(R.drawable.ic_px_wand, "Magic Wand", vm.activeTool == ToolType.MAGIC_WAND, iconSz, "tool_wand") {
            vm.selectTool(ToolType.MAGIC_WAND)
        }
        ToolIconBtn(R.drawable.ic_px_pipet, "Eyedropper", vm.activeTool == ToolType.EYEDROPPER, iconSz, "tool_pipet") {
            vm.selectTool(ToolType.EYEDROPPER)
        }
        Box {
            ToolIconBtn(R.drawable.ic_px_garis, "Line / Shapes", vm.activeTool == ToolType.LINE, iconSz, "tool_line") {
                if (vm.activeTool == ToolType.LINE) showLineMenu = true
                else vm.selectTool(ToolType.LINE)
            }
            DropdownMenu(expanded = showLineMenu, onDismissRequest = { showLineMenu = false }, modifier = Modifier.background(PxColors.Surface)) {
                PxMenuItem("Line") { showLineMenu = false; vm.shapeKind = 0; vm.selectTool(ToolType.LINE) }
                PxMenuItem("Rectangle") { showLineMenu = false; vm.shapeKind = 1; vm.selectTool(ToolType.LINE) }
                PxMenuItem("Circle / Oval") { showLineMenu = false; vm.shapeKind = 2; vm.selectTool(ToolType.LINE) }
                PxMenuItem("Polygon") { showLineMenu = false; vm.shapeKind = 3; vm.selectTool(ToolType.LINE) }
            }
        }
        ToolIconBtn(R.drawable.ic_px_kurva, "Curve", vm.activeTool == ToolType.CURVE, iconSz, "tool_curve") {
            vm.selectTool(ToolType.CURVE)
        }
        Box {
            ToolIconBtn(
                R.drawable.ic_px_sel_rect,
                "Select / Lasso",
                vm.activeTool == ToolType.SELECT_RECT || vm.activeTool == ToolType.LASSO,
                iconSz,
                "tool_sel"
            ) {
                if (vm.activeTool == ToolType.SELECT_RECT || vm.activeTool == ToolType.LASSO) showSelMenu = true
                else vm.selectTool(ToolType.SELECT_RECT)
            }
            DropdownMenu(expanded = showSelMenu, onDismissRequest = { showSelMenu = false }, modifier = Modifier.background(PxColors.Surface)) {
                PxMenuItem("Rect Select") { showSelMenu = false; vm.selectTool(ToolType.SELECT_RECT) }
                PxMenuItem("Lasso Select") { showSelMenu = false; vm.selectTool(ToolType.LASSO) }
            }
        }
        ToolIconBtn(R.drawable.ic_px_sel_line, "Point Select", vm.activeTool == ToolType.SELECT_LINE, iconSz, "tool_sel_pt") {
            vm.selectTool(ToolType.SELECT_LINE)
        }
        ToolIconBtn(R.drawable.ic_px_mirror, "Mirror / Symmetry", vm.mirrorCount > 1, iconSz, "tool_mirror") {
            vm.cycleMirror()
        }
        ToolIconBtn(R.drawable.ic_px_grid, "Grid", vm.showGrid, iconSz, "tool_grid") {
            vm.activeDialog = ActiveDialog.GRID_SETTINGS
        }
        Box {
            ToolTextChip("Fx", vm.activeTool.isFxTool, "tool_fx") { showFxMenu = true }
            DropdownMenu(expanded = showFxMenu, onDismissRequest = { showFxMenu = false }, modifier = Modifier.background(PxColors.Surface)) {
                PxMenuItem("Blur") { showFxMenu = false; vm.selectTool(ToolType.BLUR) }
                PxMenuItem("Sharpen") { showFxMenu = false; vm.selectTool(ToolType.SHARPEN) }
                PxMenuItem("Smudge") { showFxMenu = false; vm.selectTool(ToolType.SMUDGE) }
                PxMenuItem("Dodge") { showFxMenu = false; vm.selectTool(ToolType.DODGE) }
                PxMenuItem("Burn") { showFxMenu = false; vm.selectTool(ToolType.BURN) }
                PxMenuItem("Sponge") { showFxMenu = false; vm.selectTool(ToolType.SPONGE) }
            }
        }
        ToolIconBtn(R.drawable.ic_px_grad_dither, "Gradient Dither", vm.activeTool == ToolType.GRADIENT_DITHER, iconSz, "tool_grad_dither") {
            vm.selectTool(ToolType.GRADIENT_DITHER)
        }
        ToolIconBtn(R.drawable.ic_px_kanvas, "Crop to Selection", false, iconSz, "tool_crop") {
            vm.cropToSelection()
        }
    }
}

@Composable
private fun ToolIconBtn(
    resId: Int,
    desc: String,
    active: Boolean,
    iconSize: androidx.compose.ui.unit.Dp,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) PxColors.Accent else Color.Transparent)
            .border(if (active) 1.dp else 0.dp, if (active) PxColors.AccentHighlight else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Image(painter = painterResource(resId), contentDescription = desc, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun ToolTextChip(text: String, active: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) PxColors.Accent else Color.Transparent)
            .border(if (active) 1.dp else 0.dp, if (active) PxColors.AccentHighlight else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextPrimary)
    }
}

@Composable
private fun BottomBar(vm: PixelEditorViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(PxColors.BottomBar)
            .border(width = 1.dp, color = PxColors.Line)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Reset view
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(36.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(PxColors.Surface)
                .clickable { vm.resetView() }
                .testTag("bottom_reset_view"),
            contentAlignment = Alignment.Center
        ) {
            Image(painter = painterResource(R.drawable.ic_px_reset_view), contentDescription = "Reset View", modifier = Modifier.size(20.dp))
        }

        // Brush size
        PxSmallButton(
            text = "${vm.brushSize}px",
            onClick = { vm.activeDialog = ActiveDialog.BRUSH_SIZE },
            modifier = Modifier.testTag("bottom_brush_size")
        )

        // Color 1 & Color 2 + Swap
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(30.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(argbToColor(vm.primaryColor))
                    .border(2.dp, Color.White, RoundedCornerShape(5.dp))
                    .clickable {
                        vm.colorTarget = 1
                        vm.activeDialog = ActiveDialog.COLOR_POPUP
                    }
                    .testTag("bottom_color_1")
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(26.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(argbToColor(vm.secondaryColor))
                    .border(1.dp, Color.LightGray, RoundedCornerShape(5.dp))
                    .clickable {
                        vm.colorTarget = 2
                        vm.activeDialog = ActiveDialog.COLOR_POPUP
                    }
                    .testTag("bottom_color_2")
            )
            PxSmallButton(text = "⇄", onClick = { vm.swapPrimarySecondary() }, modifier = Modifier.testTag("bottom_swap_colors"))
        }

        // Shading bar toggle
        PxSmallButton(
            text = "Sh",
            bgColor = if (vm.showShadingPanel) PxColors.Accent else PxColors.Surface,
            onClick = {
                vm.showShadingPanel = !vm.showShadingPanel
                if (vm.showShadingPanel) { vm.showLayerPanel = false; if (vm.showAnimPanel) vm.toggleAnimPanel() }
            },
            modifier = Modifier.testTag("bottom_shading_btn")
        )

        // Pixel-Perfect toggle
        PxSmallButton(
            text = "PP",
            bgColor = if (vm.pixelPerfect) PxColors.Accent else PxColors.Surface,
            onClick = { vm.pixelPerfect = !vm.pixelPerfect },
            modifier = Modifier.testTag("bottom_pp_btn")
        )

        // Line Snap toggle
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (vm.lineSnapToggle) PxColors.Accent else PxColors.Surface)
                .clickable { vm.lineSnapToggle = !vm.lineSnapToggle }
                .testTag("bottom_snap_btn"),
            contentAlignment = Alignment.Center
        ) {
            Image(painter = painterResource(R.drawable.ic_px_snap), contentDescription = "Line Snap", modifier = Modifier.size(18.dp))
        }

        // Layer toggle
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .background(if (vm.showLayerPanel) PxColors.Accent else PxColors.Surface)
                .border(1.dp, if (vm.showLayerPanel) PxColors.AccentHighlight else PxColors.Line, RoundedCornerShape(6.dp))
                .clickable {
                    vm.showLayerPanel = !vm.showLayerPanel
                    if (vm.showLayerPanel) { vm.showShadingPanel = false; if (vm.showAnimPanel) vm.toggleAnimPanel() }
                }
                .padding(horizontal = 6.dp, vertical = 5.dp)
                .testTag("bottom_layer_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Image(painter = painterResource(R.drawable.ic_px_layer), contentDescription = "Layers", modifier = Modifier.size(18.dp))
            Text("L${vm.layers.size}", fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextPrimary)
        }
    }
}
