package com.archon.chess.ui.board

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.analysis.EvalPoint
import com.archon.chess.engine.EvalScore
import com.archon.chess.ui.theme.ArchonColors
import kotlin.math.roundToInt

/**
 * Smooth animated vertical evaluation bar (White fill from bottom, Black fill from top).
 */
@Composable
fun EvalBar(
    whiteEp: Double,
    labelScore: EvalScore,
    flipped: Boolean = false,
    modifier: Modifier = Modifier
) {
    val targetFraction = whiteEp.toFloat().coerceIn(0.03f, 0.97f)
    val animatedWhite by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "evalBar"
    )
    val text = labelScore.displayText(whitePerspective = true)
    val whiteWinning = animatedWhite >= 0.5f

    Box(
        modifier = modifier
            .width(28.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1F2633))
            .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(8.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val whiteHeight = size.height * animatedWhite
            val topY = if (flipped) 0f else (size.height - whiteHeight)
            drawRect(
                color = Color(0xFFF1F5F9),
                topLeft = Offset(0f, topY),
                size = androidx.compose.ui.geometry.Size(size.width, whiteHeight)
            )
            // Midline indicator
            drawLine(
                color = Color(0x8838BDF8),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2f
            )
        }
        Text(
            text = text.replace("+", ""),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (whiteWinning) Color(0xFF0F172A) else Color(0xFFF1F5F9),
            maxLines = 1,
            modifier = Modifier
                .align(
                    when {
                        flipped && whiteWinning -> Alignment.TopCenter
                        flipped && !whiteWinning -> Alignment.BottomCenter
                        !flipped && whiteWinning -> Alignment.BottomCenter
                        else -> Alignment.TopCenter
                    }
                )
                .padding(vertical = 4.dp)
        )
    }
}

/**
 * Interactive evaluation advantage graph — tap or drag anywhere to jump straight to that ply.
 */
@Composable
fun InteractiveEvalGraph(
    points: List<EvalPoint>,
    currentPly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ArchonColors.Surface)
            .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(12.dp))
            .pointerInput(points) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val idx = (frac * points.lastIndex).roundToInt().coerceIn(0, points.lastIndex)
                    onSelectPly(points[idx].ply)
                }
            }
            .pointerInput(points) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val idx = (frac * points.lastIndex).roundToInt().coerceIn(0, points.lastIndex)
                    onSelectPly(points[idx].ply)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp)) {
            val w = size.width
            val h = size.height
            val midY = h / 2f
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            // Center line
            drawLine(
                color = ArchonColors.SurfaceBorder,
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 2f
            )

            val linePath = Path()
            val fillPath = Path()
            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val y = h * (1f - pt.whiteEp.toFloat().coerceIn(0.02f, 0.98f))
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, midY)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, midY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x55F1F5F9), Color(0x18F1F5F9), Color(0x28000000))
                )
            )
            drawPath(
                path = linePath,
                color = ArchonColors.Accent,
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )

            // Active ply scrubber marker
            val activeIdx = points.indexOfFirst { it.ply == currentPly }.coerceAtLeast(0)
            val markerX = activeIdx * stepX
            val markerY = h * (1f - points[activeIdx].whiteEp.toFloat().coerceIn(0.02f, 0.98f))
            drawLine(
                color = ArchonColors.AccentAmber.copy(alpha = 0.7f),
                start = Offset(markerX, 0f),
                end = Offset(markerX, h),
                strokeWidth = 2f
            )
            drawCircle(color = ArchonColors.AccentAmber, radius = 6f, center = Offset(markerX, markerY))
        }
    }
}
