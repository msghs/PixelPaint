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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CanvasBlend
import com.example.core.FileFormats
import com.example.ui.theme.MinecraftiaFont
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.ActiveDialog
import com.example.ui.viewmodel.PixelEditorViewModel

/**
 * Bottom animation timeline mirroring scripts/anim_panel.gd.
 */
@Composable
fun AnimationPanel(
    vm: PixelEditorViewModel,
    modifier: Modifier = Modifier
) {
    val activeFrame = vm.animFrames.getOrNull(vm.activeFrameIdx)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PxColors.PanelDark)
            .border(1.dp, PxColors.Line, RoundedCornerShape(10.dp))
            .padding(6.dp)
            .testTag("anim_panel"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Row 1: Playback controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PxSmallButton(text = "|<", onClick = { vm.selectAnimFrame(vm.activeFrameIdx - 1) }, modifier = Modifier.testTag("anim_prev_btn"))
            PxSmallButton(
                text = if (vm.animPlaying) "Stop" else "Play",
                onClick = { vm.togglePlayAnimation() },
                bgColor = if (vm.animPlaying) PxColors.Danger else PxColors.Accent,
                modifier = Modifier.testTag("anim_play_btn")
            )
            PxSmallButton(text = ">|", onClick = { vm.selectAnimFrame(vm.activeFrameIdx + 1) }, modifier = Modifier.testTag("anim_next_btn"))
            Text(
                "${vm.activeFrameIdx + 1}/${vm.animFrames.size}",
                fontFamily = MinecraftiaFont,
                fontSize = 9.sp,
                color = PxColors.TextPrimary
            )
            Spacer(Modifier.weight(1f))
            PxSmallButton(
                text = "Onion",
                bgColor = if (vm.animOnion) PxColors.Accent else PxColors.Surface,
                onClick = { vm.toggleOnionSkin() },
                modifier = Modifier.testTag("anim_onion_btn")
            )
            PxSmallButton(
                text = "Export",
                onClick = { vm.activeDialog = ActiveDialog.SPRITE_SHEET_EXPORT },
                modifier = Modifier.testTag("anim_export_btn")
            )
            PxSmallButton(text = "X", onClick = { vm.toggleAnimPanel() }, modifier = Modifier.testTag("anim_close_btn"))
        }

        // Row 2: FPS, Hold, Loop mode
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("FPS:${vm.animFps}", fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextSecondary)
            PxSmallButton(text = "-", onClick = { vm.changeAnimFps(-1) })
            PxSmallButton(text = "+", onClick = { vm.changeAnimFps(1) })
            Spacer(Modifier.weight(1f))
            Text("Dur:${activeFrame?.hold ?: 1}", fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextSecondary)
            PxSmallButton(text = "-", onClick = { vm.changeFrameHold(-1) })
            PxSmallButton(text = "+", onClick = { vm.changeFrameHold(1) })
            Spacer(Modifier.weight(1f))
            PxSmallButton(
                text = if (vm.animPingPong) "Ping-Pong" else "Loop",
                onClick = { vm.animPingPong = !vm.animPingPong },
                modifier = Modifier.testTag("anim_loop_toggle")
            )
        }

        // Frame thumbnail strip
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(PxColors.Bg)
                .padding(4.dp)
                .testTag("anim_frame_strip"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(vm.animFrames, key = { _, f -> f.id }) { idx, frame ->
                val isSelected = idx == vm.activeFrameIdx
                val bmp = remember(frame.id, vm.animRevision, vm.compositeRevision.takeIf { isSelected }) {
                    val flat = if (isSelected && vm.compositeBitmap != null) {
                        vm.getFlatImage(true)
                    } else {
                        CanvasBlend.compositeLayers(frame.snapshot.layers, frame.snapshot.w, frame.snapshot.h, true)
                    }
                    FileFormats.pixelsToBitmap(flat, frame.snapshot.w, frame.snapshot.h)
                }
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PxColors.Surface)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) PxColors.AccentHighlight else PxColors.Line,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .clickable { vm.selectAnimFrame(idx) }
                        .testTag("anim_frame_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Frame ${idx + 1}",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize().padding(2.dp)
                    )
                    Text(
                        "${idx + 1}",
                        fontFamily = MinecraftiaFont,
                        fontSize = 8.sp,
                        color = PxColors.TextPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .background(PxColors.PanelDark)
                            .padding(horizontal = 2.dp)
                    )
                }
            }
        }

        // Frame CRUD row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PxSmallButton(text = "+New", onClick = { vm.addAnimFrame(false) }, modifier = Modifier.weight(1f).testTag("anim_add_btn"))
            PxSmallButton(text = "Dup", onClick = { vm.addAnimFrame(true) }, modifier = Modifier.weight(1f).testTag("anim_dup_btn"))
            PxSmallButton(text = "Erase", onClick = { vm.deleteAnimFrame() }, modifier = Modifier.weight(1f).testTag("anim_del_btn"))
            PxSmallButton(text = "<", onClick = { vm.moveAnimFrame(-1) }, modifier = Modifier.testTag("anim_move_left"))
            PxSmallButton(text = ">", onClick = { vm.moveAnimFrame(1) }, modifier = Modifier.testTag("anim_move_right"))
        }
    }
}
