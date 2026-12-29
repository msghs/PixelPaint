package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.core.BgMode
import com.example.core.BlendModes
import com.example.core.FileFormats
import com.example.core.I18n
import com.example.core.LayerManager
import com.example.ui.theme.MinecraftiaFont
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.ActiveDialog
import com.example.ui.viewmodel.PixelEditorViewModel
import kotlin.math.roundToInt

/**
 * Direct port of scenes/Main.tscn LayerPanel card:
 * LeftCol (active preview + 2-col actions), CenterCol (scrollable hierarchy + Bg mode strip),
 * RightStrip (Clear, SelFromImg, InvertSel, InvertColor, Rename, Lock, Delete),
 * BlendOption dropdown (28 modes), and OpacityRow (- / slider / +).
 */
@Composable
fun LayerPanel(
    vm: PixelEditorViewModel,
    onImportImageLayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showBlendMenu by remember { mutableStateOf(false) }
    val activeLayer = vm.layers.getOrNull(vm.activeLayerIdx)
    val iconSize = vm.settings.layerIconSize.dp
    val textSize = vm.settings.layerTextSize.sp

    val activePreviewBmp = remember(vm.compositeRevision, vm.activeLayerIdx, activeLayer?.pixels) {
        if (activeLayer != null && !activeLayer.isFolder && activeLayer.width > 0 && activeLayer.height > 0) {
            FileFormats.pixelsToBitmap(activeLayer.pixels, activeLayer.width, activeLayer.height)
        } else null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(vm.settings.layerHeight.dp.coerceIn(220.dp, 360.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(PxColors.LayerCard)
            .border(1.dp, PxColors.Line, RoundedCornerShape(10.dp))
            .padding(6.dp)
            .testTag("layer_panel")
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // LeftCol: preview + 2-col action buttons
            Column(
                modifier = Modifier
                    .width(74.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PxColors.Bg)
                        .border(1.dp, PxColors.Line, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (activePreviewBmp != null) {
                        Image(
                            bitmap = activePreviewBmp.asImageBitmap(),
                            contentDescription = "Active layer preview",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize().padding(2.dp)
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.ic_px_folder),
                            contentDescription = "Folder",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    LayerActionIcon(R.drawable.ic_px_add, "Add Layer", "layer_add_btn", iconSize) { vm.addLayer() }
                    LayerActionIcon(R.drawable.ic_px_folder, "Add Folder", "layer_folder_btn", iconSize) { vm.addFolder() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    LayerActionIcon(
                        R.drawable.ic_px_clip,
                        "Toggle Clipping",
                        "layer_clip_btn",
                        iconSize,
                        active = activeLayer?.clipped == true
                    ) { vm.toggleActiveClip() }
                    LayerActionIcon(R.drawable.ic_px_stamp_visible, "Stamp Visible", "layer_stamp_btn", iconSize) { vm.stampVisible() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    LayerActionIcon(R.drawable.ic_px_merge_down, "Merge Down", "layer_merge_down_btn", iconSize) { vm.mergeDown() }
                    LayerActionIcon(R.drawable.ic_px_import_img, "Import Image", "layer_import_btn", iconSize) { onImportImageLayer() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    LayerActionIcon(R.drawable.ic_px_flip_h, "Flip H", "layer_flip_h_btn", iconSize) { vm.flipActiveLayer(true) }
                    LayerActionIcon(R.drawable.ic_px_flip_v, "Flip V", "layer_flip_v_btn", iconSize) { vm.flipActiveLayer(false) }
                }
            }

            // CenterCol: scrollable layer stack (top layer first) + background strip
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val visibleRows = remember(vm.layers.size, vm.layers.toList(), vm.compositeRevision) {
                    (vm.layers.size - 1 downTo 0).filter { idx ->
                        !LayerManager.isHiddenByCollapsedFolder(vm.layers, vm.layers[idx])
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(PxColors.Bg)
                        .padding(3.dp)
                        .testTag("layer_list"),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(visibleRows, key = { vm.layers[it].id }) { idx ->
                        val layer = vm.layers[idx]
                        val depth = LayerManager.getLayerDepth(vm.layers, layer)
                        val isActive = idx == vm.activeLayerIdx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        isActive -> PxColors.ActiveRow
                                        layer.isFolder -> PxColors.FolderRow
                                        else -> PxColors.Surface
                                    }
                                )
                                .border(
                                    width = if (isActive) 1.dp else 0.dp,
                                    color = if (isActive) PxColors.AccentHighlight else Color.Transparent,
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .clickable { vm.activeLayerIdx = idx }
                                .padding(start = (4 + depth * 12).dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                                .testTag("layer_row_${layer.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (layer.isFolder) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clickable { vm.toggleFolderExpanded(idx) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(
                                            if (layer.expanded) R.drawable.ic_px_folder_open else R.drawable.ic_px_folder
                                        ),
                                        contentDescription = "Toggle Folder",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else if (layer.clipped) {
                                Text("↳", fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.AccentHighlight)
                            }
                            Text(
                                text = layer.name,
                                fontFamily = MinecraftiaFont,
                                fontSize = textSize,
                                color = if (layer.visible) PxColors.TextPrimary else PxColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (layer.locked) {
                                Image(
                                    painter = painterResource(R.drawable.ic_px_lock),
                                    contentDescription = "Locked",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            // Move Up/Down
                            Box(
                                modifier = Modifier.size(22.dp).clickable { vm.moveLayerOrder(idx, 1) },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(painter = painterResource(R.drawable.ic_px_arrow_up), contentDescription = "Move Up", modifier = Modifier.size(14.dp))
                            }
                            Box(
                                modifier = Modifier.size(22.dp).clickable { vm.moveLayerOrder(idx, -1) },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(painter = painterResource(R.drawable.ic_px_arrow_down), contentDescription = "Move Down", modifier = Modifier.size(14.dp))
                            }
                            // Visibility eye toggle
                            Box(
                                modifier = Modifier.size(24.dp).clickable { vm.toggleLayerVisibility(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(if (layer.visible) R.drawable.ic_px_eye_on else R.drawable.ic_px_eye_off),
                                    contentDescription = "Toggle visibility",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Background mode strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(I18n.tr("Bg"), fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextPrimary)
                    BgModeChip(R.drawable.ic_px_bg_white, vm.bgMode == BgMode.WHITE, "White") {
                        vm.bgMode = BgMode.WHITE; vm.rebuildComposite()
                    }
                    BgModeChip(R.drawable.ic_px_bg_light, vm.bgMode == BgMode.LIGHT_CHECK, "Light Check") {
                        vm.bgMode = BgMode.LIGHT_CHECK; vm.rebuildComposite()
                    }
                    BgModeChip(R.drawable.ic_px_bg_dark, vm.bgMode == BgMode.DARK_CHECK, "Dark Check") {
                        vm.bgMode = BgMode.DARK_CHECK; vm.rebuildComposite()
                    }
                    BgModeChip(R.drawable.ic_px_bg_trans, vm.bgMode == BgMode.TRANSPARENT, "Transparent") {
                        vm.bgMode = BgMode.TRANSPARENT; vm.rebuildComposite()
                    }
                    Spacer(Modifier.weight(1f))
                    LayerActionIcon(R.drawable.ic_px_folder_toggle, "Move In/Out Folder", "layer_folder_toggle_btn", 18.dp) {
                        vm.toggleLayerInFolder(vm.activeLayerIdx)
                    }
                }
            }

            // RightStrip: utility actions
            Column(
                modifier = Modifier
                    .width(34.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(PxColors.RightStrip)
                    .padding(vertical = 3.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StripIcon(R.drawable.ic_px_clear, "Clear Layer", "layer_clear_btn") { vm.clearActiveLayer() }
                StripIcon(R.drawable.ic_px_sel_from_img, "Select From Layer", "layer_sel_from_img_btn") { vm.selectFromActiveLayer() }
                StripIcon(R.drawable.ic_px_invert_sel, "Invert Selection", "layer_invert_sel_btn") { vm.invertSelection() }
                StripIcon(R.drawable.ic_px_invert_color, "Invert Color", "layer_invert_color_btn") { vm.invertActiveLayerColors() }
                StripIcon(R.drawable.ic_px_rename, "Rename Layer", "layer_rename_btn") {
                    vm.renameTargetLayerIdx = vm.activeLayerIdx
                    vm.activeDialog = ActiveDialog.RENAME_LAYER
                }
                StripIcon(
                    if (activeLayer?.locked == true) R.drawable.ic_px_unlock else R.drawable.ic_px_lock,
                    "Toggle Lock",
                    "layer_lock_btn"
                ) { vm.toggleActiveLock() }
                StripIcon(R.drawable.ic_px_delete, "Delete Layer", "layer_delete_btn") { vm.deleteActiveLayer() }
            }
        }

        Spacer(Modifier.height(4.dp))

        // Blend mode + Opacity Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                PxSmallButton(
                    text = "${BlendModes.NAMES.getOrElse(activeLayer?.blend ?: 0) { "Normal" }} ▾",
                    onClick = { showBlendMenu = true },
                    modifier = Modifier.testTag("layer_blend_btn")
                )
                DropdownMenu(
                    expanded = showBlendMenu,
                    onDismissRequest = { showBlendMenu = false },
                    modifier = Modifier.background(PxColors.Surface).height(260.dp)
                ) {
                    BlendModes.NAMES.forEachIndexed { bIdx, bName ->
                        DropdownMenuItem(
                            text = { Text(bName, fontFamily = MinecraftiaFont, fontSize = 10.sp, color = PxColors.TextPrimary) },
                            onClick = {
                                vm.setActiveLayerBlend(bIdx)
                                showBlendMenu = false
                            }
                        )
                    }
                }
            }
            val op = activeLayer?.opacity ?: 1f
            PxSmallButton(text = "-", onClick = { vm.setActiveLayerOpacity(op - 0.05f) })
            Slider(
                value = op,
                onValueChange = { vm.setActiveLayerOpacity(it) },
                colors = SliderDefaults.colors(
                    thumbColor = PxColors.AccentHighlight,
                    activeTrackColor = PxColors.Accent,
                    inactiveTrackColor = PxColors.Bg
                ),
                modifier = Modifier.weight(1f).height(24.dp).testTag("layer_opacity_slider")
            )
            PxSmallButton(text = "+", onClick = { vm.setActiveLayerOpacity(op + 0.05f) })
            Text(
                "${(op * 100).roundToInt()}%",
                fontFamily = MinecraftiaFont,
                fontSize = 8.sp,
                color = PxColors.TextPrimary,
                modifier = Modifier.width(30.dp)
            )
        }
    }
}

@Composable
private fun LayerActionIcon(
    resId: Int,
    desc: String,
    tag: String,
    iconSize: androidx.compose.ui.unit.Dp,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) PxColors.Accent else PxColors.Surface)
            .border(1.dp, if (active) PxColors.AccentHighlight else PxColors.Line, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(resId),
            contentDescription = desc,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun StripIcon(resId: Int, desc: String, tag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Image(painter = painterResource(resId), contentDescription = desc, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BgModeChip(resId: Int, selected: Boolean, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) PxColors.AccentHighlight else PxColors.Line,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(painter = painterResource(resId), contentDescription = desc, modifier = Modifier.size(20.dp))
    }
}
