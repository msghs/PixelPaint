package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

// Exact palette from PixelPaint X scripts/ui_theme.gd & scenes/Main.tscn
object PxColors {
    val Bg = Color(0xFF1F2129)            // Color(0.12, 0.13, 0.16)
    val Surface = Color(0xFF303642)       // Color(0.19, 0.21, 0.26)
    val Hover = Color(0xFF3D4557)         // Color(0.24, 0.27, 0.34)
    val Line = Color(0xFF4A5266)          // Color(0.29, 0.32, 0.40)
    val Accent = Color(0xFF4A8CF2)        // Color(0.29, 0.55, 0.95)
    val AccentHighlight = Color(0xFF73CCFF)
    val AccentDark = Color(0xFF305BA0)

    val CanvasVoid = Color(0xFFB5B5B5)    // project.godot default_clear_color(0.71, 0.71, 0.71)
    val MenuBar = Color(0xE61C1C21)       // Color(0.11, 0.11, 0.13, 0.9)
    val ToolPill = Color(0xF55C5C5C)      // Color(0.36, 0.36, 0.36, 0.96)
    val LayerCard = Color(0xFA545454)     // Color(0.33, 0.33, 0.33, 0.98)
    val RightStrip = Color(0xF0141414)    // Color(0.08, 0.08, 0.08, 0.94)
    val BottomBar = Color(0xFF696969)     // Color(0.41, 0.41, 0.41, 1)
    val CircleBtn = Color(0xCC6B6B6B)     // Color(0.42, 0.42, 0.42, 0.8)
    val PanelDark = Color(0xF726262B)     // Color(0.15, 0.15, 0.17, 0.97)
    val PanelCard = Color(0xFF2E323C)
    val ActiveRow = Color(0xFF3B66A8)
    val FolderRow = Color(0xFF444854)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFFC5CAD6)
    val Danger = Color(0xFFFF6B6B)
    val Success = Color(0xFF6BE08C)
    val Warning = Color(0xFFFFC740)
}

val MinecraftiaFont = FontFamily(
    Font(R.font.minecraftia_regular, FontWeight.Normal)
)

private val PixelPaintColorScheme = darkColorScheme(
    primary = PxColors.Accent,
    onPrimary = Color.White,
    primaryContainer = PxColors.AccentDark,
    onPrimaryContainer = Color.White,
    secondary = PxColors.AccentHighlight,
    onSecondary = Color(0xFF111827),
    background = PxColors.Bg,
    onBackground = PxColors.TextPrimary,
    surface = PxColors.Surface,
    onSurface = PxColors.TextPrimary,
    surfaceVariant = PxColors.Hover,
    onSurfaceVariant = PxColors.TextSecondary,
    outline = PxColors.Line,
    error = PxColors.Danger,
    onError = Color.White
)

private val PixelPaintTypography = Typography(
    titleLarge = TextStyle(fontFamily = MinecraftiaFont, fontSize = 15.sp, lineHeight = 22.sp, color = PxColors.TextPrimary),
    titleMedium = TextStyle(fontFamily = MinecraftiaFont, fontSize = 13.sp, lineHeight = 19.sp, color = PxColors.TextPrimary),
    titleSmall = TextStyle(fontFamily = MinecraftiaFont, fontSize = 11.sp, lineHeight = 16.sp, color = PxColors.TextPrimary),
    bodyLarge = TextStyle(fontFamily = MinecraftiaFont, fontSize = 11.sp, lineHeight = 16.sp, color = PxColors.TextPrimary),
    bodyMedium = TextStyle(fontFamily = MinecraftiaFont, fontSize = 10.sp, lineHeight = 15.sp, color = PxColors.TextPrimary),
    bodySmall = TextStyle(fontFamily = MinecraftiaFont, fontSize = 9.sp, lineHeight = 13.sp, color = PxColors.TextSecondary),
    labelLarge = TextStyle(fontFamily = MinecraftiaFont, fontSize = 11.sp, lineHeight = 15.sp, color = PxColors.TextPrimary),
    labelMedium = TextStyle(fontFamily = MinecraftiaFont, fontSize = 9.sp, lineHeight = 13.sp, color = PxColors.TextPrimary),
    labelSmall = TextStyle(fontFamily = MinecraftiaFont, fontSize = 8.sp, lineHeight = 11.sp, color = PxColors.TextPrimary)
)

private val PixelPaintShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp)
)

@Composable
fun PixelPaintXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PixelPaintColorScheme,
        typography = PixelPaintTypography,
        shapes = PixelPaintShapes,
        content = content
    )
}
