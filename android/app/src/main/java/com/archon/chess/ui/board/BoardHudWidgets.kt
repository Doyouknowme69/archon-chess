package com.archon.chess.ui.board

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalDensity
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
import com.archon.chess.ui.theme.pressScale
import kotlinx.coroutines.delay

fun botAvatarRes(botId: String): Int = when (botId) {
    "barnaby" -> R.drawable.bot_avatar_barnaby
    "milo" -> R.drawable.bot_avatar_milo
    "zoe" -> R.drawable.bot_avatar_zoe
    "maya" -> R.drawable.bot_avatar_maya
    "rico" -> R.drawable.bot_avatar_rico
    "vikram" -> R.drawable.bot_avatar_vikram
    "andrea" -> R.drawable.bot_avatar_andrea
    "nadia" -> R.drawable.bot_avatar_nadia
    "alexandra" -> R.drawable.bot_avatar_alexandra
    "elena" -> R.drawable.bot_avatar_elena
    "levy" -> R.drawable.bot_avatar_levy
    "kael" -> R.drawable.bot_avatar_kael
    "tal" -> R.drawable.bot_avatar_tal
    "judit" -> R.drawable.bot_avatar_judit
    "hikaru" -> R.drawable.bot_avatar_hikaru
    "vishy" -> R.drawable.bot_avatar_vishy
    "fischer" -> R.drawable.bot_avatar_fischer
    "kasparov" -> R.drawable.bot_avatar_kasparov
    "magnus" -> R.drawable.bot_avatar_magnus
    "danny" -> R.drawable.bot_avatar_danny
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
 * Calm stone surface card with subtle 1.dp hairline border and GPU-layer press scale.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val bg = if (elevated) ArchonColors.SurfaceElevated else ArchonColors.Surface
    val borderColor = accentBorder ?: ArchonColors.SurfaceBorder
    val interactiveMod = if (onClick != null) {
        Modifier.pressScale(0.975f).clickable(onClick = onClick)
    } else Modifier

    Box(
        modifier = modifier
            .then(interactiveMod)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
    ) {
        content()
    }
}

/**
 * Clean player HUD bar above or below the board.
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
    val pulseState = if (lowTime) {
        val inf = rememberInfiniteTransition(label = "clockPulse")
        inf.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "clockAlpha"
        )
    } else null
    val pulseAlpha = pulseState?.value ?: 1f

    val borderCol = when {
        lowTime -> ArchonColors.Danger.copy(alpha = 0.85f * pulseAlpha)
        isActive -> ArchonColors.Emerald.copy(alpha = 0.55f)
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
                modifier = Modifier.size(36.dp).clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (color == ChessColor.WHITE) Color(0xFF282D38) else Color(0xFF14171D))
                    .border(
                        1.dp,
                        if (isActive) ArchonColors.Emerald else ArchonColors.SurfaceBorderStrong,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(if (color == ChessColor.WHITE) R.drawable.piece_wk else R.drawable.piece_bk),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ArchonColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(subtitle, fontSize = 11.sp, color = ArchonColors.TextMuted, maxLines = 1)
                }
                if (isThinking) {
                    Text("thinking", fontSize = 11.sp, color = ArchonColors.Gold, fontWeight = FontWeight.Medium)
                } else if (isActive) {
                    Box(modifier = Modifier.size(6.dp).background(ArchonColors.Emerald, CircleShape))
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
                if (materialAdvantage > 0) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "+$materialAdvantage",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ArchonColors.Emerald
                    )
                }
            }
        }

        if (showClock) {
            val clockBg = when {
                lowTime -> ArchonColors.Danger.copy(alpha = 0.22f + 0.22f * pulseAlpha)
                isActive -> ArchonColors.Emerald.copy(alpha = 0.14f)
                else -> ArchonColors.Bg
            }
            val clockText = when {
                lowTime -> Color(0xFFFF9A9A)
                isActive -> ArchonColors.TextPrimary
                else -> ArchonColors.TextSecondary
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(clockBg)
                    .border(
                        1.dp,
                        if (lowTime) ArchonColors.Danger else if (isActive) ArchonColors.Emerald.copy(alpha = 0.45f) else ArchonColors.SurfaceBorder,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = PlaySessionLogic.formatClockMs(clockMs),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = clockText
                )
            }
        }
    }
}

/**
 * Strictly fixed-height (52.dp) BotSpeechBubble so the board NEVER shifts or glitches
 * vertically when a bot reacts during a match.
 */
@Composable
fun BotSpeechBubble(
    text: String?,
    accentColor: Color,
    key: Int,
    modifier: Modifier = Modifier
) {
    val slidePx = with(LocalDensity.current) { 6.dp.roundToPx() }
    val cleanText = (text ?: "").trim().ifEmpty { "Your move — let's see what you've got." }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ArchonColors.Surface)
            .border(1.dp, accentColor.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedContent(
            targetState = key to cleanText,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically(tween(180)) { slidePx })
                    .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(120)) { -slidePx })
                    .using(SizeTransform(clip = true))
            },
            label = "botSpeechFixed"
        ) { (_, quote) ->
            Text(
                text = quote,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = ArchonColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Minimal sculpted ivory & burnished-gold Knight-Crown crest.
 */
@Composable
fun ArchonEmblem(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_splash_logo),
        contentDescription = "ARCHON Chess",
        modifier = modifier.size(size)
    )
}

/**
 * Fast, calm ~850 ms cold-start intro revealing the minimal Knight-Crown emblem
 * and seamlessly dissolving straight into Home (never replays on rotation).
 */
@Composable
fun ArchonSplashOverlay(onFinished: () -> Unit) {
    val emblemScale = remember { Animatable(0.84f) }
    val titleAlpha = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }
    var done by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        emblemScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
        titleAlpha.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        delay(210)
        overlayAlpha.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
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
                    colors = listOf(Color(0xFF181C24), ArchonColors.Bg),
                    radius = 750f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ArchonEmblem(
                size = 96.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = emblemScale.value
                    scaleY = emblemScale.value
                }
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "ARCHON",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 5.sp,
                color = ArchonColors.TextPrimary,
                modifier = Modifier.alpha(titleAlpha.value)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "CHESS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 4.sp,
                color = ArchonColors.Gold,
                modifier = Modifier.alpha(titleAlpha.value)
            )
        }
    }
}
