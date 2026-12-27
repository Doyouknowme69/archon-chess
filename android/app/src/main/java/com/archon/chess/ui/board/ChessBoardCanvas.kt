package com.archon.chess.ui.board

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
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

@Composable
fun ChessBoardCanvas(
    position: ChessPosition,
    boardTheme: BoardTheme,
    flipped: Boolean = false,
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
    val legalMoves = remember(position) {
        if (interactive) position.generateLegalMoves() else emptyList()
    }
    val lastFrom = lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(0, 2)) } ?: Squares.NONE
    val lastTo = lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(2, 4)) } ?: Squares.NONE
    val checkedKingSq = if (position.inCheck()) position.kingSquare(position.sideToMove) else Squares.NONE

    var selectedSq by remember(position) { mutableStateOf(Squares.NONE) }
    var draggingSq by remember { mutableStateOf(Squares.NONE) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var arrowStartSq by remember { mutableStateOf(Squares.NONE) }
    var arrowDragPos by remember { mutableStateOf(Offset.Zero) }
    var pendingPromo by remember { mutableStateOf<PendingPromotion?>(null) }

    val legalTargetsForSelected = remember(selectedSq, legalMoves) {
        if (selectedSq == Squares.NONE) emptyList() else legalMoves.filter { it.from == selectedSq }
    }
    val legalTargetsForDrag = remember(draggingSq, legalMoves) {
        if (draggingSq == Squares.NONE) emptyList() else legalMoves.filter { it.from == draggingSq }
    }
    val activeTargets = if (draggingSq != Squares.NONE) legalTargetsForDrag else legalTargetsForSelected

    fun tryMove(from: Int, to: Int) {
        val candidates = legalMoves.filter { it.from == from && it.to == to }
        if (candidates.isEmpty()) return
        if (candidates.size > 1 && candidates.any { it.promotion != null }) {
            pendingPromo = PendingPromotion(from, to, position.sideToMove)
            return
        }
        selectedSq = Squares.NONE
        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onMoveAttempt(candidates.first())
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

    Box(modifier = modifier.aspectRatio(1f)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(position, flipped, interactive, arrowDrawMode, legalMoves) {
                    detectTapGestures { offset ->
                        val sqSize = size.width / 8f
                        val sq = offsetToSquare(offset, sqSize, flipped)
                        if (sq == Squares.NONE) return@detectTapGestures
                        if (arrowDrawMode || !interactive) return@detectTapGestures

                        if (selectedSq != Squares.NONE && legalTargetsForSelected.any { it.to == sq }) {
                            tryMove(selectedSq, sq)
                        } else {
                            val p = position.pieceAt(sq)
                            selectedSq = if (p != null && p.color == position.sideToMove && sq != selectedSq) {
                                sq
                            } else {
                                Squares.NONE
                            }
                        }
                    }
                }
                .pointerInput(position, flipped, interactive, arrowDrawMode, legalMoves) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val sqSize = size.width / 8f
                            val sq = offsetToSquare(start, sqSize, flipped)
                            if (sq == Squares.NONE) return@detectDragGestures
                            if (arrowDrawMode) {
                                arrowStartSq = sq
                                arrowDragPos = start
                                return@detectDragGestures
                            }
                            if (!interactive) return@detectDragGestures
                            val p = position.pieceAt(sq)
                            if (p != null && p.color == position.sideToMove) {
                                draggingSq = sq
                                selectedSq = sq
                                dragPos = start
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            if (arrowDrawMode && arrowStartSq != Squares.NONE) {
                                arrowDragPos = change.position
                            } else if (draggingSq != Squares.NONE) {
                                dragPos = change.position
                            }
                        },
                        onDragEnd = {
                            val sqSize = size.width / 8f
                            if (arrowDrawMode && arrowStartSq != Squares.NONE) {
                                val endSq = offsetToSquare(arrowDragPos, sqSize, flipped)
                                if (endSq != Squares.NONE && endSq != arrowStartSq) {
                                    onToggleUserArrow(arrowStartSq, endSq)
                                }
                                arrowStartSq = Squares.NONE
                                return@detectDragGestures
                            }
                            if (draggingSq != Squares.NONE) {
                                // Drop uses raised position matching where the lifted piece visually hovers.
                                val visualPos = Offset(dragPos.x, (dragPos.y - thumbLiftPx).coerceIn(0f, size.height - 1f))
                                val dropSq = offsetToSquare(visualPos, sqSize, flipped)
                                val fallbackSq = offsetToSquare(dragPos, sqSize, flipped)
                                val chosenTo = when {
                                    legalTargetsForDrag.any { it.to == dropSq } -> dropSq
                                    legalTargetsForDrag.any { it.to == fallbackSq } -> fallbackSq
                                    else -> Squares.NONE
                                }
                                if (chosenTo != Squares.NONE) {
                                    tryMove(draggingSq, chosenTo)
                                }
                                draggingSq = Squares.NONE
                            }
                        },
                        onDragCancel = {
                            draggingSq = Squares.NONE
                            arrowStartSq = Squares.NONE
                        }
                    )
                }
        ) {
            val sqSize = size.width / 8f

            // 1. Draw squares + last-move + selection + check glow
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
                                colors = listOf(Color(0xEEEF4444), Color(0x88DC2626), Color.Transparent),
                                center = Offset(x + sqSize / 2f, y + sqSize / 2f),
                                radius = sqSize * 0.62f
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
                        android.graphics.Color.argb(185, 30, 38, 52)
                    } else {
                        android.graphics.Color.argb(185, 240, 244, 248)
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
                        android.graphics.Color.argb(185, 30, 38, 52)
                    } else {
                        android.graphics.Color.argb(185, 240, 244, 248)
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        rankChar,
                        sqSize * 0.07f,
                        i * sqSize + sqSize * 0.23f,
                        coordPaint
                    )
                }
            }

            // 3. Legal move dots / capture rings
            for (m in activeTargets) {
                val center = squareCenter(m.to, sqSize, flipped)
                if (m.isCapture || position.pieceAt(m.to) != null) {
                    drawCircle(
                        color = Color(0x660F172A),
                        radius = sqSize * 0.43f,
                        center = center,
                        style = Stroke(width = sqSize * 0.10f)
                    )
                } else {
                    drawCircle(
                        color = Color(0x550F172A),
                        radius = sqSize * 0.16f,
                        center = center
                    )
                }
            }

            // 4. Static pieces (skip dragged piece drawn lifted above)
            for (sq in 0..63) {
                if (sq == draggingSq) continue
                val piece = position.pieceAt(sq) ?: continue
                val painter = painters[pieceKey(piece)] ?: continue
                val topLeft = squareTopLeft(sq, sqSize, flipped)
                drawPiece(painter, topLeft, sqSize)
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

            // 6. Floating classification badge pinned top-right of destination square
            if (badge != null && badge.square in 0..63 && badge.moveClass != MoveClass.EXCELLENT && badge.moveClass != MoveClass.GOOD) {
                val topLeft = squareTopLeft(badge.square, sqSize, flipped)
                val r = sqSize * 0.23f
                val cx = (topLeft.x + sqSize - r * 0.72f).coerceAtMost(size.width - r * 1.05f)
                val cy = (topLeft.y + r * 0.72f).coerceAtLeast(r * 1.05f)
                drawCircle(color = Color(0xFF0B0F17), radius = r * 1.14f, center = Offset(cx, cy))
                drawCircle(color = Color(badge.moveClass.colorHex), radius = r, center = Offset(cx, cy))
                val text = badge.moveClass.glyph
                badgePaint.textSize = if (text.length >= 2) r * 1.02f else r * 1.22f
                val yOffset = -(badgePaint.descent() + badgePaint.ascent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(text, cx, cy + yOffset, badgePaint)
            }

            // 7. Dragged piece with raised finger offset so thumb never hides it
            if (draggingSq != Squares.NONE) {
                val piece = position.pieceAt(draggingSq)
                val painter = piece?.let { painters[pieceKey(it)] }
                if (painter != null) {
                    val liftedSize = sqSize * 1.22f
                    val drawTopLeft = Offset(
                        dragPos.x - liftedSize / 2f,
                        dragPos.y - thumbLiftPx - liftedSize / 2f
                    )
                    drawPiece(painter, drawTopLeft, liftedSize)
                }
            }
        }

        // Promotion picker modal
        val promo = pendingPromo
        if (promo != null) {
            AlertDialog(
                onDismissRequest = { pendingPromo = null },
                containerColor = ArchonColors.SurfaceElevated,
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
                                    .clickable {
                                        val chosen = legalMoves.firstOrNull {
                                            it.from == promo.from && it.to == promo.to && it.promotion == pt
                                        }
                                        pendingPromo = null
                                        selectedSq = Squares.NONE
                                        if (chosen != null) onMoveAttempt(chosen)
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

private fun DrawScope.drawPiece(painter: Painter, topLeft: Offset, pxSize: Float) {
    translate(left = topLeft.x, top = topLeft.y) {
        with(painter) {
            draw(size = Size(pxSize, pxSize))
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
