package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.CANVAS_PRESETS
import com.example.core.COLOR_PROFILES
import com.example.core.I18n
import com.example.core.ImageFilters
import com.example.core.argbToColor
import com.example.ui.theme.MinecraftiaFont
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.ActiveDialog
import com.example.ui.viewmodel.PixelEditorViewModel
import kotlin.math.roundToInt

@Composable
fun EditorDialogs(
    vm: PixelEditorViewModel,
    onExportConfirmed: (Int, String) -> Unit,
    onExportSpriteSheetConfirmed: (Int, Int, Boolean) -> Unit,
    onImportPalette: () -> Unit,
    onExportPalette: (Int) -> Unit,
    onPickReferenceImage: () -> Unit
) {
    when (vm.activeDialog) {
        ActiveDialog.NONE -> Unit
        ActiveDialog.COLOR_POPUP -> ColorPickerPopup(
            vm = vm,
            onImportPalette = onImportPalette,
            onExportPalette = onExportPalette,
            onDismiss = { vm.activeDialog = ActiveDialog.NONE }
        )
        ActiveDialog.NEW_CANVAS -> NewCanvasDialog(vm)
        ActiveDialog.RENAME_LAYER -> RenameLayerDialog(vm)
        ActiveDialog.RESIZE_CANVAS -> ResizeCanvasDialog(vm)
        ActiveDialog.RESIZE_IMAGE -> ResizeImageDialog(vm)
        ActiveDialog.GRID_SETTINGS -> GridSettingsDialog(vm)
        ActiveDialog.TEXT_INPUT -> TextInputDialog(vm)
        ActiveDialog.FILTER -> FilterDialog(vm)
        ActiveDialog.INDEXED_CONVERT -> IndexedConvertDialog(vm)
        ActiveDialog.BRUSH_SIZE -> BrushSizeDialog(vm)
        ActiveDialog.SETTINGS -> SettingsDialog(vm, onPickReferenceImage)
        ActiveDialog.IMAGE_INFO -> ImageInfoDialog(vm)
        ActiveDialog.ABOUT -> AboutDialog(vm)
        ActiveDialog.SAVE_AS -> SaveAsDialog(vm, onExportConfirmed)
        ActiveDialog.SPRITE_SHEET_EXPORT -> SpriteSheetExportDialog(vm, onExportSpriteSheetConfirmed)
        ActiveDialog.CLOSE_TAB_CONFIRM -> CloseTabConfirmDialog(vm)
    }
}

@Composable
private fun PxModal(
    title: String,
    onDismiss: () -> Unit,
    tag: String = "modal_dialog",
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 380.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PxColors.PanelDark)
                .border(1.dp, PxColors.Line, RoundedCornerShape(10.dp))
                .padding(12.dp)
                .testTag(tag),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontFamily = MinecraftiaFont, fontSize = 12.sp, color = PxColors.TextPrimary)
                Spacer(Modifier.weight(1f))
                PxSmallButton(text = "X", onClick = onDismiss)
            }
            content()
        }
    }
}

@Composable
private fun PxTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    numeric: Boolean = false,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontFamily = MinecraftiaFont, fontSize = 9.sp) },
        singleLine = true,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        textStyle = TextStyle(fontFamily = MinecraftiaFont, fontSize = 11.sp, color = PxColors.TextPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PxColors.Accent,
            unfocusedBorderColor = PxColors.Line,
            focusedLabelColor = PxColors.AccentHighlight,
            unfocusedLabelColor = PxColors.TextSecondary,
            focusedContainerColor = PxColors.Bg,
            unfocusedContainerColor = PxColors.Bg
        ),
        modifier = modifier
    )
}

@Composable
private fun NewCanvasDialog(vm: PixelEditorViewModel) {
    var wText by remember { mutableStateOf("64") }
    var hText by remember { mutableStateOf("64") }
    var dpiText by remember { mutableStateOf("72") }
    var profileIdx by remember { mutableIntStateOf(0) }
    var showPresets by remember { mutableStateOf(false) }

    PxModal(I18n.tr("New Canvas"), onDismiss = { vm.activeDialog = ActiveDialog.NONE }, tag = "new_canvas_dialog") {
        Box {
            PxSmallButton(text = "Presets ▾", onClick = { showPresets = true }, modifier = Modifier.fillMaxWidth())
            DropdownMenu(expanded = showPresets, onDismissRequest = { showPresets = false }, modifier = Modifier.background(PxColors.Surface)) {
                CANVAS_PRESETS.filter { it.w > 0 }.forEach { preset ->
                    DropdownMenuItem(
                        text = { Text(preset.label, fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary) },
                        onClick = {
                            wText = preset.w.toString()
                            hText = preset.h.toString()
                            showPresets = false
                        }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxTextInput(wText, { wText = it.filter(Char::isDigit) }, "Width", true, Modifier.weight(1f))
            PxTextInput(hText, { hText = it.filter(Char::isDigit) }, "Height", true, Modifier.weight(1f))
        }
        PxTextInput(dpiText, { dpiText = it.filter(Char::isDigit) }, "DPI", true, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            COLOR_PROFILES.forEachIndexed { idx, name ->
                PxTabChip(name, profileIdx == idx, { profileIdx = idx }, Modifier.weight(1f))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = I18n.tr("Create"),
                bgColor = PxColors.Accent,
                onClick = {
                    val w = wText.toIntOrNull()?.coerceIn(8, 2048) ?: 64
                    val h = hText.toIntOrNull()?.coerceIn(8, 2048) ?: 64
                    val dpi = dpiText.toIntOrNull()?.coerceIn(1, 1200) ?: 72
                    vm.addNewTab(w, h, dpi, profileIdx)
                    vm.activeDialog = ActiveDialog.NONE
                },
                modifier = Modifier.testTag("new_canvas_create_btn")
            )
        }
    }
}

@Composable
private fun RenameLayerDialog(vm: PixelEditorViewModel) {
    val current = vm.layers.getOrNull(vm.renameTargetLayerIdx)?.name ?: ""
    var name by remember(current) { mutableStateOf(current) }
    PxModal(I18n.tr("Rename Layer"), onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        PxTextInput(name, { name = it }, "Layer Name", false, Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = I18n.tr("OK"),
                bgColor = PxColors.Accent,
                onClick = {
                    vm.renameLayer(vm.renameTargetLayerIdx, name)
                    vm.activeDialog = ActiveDialog.NONE
                }
            )
        }
    }
}

@Composable
private fun ResizeCanvasDialog(vm: PixelEditorViewModel) {
    var wText by remember { mutableStateOf(vm.canvasW.toString()) }
    var hText by remember { mutableStateOf(vm.canvasH.toString()) }
    var ax by remember { mutableIntStateOf(1) }
    var ay by remember { mutableIntStateOf(1) }

    PxModal(I18n.tr("Resize Canvas"), onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxTextInput(wText, { wText = it.filter(Char::isDigit) }, "Width", true, Modifier.weight(1f))
            PxTextInput(hText, { hText = it.filter(Char::isDigit) }, "Height", true, Modifier.weight(1f))
        }
        Text("Anchor:", fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextSecondary)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            for (row in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 0..2) {
                        val active = ax == col && ay == row
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) PxColors.Accent else PxColors.Surface)
                                .border(1.dp, if (active) PxColors.AccentHighlight else PxColors.Line, RoundedCornerShape(4.dp))
                                .clickable { ax = col; ay = row },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (active) "●" else "·", color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = I18n.tr("Apply"),
                bgColor = PxColors.Accent,
                onClick = {
                    vm.resizeCanvas(wText.toIntOrNull() ?: vm.canvasW, hText.toIntOrNull() ?: vm.canvasH, ax, ay)
                    vm.activeDialog = ActiveDialog.NONE
                }
            )
        }
    }
}

@Composable
private fun ResizeImageDialog(vm: PixelEditorViewModel) {
    var wText by remember { mutableStateOf(vm.canvasW.toString()) }
    var hText by remember { mutableStateOf(vm.canvasH.toString()) }
    var smooth by remember { mutableStateOf(false) }

    PxModal(I18n.tr("Resize Image"), onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxTextInput(wText, { wText = it.filter(Char::isDigit) }, "Width", true, Modifier.weight(1f))
            PxTextInput(hText, { hText = it.filter(Char::isDigit) }, "Height", true, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PxTabChip("Nearest (Pixel)", !smooth, { smooth = false }, Modifier.weight(1f))
            PxTabChip("Smooth", smooth, { smooth = true }, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = I18n.tr("Apply"),
                bgColor = PxColors.Accent,
                onClick = {
                    vm.resizeImage(wText.toIntOrNull() ?: vm.canvasW, hText.toIntOrNull() ?: vm.canvasH, smooth)
                    vm.activeDialog = ActiveDialog.NONE
                }
            )
        }
    }
}

@Composable
private fun GridSettingsDialog(vm: PixelEditorViewModel) {
    var gx by remember { mutableStateOf(vm.gridStepX.toString()) }
    var gy by remember { mutableStateOf(vm.gridStepY.toString()) }
    PxModal("Grid Settings", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxTextInput(gx, { gx = it.filter(Char::isDigit) }, "Step X", true, Modifier.weight(1f))
            PxTextInput(gy, { gy = it.filter(Char::isDigit) }, "Step Y", true, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = if (vm.showGrid) "Hide Grid" else "Show Grid", onClick = {
                vm.showGrid = !vm.showGrid
                vm.activeDialog = ActiveDialog.NONE
            })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = "Apply",
                bgColor = PxColors.Accent,
                onClick = {
                    vm.gridStepX = (gx.toIntOrNull() ?: 1).coerceIn(1, 256)
                    vm.gridStepY = (gy.toIntOrNull() ?: 1).coerceIn(1, 256)
                    vm.showGrid = true
                    vm.activeDialog = ActiveDialog.NONE
                }
            )
        }
    }
}

@Composable
private fun TextInputDialog(vm: PixelEditorViewModel) {
    var text by remember { mutableStateOf("") }
    var sizePx by remember { mutableFloatStateOf(16f) }
    PxModal(I18n.tr("Add Text"), onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        PxTextInput(text, { text = it }, "Text", false, Modifier.fillMaxWidth())
        PxSliderRow("Size", sizePx, 6f..96f, "${sizePx.roundToInt()}px") { sizePx = it }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = I18n.tr("Add"),
                bgColor = PxColors.Accent,
                onClick = {
                    vm.addTextOverlay(text, sizePx)
                    vm.activeDialog = ActiveDialog.NONE
                }
            )
        }
    }
}

@Composable
private fun FilterDialog(vm: PixelEditorViewModel) {
    val def = ImageFilters.ALL.firstOrNull { it.id == vm.activeFilterId } ?: return
    var selectedMixBand by remember { mutableIntStateOf(0) }

    PxModal(def.title, onDismiss = { vm.cancelFilter() }, tag = "filter_dialog") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            def.sliders.forEach { s ->
                val cur = vm.filterParams[s.key] ?: s.default
                PxSliderRow(
                    label = s.label,
                    value = cur,
                    range = s.min..s.max,
                    valueLabel = if (s.step >= 1f) cur.roundToInt().toString() else "%.2f".format(cur)
                ) { vm.updateFilterParam(s.key, it) }
            }

            if (def.id == "curves") {
                CurveEditorCanvas(vm)
            }

            if (def.id == "replace") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("From", fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextSecondary)
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(argbToColor(vm.filterReplaceFrom))
                                .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                                .clickable {
                                    vm.filterReplaceFrom = vm.primaryColor
                                    vm.scheduleFilterPreview()
                                }
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("To", fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextSecondary)
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(argbToColor(vm.filterReplaceTo))
                                .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                                .clickable {
                                    vm.filterReplaceTo = vm.secondaryColor
                                    vm.scheduleFilterPreview()
                                }
                        )
                    }
                    Text(
                        "Tap swatch to sync\nwith Color 1 / 2",
                        fontFamily = MinecraftiaFont,
                        fontSize = 8.sp,
                        color = PxColors.TextSecondary
                    )
                }
            }

            if (def.id == "noise") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = vm.filterNoiseMono,
                        onCheckedChange = {
                            vm.filterNoiseMono = it
                            vm.scheduleFilterPreview()
                        },
                        colors = CheckboxDefaults.colors(checkedColor = PxColors.Accent)
                    )
                    Text("Monochrome", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
                }
            }

            if (def.id == "mixer") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    ImageFilters.MIX_COLORS.forEachIndexed { idx, col ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(argbToColor(col))
                                .border(
                                    if (selectedMixBand == idx) 2.dp else 1.dp,
                                    if (selectedMixBand == idx) Color.White else PxColors.Line,
                                    RoundedCornerShape(3.dp)
                                )
                                .clickable { selectedMixBand = idx }
                        )
                    }
                }
                Text(
                    ImageFilters.MIX_NAMES[selectedMixBand],
                    fontFamily = MinecraftiaFont,
                    fontSize = 10.sp,
                    color = PxColors.TextPrimary
                )
                val band = vm.filterMixerAdjust[selectedMixBand]
                PxSliderRow("Hue", band[0], -100f..100f, "${band[0].roundToInt()}") {
                    val copy = band.copyOf().apply { this[0] = it }
                    vm.filterMixerAdjust[selectedMixBand] = copy
                    vm.scheduleFilterPreview()
                }
                PxSliderRow("Sat", band[1], -100f..100f, "${band[1].roundToInt()}") {
                    val copy = band.copyOf().apply { this[1] = it }
                    vm.filterMixerAdjust[selectedMixBand] = copy
                    vm.scheduleFilterPreview()
                }
                PxSliderRow("Lum", band[2], -100f..100f, "${band[2].roundToInt()}") {
                    val copy = band.copyOf().apply { this[2] = it }
                    vm.filterMixerAdjust[selectedMixBand] = copy
                    vm.scheduleFilterPreview()
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.cancelFilter() })
                Spacer(Modifier.width(8.dp))
                PxSmallButton(text = I18n.tr("Apply"), bgColor = PxColors.Accent, onClick = { vm.applyFilter() })
            }
        }
    }
}

@Composable
private fun CurveEditorCanvas(vm: PixelEditorViewModel) {
    var dragIdx by remember { mutableIntStateOf(-1) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(PxColors.Bg)
                .border(1.dp, PxColors.Line, RoundedCornerShape(6.dp))
                .pointerInput(Unit) {
                    detectTapGestures { off ->
                        val nx = (off.x / size.width).coerceIn(0.02f, 0.98f)
                        val ny = (1f - off.y / size.height).coerceIn(0f, 1f)
                        vm.filterCurvePoints.add(nx to ny)
                        vm.filterCurvePoints.sortBy { it.first }
                        vm.scheduleFilterPreview()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val nx = start.x / size.width
                            val ny = 1f - start.y / size.height
                            dragIdx = vm.filterCurvePoints.indices.minByOrNull { i ->
                                val (px, py) = vm.filterCurvePoints[i]
                                (px - nx) * (px - nx) + (py - ny) * (py - ny)
                            } ?: -1
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val i = dragIdx
                            if (i in vm.filterCurvePoints.indices) {
                                val nx = if (i == 0) 0f else if (i == vm.filterCurvePoints.lastIndex) 1f
                                else (change.position.x / size.width).coerceIn(
                                    vm.filterCurvePoints[i - 1].first + 0.02f,
                                    vm.filterCurvePoints[i + 1].first - 0.02f
                                )
                                val ny = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                vm.filterCurvePoints[i] = nx to ny
                                vm.scheduleFilterPreview()
                            }
                        },
                        onDragEnd = { dragIdx = -1 }
                    )
                }
        ) {
            for (g in 1..3) {
                val x = size.width * g / 4f
                val y = size.height * g / 4f
                drawLine(PxColors.Line.copy(alpha = 0.4f), Offset(x, 0f), Offset(x, size.height), 1f)
                drawLine(PxColors.Line.copy(alpha = 0.4f), Offset(0f, y), Offset(size.width, y), 1f)
            }
            val pts = vm.filterCurvePoints.toList()
            val path = Path()
            for (i in 0..64) {
                val t = i / 64f
                val y = 1f - ImageFilters.sampleCurve(pts, t)
                if (i == 0) path.moveTo(t * size.width, y * size.height)
                else path.lineTo(t * size.width, y * size.height)
            }
            drawPath(path, PxColors.AccentHighlight, style = Stroke(2.dp.toPx()))
            pts.forEach { (px, py) ->
                drawCircle(Color.White, 5.dp.toPx(), Offset(px * size.width, (1f - py) * size.height))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PxSmallButton(text = "Reset Curve", onClick = {
                vm.filterCurvePoints.clear()
                vm.filterCurvePoints.add(0f to 0f)
                vm.filterCurvePoints.add(1f to 1f)
                vm.scheduleFilterPreview()
            })
        }
    }
}

@Composable
private fun IndexedConvertDialog(vm: PixelEditorViewModel) {
    PxModal("Indexed Color", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Text("Choose palette reduction:", fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextSecondary)
        PxSmallButton(
            text = "Current Palette (${vm.currentPaletteName})",
            onClick = { vm.convertToIndexed(0) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(8, 16, 32, 64, 256).forEach { count ->
                PxSmallButton(text = "$count", onClick = { vm.convertToIndexed(count) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BrushSizeDialog(vm: PixelEditorViewModel) {
    PxModal("Brush Size & Opacity", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        PxSliderRow("Size", vm.brushSize.toFloat(), 1f..16f, "${vm.brushSize}px") {
            vm.brushSize = it.roundToInt().coerceIn(1, 16)
        }
        PxSliderRow("Opacity", vm.brushOpacity, 0.05f..1f, "${(vm.brushOpacity * 100).roundToInt()}%") {
            vm.brushOpacity = it
        }
        PxSliderRow("Dither", vm.ditherDensity, 0.05f..1f, "${(vm.ditherDensity * 100).roundToInt()}%") {
            vm.ditherDensity = it
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PxSmallButton(text = "-", onClick = { vm.brushSize = (vm.brushSize - 1).coerceAtLeast(1) })
            PxSmallButton(text = "+", onClick = { vm.brushSize = (vm.brushSize + 1).coerceAtMost(16) })
            Spacer(Modifier.weight(1f))
            PxTabChip(if (vm.settings.brushShapeCircle) "Circle" else "Square", true, {
                vm.updateSettings { it.copy(brushShapeCircle = !it.brushShapeCircle) }
            })
        }
    }
}

@Composable
private fun SettingsDialog(vm: PixelEditorViewModel, onPickReferenceImage: () -> Unit) {
    val s = vm.settings
    PxModal(I18n.tr("Settings"), onDismiss = { vm.activeDialog = ActiveDialog.NONE }, tag = "settings_dialog") {
        Column(
            modifier = Modifier.fillMaxWidth().height(360.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PxSliderRow("Icon Size", s.iconSize.toFloat(), 18f..36f, "${s.iconSize}") {
                vm.updateSettings { st -> st.copy(iconSize = it.roundToInt()) }
            }
            PxSliderRow("Font Size", s.fontSize.toFloat(), 8f..16f, "${s.fontSize}") {
                vm.updateSettings { st -> st.copy(fontSize = it.roundToInt()) }
            }
            PxSliderRow("Layer H", s.layerHeight, 200f..360f, "${s.layerHeight.roundToInt()}") {
                vm.updateSettings { st -> st.copy(layerHeight = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PxTabChip("Toolbar Left", s.toolSide == 0, { vm.updateSettings { it.copy(toolSide = 0) } }, Modifier.weight(1f))
                PxTabChip("Toolbar Right", s.toolSide == 1, { vm.updateSettings { it.copy(toolSide = 1) } }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PxTabChip("Top", s.toolVAlign == 0, { vm.updateSettings { it.copy(toolVAlign = 0) } }, Modifier.weight(1f))
                PxTabChip("Center", s.toolVAlign == 1, { vm.updateSettings { it.copy(toolVAlign = 1) } }, Modifier.weight(1f))
                PxTabChip("Bottom", s.toolVAlign == 2, { vm.updateSettings { it.copy(toolVAlign = 2) } }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PxTabChip("English", s.lang == "en", { vm.updateSettings { it.copy(lang = "en") } }, Modifier.weight(1f))
                PxTabChip("Indonesia", s.lang == "id", { vm.updateSettings { it.copy(lang = "id") } }, Modifier.weight(1f))
            }
            ToggleRow("2-Finger Tap Undo", s.enableUndo2F) { vm.updateSettings { st -> st.copy(enableUndo2F = it) } }
            ToggleRow("3-Finger Tap Redo", s.enableRedo3F) { vm.updateSettings { st -> st.copy(enableRedo3F = it) } }
            ToggleRow("Quick Eyedropper (Long Press)", s.enableQuickPipet) { vm.updateSettings { st -> st.copy(enableQuickPipet = it) } }
            ToggleRow("Show Brush Cursor", s.showBrushCursor) { vm.updateSettings { st -> st.copy(showBrushCursor = it) } }
            ToggleRow("Reference Window", s.refVisible) { vm.updateSettings { st -> st.copy(refVisible = it) } }
            ToggleRow("Ref Live Canvas Preview", s.refLiveCanvas) { vm.updateSettings { st -> st.copy(refLiveCanvas = it) } }
            PxSmallButton(text = "Load Reference Image", onClick = onPickReferenceImage, modifier = Modifier.fillMaxWidth())
            PxSmallButton(text = "Reset Default Settings", bgColor = PxColors.Danger, onClick = { vm.resetSettings() }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = PxColors.Accent)
        )
        Text(label, fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextPrimary)
    }
}

@Composable
private fun ImageInfoDialog(vm: PixelEditorViewModel) {
    PxModal("Image Info", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Text("Dimensions: ${vm.canvasW} × ${vm.canvasH} px", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
        Text("DPI: ${vm.canvasDpi}", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
        Text("Color Profile: ${COLOR_PROFILES.getOrElse(vm.colorProfile) { "sRGB" }}", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
        Text("Color Mode: ${vm.colorMode.label}", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
        Text("Layers: ${vm.layers.size}", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
        Text("Frames: ${vm.animFrames.size.coerceAtLeast(1)}", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary)
    }
}

@Composable
private fun AboutDialog(vm: PixelEditorViewModel) {
    PxModal("About PixelPaint X", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painter = painterResource(R.drawable.ic_px_app_logo), contentDescription = "PixelPaint X", modifier = Modifier.size(44.dp))
            Column {
                Text("PixelPaint X", fontFamily = MinecraftiaFont, fontSize = 13.sp, color = PxColors.TextPrimary)
                Text("Android Kotlin / Jetpack Compose", fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.AccentHighlight)
            }
        }
        Text(
            "Native pixel-art editor with layers, 28 blend modes, dithering, symmetry, shading bar, filters, palettes, and frame animation.",
            fontFamily = MinecraftiaFont,
            fontSize = 9.sp,
            color = PxColors.TextSecondary
        )
    }
}

@Composable
private fun SaveAsDialog(vm: PixelEditorViewModel, onExportConfirmed: (Int, String) -> Unit) {
    val formats = listOf("PNG (.png)", "JPG (.jpg)", "JPEG (.jpeg)", "WebP (.webp)", "SVG (.svg)", "OpenRaster (.ora)")
    var selected by remember { mutableIntStateOf(vm.pendingSaveFormatIdx) }
    var fileName by remember { mutableStateOf(vm.pendingSaveFileName) }

    PxModal("Export / Save As", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        PxTextInput(fileName, { fileName = it }, "File Name", false, Modifier.fillMaxWidth())
        formats.forEachIndexed { idx, label ->
            PxTabChip(label, selected == idx, { selected = idx }, Modifier.fillMaxWidth())
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = "Export",
                bgColor = PxColors.Accent,
                onClick = {
                    vm.pendingSaveFormatIdx = selected
                    vm.pendingSaveFileName = fileName.ifBlank { "pixelart" }
                    vm.activeDialog = ActiveDialog.NONE
                    onExportConfirmed(selected, vm.pendingSaveFileName)
                }
            )
        }
    }
}

@Composable
private fun SpriteSheetExportDialog(
    vm: PixelEditorViewModel,
    onExport: (Int, Int, Boolean) -> Unit
) {
    var cols by remember { mutableStateOf("4") }
    var scale by remember { mutableStateOf("1") }
    var withBg by remember { mutableStateOf(false) }

    PxModal("Export Sprite Sheet", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxTextInput(cols, { cols = it.filter(Char::isDigit) }, "Columns", true, Modifier.weight(1f))
            PxTextInput(scale, { scale = it.filter(Char::isDigit) }, "Scale", true, Modifier.weight(1f))
        }
        ToggleRow("Include White Background", withBg) { withBg = it }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(
                text = "Export PNG",
                bgColor = PxColors.Accent,
                onClick = {
                    vm.activeDialog = ActiveDialog.NONE
                    onExport(
                        (cols.toIntOrNull() ?: 4).coerceAtLeast(1),
                        (scale.toIntOrNull() ?: 1).coerceIn(1, 16),
                        withBg
                    )
                }
            )
        }
    }
}

@Composable
private fun CloseTabConfirmDialog(vm: PixelEditorViewModel) {
    PxModal("Close Canvas?", onDismiss = { vm.activeDialog = ActiveDialog.NONE }) {
        Text("Unsaved changes on this tab will be lost.", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextSecondary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxSmallButton(text = I18n.tr("Cancel"), onClick = { vm.activeDialog = ActiveDialog.NONE })
            Spacer(Modifier.width(8.dp))
            PxSmallButton(text = "Close", bgColor = PxColors.Danger, onClick = { vm.closeTabConfirmed() })
        }
    }
}
