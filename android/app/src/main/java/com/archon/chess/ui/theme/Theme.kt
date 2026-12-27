package com.archon.chess.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
        label = "Slate",
        lightSquare = Color(0xFFB5BCC7),
        darkSquare = Color(0xFF475060),
        lastMoveLight = Color(0xFFD9C58B),
        lastMoveDark = Color(0xFF8C7A46),
        selected = Color(0x8838C985)
    ),
    EMERALD(
        label = "Sage",
        lightSquare = Color(0xFFE1E6D6),
        darkSquare = Color(0xFF56785D),
        lastMoveLight = Color(0xFFD6DA7C),
        lastMoveDark = Color(0xFF8C9F4B),
        selected = Color(0x88E6B85C)
    ),
    WALNUT(
        label = "Walnut",
        lightSquare = Color(0xFFE5D2B5),
        darkSquare = Color(0xFF8A6245),
        lastMoveLight = Color(0xFFE9CE7C),
        lastMoveDark = Color(0xFFA88542),
        selected = Color(0x8838C985)
    ),
    MIDNIGHT(
        label = "Ink",
        lightSquare = Color(0xFF8D98AC),
        darkSquare = Color(0xFF2B3242),
        lastMoveLight = Color(0xFF879ECC),
        lastMoveDark = Color(0xFF475A85),
        selected = Color(0x88E6B85C)
    )
}

/**
 * Calm, editorial dark palette — warm matte ink, quiet stone surfaces,
 * hairline borders, burnished gold & restrained emerald accents.
 */
object ArchonColors {
    val Bg = Color(0xFF0E1014)
    val Surface = Color(0xFF171A21)
    val SurfaceElevated = Color(0xFF1F242E)
    val SurfaceBorder = Color(0xFF2A303C)
    val SurfaceBorderStrong = Color(0xFF394150)

    val Gold = Color(0xFFE6B85C)
    val Emerald = Color(0xFF38C985)
    val Accent = Gold
    val AccentEmerald = Emerald
    val AccentAmber = Gold
    val Info = Color(0xFF7CA7E8)
    val Danger = Color(0xFFE26161)

    val TextPrimary = Color(0xFFF4F5F7)
    val TextSecondary = Color(0xFF9AA1AE)
    val TextMuted = Color(0xFF6B7280)
}

private val ArchonDarkScheme = darkColorScheme(
    primary = ArchonColors.Emerald,
    onPrimary = Color(0xFF082015),
    primaryContainer = Color(0xFF183428),
    onPrimaryContainer = ArchonColors.TextPrimary,
    secondary = ArchonColors.Gold,
    onSecondary = Color(0xFF241B08),
    tertiary = ArchonColors.Info,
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
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, color = ArchonColors.TextPrimary),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, color = ArchonColors.TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp, color = ArchonColors.TextPrimary),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp, color = ArchonColors.TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 17.sp, color = ArchonColors.TextSecondary),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ArchonColors.TextSecondary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = ArchonColors.TextMuted)
)

/**
 * Reusable tactile GPU-layer press scale without triggering recomposition.
 */
fun Modifier.pressScale(targetScale: Float = 0.97f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            while (true) {
                awaitPointerEventScope {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}

@Composable
fun ArchonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ArchonDarkScheme,
        typography = ArchonTypography,
        content = content
    )
}
