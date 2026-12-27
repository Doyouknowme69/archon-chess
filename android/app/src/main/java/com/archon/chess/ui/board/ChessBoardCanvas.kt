package com.archon.chess.ui.board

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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
import kotlin.math.sin

data class BoardArrow(
    val fromSq: Int,
    val toSq: Int,
    val color: Color,
    val strokeFraction: Float = 0.14f
)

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
 * 60 FPS Compose Canvas Chessboard with unified single-stream gesture pipeline
 * (`awaitEachGesture` inside `pointerInput(Unit)` + `rememberUpdatedState`),
 * 150ms piece glide animation, pulsing check glow, spring-pop badges, and
 * optional 180-degree Face-to-Face tabletop rendering for Black's pieces.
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
    engineArrows: List<BoardArrow> = emptyList(),
    userArrows: List<BoardArrow> = emptyList(),
    badge: SquareBadge? = null,
    onMoveAttempt: (ChessMove) -> Unit = {},
    onToggleUserArrow: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val thumbLiftPx = with(density) { 54.dp.toPx() }
    val painters = rememberPiecePainters()

    val fenKey = remember(position) { position.toFen() }
    val legalMoves = remember(fenKey, interactive) {
        if (interactive) position.generateLegalMoves() else emptyList()
    }
    val lastFrom = lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(0, 2)) } ?: Squares.NONE
    val lastTo = lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(2, 4)) } ?: Squares.NONE
    val checkedKingSq = if (position.inCheck()) position.kingSquare(position.sideToMove) else Squares.NONE

    // Persistent MutableState objects so pointerInput(Unit) always reads/writes live state.
    var selectedSq by remember { mutableStateOf(Squares.NONE) }
    var draggingSq by remember { mutableStateOf(Squares.NONE) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var arrowStartSq by remember { mutableStateOf(Squares.NONE) }
    var arrowDragPos by remember { mutableStateOf(Offset.Zero) }
    var pendingPromo by remember { mutableStateOf<PendingPromotion?>(null) }
    var lastDraggedUci by remember { mutableStateOf<String?>(null) }

    // Clear stale selection whenever position actually changes (move, engine reply, undo, reset).
    LaunchedEffect(fenKey) {
        selectedSq = Squares.NONE
        draggingSq = Squares.NONE
        pendingPromo = null
    }

    // Smooth 150ms piece glide animation for tap moves & engine replies (skipped on drop).
    val moveAnim = remember { Animatable(1f) }
    LaunchedEffect(lastMoveUci, fenKey) {
        if (lastMoveUci != null && lastMoveUci != lastDraggedUci && lastFrom != Squares.NONE && lastTo != Squares.NONE) {
            moveAnim.snapTo(0f)
            moveAnim.animateTo(1f, animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing))
        } else {
            moveAnim.snapTo(1f)
        }
        lastDraggedUci = null
    }

    // Legal-move dot scale pop on selection.
    val activeOriginSq = if (draggingSq != Squares.NONE) draggingSq else selectedSq
    val activeTargets = remember(activeOriginSq, legalMoves) {
        if (activeOriginSq == Squares.NONE) emptyList() else legalMoves.filter { it.from == activeOriginSq }
    }
    val dotScale by animateFloatAsState(
        targetValue = if (activeTargets.isNotEmpty()) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "dotScale"
    )

    // Spring-pop floating badge.
    val badgeScale = remember { Animatable(0f) }
    LaunchedEffect(badge?.square, badge?.moveClass, lastMoveUci) {
        if (badge != null) {
            badgeScale.snapTo(0.25f)
            badgeScale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
        }
    }

    // Pulsing radial check glow (runs ONLY when a king is in check).
    val checkPulseAlpha = if (checkedKingSq != Squares.NONE) {
        val inf = rememberInfiniteTransition(label = "checkPulse")
        val a by inf.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(680, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "checkAlpha"
        )
        a
    } else 1f

    // Always-fresh captured references inside pointerInput(Unit).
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

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, ArchonColors.SurfaceBorderStrong, RoundedCornerShape(10.dp))
    ) {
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
                            // Clean single tap: either complete a selected move or toggle selection.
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

            // 1. Squares + last-move + selection + pulsing check glow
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
                    drawRect(color = bg, topLeft = Offset(x, y), size = Size(sqSize, sqSize))

                    if (sq == selectedSq || sq == draggingSq) {
                        drawRect(color = boardTheme.selected, topLeft = Offset(x, y), size = Size(sqSize, sqSize))
                    }

                    if (sq == checkedKingSq) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFEF4444).copy(alpha = 0.92f * checkPulseAlpha),
                                    Color(0xFFDC2626).copy(alpha = 0.50f * checkPulseAlpha),
                                    Color.Transparent
                                ),
                                center = Offset(x + sqSize / 2f, y + sqSize / 2f),
                                radius = sqSize * 0.68f
                            ),
                            topLeft = Offset(x, y),
                            size = Size(sqSize, sqSize)
                        )
                    }
                }
            }

            // 2. Coordinates (a-h, 1-8)
            if (showCoordinates) {
                coordPaint.textSize = sqSize * 0.19f
                for (i in 0..7) {
                    val fileSq = displayToSquare(i, 7, flipped)
                    val fileChar = ('a'.code + Squares.fileOf(fileSq)).toChar().toString()
                    coordPaint.color = if (Squares.isLight(fileSq)) {
                        android.graphics.Color.argb(185, 22, 30, 44)
                    } else {
                        android.graphics.Color.argb(190, 241, 245, 249)
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        fileChar,
                        i * sqSize + sqSize * 0.78f,
                        8 * sqSize - sqSize * 0.08f,
                        coordPaint
                    )

                    val rankSq = displayToSquare(0, i, flipped)
                    val rankChar = ('1'.code + Squares.rankOf(rankSq)).toChar().toString()
                    coordPaint.color = if (Squares.isLight(rankSq)) {
                        android.graphics.Color.argb(185, 22, 30, 44)
                    } else {
                        android.graphics.Color.argb(190, 241, 245, 249)
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        rankChar,
                        sqSize * 0.07f,
                        i * sqSize + sqSize * 0.23f,
                        coordPaint
                    )
                }
            }

            // 3. Static & gliding pieces (skip dragged piece drawn lifted above)
            for (sq in 0..63) {
                if (sq == draggingSq) continue
                val piece = position.pieceAt(sq) ?: continue
                val painter = painters[pieceKey(piece)] ?: continue
                val dstTopLeft = squareTopLeft(sq, sqSize, flipped)
                val drawTopLeft = if (sq == lastTo && moveAnim.value < 1f && lastFrom != Squares.NONE) {
                    val srcTopLeft = squareTopLeft(lastFrom, sqSize, flipped)
                    val t = moveAnim.value
                    Offset(
                        srcTopLeft.x + (dstTopLeft.x - srcTopLeft.x) * t,
                        srcTopLeft.y + (dstTopLeft.y - srcTopLeft.y) * t
                    )
                } else dstTopLeft
                val rotate180 = faceToFace && piece.color == ChessColor.BLACK
                drawPiece(painter, drawTopLeft, sqSize, rotate180)
            }

            // 4. Legal move dots / capture rings drawn softly above squares/pieces
            if (dotScale > 0.01f) {
                for (m in activeTargets) {
                    val center = squareCenter(m.to, sqSize, flipped)
                    if (m.isCapture || position.pieceAt(m.to) != null) {
                        drawCircle(
                            color = Color(0x880B0F17),
                            radius = sqSize * 0.43f * (0.82f + 0.18f * dotScale),
                            center = center,
                            style = Stroke(width = sqSize * 0.095f)
                        )
                    } else {
                        drawCircle(
                            color = Color(0x700B0F17),
                            radius = sqSize * 0.155f * dotScale,
                            center = center
                        )
                    }
                }
            }

            // 5. Engine Multi-PV arrows + user annotation arrows
            for (arrow in engineArrows) {
                drawTaperedArrow(
                    start = squareCenter(arrow.fromSq, sqSize, flipped),
                    end = squareCenter(arrow.toSq, sqSize, flipped),
                    sqSize = sqSize,
                    color = arrow.color,
                    strokeFraction = arrow.strokeFraction
                )
            }
            for (arrow in userArrows) {
                drawTaperedArrow(
                    start = squareCenter(arrow.fromSq, sqSize, flipped),
                    end = squareCenter(arrow.toSq, sqSize, flipped),
                    sqSize = sqSize,
                    color = arrow.color,
                    strokeFraction = arrow.strokeFraction
                )
            }
            if (arrowDrawMode && arrowStartSq != Squares.NONE) {
                val endSq = offsetToSquare(arrowDragPos, sqSize, flipped)
                if (endSq != Squares.NONE && endSq != arrowStartSq) {
                    drawTaperedArrow(
                        start = squareCenter(arrowStartSq, sqSize, flipped),
                        end = squareCenter(endSq, sqSize, flipped),
                        sqSize = sqSize,
                        color = Color(0xBBFACC15),
                        strokeFraction = 0.14f
                    )
                }
            }

            // 6. Floating spring-popped classification badge
            if (badge != null && badge.square in 0..63 && badge.moveClass != MoveClass.EXCELLENT && badge.moveClass != MoveClass.GOOD) {
                val topLeft = squareTopLeft(badge.square, sqSize, flipped)
                val r = sqSize * 0.23f * badgeScale.value.coerceAtLeast(0.01f)
                val cx = (topLeft.x + sqSize - sqSize * 0.165f).coerceAtMost(size.width - sqSize * 0.24f)
                val cy = (topLeft.y + sqSize * 0.165f).coerceAtLeast(sqSize * 0.24f)
                drawCircle(color = Color(0xFF0B0F17), radius = r * 1.15f, center = Offset(cx, cy))
                drawCircle(color = Color(badge.moveClass.colorHex), radius = r, center = Offset(cx, cy))
                val text = badge.moveClass.glyph
                badgePaint.textSize = if (text.length >= 2) r * 1.02f else r * 1.22f
                val yOffset = -(badgePaint.descent() + badgePaint.ascent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(text, cx, cy + yOffset, badgePaint)
            }

            // 7. Dragged piece lifted clear of thumb (flips lift direction for Black in Face-to-Face)
            if (draggingSq != Squares.NONE) {
                val piece = position.pieceAt(draggingSq)
                val painter = piece?.let { painters[pieceKey(it)] }
                if (painter != null) {
                    val liftedSize = sqSize * 1.24f
                    val liftSign = if (faceToFace && piece.color == ChessColor.BLACK) 1f else -1f
                    val drawTopLeft = Offset(
                        dragPos.x - liftedSize / 2f,
                        dragPos.y + liftSign * thumbLiftPx - liftedSize / 2f
                    )
                    drawPiece(painter, drawTopLeft, liftedSize, faceToFace && piece.color == ChessColor.BLACK)
                }
            }
        }

        // Promotion picker modal (rotates 180° for Black in Face-to-Face tabletop mode)
        val promo = pendingPromo
        if (promo != null) {
            val rotatePromo = if (faceToFace && promo.color == ChessColor.BLACK) 180f else 0f
            AlertDialog(
                onDismissRequest = { pendingPromo = null },
                containerColor = ArchonColors.SurfaceElevated,
                modifier = Modifier.graphicsLayer { rotationZ = rotatePromo },
                title = { Text("Promote Pawn", color = ArchonColors.TextPrimary) },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (pt in listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)) {
                            val key = pieceKey(Piece(promo.color, pt))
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
                                    painters[key]?.let { p ->
                                        Icon(
                                            painter = p,
                                            contentDescription = pt.name,
                                            tint = Color.Unspecified,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { pendingPromo = null }) { Text("Cancel") }
                }
            )
        }
    }
}

private fun DrawScope.drawPiece(painter: Painter, topLeft: Offset, pxSize: Float, rotate180: Boolean) {
    if (rotate180) {
        val pivot = Offset(topLeft.x + pxSize / 2f, topLeft.y + pxSize / 2f)
        rotate(degrees = 180f, pivot = pivot) {
            translate(left = topLeft.x, top = topLeft.y) {
                with(painter) { draw(size = Size(pxSize, pxSize)) }
            }
        }
    } else {
        translate(left = topLeft.x, top = topLeft.y) {
            with(painter) { draw(size = Size(pxSize, pxSize)) }
        }
    }
}

private fun DrawScope.drawTaperedArrow(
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
    val path = Path().apply {
        moveTo(end.x, end.y)
        lineTo(
            end.x - cos(angle) * headLen - sin(angle) * headWidth,
            end.y - sin(angle) * headLen + cos(angle) * headWidth
        )
        lineTo(
            end.x - cos(angle) * headLen + sin(angle) * headWidth,
            end.y - sin(angle) * headLen - cos(angle) * headWidth
        )
        close()
    }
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
    return Offset(tl.x + sqSize / 2f, tl.y + sqSize / 2f)
}

private fun offsetToSquare(offset: Offset, sqSize: Float, flipped: Boolean): Int {
    val col = (offset.x / sqSize).toInt()
    val row = (offset.y / sqSize).toInt()
    if (col !in 0..7 || row !in 0..7) return Squares.NONE
    return displayToSquare(col, row, flipped)
}

private fun pieceKey(piece: Piece): String {
    val c = if (piece.color == ChessColor.WHITE) "w" else "b"
    val t = piece.type.symbol.lowercaseChar()
    return "$c$t"
}

@Composable
private fun rememberPiecePainters(): Map<String, Painter> {
    val wk = painterResource(R.drawable.piece_wk)
    val wq = painterResource(R.drawable.piece_wq)
    val wr = painterResource(R.drawable.piece_wr)
    val wb = painterResource(R.drawable.piece_wb)
    val wn = painterResource(R.drawable.piece_wn)
    val wp = painterResource(R.drawable.piece_wp)
    val bk = painterResource(R.drawable.piece_bk)
    val bq = painterResource(R.drawable.piece_bq)
    val br = painterResource(R.drawable.piece_br)
    val bb = painterResource(R.drawable.piece_bb)
    val bn = painterResource(R.drawable.piece_bn)
    val bp = painterResource(R.drawable.piece_bp)
    return remember(wk, wq, wr, wb, wn, wp, bk, bq, br, bb, bn, bp) {
        mapOf(
            "wk" to wk, "wq" to wq, "wr" to wr, "wb" to wb, "wn" to wn, "wp" to wp,
            "bk" to bk, "bq" to bq, "br" to br, "bb" to bb, "bn" to bn, "bp" to bp
        )
    }
}

@Composable
fun BoardLegendPill(text: String, color: Color = ArchonColors.Accent) {
    Column(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}
