package com.archon.chess.ui.board

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.R
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.engine.PieceType
import com.archon.chess.ui.PlaySessionLogic
import com.archon.chess.ui.theme.ArchonColors
import kotlinx.coroutines.delay

fun botAvatarRes(botId: String): Int = when (botId) {
    "milo" -> R.drawable.bot_avatar_milo
    "maya" -> R.drawable.bot_avatar_maya
    "vikram" -> R.drawable.bot_avatar_vikram
    "elena" -> R.drawable.bot_avatar_elena
    "kael" -> R.drawable.bot_avatar_kael
    else -> R.drawable.bot_avatar_archon
}

private fun miniPieceRes(color: ChessColor, type: PieceType): Int = when (color) {
    ChessColor.WHITE -> when (type) {
        PieceType.QUEEN -> R.drawable.piece_wq
        PieceType.ROOK -> R.drawable.piece_wr
        PieceType.BISHOP -> R.drawable.piece_wb
        PieceType.KNIGHT -> R.drawable.piece_wn
        else -> R.drawable.piece_wp
    }
    ChessColor.BLACK -> when (type) {
        PieceType.QUEEN -> R.drawable.piece_bq
        PieceType.ROOK -> R.drawable.piece_br
        PieceType.BISHOP -> R.drawable.piece_bb
        PieceType.KNIGHT -> R.drawable.piece_bn
        else -> R.drawable.piece_bp
    }
}

/**
 * Shared obsidian card container with subtle 1.dp translucent border and gentle press-scale feedback.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "cardScale"
    )
    val shape = RoundedCornerShape(16.dp)
    val bg = if (elevated) ArchonColors.SurfaceElevated else ArchonColors.Surface
    val borderColor = accentBorder ?: ArchonColors.SurfaceBorder
    val clickMod = if (onClick != null) {
        Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
    } else Modifier

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .then(clickMod)
    ) {
        content()
    }
}

/**
 * Clean player HUD bar above or below the board showing avatar/color icon, name,
 * turn indicator pill, captured pieces + material advantage, and digital clock.
 * Supports [rotated180] for Pass & Play Face-to-Face tabletop mode.
 */
@Composable
fun PlayerHudBar(
    name: String,
    subtitle: String? = null,
    color: ChessColor,
    isActive: Boolean,
    avatarRes: Int? = null,
    captured: List<PieceType> = emptyList(),
    materialAdvantage: Int = 0,
    showClock: Boolean = false,
    clockMs: Long = 0L,
    rotated180: Boolean = false,
    isThinking: Boolean = false,
    modifier: Modifier = Modifier
) {
    val lowTime = showClock && isActive && clockMs in 1..20_000L
    val pulseAlpha = if (lowTime) {
        val inf = rememberInfiniteTransition(label = "clockPulse")
        val a by inf.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "clockAlpha"
        )
        a
    } else 1f

    val borderCol = when {
        lowTime -> ArchonColors.Danger.copy(alpha = 0.85f * pulseAlpha)
        isActive -> ArchonColors.AccentEmerald.copy(alpha = 0.65f)
        else -> ArchonColors.SurfaceBorder
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { rotationZ = if (rotated180) 180f else 0f }
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) ArchonColors.SurfaceElevated else ArchonColors.Surface)
            .border(1.dp, borderCol, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (avatarRes != null) {
            Image(
                painter = painterResource(avatarRes),
                contentDescription = name,
                modifier = Modifier.size(38.dp).clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (color == ChessColor.WHITE) Color(0xFF243044) else Color(0xFF151C28))
                    .border(
                        1.5.dp,
                        if (isActive) ArchonColors.AccentEmerald else ArchonColors.SurfaceBorderStrong,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(if (color == ChessColor.WHITE) R.drawable.piece_wk else R.drawable.piece_bk),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ArchonColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(subtitle, fontSize = 11.sp, color = ArchonColors.TextMuted, maxLines = 1)
                }
                if (isThinking) {
                    Text("• thinking…", fontSize = 11.sp, color = ArchonColors.AccentAmber, fontWeight = FontWeight.SemiBold)
                } else if (isActive) {
                    Box(modifier = Modifier.size(7.dp).background(ArchonColors.AccentEmerald, CircleShape))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                val oppColor = color.opposite()
                for (pt in captured.take(10)) {
                    Image(
                        painter = painterResource(miniPieceRes(oppColor, pt)),
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (captured.size > 10) {
                    Text("+", fontSize = 10.sp, color = ArchonColors.TextMuted)
                }
                if (materialAdvantage > 0) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "+$materialAdvantage",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ArchonColors.AccentEmerald
                    )
                }
            }
        }

        if (showClock) {
            val clockBg = when {
                lowTime -> ArchonColors.Danger.copy(alpha = 0.25f + 0.25f * pulseAlpha)
                isActive -> ArchonColors.AccentEmerald.copy(alpha = 0.18f)
                else -> Color(0xFF0E141F)
            }
            val clockText = when {
                lowTime -> Color(0xFFFF8A80)
                isActive -> ArchonColors.TextPrimary
                else -> ArchonColors.TextSecondary
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(clockBg)
                    .border(
                        1.dp,
                        if (lowTime) ArchonColors.Danger else if (isActive) ArchonColors.AccentEmerald.copy(alpha = 0.5f) else ArchonColors.SurfaceBorder,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = PlaySessionLogic.formatClockMs(clockMs),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = clockText
                )
            }
        }
    }
}

/**
 * Animated speech bubble for bot reactions above the board.
 */
@Composable
fun BotSpeechBubble(
    text: String?,
    accentColor: Color,
    key: Int,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !text.isNullOrBlank(),
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.7f)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = key to text.orEmpty(),
            label = "botSpeech"
        ) { (_, quote) ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            ) {
                Text(
                    text = "“$quote”",
                    fontSize = 12.sp,
                    color = ArchonColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/**
 * Crisp ARCHON crown-knight vector emblem used on Splash & Home Hero.
 */
@Composable
fun ArchonEmblem(size: Dp = 64.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_splash_logo),
        contentDescription = "ARCHON Chess",
        modifier = modifier.size(size)
    )
}

/**
 * Sleek ~1.1-second cold-start Compose intro overlay that springs the glowing gold/emerald
 * ARCHON emblem into focus, reveals "ARCHON CHESS", and cross-fades straight into Home.
 */
@Composable
fun ArchonSplashOverlay(onFinished: () -> Unit) {
    val emblemScale = remember { Animatable(0.55f) }
    val titleAlpha = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }
    var done by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        emblemScale.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow))
        titleAlpha.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        delay(360)
        overlayAlpha.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        done = true
        onFinished()
    }

    if (done) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(overlayAlpha.value)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF142C2A), ArchonColors.Bg),
                    radius = 900f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .scale(emblemScale.value)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ArchonColors.AccentEmerald.copy(alpha = 0.28f),
                                ArchonColors.AccentAmber.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                ArchonEmblem(size = 104.dp)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "ARCHON CHESS",
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 4.sp,
                color = ArchonColors.TextPrimary,
                modifier = Modifier.alpha(titleAlpha.value)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "ARM NEON • NNUE ENGINE",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
                color = ArchonColors.AccentAmber.copy(alpha = 0.9f),
                modifier = Modifier.alpha(titleAlpha.value)
            )
        }
    }
}
