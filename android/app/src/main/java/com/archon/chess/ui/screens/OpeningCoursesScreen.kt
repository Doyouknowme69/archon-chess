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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.R
import com.archon.chess.analysis.EcoCategory
import com.archon.chess.analysis.EcoEntry
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.engine.Piece
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.Squares
import com.archon.chess.openings.OpeningBrowseTab
import com.archon.chess.openings.OpeningCategory
import com.archon.chess.openings.OpeningCourse
import com.archon.chess.openings.OpeningCourseRepository
import com.archon.chess.openings.OpeningFilterOption
import com.archon.chess.openings.OpeningLine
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

private val STUDIO_CARD_BG = Color(0xFF161920)
private val STUDIO_CARD_BORDER = Color(0xFF252B36)
private val CAT_OPENING_COLOR = Color(0xFFE6B85C) // Burnished Gold
private val CAT_GAMBIT_COLOR = Color(0xFFE5935F)  // Warm Amber/Coral
private val CAT_TRAP_COLOR = Color(0xFF38C985)    // Soft Emerald
private val CAT_DEFENSE_COLOR = Color(0xFF7CA7E8) // Soft Blue
private val CAT_ATTACK_COLOR = Color(0xFFE26161)  // Warm Coral Red

private fun categoryColor(cat: OpeningCategory): Color = when (cat) {
    OpeningCategory.OPENING -> CAT_OPENING_COLOR
    OpeningCategory.GAMBIT -> CAT_GAMBIT_COLOR
    OpeningCategory.TRAP -> CAT_TRAP_COLOR
}

private fun ecoCategoryColor(cat: EcoCategory): Color = when (cat) {
    EcoCategory.OPENING -> CAT_OPENING_COLOR
    EcoCategory.GAMBIT -> CAT_GAMBIT_COLOR
    EcoCategory.TRAP -> CAT_TRAP_COLOR
    EcoCategory.DEFENSE -> CAT_DEFENSE_COLOR
    EcoCategory.ATTACK -> CAT_ATTACK_COLOR
}

@Composable
fun OpeningCoursesScreen(vm: ArchonViewModel) {
    val st by vm.openingState.collectAsState()
    val settings by vm.settings.collectAsState()
    val ecoTotalCount by vm.ecoEntryCount.collectAsState()
    val curatedTotalCount by vm.curatedCourseCount.collectAsState()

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
    val miniBoardDp = 84.dp
    val miniSqPx = remember(density) { (with(density) { miniBoardDp.toPx() } / 8f).roundToInt().coerceAtLeast(14) }
    val miniBitmaps = remember(context, miniSqPx) { rasterizeMiniPieces(context, miniSqPx) }

    val totalCourses = curatedTotalCount.coerceAtLeast(OpeningCourseRepository.courses.size)
    val masteredTotal = OpeningCourseRepository.masteredCourseCount(settings.masteredLineIds)
    val featured = remember(st.selectedSide, totalCourses) {
        if (OpeningCourseRepository.courses.isNotEmpty()) OpeningCourseRepository.featuredGambit(st.selectedSide) else null
    }
    val query = st.searchQuery.trim()
    val ecoHits = remember(query, ecoTotalCount) {
        if (st.browseTab == OpeningBrowseTab.CURATED && query.length >= 2) vm.searchEcoBook(query, 20) else emptyList()
    }
    val curatedHits = remember(query, totalCourses) {
        if (st.browseTab == OpeningBrowseTab.CURATED && query.length >= 2) {
            val q = query.lowercase()
            OpeningCourseRepository.courses.filter {
                it.title.lowercase().contains(q) || it.eco.lowercase().contains(q) || it.tagline.lowercase().contains(q)
            }
        } else emptyList()
    }
    val encyclopediaList = remember(
        st.browseTab, st.searchQuery, st.ecoSideFilter, st.ecoCategoryFilter, st.ecoVolumeFilter, ecoTotalCount
    ) {
        if (st.browseTab == OpeningBrowseTab.ENCYCLOPEDIA) {
            vm.filterEcoEncyclopedia(st.searchQuery, st.ecoSideFilter, st.ecoCategoryFilter, st.ecoVolumeFilter)
        } else emptyList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ArchonColors.Bg),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Editorial Summary Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Column {
                        Text("Openings", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "$totalCourses curated courses • ${"%,d".format(ecoTotalCount.coerceAtLeast(3865))} Encyclopedia lines",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "$masteredTotal / $totalCourses Mastered",
                        fontSize = 11.5.sp,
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

        // Top Browse Switcher: Curated (78) | Encyclopedia (3,865)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(STUDIO_CARD_BG)
                    .border(1.dp, STUDIO_CARD_BORDER, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OpeningBrowseTab.entries.forEach { tab ->
                    val sel = st.browseTab == tab
                    val label = when (tab) {
                        OpeningBrowseTab.CURATED -> "Curated ($totalCourses)"
                        OpeningBrowseTab.ENCYCLOPEDIA -> "Encyclopedia (${"%,d".format(ecoTotalCount.coerceAtLeast(3865))})"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) ArchonColors.Gold.copy(alpha = 0.16f) else Color.Transparent)
                            .border(1.dp, if (sel) ArchonColors.Gold.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { vm.setOpeningBrowseTab(tab) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (sel) ArchonColors.Gold else ArchonColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Universal Search Bar
        item {
            OutlinedTextField(
                value = st.searchQuery,
                onValueChange = vm::setOpeningSearchQuery,
                placeholder = {
                    Text(
                        if (st.browseTab == OpeningBrowseTab.CURATED) "Search Alien, Stafford, Cow, ECO…"
                        else "Search all 3,865 openings, gambits, traps…",
                        fontSize = 12.5.sp
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ArchonColors.TextMuted, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (st.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { vm.setOpeningSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, "Clear", tint = ArchonColors.TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
        }

        // ==================== ENCYCLOPEDIA TAB (3,865 PLAYABLE LINES) ====================
        if (st.browseTab == OpeningBrowseTab.ENCYCLOPEDIA) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // ECO Volumes A–E quick chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = st.ecoVolumeFilter == null,
                                onClick = { vm.setEcoVolumeFilter(null) },
                                label = { Text("All ECO", fontSize = 11.sp) }
                            )
                        }
                        items(listOf('A', 'B', 'C', 'D', 'E')) { vol ->
                            FilterChip(
                                selected = st.ecoVolumeFilter == vol,
                                onClick = { vm.setEcoVolumeFilter(vol) },
                                label = { Text("Vol $vol", fontSize = 11.sp) }
                            )
                        }
                    }
                    // Side & Category filter chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = st.ecoSideFilter == null && st.ecoCategoryFilter == null,
                                onClick = { vm.setEcoSideFilter(null); vm.setEcoCategoryFilter(null) },
                                label = { Text("All Types", fontSize = 11.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = st.ecoSideFilter == ChessColor.WHITE,
                                onClick = { vm.setEcoSideFilter(if (st.ecoSideFilter == ChessColor.WHITE) null else ChessColor.WHITE) },
                                label = { Text("White", fontSize = 11.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = st.ecoSideFilter == ChessColor.BLACK,
                                onClick = { vm.setEcoSideFilter(if (st.ecoSideFilter == ChessColor.BLACK) null else ChessColor.BLACK) },
                                label = { Text("Black", fontSize = 11.sp) }
                            )
                        }
                        items(EcoCategory.entries) { cat ->
                            FilterChip(
                                selected = st.ecoCategoryFilter == cat,
                                onClick = { vm.setEcoCategoryFilter(if (st.ecoCategoryFilter == cat) null else cat) },
                                label = { Text(cat.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text(
                        "${"%,d".format(encyclopediaList.size)} playable lines • Tap Learn or Practice on any opening",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (encyclopediaList.isEmpty()) {
                item {
                    Text("No Encyclopedia entries matched your filters.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 12.dp))
                }
            } else {
                items(
                    items = encyclopediaList,
                    key = { "${it.eco}_${it.name}_${it.movesUci.joinToString("")}" }
                ) { entry ->
                    EncyclopediaRowCard(
                        entry = entry,
                        onLearn = { vm.startEncyclopediaEntry(entry, OpeningMode.LEARN) },
                        onPractice = { vm.startEncyclopediaEntry(entry, OpeningMode.PRACTICE) },
                        onAnalyze = { vm.openEcoEntryInAnalysis(entry) }
                    )
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
            return@LazyColumn
        }

        // ==================== CURATED TAB (78 HAND-ANNOTATED COURSES) ====================
        if (query.length >= 2) {
            if (curatedHits.isEmpty() && ecoHits.isEmpty()) {
                item {
                    Text("No courses or Encyclopedia lines matched '$query'.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                }
            } else {
                if (curatedHits.isNotEmpty()) {
                    item { Text("Curated Courses (${curatedHits.size})", style = MaterialTheme.typography.titleSmall) }
                    items(curatedHits, key = { "srch_${it.id}" }) { c ->
                        OpeningStudioCard(
                            course = c,
                            masteredLineIds = settings.masteredLineIds,
                            boardTheme = settings.boardTheme,
                            miniBitmaps = miniBitmaps,
                            miniBoardDp = miniBoardDp,
                            onLearn = { ln -> vm.startOpeningLine(c, ln, OpeningMode.LEARN) },
                            onPractice = { ln -> vm.startOpeningLine(c, ln, OpeningMode.PRACTICE) }
                        )
                    }
                }
                if (ecoHits.isNotEmpty()) {
                    item { Text("World Encyclopedia (${ecoHits.size})", style = MaterialTheme.typography.titleSmall) }
                    items(ecoHits, key = { "ecohit_${it.eco}_${it.name}_${it.movesUci.joinToString("")}" }) { entry ->
                        EncyclopediaRowCard(
                            entry = entry,
                            onLearn = { vm.startEncyclopediaEntry(entry, OpeningMode.LEARN) },
                            onPractice = { vm.startEncyclopediaEntry(entry, OpeningMode.PRACTICE) },
                            onAnalyze = { vm.openEcoEntryInAnalysis(entry) }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
            return@LazyColumn
        }

        // White | Black Segmented Pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(STUDIO_CARD_BG)
                    .border(1.dp, STUDIO_CARD_BORDER, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SideSegmentButton("Openings for White", true, st.selectedSide == ChessColor.WHITE, { vm.setOpeningSide(ChessColor.WHITE) }, Modifier.weight(1f))
                SideSegmentButton("Openings for Black", false, st.selectedSide == ChessColor.BLACK, { vm.setOpeningSide(ChessColor.BLACK) }, Modifier.weight(1f))
            }
        }

        // Filter Chips: All | Openings | Gambits | Traps | Viral
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(OpeningFilterOption.entries) { opt ->
                    val count = OpeningCourseRepository.filterCourses(st.selectedSide, opt).size
                    FilterChip(
                        selected = st.selectedFilter == opt,
                        onClick = { vm.setOpeningFilter(opt) },
                        label = { Text("${opt.label} ($count)", fontSize = 11.5.sp) }
                    )
                }
            }
        }

        // Featured Gambit Hero Card (Alien for White, Stafford for Black)
        if (featured != null && (st.selectedFilter == OpeningFilterOption.ALL || st.selectedFilter == OpeningFilterOption.GAMBITS || st.selectedFilter == OpeningFilterOption.VIRAL)) {
            item {
                FeaturedGambitHeroCard(
                    course = featured,
                    boardTheme = settings.boardTheme,
                    miniBitmaps = miniBitmaps,
                    onLearn = { featured.lines.firstOrNull()?.let { ln -> vm.startOpeningLine(featured, ln, OpeningMode.LEARN) } },
                    onPractice = { featured.lines.firstOrNull()?.let { ln -> vm.startOpeningLine(featured, ln, OpeningMode.PRACTICE) } }
                )
            }
        }

        // Smooth filtered curated courses list
        item {
            AnimatedContent(
                targetState = st.selectedSide to st.selectedFilter,
                transitionSpec = {
                    (fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) +
                        slideInVertically(tween(180)) { it / 28 })
                        .togetherWith(fadeOut(tween(110)))
                },
                label = "openingStudioFilter"
            ) { (side, filter) ->
                val list = remember(side, filter, totalCourses) { OpeningCourseRepository.filterCourses(side, filter) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (c in list) {
                        OpeningStudioCard(
                            course = c,
                            masteredLineIds = settings.masteredLineIds,
                            boardTheme = settings.boardTheme,
                            miniBitmaps = miniBitmaps,
                            miniBoardDp = miniBoardDp,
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
private fun EncyclopediaRowCard(
    entry: EcoEntry,
    onLearn: () -> Unit,
    onPractice: () -> Unit,
    onAnalyze: () -> Unit
) {
    val catColor = ecoCategoryColor(entry.category)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(STUDIO_CARD_BG)
            .border(1.dp, STUDIO_CARD_BORDER, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(entry.eco, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ArchonColors.Gold)
                Text("• ${entry.category.label.uppercase()}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = catColor)
                Text("• ${if (entry.side == ChessColor.WHITE) "White" else "Black"}", fontSize = 10.sp, color = ArchonColors.TextMuted)
            }
            Text("${entry.movesUci.size} plies", fontSize = 10.5.sp, color = ArchonColors.TextMuted)
        }
        Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onLearn,
                contentPadding = PaddingValues(vertical = 4.dp),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Text("Learn", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.Gold)
            }
            Button(
                onClick = onPractice,
                contentPadding = PaddingValues(vertical = 4.dp),
                shape = RoundedCornerShape(9.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13)),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Text("Practice", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onAnalyze,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("Board", fontSize = 11.sp, color = ArchonColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun FeaturedGambitHeroCard(
    course: OpeningCourse,
    boardTheme: BoardTheme,
    miniBitmaps: Array<ImageBitmap?>,
    onLearn: () -> Unit,
    onPractice: () -> Unit
) {
    val (pos, lastUci) = remember(course.id) { OpeningCourseRepository.keyPreviewPosition(course) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(STUDIO_CARD_BG)
            .border(1.dp, CAT_GAMBIT_COLOR.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Whatshot, null, tint = CAT_GAMBIT_COLOR, modifier = Modifier.size(16.dp))
            Text(
                "FEATURED ${if (course.side == ChessColor.WHITE) "WHITE" else "BLACK"} GAMBIT • ${course.eco}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = CAT_GAMBIT_COLOR
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniBoardThumbnail(pos, lastUci, course.side == ChessColor.BLACK, boardTheme, miniBitmaps, 90.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(course.title, style = MaterialTheme.typography.titleMedium)
                Text(course.tagline, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(modifier = Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onLearn, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp), modifier = Modifier.height(34.dp)) {
                        Text("Learn", fontSize = 12.sp, color = ArchonColors.Gold)
                    }
                    Button(
                        onClick = onPractice,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                    ) {
                        Text("Practice", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
            .border(1.dp, if (selected) ArchonColors.Gold.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(10.dp))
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
private fun OpeningStudioCard(
    course: OpeningCourse,
    masteredLineIds: Set<String>,
    boardTheme: BoardTheme,
    miniBitmaps: Array<ImageBitmap?>,
    miniBoardDp: Dp,
    onLearn: (OpeningLine) -> Unit,
    onPractice: (OpeningLine) -> Unit
) {
    val catColor = categoryColor(course.category)
    val allMastered = course.lines.all { it.id in masteredLineIds }
    val (previewPos, previewLastUci) = remember(course.id) { OpeningCourseRepository.keyPreviewPosition(course) }
    val primaryLine = course.lines.firstOrNull() ?: return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(STUDIO_CARD_BG)
            .border(1.dp, if (allMastered) ArchonColors.Emerald.copy(alpha = 0.42f) else STUDIO_CARD_BORDER, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniBoardThumbnail(previewPos, previewLastUci, course.side == ChessColor.BLACK, boardTheme, miniBitmaps, miniBoardDp)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(course.category.label.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = catColor)
                        if (course.isViral) Text("• VIRAL", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CAT_GAMBIT_COLOR)
                        Text("• ${course.eco}", fontSize = 10.5.sp, color = ArchonColors.TextMuted)
                    }
                    if (allMastered) Icon(Icons.Rounded.CheckCircle, "Mastered", tint = ArchonColors.Emerald, modifier = Modifier.size(16.dp))
                    else Text("${course.lines.count { it.id in masteredLineIds }}/${course.lines.size} branches", fontSize = 10.sp, color = ArchonColors.TextMuted)
                }

                Text(course.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(course.tagline, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val maxPlies = course.lines.maxOfOrNull { it.steps.size } ?: 0
                Text("${course.difficulty} • up to $maxPlies plies", fontSize = 10.5.sp, color = ArchonColors.Gold)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onLearn(primaryLine) }, contentPadding = PaddingValues(vertical = 5.dp), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f).height(36.dp)) {
                Text("Learn", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.Gold)
            }
            Button(
                onClick = { onPractice(primaryLine) },
                contentPadding = PaddingValues(vertical = 5.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13)),
                modifier = Modifier.weight(1f).height(36.dp)
            ) {
                Text("Practice", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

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
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Learn", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = ArchonColors.Gold, modifier = Modifier.clickable { onLearn(ln) })
                            Text("Practice", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = ArchonColors.Emerald, modifier = Modifier.clickable { onPractice(ln) })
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
    bitmaps: Array<ImageBitmap?>,
    boardDp: Dp
) {
    val lastFrom = remember(lastMoveUci) { lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(0, 2)) } ?: Squares.NONE }
    val lastTo = remember(lastMoveUci) { lastMoveUci?.takeIf { it.length >= 4 }?.let { Squares.parse(it.substring(2, 4)) } ?: Squares.NONE }

    Canvas(
        modifier = Modifier
            .size(boardDp)
            .clip(RoundedCornerShape(9.dp))
            .border(1.dp, ArchonColors.SurfaceBorderStrong, RoundedCornerShape(9.dp))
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
                drawImage(image = bmp, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()), dstSize = IntSize(sqInt, sqInt), filterQuality = FilterQuality.Low)
            }
        }
    }
}

private fun rasterizeMiniPieces(context: Context, px: Int): Array<ImageBitmap?> {
    val out = arrayOfNulls<ImageBitmap>(12)
    val safePx = px.coerceIn(14, 64)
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
    val nextExpected = if (!st.sparringStarted && st.position.sideToMove == course.side) line.steps.getOrNull(st.stepIndex) else null
    val hintFrom = if (st.showHint && nextExpected != null) Squares.parse(nextExpected.uci.substring(0, 2)) else Squares.NONE
    val hintTo = if (st.showHint && nextExpected != null) Squares.parse(nextExpected.uci.substring(2, 4)) else Squares.NONE
    val interactive = !st.engineThinking && st.position.sideToMove == course.side && (!st.lineCompleted || st.sparringStarted)

    Column(
        modifier = Modifier.fillMaxSize().background(ArchonColors.Bg).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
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
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(STUDIO_CARD_BG).border(1.dp, STUDIO_CARD_BORDER, RoundedCornerShape(12.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OpeningMode.entries.forEach { m ->
                val sel = st.mode == m
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (sel) ArchonColors.Gold.copy(alpha = 0.16f) else Color.Transparent).clickable { vm.setOpeningMode(m) }.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(m.label, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) ArchonColors.Gold else ArchonColors.TextSecondary)
                }
            }
        }

        // Opponent Responses (Branches) Strip + Quiz All Branches toggle
        if (course.lines.size > 1) {
            val masteredCount = course.lines.count { it.id in mastered }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Opponent Responses ($masteredCount/${course.lines.size} Mastered)", style = MaterialTheme.typography.labelSmall, color = ArchonColors.TextSecondary)
                    FilterChip(
                        selected = st.quizAllBranches,
                        onClick = vm::toggleQuizAllBranches,
                        label = { Text("Quiz All Branches", fontSize = 10.5.sp) }
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(course.lines.size) { idx ->
                        val br = course.lines[idx]
                        val isCurrent = br.id == line.id
                        val isDone = br.id in mastered
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isCurrent) ArchonColors.Gold.copy(alpha = 0.16f) else STUDIO_CARD_BG)
                                .border(
                                    1.dp,
                                    when {
                                        isCurrent -> ArchonColors.Gold.copy(alpha = 0.65f)
                                        isDone -> ArchonColors.Emerald.copy(alpha = 0.45f)
                                        else -> STUDIO_CARD_BORDER
                                    },
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { vm.startOpeningLine(course, br, st.mode, keepQuizFlag = st.quizAllBranches) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isDone) Icon(Icons.Rounded.CheckCircle, null, tint = ArchonColors.Emerald, modifier = Modifier.size(13.dp))
                            Text(
                                "${idx + 1}/${course.lines.size}: ${br.title}",
                                fontSize = 11.sp,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) ArchonColors.Gold else ArchonColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        ChessBoardCanvas(
            position = st.position, boardTheme = boardTheme, flipped = course.side == ChessColor.BLACK,
            showCoordinates = showCoords, interactive = interactive, hapticsEnabled = haptics,
            lastMoveUci = st.movesUci.lastOrNull(), hintFromSq = hintFrom, hintToSq = hintTo,
            onMoveAttempt = vm::onOpeningUserMove, modifier = Modifier.fillMaxWidth()
        )

        // Line Complete — What's Next? Card
        if (st.lineCompleted) {
            val curIdx = course.lines.indexOfFirst { it.id == line.id }
            val nextBranch = if (course.lines.size > 1) course.lines[(curIdx + 1) % course.lines.size] else null
            GlassCard(accentBorder = ArchonColors.Emerald.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Branch Mastered — What's Next?", style = MaterialTheme.typography.titleSmall, color = ArchonColors.Emerald)
                    if (line.plan.isNotBlank()) {
                        Text("Plan: ${line.plan}", style = MaterialTheme.typography.bodySmall, color = ArchonColors.TextPrimary)
                    }
                    if (nextBranch != null) {
                        Button(
                            onClick = vm::nextOpeningBranch,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Gold, contentColor = Color(0xFF241B08))
                        ) {
                            Text("Next Branch: ${nextBranch.title}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = vm::continueOpeningInFullMatch,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                        ) {
                            Text("Play Middlegame", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(onClick = { vm.startOpeningLine(course, line, st.mode, keepQuizFlag = st.quizAllBranches) }, modifier = Modifier.weight(1f)) {
                            Text("Retry Branch", fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }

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
                    OutlinedButton(onClick = { vm.startOpeningLine(course, line, st.mode, keepQuizFlag = st.quizAllBranches) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry Line", fontSize = 12.sp)
                    }
                }
                if (!st.lineCompleted && st.movesUci.size >= 4) {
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

        // Smart Automatic ECO Next-Move Continuations ("What if opponent plays...?")
        if (st.ecoNextBranches.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Explore Deeper ECO Branches", style = MaterialTheme.typography.titleSmall, color = ArchonColors.Gold)
                    for (opt in st.ecoNextBranches.take(5)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ArchonColors.SurfaceElevated)
                                .clickable { vm.startEcoBranchContinuation(opt) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("What if ${opt.san}? (${opt.eco})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextPrimary)
                            Text(opt.label, fontSize = 11.sp, color = ArchonColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
                        }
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
                    Slider(value = st.practiceElo.toFloat(), onValueChange = { vm.setPracticeElo(it.toInt()) }, valueRange = 600f..2800f)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
