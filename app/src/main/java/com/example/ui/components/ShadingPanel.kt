package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.I18n
import com.example.core.argbToColor
import com.example.core.hsvToArgb
import com.example.core.rgbToHsv
import com.example.ui.theme.MinecraftiaFont
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.PixelEditorViewModel
import kotlin.math.roundToInt

/**
 * Draggable floating shading bar mirroring scripts/shading_panel.gd:
 * Shade, Lightness, Saturation, Hue, and Mix 1-2 rows (7 steps each).
 */
@Composable
fun ShadingPanel(
    vm: PixelEditorViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }
    val base = vm.primaryColor
    val base2 = vm.secondaryColor
    val hsv = rgbToHsv(base)
    val steps = 7

    Column(
        modifier = modifier
            .offset { IntOffset(offX.roundToInt(), offY.roundToInt()) }
            .width(236.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(PxColors.PanelDark)
            .border(1.dp, PxColors.Line, RoundedCornerShape(8.dp))
            .padding(6.dp)
            .testTag("shading_panel")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offX += dragAmount.x
                        offY += dragAmount.y
                    }
                }
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                I18n.tr("Shading"),
                fontFamily = MinecraftiaFont,
                fontSize = 9.sp,
                color = PxColors.TextPrimary
            )
            Spacer(Modifier.weight(1f))
            PxSmallButton(text = "X", onClick = onClose, modifier = Modifier.testTag("shading_close_btn"))
        }

        ShadeRow(
            label = I18n.tr("Shade"),
            colors = {
                List(steps) { i ->
                    val t = (i - 3) / 3f // -1..1
                    if (t < 0f) {
                        hsvToArgb((hsv[0] - 0.05f * (-t) + 1f) % 1f, (hsv[1] + 0.12f * (-t)).coerceIn(0f, 1f), (hsv[2] + 0.25f * t).coerceIn(0f, 1f), 1f)
                    } else {
                        hsvToArgb((hsv[0] + 0.04f * t) % 1f, (hsv[1] - 0.15f * t).coerceIn(0f, 1f), (hsv[2] + (1f - hsv[2]) * 0.55f * t).coerceIn(0f, 1f), 1f)
                    }
                }
            },
            onPick = { vm.primaryColor = it }
        )

        ShadeRow(
            label = I18n.tr("Lightness"),
            colors = {
                List(steps) { i ->
                    val v = i / (steps - 1f)
                    hsvToArgb(hsv[0], hsv[1], v, 1f)
                }
            },
            onPick = { vm.primaryColor = it }
        )

        ShadeRow(
            label = I18n.tr("Saturation"),
            colors = {
                List(steps) { i ->
                    val s = i / (steps - 1f)
                    hsvToArgb(hsv[0], s, hsv[2].coerceAtLeast(0.15f), 1f)
                }
            },
            onPick = { vm.primaryColor = it }
        )

        ShadeRow(
            label = I18n.tr("Hue"),
            colors = {
                List(steps) { i ->
                    val h = ((hsv[0] + (i - 3) * 0.06f) % 1f + 1f) % 1f
                    hsvToArgb(h, hsv[1].coerceAtLeast(0.4f), hsv[2].coerceAtLeast(0.3f), 1f)
                }
            },
            onPick = { vm.primaryColor = it }
        )

        ShadeRow(
            label = I18n.tr("Mix 1-2"),
            colors = {
                List(steps) { i ->
                    val t = i / (steps - 1f)
                    lerpColor(base, base2, t)
                }
            },
            onPick = { vm.primaryColor = it }
        )
    }
}

@Composable
private fun ShadeRow(
    label: String,
    colors: () -> List<Int>,
    onPick: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, fontFamily = MinecraftiaFont, fontSize = 8.sp, color = PxColors.TextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(3.dp))
                .border(1.dp, PxColors.Line, RoundedCornerShape(3.dp))
        ) {
            colors().forEach { argb ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                        .background(argbToColor(argb))
                        .clickable { onPick(argb) }
                )
            }
        }
    }
}

private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
    val r = (((c1 ushr 16) and 0xFF) + (((c2 ushr 16) and 0xFF) - ((c1 ushr 16) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
    val g = (((c1 ushr 8) and 0xFF) + (((c2 ushr 8) and 0xFF) - ((c1 ushr 8) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
    val b = ((c1 and 0xFF) + ((c2 and 0xFF) - (c1 and 0xFF)) * t).roundToInt().coerceIn(0, 255)
    return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
}
