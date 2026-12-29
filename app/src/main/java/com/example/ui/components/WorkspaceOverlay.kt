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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.BitmapFactory
import com.example.R
import com.example.core.I18n
import com.example.ui.theme.MinecraftiaFont
import com.example.ui.theme.PxColors
import com.example.ui.viewmodel.ActiveDialog
import com.example.ui.viewmodel.PixelEditorViewModel
import java.io.File

/**
 * Workspace overlay shown when all tabs are closed or minimized.
 * Uses the original assets/workspace_bg.jpeg background.
 */
@Composable
fun WorkspaceOverlay(
    vm: PixelEditorViewModel,
    onOpenFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize().testTag("workspace_overlay")) {
        Image(
            painter = painterResource(R.drawable.workspace_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PxColors.Bg.copy(alpha = 0.62f))
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_px_logo),
                    contentDescription = "PixelPaint X Logo",
                    modifier = Modifier.size(40.dp)
                )
                Column {
                    Text("PixelPaint X", fontFamily = MinecraftiaFont, fontSize = 15.sp, color = PxColors.TextPrimary)
                    Text("Workspace", fontFamily = MinecraftiaFont, fontSize = 9.sp, color = PxColors.TextSecondary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PxTabChip(
                    label = "+ ${I18n.tr("New Canvas")}",
                    selected = true,
                    onClick = { vm.activeDialog = ActiveDialog.NEW_CANVAS },
                    modifier = Modifier.weight(1f).testTag("workspace_new_btn")
                )
                PxTabChip(
                    label = I18n.tr("Open File"),
                    selected = false,
                    onClick = onOpenFile,
                    modifier = Modifier.weight(1f).testTag("workspace_open_btn")
                )
                if (vm.recentItems.isNotEmpty()) {
                    PxSmallButton(
                        text = "Clear",
                        onClick = { vm.clearAllRecent() },
                        modifier = Modifier.testTag("workspace_clear_recent")
                    )
                }
            }

            Text(
                I18n.tr("Recent"),
                fontFamily = MinecraftiaFont,
                fontSize = 10.sp,
                color = PxColors.TextPrimary
            )

            if (vm.recentItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(PxColors.PanelDark.copy(alpha = 0.7f))
                        .border(1.dp, PxColors.Line, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No recent canvases yet",
                        fontFamily = MinecraftiaFont,
                        fontSize = 10.sp,
                        color = PxColors.TextSecondary
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    items(vm.recentItems, key = { it.id }) { item ->
                        val thumbBmp = remember(item.thumbPath) {
                            val f = File(item.thumbPath)
                            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                        }
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(PxColors.PanelDark)
                                .border(1.dp, PxColors.Line, RoundedCornerShape(8.dp))
                                .clickable { vm.openRecentItem(item) }
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PxColors.Bg),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumbBmp != null) {
                                    Image(
                                        bitmap = thumbBmp.asImageBitmap(),
                                        contentDescription = item.title,
                                        filterQuality = FilterQuality.None,
                                        modifier = Modifier.fillMaxSize().padding(4.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.title,
                                        fontFamily = MinecraftiaFont,
                                        fontSize = 9.sp,
                                        color = PxColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${item.w}x${item.h}",
                                        fontFamily = MinecraftiaFont,
                                        fontSize = 8.sp,
                                        color = PxColors.TextSecondary
                                    )
                                }
                                Text(
                                    "X",
                                    fontFamily = MinecraftiaFont,
                                    fontSize = 9.sp,
                                    color = PxColors.Danger,
                                    modifier = Modifier
                                        .clickable { vm.removeRecentItem(item) }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
