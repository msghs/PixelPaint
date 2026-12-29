package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import com.example.R
import com.example.core.I18n
import com.example.core.PaletteCatalog
import com.example.core.argbHex
import com.example.core.argbToColor
import com.example.core.hsvToArgb
import com.example.core.rgbToHsv
import com.example.ui.theme.MinecraftiaFont
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.PixelEditorViewModel
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ColorPickerPopup(
    vm: PixelEditorViewModel,
    onImportPalette: () -> Unit,
    onExportPalette: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initialArgb = if (vm.colorTarget == 2) vm.secondaryColor else vm.primaryColor
    val initHsv = remember(initialArgb) { rgbToHsv(initialArgb) }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var value by remember { mutableFloatStateOf(initHsv[2]) }
    var alpha by remember { mutableFloatStateOf(((initialArgb ushr 24) and 0xFF) / 255f) }
    var hexText by remember { mutableStateOf(argbHex(initialArgb, false)) }
    var discreteWheel by remember { mutableStateOf(true) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Wheel, 1 = Palette
    var showPresetMenu by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    val currentArgb = hsvToArgb(hue, sat, value, alpha)

    fun pushColor(newArgb: Int) {
        if (vm.colorTarget == 2) vm.secondaryColor = newArgb else vm.primaryColor = newArgb
    }

    fun applyFromArgb(argb: Int) {
        val h = rgbToHsv(argb)
        hue = h[0]; sat = h[1]; value = h[2]
        alpha = ((argb ushr 24) and 0xFF) / 255f
        hexText = argbHex(argb, false)
        pushColor(argb)
    }

    LaunchedEffect(hue, sat, value, alpha) {
        val c = hsvToArgb(hue, sat, value, alpha)
        hexText = argbHex(c, false)
        pushColor(c)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 380.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PxColors.PanelDark)
                .border(1.dp, PxColors.Line, RoundedCornerShape(10.dp))
                .padding(10.dp)
                .testTag("color_picker_dialog")
        ) {
            // Header + Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PxTabChip(
                    label = I18n.tr(if (vm.colorTarget == 2) "Color 2" else "Color 1"),
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    modifier = Modifier.testTag("color_tab_wheel")
                )
                PxTabChip(
                    label = I18n.tr("Palette"),
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    modifier = Modifier.testTag("color_tab_palette")
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(argbToColor(currentArgb))
                        .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                )
                PxSmallButton(
                    text = "X",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("color_picker_close")
                )
            }

            Spacer(Modifier.height(8.dp))

            if (activeTab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Mode toggle + Eyedropper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PxTabChip(
                            label = if (discreteWheel) "Discrete" else "Smooth",
                            selected = true,
                            onClick = { discreteWheel = !discreteWheel },
                            modifier = Modifier.testTag("color_wheel_mode_toggle")
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(PxColors.Surface)
                                .border(1.dp, PxColors.Line, RoundedCornerShape(6.dp))
                                .clickable {
                                    vm.selectTool(com.example.core.ToolType.EYEDROPPER)
                                    onDismiss()
                                }
                                .testTag("color_picker_eyedropper"),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_px_pipet),
                                contentDescription = "Pick color from canvas",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Wheel + Value Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ColorWheelCanvas(
                            hue = hue,
                            sat = sat,
                            value = value,
                            discrete = discreteWheel,
                            onPick = { h, s -> hue = h; sat = s },
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .testTag("color_wheel_canvas")
                        )
                        ValueBarCanvas(
                            hue = hue,
                            sat = sat,
                            value = value,
                            onPick = { value = it },
                            modifier = Modifier
                                .width(28.dp)
                                .height(190.dp)
                                .testTag("color_value_bar")
                        )
                    }

                    // 4x11 Tint / Shade / Tone / Alpha Strip
                    ShadeToneStrip(
                        hue = hue,
                        sat = sat,
                        value = value,
                        alpha = alpha,
                        onSelect = { h, s, v, a -> hue = h; sat = s; value = v; alpha = a }
                    )

                    // HEX Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("HEX #", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextSecondary)
                        OutlinedTextField(
                            value = hexText,
                            onValueChange = { raw ->
                                val clean = raw.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                                hexText = clean
                                if (clean.length == 6) {
                                    applyFromArgb(PaletteCatalog.parseHexColor(clean))
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = MinecraftiaFont, fontSize = 11.sp, color = PxColors.TextPrimary),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PxColors.Accent,
                                unfocusedBorderColor = PxColors.Line,
                                focusedContainerColor = PxColors.Bg,
                                unfocusedContainerColor = PxColors.Bg
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("color_hex_input")
                        )
                        PxSmallButton(
                            text = "+Pal",
                            onClick = {
                                vm.addColorToPalette(currentArgb)
                                vm.showStatus("Added to palette")
                            },
                            modifier = Modifier.testTag("color_add_to_palette")
                        )
                    }

                    // HSV+A Sliders
                    PxSliderRow("H", hue, 0f..1f, "${(hue * 360).roundToInt()}°") { hue = it }
                    PxSliderRow("S", sat, 0f..1f, "${(sat * 100).roundToInt()}%") { sat = it }
                    PxSliderRow("V", value, 0f..1f, "${(value * 100).roundToInt()}%") { value = it }
                    PxSliderRow("A", alpha, 0f..1f, "${(alpha * 100).roundToInt()}%") { alpha = it }
                }
            } else {
                // Palette Panel Tab
                val paletteNames = vm.allPaletteNames()
                val colors = vm.currentPaletteColors()
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            PxSmallButton(
                                text = "${vm.currentPaletteName} ▾",
                                onClick = { showPresetMenu = true },
                                modifier = Modifier.fillMaxWidth().testTag("palette_selector_btn")
                            )
                            DropdownMenu(
                                expanded = showPresetMenu,
                                onDismissRequest = { showPresetMenu = false },
                                modifier = Modifier.background(PxColors.Surface)
                            ) {
                                paletteNames.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name, fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary) },
                                        onClick = {
                                            vm.currentPaletteName = name
                                            vm.selectedPaletteSwatchIdx = -1
                                            showPresetMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        PxSmallButton(text = "+New", onClick = { vm.createNewPalette() }, modifier = Modifier.testTag("palette_new_btn"))
                        PxSmallButton(text = "Del", onClick = { vm.deleteCurrentPalette() }, modifier = Modifier.testTag("palette_delete_btn"))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PxSmallButton(text = "+Color", onClick = { vm.addColorToPalette(currentArgb) }, modifier = Modifier.testTag("palette_add_color"))
                        PxSmallButton(text = "-Color", onClick = { vm.removeSelectedColorFromPalette() }, modifier = Modifier.testTag("palette_remove_color"))
                        Spacer(Modifier.weight(1f))
                        PxSmallButton(text = "Imp", onClick = onImportPalette, modifier = Modifier.testTag("palette_import_btn"))
                        Box {
                            PxSmallButton(text = "Exp ▾", onClick = { showExportMenu = true }, modifier = Modifier.testTag("palette_export_btn"))
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false },
                                modifier = Modifier.background(PxColors.Surface)
                            ) {
                                PaletteCatalog.FORMAT_NAMES.forEachIndexed { fmtIdx, label ->
                                    DropdownMenuItem(
                                        text = { Text(label, fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary) },
                                        onClick = {
                                            showExportMenu = false
                                            onExportPalette(fmtIdx)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 36.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(PxColors.Bg)
                            .padding(6.dp)
                            .testTag("palette_swatch_grid")
                    ) {
                        itemsIndexed(colors) { idx, argb ->
                            val selected = idx == vm.selectedPaletteSwatchIdx
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(argbToColor(argb))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) PxColors.AccentHighlight else PxColors.Line,
                                        shape = RoundedCornerShape(3.dp)
                                    )
                                    .clickable {
                                        vm.selectedPaletteSwatchIdx = idx
                                        applyFromArgb(argb)
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorWheelCanvas(
    hue: Float,
    sat: Float,
    value: Float,
    discrete: Boolean,
    onPick: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    fun pickAt(pos: Offset, width: Float, height: Float) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = min(width, height) * 0.48f
        val dx = pos.x - cx
        val dy = pos.y - cy
        val dist = hypot(dx, dy)
        var h = (atan2(dy, dx) / (2.0 * PI)).toFloat()
        if (h < 0f) h += 1f
        var s = (dist / radius).coerceIn(0f, 1f)
        if (discrete) {
            h = (floor(h * 12f) / 12f)
            s = ((floor(s * 6f) + 0.5f) / 6f).coerceIn(0f, 1f)
        }
        onPick(h, s)
    }

    Canvas(
        modifier = modifier
            .pointerInput(discrete) {
                detectTapGestures { pickAt(it, size.width.toFloat(), size.height.toFloat()) }
            }
            .pointerInput(discrete) {
                detectDragGestures { change, _ ->
                    change.consume()
                    pickAt(change.position, size.width.toFloat(), size.height.toFloat())
                }
            }
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = min(size.width, size.height) * 0.48f
        val hueSteps = if (discrete) 12 else 60
        val satSteps = if (discrete) 6 else 18
        for (ri in satSteps - 1 downTo 0) {
            val s = (ri + 1f) / satSteps
            val outerR = r * s
            for (hi in 0 until hueSteps) {
                val startDeg = hi * (360f / hueSteps)
                val sweep = 360f / hueSteps + if (discrete) 0f else 1.2f
                val h = hi.toFloat() / hueSteps
                drawArc(
                    color = Color(hsvToArgb(h, s, value, 1f)),
                    startAngle = startDeg,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = Offset(cx - outerR, cy - outerR),
                    size = Size(outerR * 2f, outerR * 2f)
                )
            }
        }
        // Selection ring
        val ang = hue * 2.0 * PI
        val px = cx + (cos(ang) * sat * r).toFloat()
        val py = cy + (sin(ang) * sat * r).toFloat()
        drawCircle(Color.Black, radius = 7.dp.toPx(), center = Offset(px, py), style = Stroke(2.5.dp.toPx()))
        drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(px, py), style = Stroke(1.5.dp.toPx()))
    }
}

@Composable
private fun ValueBarCanvas(
    hue: Float,
    sat: Float,
    value: Float,
    onPick: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, PxColors.Line, RoundedCornerShape(4.dp))
            .pointerInput(Unit) {
                detectTapGestures { off -> onPick((1f - off.y / size.height).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onPick((1f - change.position.y / size.height).coerceIn(0f, 1f))
                }
            }
    ) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(hsvToArgb(hue, sat, 1f)), Color.Black)
            )
        )
        val y = (1f - value) * size.height
        drawRect(
            color = Color.White,
            topLeft = Offset(0f, (y - 3f).coerceIn(0f, size.height - 6f)),
            size = Size(size.width, 6f),
            style = Stroke(2.dp.toPx())
        )
    }
}

@Composable
private fun ShadeToneStrip(
    hue: Float,
    sat: Float,
    value: Float,
    alpha: Float,
    onSelect: (Float, Float, Float, Float) -> Unit
) {
    val steps = 11
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, PxColors.Line, RoundedCornerShape(4.dp)),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Row 0: Tints (sat -> 0)
        Row(Modifier.fillMaxWidth().height(18.dp)) {
            for (i in 0 until steps) {
                val s = sat * (1f - i / (steps - 1f))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color(hsvToArgb(hue, s, value, alpha)))
                        .clickable { onSelect(hue, s, value, alpha) }
                )
            }
        }
        // Row 1: Shades (val -> 0)
        Row(Modifier.fillMaxWidth().height(18.dp)) {
            for (i in 0 until steps) {
                val v = value * (1f - i / (steps - 1f))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color(hsvToArgb(hue, sat, v, alpha)))
                        .clickable { onSelect(hue, sat, v, alpha) }
                )
            }
        }
        // Row 2: Hue shift
        Row(Modifier.fillMaxWidth().height(18.dp)) {
            for (i in 0 until steps) {
                val h = ((hue + (i - 5) * 0.04f) % 1f + 1f) % 1f
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color(hsvToArgb(h, sat, value, alpha)))
                        .clickable { onSelect(h, sat, value, alpha) }
                )
            }
        }
        // Row 3: Alpha
        Row(Modifier.fillMaxWidth().height(16.dp).background(PxColors.Bg)) {
            for (i in 0 until steps) {
                val a = i / (steps - 1f)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color(hsvToArgb(hue, sat, value, a)))
                        .clickable { onSelect(hue, sat, value, a) }
                )
            }
        }
    }
}

@Composable
internal fun PxTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) PxColors.Accent else PxColors.Surface)
            .border(1.dp, if (selected) PxColors.AccentHighlight else PxColors.Line, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextPrimary)
    }
}

@Composable
internal fun PxSmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bgColor: Color = PxColors.Surface,
    textColor: Color = PxColors.TextPrimary
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(5.dp))
            .background(bgColor)
            .border(1.dp, PxColors.Line, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontFamily = MinecraftiaFont, fontSize = 9.sp, color = textColor)
    }
}

@Composable
internal fun PxSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            label,
            fontFamily = MinecraftiaFont,
            fontSize = 9.sp,
            color = PxColors.TextSecondary,
            modifier = Modifier.width(64.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = PxColors.AccentHighlight,
                activeTrackColor = PxColors.Accent,
                inactiveTrackColor = PxColors.Line
            ),
            modifier = Modifier.weight(1f).height(28.dp)
        )
        Text(
            valueLabel,
            fontFamily = MinecraftiaFont,
            fontSize = 9.sp,
            color = PxColors.TextPrimary,
            modifier = Modifier.width(42.dp)
        )
    }
}
