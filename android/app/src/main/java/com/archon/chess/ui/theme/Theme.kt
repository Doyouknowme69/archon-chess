package com.archon.chess.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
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
        lightSquare = Color(0xFF94A3B8),
        darkSquare = Color(0xFF334155),
        lastMoveLight = Color(0xFF7CA6C8),
        lastMoveDark = Color(0xFF3E688D),
        selected = Color(0xAA34D399)
    ),
    EMERALD(
        label = "Emerald",
        lightSquare = Color(0xFFDFE7D5),
        darkSquare = Color(0xFF4F7A5B),
        lastMoveLight = Color(0xFFD2DC7E),
        lastMoveDark = Color(0xFF8AA44B),
        selected = Color(0xAAF5C451)
    ),
    WALNUT(
        label = "Walnut",
        lightSquare = Color(0xFFE5CCA8),
        darkSquare = Color(0xFF8B6042),
        lastMoveLight = Color(0xFFE9CD74),
        lastMoveDark = Color(0xFFA9843E),
        selected = Color(0xAAFBBF24)
    ),
    MIDNIGHT(
        label = "Midnight",
        lightSquare = Color(0xFF7D8AA8),
        darkSquare = Color(0xFF242E47),
        lastMoveLight = Color(0xFF6B81BE),
        lastMoveDark = Color(0xFF3A4E85),
        selected = Color(0xAAA78BFA)
    )
}

object ArchonColors {
    val Bg = Color(0xFF0B0F17)
    val Surface = Color(0xFF131A26)
    val SurfaceElevated = Color(0xFF1B2434)
    val SurfaceBorder = Color(0x14FFFFFF) // Subtle 1.dp translucent white (8% alpha)
    val SurfaceBorderStrong = Color(0x26FFFFFF)
    val Accent = Color(0xFF38BDF8)
    val AccentEmerald = Color(0xFF34D399)
    val AccentAmber = Color(0xFFF5C451) // Sovereign Gold
    val AccentViolet = Color(0xFFA78BFA)
    val Danger = Color(0xFFEF5350)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val HeroGradient: Brush
        get() = Brush.linearGradient(
            colors = listOf(Color(0xFF0F2626), Color(0xFF131A26), Color(0xFF231E12))
        )

    val EmeraldGoldGradient: Brush
        get() = Brush.horizontalGradient(
            colors = listOf(AccentEmerald, AccentAmber)
        )
}

private val ArchonDarkScheme = darkColorScheme(
    primary = ArchonColors.AccentEmerald,
    onPrimary = Color(0xFF052016),
    primaryContainer = Color(0xFF12362C),
    onPrimaryContainer = ArchonColors.TextPrimary,
    secondary = ArchonColors.AccentAmber,
    onSecondary = Color(0xFF241A04),
    tertiary = ArchonColors.Accent,
    background = ArchonColors.Bg,
    onBackground = ArchonColors.TextPrimary,
    surface = ArchonColors.Surface,
    onSurface = ArchonColors.TextPrimary,
    surfaceVariant = ArchonColors.SurfaceElevated,
    onSurfaceVariant = ArchonColors.TextSecondary,
    outline = Color(0xFF28344A),
    error = ArchonColors.Danger
)

private val ArchonTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, color = ArchonColors.TextPrimary),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, color = ArchonColors.TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextPrimary),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = ArchonColors.TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = ArchonColors.TextSecondary),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextSecondary),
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
