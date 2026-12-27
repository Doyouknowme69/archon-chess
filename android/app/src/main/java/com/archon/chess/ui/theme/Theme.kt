package com.archon.chess.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class BoardTheme(
    val label: String,
    val lightSquare: Color,
    val darkSquare: Color,
    val lastMoveLight: Color,
    val lastMoveDark: Color,
    val selected: Color
) {
    OBSIDIAN(
        label = "Obsidian",
        lightSquare = Color(0xFF8C97A8),
        darkSquare = Color(0xFF394354),
        lastMoveLight = Color(0xFF7B9CC4),
        lastMoveDark = Color(0xFF47698F),
        selected = Color(0x9938BDF8)
    ),
    EMERALD(
        label = "Emerald",
        lightSquare = Color(0xFFDCE4D1),
        darkSquare = Color(0xFF567D5E),
        lastMoveLight = Color(0xFFCFD97C),
        lastMoveDark = Color(0xFF8AA14B),
        selected = Color(0x99FACC15)
    ),
    WALNUT(
        label = "Walnut",
        lightSquare = Color(0xFFE0C7A5),
        darkSquare = Color(0xFF8B6244),
        lastMoveLight = Color(0xFFE6C973),
        lastMoveDark = Color(0xFFA8833D),
        selected = Color(0x99FBBF24)
    ),
    MIDNIGHT(
        label = "Midnight",
        lightSquare = Color(0xFF7885A1),
        darkSquare = Color(0xFF283148),
        lastMoveLight = Color(0xFF6B7EB8),
        lastMoveDark = Color(0xFF3B4D80),
        selected = Color(0x99A78BFA)
    )
}

object ArchonColors {
    val Bg = Color(0xFF0B0F17)
    val Surface = Color(0xFF131A26)
    val SurfaceElevated = Color(0xFF1C2536)
    val SurfaceBorder = Color(0xFF28344A)
    val Accent = Color(0xFF38BDF8)
    val AccentEmerald = Color(0xFF34D399)
    val AccentAmber = Color(0xFFFBBF24)
    val Danger = Color(0xFFEF5350)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val ArchonDarkScheme = darkColorScheme(
    primary = ArchonColors.Accent,
    onPrimary = Color(0xFF061523),
    primaryContainer = Color(0xFF16324A),
    onPrimaryContainer = ArchonColors.TextPrimary,
    secondary = ArchonColors.AccentEmerald,
    onSecondary = Color(0xFF052016),
    background = ArchonColors.Bg,
    onBackground = ArchonColors.TextPrimary,
    surface = ArchonColors.Surface,
    onSurface = ArchonColors.TextPrimary,
    surfaceVariant = ArchonColors.SurfaceElevated,
    onSurfaceVariant = ArchonColors.TextSecondary,
    outline = ArchonColors.SurfaceBorder,
    error = ArchonColors.Danger
)

private val ArchonTypography = Typography(
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ArchonColors.TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextPrimary),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = ArchonColors.TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = ArchonColors.TextSecondary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = ArchonColors.TextSecondary)
)

@Composable
fun ArchonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ArchonDarkScheme,
        typography = ArchonTypography,
        content = content
    )
}
