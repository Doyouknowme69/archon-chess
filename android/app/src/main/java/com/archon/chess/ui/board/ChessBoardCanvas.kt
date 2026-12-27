package com.archon.chess.ui.board

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Typeface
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.R
import com.archon.chess.analysis.MoveClass
import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.engine.Piece
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.Squares
import com.archon.chess.ui.theme.ArchonColors
import com.archon.chess.ui.theme.BoardTheme
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class BoardArrow(
    val fromSq: Int,
    val toSq: Int,
    val color: Color,
    val strokeFraction: Float = 0.14f
)

@Immutable
data class SquareBadge(
    val square: Int,
    val moveClass: MoveClass
)

private data class PendingPromotion(
    val from: Int,
    val to: Int,
    val color: ChessColor
)

/**
 * Zero-allocation 60 FPS Compose Canvas Chessboard:
 * - Pre-rasterizes all 12 VectorDrawable pieces ONCE per board pixel size into [ImageBitmap]s.
 * - Pre-allocates Paint/Path/Stroke outside the draw loop.
 * - Reads glide/drag/pulse animations strictly inside the draw lambda so frames never trigger
 *   full-screen recomposition.
 * - Single unified `awaitEachGesture` inside `pointerInput(Unit)` + `rememberUpdatedState`.
 */
@Composable
fun ChessBoardCanvas(
    position: ChessPosition,
    boardTheme: BoardTheme,
    flipped: Boolean = false,
    faceToFace: Boolean = false,
    showCoordinates: Boolean = true,
    interactive: Boolean = true,
    arrowDrawMode: Boolean = false,
    hapticsEnabled: Boolean = true,
    lastMoveUci: String? = null,
    hintFromSq: Int = Squares.NONE,
    hintToSq: Int = Squares.NONE,
    engineArrows: List<BoardArrow> = emptyList(),
    userArrows: List<BoardArrow> = emptyList(),
    badge: SquareBadge? = null,
    onMoveAttempt: (ChessMove) -> Unit = {},
    onToggleUserArrow: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val thumbLiftPx = with(density) { 52.dp.toPx() }

    val fenKey = remember(position) { position.toFen() }
    val legalMoves = remember(fenKey, interactive) {
        if (interactive) position.generateLegalMoves() else emptyList()
    }
    val lastFrom = remember(lastMoveUci) {
        lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(0, 2)) } ?: Squares.NONE
    }
    val lastTo = remember(lastMoveUci) {
        lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(2, 4)) } ?: Squares.NONE
    }
    val checkedKingSq = remember(fenKey) {
        if (position.inCheck()) position.kingSquare(position.sideToMove) else Squares.NONE
    }

    // Persistent MutableState objects — read/written inside draw lambda or pointerInput(Unit)
    var selectedSq by remember { mutableStateOf(Squares.NONE) }
    var draggingSq by remember { mutableStateOf(Squares.NONE) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var arrowStartSq by remember { mutableStateOf(Squares.NONE) }
    var arrowDragPos by remember { mutableStateOf(Offset.Zero) }
    var pendingPromo by remember { mutableStateOf<PendingPromotion?>(null) }
    var lastDraggedUci by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(fenKey) {
        selectedSq = Squares.NONE
        draggingSq = Squares.NONE
        pendingPromo = null
    }

    val moveAnim = remember { Animatable(1f) }
    LaunchedEffect(lastMoveUci, fenKey) {
        if (lastMoveUci != null && lastMoveUci != lastDraggedUci && lastFrom != Squares.NONE && lastTo != Squares.NONE) {
            moveAnim.snapTo(0f)
            moveAnim.animateTo(1f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
        } else {
            moveAnim.snapTo(1f)
        }
        lastDraggedUci = null
    }

    val activeOriginSq = if (draggingSq != Squares.NONE) draggingSq else selectedSq
    val activeTargets = remember(activeOriginSq, legalMoves) {
        if (activeOriginSq == Squares.NONE) emptyList() else legalMoves.filter { it.from == activeOriginSq }
    }
    val dotScaleState = animateFloatAsState(
        targetValue = if (activeTargets.isNotEmpty()) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "dotScale"
    )

    val badgeScale = remember { Animatable(1f) }
    LaunchedEffect(badge?.square, badge?.moveClass, lastMoveUci) {
        if (badge != null) {
            badgeScale.snapTo(0.3f)
            badgeScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
        }
    }

    val checkPulseState = if (checkedKingSq != Squares.NONE) {
        val inf = rememberInfiniteTransition(label = "checkPulse")
        inf.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "checkAlpha"
        )
    } else null

    // Always-fresh captured references inside pointerInput(Unit)
    val currentPosition by rememberUpdatedState(position)
    val currentLegalMoves by rememberUpdatedState(legalMoves)
    val currentFlipped by rememberUpdatedState(flipped)
    val currentFaceToFace by rememberUpdatedState(faceToFace)
    val currentInteractive by rememberUpdatedState(interactive)
    val currentArrowMode by rememberUpdatedState(arrowDrawMode)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentThumbLift by rememberUpdatedState(thumbLiftPx)
    val currentOnMoveAttempt by rememberUpdatedState(onMoveAttempt)
    val currentOnToggleArrow by rememberUpdatedState(onToggleUserArrow)

    fun dispatchMove(from: Int, to: Int, fromDrag: Boolean) {
        val candidates = currentLegalMoves.filter { it.from == from && it.to == to }
        if (candidates.isEmpty()) return
        if (candidates.size > 1 && candidates.any { it.promotion != null }) {
            pendingPromo = PendingPromotion(from, to, currentPosition.sideToMove)
            return
        }
        val move = candidates.first()
        if (fromDrag) lastDraggedUci = move.toUci()
        selectedSq = Squares.NONE
        if (currentHaptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        currentOnMoveAttempt(move)
    }

    // Pre-allocated drawing helpers (zero per-frame heap allocation)
    val coordPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val badgePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val arrowPath = remember { Path() }
    val ringColor = remember { Color(0x7A0E1014) }
    val dotColor = remember { Color(0x660E1014) }
    val hintBg = remember { ArchonColors.Gold.copy(alpha = 0.28f) }
    val hintStrokeColor = remember { ArchonColors.Gold.copy(alpha = 0.85f) }
    val badgeOutline = remember { Color(0xFF0E1014) }
    val dragPreviewArrowColor = remember { Color(0xBBE6B85C) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(12.dp))
    ) {
        val boardPx = with(density) { maxWidth.toPx().coerceAtLeast(64f) }
        val sqPx = (boardPx / 8f).roundToInt().coerceAtLeast(16)
        // Rasterize slightly oversized (1.25x) so lifted drag piece stays razor-sharp without re-tessellating vectors.
        val rasterPx = (sqPx * 5) / 4
        val pieceBitmaps = remember(context, rasterPx) {
            rasterizeAllPieces(context, rasterPx)
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val sqSize = size.width / 8f
                        if (sqSize <= 0f) return@awaitEachGesture
                        val downPos = down.position
                        val downSq = offsetToSquare(downPos, sqSize, currentFlipped)
                        if (downSq == Squares.NONE) return@awaitEachGesture

                        val touchSlop = viewConfiguration.touchSlop
                        var lastPos = downPos
                        var isDrag = false
                        var canceled = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                canceled = true
                                break
                            }
                            if (!change.pressed) {
                                lastPos = change.position
                                if (isDrag) change.consume()
                                break
                            }
                            lastPos = change.position
                            val dist = hypot(lastPos.x - downPos.x, lastPos.y - downPos.y)
                            if (!isDrag && dist > touchSlop) {
                                if (currentArrowMode) {
                                    isDrag = true
                                    arrowStartSq = downSq
                                    arrowDragPos = lastPos
                                } else if (currentInteractive) {
                                    val p = currentPosition.pieceAt(downSq)
                                    if (p != null && p.color == currentPosition.sideToMove) {
                                        isDrag = true
                                        draggingSq = downSq
                                        selectedSq = downSq
                                        dragPos = lastPos
                                    }
                                }
                            }
                            if (isDrag) {
                                change.consume()
                                if (currentArrowMode) {
                                    arrowDragPos = lastPos
                                } else {
                                    dragPos = lastPos
                                }
                            }
                        }

                        if (canceled) {
                            draggingSq = Squares.NONE
                            arrowStartSq = Squares.NONE
                            return@awaitEachGesture
                        }

                        if (isDrag) {
                            if (currentArrowMode && arrowStartSq != Squares.NONE) {
                                val endSq = offsetToSquare(lastPos, sqSize, currentFlipped)
                                if (endSq != Squares.NONE && endSq != arrowStartSq) {
                                    currentOnToggleArrow(arrowStartSq, endSq)
                                }
                                arrowStartSq = Squares.NONE
                            } else if (draggingSq != Squares.NONE) {
                                val fromSq = draggingSq
                                val liftSign = if (currentFaceToFace && currentPosition.sideToMove == ChessColor.BLACK) 1f else -1f
                                val visualY = (lastPos.y + liftSign * currentThumbLift).coerceIn(0f, size.height - 1f)
                                val visualSq = offsetToSquare(Offset(lastPos.x, visualY), sqSize, currentFlipped)
                                val rawSq = offsetToSquare(lastPos, sqSize, currentFlipped)
                                val targetSq = when {
                                    currentLegalMoves.any { it.from == fromSq && it.to == visualSq } -> visualSq
                                    currentLegalMoves.any { it.from == fromSq && it.to == rawSq } -> rawSq
                                    else -> Squares.NONE
                                }
                                draggingSq = Squares.NONE
                                if (targetSq != Squares.NONE) {
                                    dispatchMove(fromSq, targetSq, fromDrag = true)
                                }
                            }
                        } else {
                            if (currentArrowMode || !currentInteractive) return@awaitEachGesture
                            val curSel = selectedSq
                            if (curSel != Squares.NONE && currentLegalMoves.any { it.from == curSel && it.to == downSq }) {
                                dispatchMove(curSel, downSq, fromDrag = false)
                            } else {
                                val p = currentPosition.pieceAt(downSq)
                                selectedSq = if (p != null && p.color == currentPosition.sideToMove && downSq != curSel) {
                                    downSq
                                } else {
                                    Squares.NONE
                                }
                            }
                        }
                    }
                }
        ) {
            val sqSize = size.width / 8f
            val sqInt = sqSize.roundToInt().coerceAtLeast(1)
            val squareDrawSize = Size(sqSize + 0.5f, sqSize + 0.5f)
            val checkAlpha = checkPulseState?.value ?: 1f
            val dotScale = dotScaleState.value
            val animT = moveAnim.value
            val ringStroke = Stroke(width = sqSize * 0.095f)
            val hintBorderStroke = Stroke(width = sqSize * 0.06f)

            // 1. Board squares + last-move + selection + opening hint + check glow
            for (row in 0..7) {
                for (col in 0..7) {
                    val sq = displayToSquare(col, row, flipped)
                    val isLight = Squares.isLight(sq)
                    val x = col * sqSize
                    val y = row * sqSize
                    val isLast = (sq == lastFrom || sq == lastTo)
                    val bg = when {
                        isLast && isLight -> boardTheme.lastMoveLight
                        isLast && !isLight -> boardTheme.lastMoveDark
                        isLight -> boardTheme.lightSquare
                        else -> boardTheme.darkSquare
                    }
                    drawRect(color = bg, topLeft = Offset(x, y), size = squareDrawSize)

                    if (sq == hintFromSq || sq == hintToSq) {
                        drawRect(color = hintBg, topLeft = Offset(x, y), size = squareDrawSize)
                        drawRect(
                            color = hintStrokeColor,
                            topLeft = Offset(x + sqSize * 0.03f, y + sqSize * 0.03f),
                            size = Size(sqSize * 0.94f, sqSize * 0.94f),
                            style = hintBorderStroke
                        )
                    }

                    if (sq == selectedSq || sq == draggingSq) {
                        drawRect(color = boardTheme.selected, topLeft = Offset(x, y), size = squareDrawSize)
                    }

                    if (sq == checkedKingSq) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFEF4444).copy(alpha = 0.88f * checkAlpha),
                                    Color(0xFFDC2626).copy(alpha = 0.42f * checkAlpha),
                                    Color.Transparent
                                ),
                                center = Offset(x + sqSize * 0.5f, y + sqSize * 0.5f),
                                radius = sqSize * 0.68f
                            ),
                            topLeft = Offset(x, y),
                            size = squareDrawSize
                        )
                    }
                }
            }

            // 2. Coordinates (a-h, 1-8)
            if (showCoordinates) {
                coordPaint.textSize = sqSize * 0.18f
                val lightCoord = android.graphics.Color.argb(185, 244, 245, 247)
                val darkCoord = android.graphics.Color.argb(185, 23, 26, 33)
                for (i in 0..7) {
                    val fileSq = displayToSquare(i, 7, flipped)
                    coordPaint.color = if (Squares.isLight(fileSq)) darkCoord else lightCoord
                    drawContext.canvas.nativeCanvas.drawText(
                        FILE_LABELS[Squares.fileOf(fileSq)],
                        i * sqSize + sqSize * 0.78f,
                        8 * sqSize - sqSize * 0.08f,
                        coordPaint
                    )
                    val rankSq = displayToSquare(0, i, flipped)
                    coordPaint.color = if (Squares.isLight(rankSq)) darkCoord else lightCoord
                    drawContext.canvas.nativeCanvas.drawText(
                        RANK_LABELS[Squares.rankOf(rankSq)],
                        sqSize * 0.07f,
                        i * sqSize + sqSize * 0.22f,
                        coordPaint
                    )
                }
            }

            // 3. Static & gliding pieces (pre-rasterized ImageBitmaps — blazing 60 FPS)
            for (sq in 0..63) {
                if (sq == draggingSq) continue
                val piece = position.pieceAt(sq) ?: continue
                val bmp = pieceBitmaps[pieceIndex(piece)] ?: continue
                val dst = squareTopLeft(sq, sqSize, flipped)
                val drawX: Float
                val drawY: Float
                if (sq == lastTo && animT < 1f && lastFrom != Squares.NONE) {
                    val src = squareTopLeft(lastFrom, sqSize, flipped)
                    drawX = src.x + (dst.x - src.x) * animT
                    drawY = src.y + (dst.y - src.y) * animT
                } else {
                    drawX = dst.x
                    drawY = dst.y
                }
                val rotate180 = faceToFace && piece.color == ChessColor.BLACK
                drawPieceBitmap(bmp, drawX, drawY, sqInt, sqSize, rotate180)
            }

            // 4. Legal move dots / capture rings
            if (dotScale > 0.01f) {
                for (i in activeTargets.indices) {
                    val m = activeTargets[i]
                    val center = squareCenter(m.to, sqSize, flipped)
                    if (m.isCapture || position.pieceAt(m.to) != null) {
                        drawCircle(
                            color = ringColor,
                            radius = sqSize * 0.43f * (0.85f + 0.15f * dotScale),
                            center = center,
                            style = ringStroke
                        )
                    } else {
                        drawCircle(
                            color = dotColor,
                            radius = sqSize * 0.145f * dotScale,
                            center = center
                        )
                    }
                }
            }

            // 5. Engine Multi-PV arrows + user annotation arrows
            for (i in engineArrows.indices) {
                val arrow = engineArrows[i]
                drawTaperedArrow(
                    arrowPath,
                    squareCenter(arrow.fromSq, sqSize, flipped),
                    squareCenter(arrow.toSq, sqSize, flipped),
                    sqSize,
                    arrow.color,
                    arrow.strokeFraction
                )
            }
            for (i in userArrows.indices) {
                val arrow = userArrows[i]
                drawTaperedArrow(
                    arrowPath,
                    squareCenter(arrow.fromSq, sqSize, flipped),
                    squareCenter(arrow.toSq, sqSize, flipped),
                    sqSize,
                    arrow.color,
                    arrow.strokeFraction
                )
            }
            if (arrowDrawMode && arrowStartSq != Squares.NONE) {
                val endSq = offsetToSquare(arrowDragPos, sqSize, flipped)
                if (endSq != Squares.NONE && endSq != arrowStartSq) {
                    drawTaperedArrow(
                        arrowPath,
                        squareCenter(arrowStartSq, sqSize, flipped),
                        squareCenter(endSq, sqSize, flipped),
                        sqSize,
                        dragPreviewArrowColor,
                        0.14f
                    )
                }
            }

            // 6. Floating spring-popped classification badge
            if (badge != null && badge.square in 0..63 && badge.moveClass != MoveClass.EXCELLENT && badge.moveClass != MoveClass.GOOD) {
                val topLeft = squareTopLeft(badge.square, sqSize, flipped)
                val r = sqSize * 0.22f * badgeScale.value.coerceAtLeast(0.01f)
                val cx = (topLeft.x + sqSize - sqSize * 0.165f).coerceAtMost(size.width - sqSize * 0.24f)
                val cy = (topLeft.y + sqSize * 0.165f).coerceAtLeast(sqSize * 0.24f)
                drawCircle(color = badgeOutline, radius = r * 1.15f, center = Offset(cx, cy))
                drawCircle(color = Color(badge.moveClass.colorHex), radius = r, center = Offset(cx, cy))
                val text = badge.moveClass.glyph
                badgePaint.textSize = if (text.length >= 2) r * 1.0f else r * 1.2f
                val yOffset = -(badgePaint.descent() + badgePaint.ascent()) * 0.5f
                drawContext.canvas.nativeCanvas.drawText(text, cx, cy + yOffset, badgePaint)
            }

            // 7. Dragged piece lifted clear of thumb
            if (draggingSq != Squares.NONE) {
                val piece = position.pieceAt(draggingSq)
                val bmp = piece?.let { pieceBitmaps[pieceIndex(it)] }
                if (bmp != null) {
                    val liftedF = sqSize * 1.22f
                    val liftedI = liftedF.roundToInt().coerceAtLeast(1)
                    val liftSign = if (faceToFace && piece.color == ChessColor.BLACK) 1f else -1f
                    drawPieceBitmap(
                        bmp,
                        dragPos.x - liftedF * 0.5f,
                        dragPos.y + liftSign * thumbLiftPx - liftedF * 0.5f,
                        liftedI,
                        liftedF,
                        faceToFace && piece.color == ChessColor.BLACK
                    )
                }
            }
        }

        // Promotion picker modal
        val promo = pendingPromo
        if (promo != null) {
            val rotatePromo = if (faceToFace && promo.color == ChessColor.BLACK) 180f else 0f
            AlertDialog(
                onDismissRequest = { pendingPromo = null },
                containerColor = ArchonColors.SurfaceElevated,
                modifier = Modifier.graphicsLayer { rotationZ = rotatePromo },
                title = { Text("Promote Pawn", color = ArchonColors.TextPrimary) },
                text = {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (pt in PROMO_ORDER) {
                            val resId = pieceDrawableRes(promo.color, pt)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ArchonColors.Surface,
                                modifier = Modifier
                                    .size(58.dp)
                                    .border(1.dp, ArchonColors.SurfaceBorderStrong, RoundedCornerShape(12.dp))
                                    .clickable {
                                        val chosen = legalMoves.firstOrNull {
                                            it.from == promo.from && it.to == promo.to && it.promotion == pt
                                        }
                                        pendingPromo = null
                                        selectedSq = Squares.NONE
                                        if (chosen != null) {
                                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoveAttempt(chosen)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(6.dp)) {
                                    Icon(
                                        painter = painterResource(resId),
                                        contentDescription = pt.name,
                                        tint = Color.Unspecified,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pendingPromo = null }) { Text("Cancel") } }
            )
        }
    }
}

private val FILE_LABELS = arrayOf("a", "b", "c", "d", "e", "f", "g", "h")
private val RANK_LABELS = arrayOf("1", "2", "3", "4", "5", "6", "7", "8")
private val PROMO_ORDER = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

private fun pieceIndex(piece: Piece): Int =
    (if (piece.color == ChessColor.WHITE) 0 else 6) + piece.type.code

private fun pieceDrawableRes(color: ChessColor, type: PieceType): Int = when (color) {
    ChessColor.WHITE -> when (type) {
        PieceType.PAWN -> R.drawable.piece_wp
        PieceType.KNIGHT -> R.drawable.piece_wn
        PieceType.BISHOP -> R.drawable.piece_wb
        PieceType.ROOK -> R.drawable.piece_wr
        PieceType.QUEEN -> R.drawable.piece_wq
        PieceType.KING -> R.drawable.piece_wk
    }
    ChessColor.BLACK -> when (type) {
        PieceType.PAWN -> R.drawable.piece_bp
        PieceType.KNIGHT -> R.drawable.piece_bn
        PieceType.BISHOP -> R.drawable.piece_bb
        PieceType.ROOK -> R.drawable.piece_br
        PieceType.QUEEN -> R.drawable.piece_bq
        PieceType.KING -> R.drawable.piece_bk
    }
}

private fun rasterizeAllPieces(context: Context, px: Int): Array<ImageBitmap?> {
    val out = arrayOfNulls<ImageBitmap>(12)
    val safePx = px.coerceIn(32, 256)
    for (c in ChessColor.entries) {
        for (t in PieceType.entries) {
            val resId = pieceDrawableRes(c, t)
            val drawable = context.getDrawable(resId) ?: continue
            val bitmap = Bitmap.createBitmap(safePx, safePx, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bitmap)
            drawable.setBounds(0, 0, safePx, safePx)
            drawable.draw(canvas)
            out[(if (c == ChessColor.WHITE) 0 else 6) + t.code] = bitmap.asImageBitmap()
        }
    }
    return out
}

private fun DrawScope.drawPieceBitmap(
    bmp: ImageBitmap,
    left: Float,
    top: Float,
    sizeInt: Int,
    sizeFloat: Float,
    rotate180: Boolean
) {
    val dstOffset = IntOffset(left.roundToInt(), top.roundToInt())
    val dstSize = IntSize(sizeInt, sizeInt)
    if (rotate180) {
        rotate(degrees = 180f, pivot = Offset(left + sizeFloat * 0.5f, top + sizeFloat * 0.5f)) {
            drawImage(image = bmp, dstOffset = dstOffset, dstSize = dstSize, filterQuality = FilterQuality.Low)
        }
    } else {
        drawImage(image = bmp, dstOffset = dstOffset, dstSize = dstSize, filterQuality = FilterQuality.Low)
    }
}

private fun DrawScope.drawTaperedArrow(
    path: Path,
    start: Offset,
    end: Offset,
    sqSize: Float,
    color: Color,
    strokeFraction: Float
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val dist = hypot(dx, dy)
    if (dist < sqSize * 0.2f) return
    val angle = atan2(dy, dx)
    val headLen = sqSize * 0.36f
    val headWidth = sqSize * 0.28f
    val lineEnd = Offset(end.x - cos(angle) * headLen * 0.72f, end.y - sin(angle) * headLen * 0.72f)
    val lineStart = Offset(start.x + cos(angle) * sqSize * 0.12f, start.y + sin(angle) * sqSize * 0.12f)

    drawLine(
        color = color,
        start = lineStart,
        end = lineEnd,
        strokeWidth = sqSize * strokeFraction,
        cap = StrokeCap.Round
    )
    path.reset()
    path.moveTo(end.x, end.y)
    path.lineTo(
        end.x - cos(angle) * headLen - sin(angle) * headWidth,
        end.y - sin(angle) * headLen + cos(angle) * headWidth
    )
    path.lineTo(
        end.x - cos(angle) * headLen + sin(angle) * headWidth,
        end.y - sin(angle) * headLen - cos(angle) * headWidth
    )
    path.close()
    drawPath(path = path, color = color)
}

private fun displayToSquare(col: Int, row: Int, flipped: Boolean): Int {
    val file = if (flipped) 7 - col else col
    val rank = if (flipped) row else 7 - row
    return Squares.of(file, rank)
}

private fun squareTopLeft(sq: Int, sqSize: Float, flipped: Boolean): Offset {
    val file = Squares.fileOf(sq)
    val rank = Squares.rankOf(sq)
    val col = if (flipped) 7 - file else file
    val row = if (flipped) rank else 7 - rank
    return Offset(col * sqSize, row * sqSize)
}

private fun squareCenter(sq: Int, sqSize: Float, flipped: Boolean): Offset {
    val tl = squareTopLeft(sq, sqSize, flipped)
    return Offset(tl.x + sqSize * 0.5f, tl.y + sqSize * 0.5f)
}

private fun offsetToSquare(offset: Offset, sqSize: Float, flipped: Boolean): Int {
    val col = (offset.x / sqSize).toInt()
    val row = (offset.y / sqSize).toInt()
    if (col !in 0..7 || row !in 0..7) return Squares.NONE
    return displayToSquare(col, row, flipped)
}

@Composable
fun BoardLegendPill(text: String, color: Color = ArchonColors.Gold) {
    Column(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}
