package com.archon.chess.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.R
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.engine.Piece
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.Squares
import com.archon.chess.openings.OpeningCategory
import com.archon.chess.openings.OpeningCourse
import com.archon.chess.openings.OpeningCourseRepository
import com.archon.chess.openings.OpeningMode
import com.archon.chess.openings.OpeningTrainerState
import com.archon.chess.openings.PracticeRatingPreset
import com.archon.chess.openings.PracticeStyle
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.ChessBoardCanvas
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.theme.ArchonColors
import com.archon.chess.ui.theme.BoardTheme
import kotlin.math.roundToInt

private val CAT_OPENING_COLOR = Color(0xFFE6B85C) // Burnished Gold
private val CAT_GAMBIT_COLOR = Color(0xFFE5935F)  // Warm Amber/Coral
private val CAT_TRAP_COLOR = Color(0xFF38C985)    // Soft Emerald

private fun categoryColor(cat: OpeningCategory): Color = when (cat) {
    OpeningCategory.OPENING -> CAT_OPENING_COLOR
    OpeningCategory.GAMBIT -> CAT_GAMBIT_COLOR
    OpeningCategory.TRAP -> CAT_TRAP_COLOR
}

@Composable
fun OpeningCoursesScreen(vm: ArchonViewModel) {
    val st by vm.openingState.collectAsState()
    val settings by vm.settings.collectAsState()

    val course = st.activeCourse
    val line = st.activeLine
    if (course != null && line != null) {
        OpeningTrainerView(
            st = st,
            course = course,
            mastered = settings.masteredLineIds,
            boardTheme = settings.boardTheme,
            showCoords = settings.showCoordinates,
            haptics = settings.hapticsEnabled,
            vm = vm
        )
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val miniBoardDp = 76.dp
    val miniSqPx = remember(density) { (with(density) { miniBoardDp.toPx() } / 8f).roundToInt().coerceAtLeast(12) }
    // Shared pre-rasterized piece bitmaps for silky 60 FPS scrolling across all 24 mini-boards
    val miniBitmaps = remember(context, miniSqPx) { rasterizeMiniPieces(context, miniSqPx) }

    val sideCourses = remember(st.selectedSide) {
        OpeningCourseRepository.courses.filter { it.side == st.selectedSide }
    }
    val openingCount = sideCourses.count { it.category == OpeningCategory.OPENING }
    val gambitCount = sideCourses.count { it.category == OpeningCategory.GAMBIT }
    val trapCount = sideCourses.count { it.category == OpeningCategory.TRAP }
    val masteredTotal = OpeningCourseRepository.masteredCourseCount(settings.masteredLineIds)
    val totalCourses = OpeningCourseRepository.courses.size

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ArchonColors.Bg),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Editorial Summary Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text("Openings", style = MaterialTheme.typography.headlineSmall)
                        Text("Repertoire, gambits & famous traps", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "$masteredTotal / $totalCourses Mastered",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ArchonColors.Gold
                    )
                }
                LinearProgressIndicator(
                    progress = { masteredTotal.toFloat() / totalCourses.coerceAtLeast(1) },
                    color = ArchonColors.Gold,
                    trackColor = ArchonColors.SurfaceElevated,
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                )
            }
        }

        // Segmented Pill: Openings for White | Openings for Black
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ArchonColors.Surface)
                    .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SideSegmentButton(
                    label = "Openings for White",
                    isWhite = true,
                    selected = st.selectedSide == ChessColor.WHITE,
                    onClick = { vm.setOpeningSide(ChessColor.WHITE) },
                    modifier = Modifier.weight(1f)
                )
                SideSegmentButton(
                    label = "Openings for Black",
                    isWhite = false,
                    selected = st.selectedSide == ChessColor.BLACK,
                    onClick = { vm.setOpeningSide(ChessColor.BLACK) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Category Filter Chips with live counts
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = st.selectedCategory == null,
                        onClick = { vm.setOpeningCategory(null) },
                        label = { Text("All (${sideCourses.size})", fontSize = 12.sp) }
                    )
                }
                item {
                    FilterChip(
                        selected = st.selectedCategory == OpeningCategory.OPENING,
                        onClick = { vm.setOpeningCategory(OpeningCategory.OPENING) },
                        label = { Text("Openings ($openingCount)", fontSize = 12.sp) }
                    )
                }
                item {
                    FilterChip(
                        selected = st.selectedCategory == OpeningCategory.GAMBIT,
                        onClick = { vm.setOpeningCategory(OpeningCategory.GAMBIT) },
                        label = { Text("Gambits ($gambitCount)", fontSize = 12.sp) }
                    )
                }
                item {
                    FilterChip(
                        selected = st.selectedCategory == OpeningCategory.TRAP,
                        onClick = { vm.setOpeningCategory(OpeningCategory.TRAP) },
                        label = { Text("Traps ($trapCount)", fontSize = 12.sp) }
                    )
                }
            }
        }

        // Smooth animated course list on side / category switch
        item {
            AnimatedContent(
                targetState = st.selectedSide to st.selectedCategory,
                transitionSpec = {
                    (fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) +
                        slideInVertically(tween(180)) { it / 28 })
                        .togetherWith(fadeOut(tween(110)))
                },
                label = "openingFilterList"
            ) { (side, cat) ->
                val list = remember(side, cat) { OpeningCourseRepository.filterCourses(side, cat) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (c in list) {
                        OpeningCourseCard(
                            course = c,
                            masteredLineIds = settings.masteredLineIds,
                            boardTheme = settings.boardTheme,
                            miniBitmaps = miniBitmaps,
                            onLearn = { ln -> vm.startOpeningLine(c, ln, OpeningMode.LEARN) },
                            onPractice = { ln -> vm.startOpeningLine(c, ln, OpeningMode.PRACTICE) }
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun SideSegmentButton(
    label: String,
    isWhite: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ArchonColors.SurfaceElevated else Color.Transparent)
            .border(
                1.dp,
                if (selected) ArchonColors.Gold.copy(alpha = 0.45f) else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (isWhite) Color(0xFFF4F5F7) else Color(0xFF14171D))
                .border(1.dp, if (isWhite) Color(0xFFD1D5DB) else Color(0xFF4B5563), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(if (isWhite) R.drawable.piece_wk else R.drawable.piece_bk),
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) ArchonColors.TextPrimary else ArchonColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OpeningCourseCard(
    course: OpeningCourse,
    masteredLineIds: Set<String>,
    boardTheme: BoardTheme,
    miniBitmaps: Array<ImageBitmap?>,
    onLearn: (com.archon.chess.openings.OpeningLine) -> Unit,
    onPractice: (com.archon.chess.openings.OpeningLine) -> Unit
) {
    val catColor = categoryColor(course.category)
    val linesDone = course.lines.count { it.id in masteredLineIds }
    val allMastered = linesDone == course.lines.size
    val (previewPos, previewLastUci) = remember(course.id) { OpeningCourseRepository.keyPreviewPosition(course) }
    val primaryLine = course.lines.first()

    GlassCard(
        accentBorder = if (allMastered) ArchonColors.Emerald.copy(alpha = 0.42f) else ArchonColors.SurfaceBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Static 60 FPS Mini-Chessboard Preview (flipped automatically for Black)
                MiniBoardThumbnail(
                    position = previewPos,
                    lastMoveUci = previewLastUci,
                    flipped = course.side == ChessColor.BLACK,
                    boardTheme = boardTheme,
                    bitmaps = miniBitmaps
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                course.category.label.uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = catColor
                            )
                            Text("• ${course.eco}", fontSize = 10.5.sp, color = ArchonColors.TextMuted)
                        }
                        if (allMastered) {
                            Icon(Icons.Rounded.CheckCircle, "Mastered", tint = ArchonColors.Emerald, modifier = Modifier.size(16.dp))
                        } else {
                            Text(course.difficulty, fontSize = 10.5.sp, color = ArchonColors.TextMuted)
                        }
                    }

                    Text(
                        course.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        course.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Primary action buttons (Learn / Practice)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onLearn(primaryLine) },
                    contentPadding = PaddingValues(vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Text("Learn", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.Gold)
                }
                Button(
                    onClick = { onPractice(primaryLine) },
                    contentPadding = PaddingValues(vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13)),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Text("Practice", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Additional variations when a course has 2+ lines
            if (course.lines.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (ln in course.lines.drop(1)) {
                        val done = ln.id in masteredLineIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(ArchonColors.SurfaceElevated)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (done) Icon(Icons.Rounded.CheckCircle, null, tint = ArchonColors.Emerald, modifier = Modifier.size(13.dp))
                                Text(ln.title, fontSize = 12.sp, color = ArchonColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Learn",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ArchonColors.Gold,
                                    modifier = Modifier.clickable { onLearn(ln) }
                                )
                                Text(
                                    "Practice",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ArchonColors.Emerald,
                                    modifier = Modifier.clickable { onPractice(ln) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBoardThumbnail(
    position: ChessPosition,
    lastMoveUci: String?,
    flipped: Boolean,
    boardTheme: BoardTheme,
    bitmaps: Array<ImageBitmap?>
) {
    val lastFrom = remember(lastMoveUci) { lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(0, 2)) } ?: Squares.NONE }
    val lastTo = remember(lastMoveUci) { lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(2, 4)) } ?: Squares.NONE }

    Canvas(
        modifier = Modifier
            .size(76.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, ArchonColors.SurfaceBorderStrong, RoundedCornerShape(8.dp))
    ) {
        val sqSize = size.width / 8f
        val sqInt = sqSize.roundToInt().coerceAtLeast(1)
        val drawSq = Size(sqSize + 0.5f, sqSize + 0.5f)
        for (row in 0..7) {
            for (col in 0..7) {
                val file = if (flipped) 7 - col else col
                val rank = if (flipped) row else 7 - row
                val sq = Squares.of(file, rank)
                val isLight = Squares.isLight(sq)
                val isLast = (sq == lastFrom || sq == lastTo)
                val bg = when {
                    isLast && isLight -> boardTheme.lastMoveLight
                    isLast && !isLight -> boardTheme.lastMoveDark
                    isLight -> boardTheme.lightSquare
                    else -> boardTheme.darkSquare
                }
                val x = col * sqSize
                val y = row * sqSize
                drawRect(color = bg, topLeft = Offset(x, y), size = drawSq)
                val p = position.pieceAt(sq) ?: continue
                val bmp = bitmaps[(if (p.color == ChessColor.WHITE) 0 else 6) + p.type.code] ?: continue
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                    dstSize = IntSize(sqInt, sqInt),
                    filterQuality = FilterQuality.Low
                )
            }
        }
    }
}

private fun rasterizeMiniPieces(context: Context, px: Int): Array<ImageBitmap?> {
    val out = arrayOfNulls<ImageBitmap>(12)
    val safePx = px.coerceIn(12, 64)
    val map = mapOf(
        Piece(ChessColor.WHITE, PieceType.PAWN) to R.drawable.piece_wp,
        Piece(ChessColor.WHITE, PieceType.KNIGHT) to R.drawable.piece_wn,
        Piece(ChessColor.WHITE, PieceType.BISHOP) to R.drawable.piece_wb,
        Piece(ChessColor.WHITE, PieceType.ROOK) to R.drawable.piece_wr,
        Piece(ChessColor.WHITE, PieceType.QUEEN) to R.drawable.piece_wq,
        Piece(ChessColor.WHITE, PieceType.KING) to R.drawable.piece_wk,
        Piece(ChessColor.BLACK, PieceType.PAWN) to R.drawable.piece_bp,
        Piece(ChessColor.BLACK, PieceType.KNIGHT) to R.drawable.piece_bn,
        Piece(ChessColor.BLACK, PieceType.BISHOP) to R.drawable.piece_bb,
        Piece(ChessColor.BLACK, PieceType.ROOK) to R.drawable.piece_br,
        Piece(ChessColor.BLACK, PieceType.QUEEN) to R.drawable.piece_bq,
        Piece(ChessColor.BLACK, PieceType.KING) to R.drawable.piece_bk
    )
    for ((piece, resId) in map) {
        val drawable = context.getDrawable(resId) ?: continue
        val bmp = Bitmap.createBitmap(safePx, safePx, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        drawable.setBounds(0, 0, safePx, safePx)
        drawable.draw(c)
        out[(if (piece.color == ChessColor.WHITE) 0 else 6) + piece.type.code] = bmp.asImageBitmap()
    }
    return out
}

@Composable
private fun OpeningTrainerView(
    st: OpeningTrainerState,
    course: OpeningCourse,
    mastered: Set<String>,
    boardTheme: BoardTheme,
    showCoords: Boolean,
    haptics: Boolean,
    vm: ArchonViewModel
) {
    val line = st.activeLine ?: return
    val nextExpected = if (!st.sparringStarted && st.position.sideToMove == course.side) {
        line.steps.getOrNull(st.stepIndex)
    } else null
    val hintFrom = if (st.showHint && nextExpected != null) Squares.parse(nextExpected.uci.substring(0, 2)) else Squares.NONE
    val hintTo = if (st.showHint && nextExpected != null) Squares.parse(nextExpected.uci.substring(2, 4)) else Squares.NONE
    val interactive = !st.engineThinking && st.position.sideToMove == course.side && (!st.lineCompleted || st.sparringStarted)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = vm::closeActiveOpening) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ArchonColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("${course.title} — ${line.title}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${course.category.label} • ${if (course.side == ChessColor.WHITE) "Play White" else "Play Black"} • Step ${st.stepIndex.coerceAtMost(line.steps.size)}/${line.steps.size}${if (line.id in mastered) " • Mastered" else ""}",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ArchonColors.Surface)
                .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OpeningMode.entries.forEach { m ->
                val sel = st.mode == m
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (sel) ArchonColors.Gold.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { vm.setOpeningMode(m) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(m.label, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) ArchonColors.Gold else ArchonColors.TextSecondary)
                }
            }
        }

        ChessBoardCanvas(
            position = st.position,
            boardTheme = boardTheme,
            flipped = course.side == ChessColor.BLACK,
            showCoordinates = showCoords,
            interactive = interactive,
            hapticsEnabled = haptics,
            lastMoveUci = st.movesUci.lastOrNull(),
            hintFromSq = hintFrom,
            hintToSq = hintTo,
            onMoveAttempt = vm::onOpeningUserMove,
            modifier = Modifier.fillMaxWidth()
        )

        GlassCard(accentBorder = if (st.lineCompleted) ArchonColors.Emerald.copy(alpha = 0.5f) else ArchonColors.Gold.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (st.mode == OpeningMode.PRACTICE) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Accuracy ${st.accuracyPct}%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.Emerald)
                        Text("Streak ${st.streak}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.Gold)
                        Text("Elo ${st.practiceElo}", fontSize = 12.sp, color = ArchonColors.TextSecondary)
                    }
                }
                Text(st.feedback, style = MaterialTheme.typography.bodyMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::toggleOpeningHint, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Lightbulb, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (st.showHint) "Hide Hint" else "Hint", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { vm.startOpeningLine(course, line, st.mode) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry Line", fontSize = 12.sp)
                    }
                }
                if (st.lineCompleted || st.movesUci.size >= 4) {
                    Button(
                        onClick = vm::continueOpeningInFullMatch,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Continue Playing From Here (Elo ${st.practiceElo})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }

        if (st.mode == OpeningMode.PRACTICE) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Bot Rating / Style", style = MaterialTheme.typography.titleSmall)
                        Text("Custom Elo ${st.practiceElo}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.Gold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PracticeStyle.entries.forEach { ps ->
                            FilterChip(selected = st.practiceStyle == ps, onClick = { vm.setPracticeStyle(ps) }, label = { Text(ps.label, fontSize = 12.sp) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PracticeRatingPreset.entries) { preset ->
                            FilterChip(selected = st.practiceElo == preset.elo, onClick = { vm.setPracticeElo(preset.elo) }, label = { Text(preset.label, fontSize = 11.sp) })
                        }
                    }
                    Slider(
                        value = st.practiceElo.toFloat(),
                        onValueChange = { vm.setPracticeElo(it.toInt()) },
                        valueRange = 600f..2800f
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
