package com.archon.chess.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.openings.OpeningCourseRepository
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.BOT_PRESETS
import com.archon.chess.ui.PlayMode
import com.archon.chess.ui.board.ArchonEmblem
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.board.botAvatarRes
import com.archon.chess.ui.theme.ArchonColors
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(vm: ArchonViewModel) {
    val engineReady by vm.engineReady.collectAsState()
    val savedGames by vm.savedGames.collectAsState()
    val settings by vm.settings.collectAsState()
    val playState by vm.playState.collectAsState()
    val autoLearnProg by vm.autoLearnProgress.collectAsState()
    val mistakes by vm.userMistakes.collectAsState()
    val puzzleState by vm.puzzleState.collectAsState()

    val curatedCount by vm.curatedCourseCount.collectAsState()
    val masteredCourses = remember(settings.masteredLineIds, curatedCount) {
        if (curatedCount > 0) OpeningCourseRepository.masteredCourseCount(settings.masteredLineIds) else 0
    }
    val totalCourses = curatedCount
    val showcaseBots = remember {
        listOf("levy", "hikaru", "magnus", "tal", "judit", "rico")
            .mapNotNull { id -> BOT_PRESETS.firstOrNull { it.id == id } }
    }

    var visibleStage by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        for (i in 1..5) {
            visibleStage = i
            delay(40)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ArchonColors.Bg),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // Minimal editorial top header + persistent Brain & Auto-Learner icon with live status dot
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ArchonEmblem(size = 42.dp)
                    Column {
                        Text(
                            "ARCHON",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = ArchonColors.TextPrimary
                        )
                        Text("Offline Chess Studio", fontSize = 12.sp, color = ArchonColors.TextSecondary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(onClick = { vm.selectTab(AppTab.BRAIN) }) {
                            Icon(Icons.Rounded.Psychology, "Brain & Auto-Learner", tint = ArchonColors.TextPrimary, modifier = Modifier.size(24.dp))
                        }
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp, end = 8.dp)
                                .size(8.dp)
                                .background(
                                    when {
                                        autoLearnProg.running -> ArchonColors.Gold
                                        engineReady -> ArchonColors.Emerald
                                        else -> ArchonColors.TextMuted
                                    },
                                    CircleShape
                                )
                                .border(1.dp, ArchonColors.Bg, CircleShape)
                        )
                    }
                }
            }
        }

        // Subtle live Auto-Learner status pill
        if (autoLearnProg.running || settings.lastAutoLearnSummary.isNotBlank()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ArchonColors.Surface)
                        .border(1.dp, (if (autoLearnProg.running) ArchonColors.Gold else ArchonColors.Emerald).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .clickable { vm.selectTab(AppTab.BRAIN) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        null,
                        tint = if (autoLearnProg.running) ArchonColors.Gold else ArchonColors.Emerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        if (autoLearnProg.running) autoLearnProg.statusText else settings.lastAutoLearnSummary,
                        fontSize = 11.sp,
                        color = ArchonColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Primary Action Card (Continue or Quick Play + Play Coach headline)
        item {
            val hasActiveGame = playState.gameActive && playState.movesUci.isNotEmpty()
            GlassCard(
                accentBorder = ArchonColors.Gold.copy(alpha = 0.28f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (hasActiveGame) "Continue your game" else "Ready for a match?",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            if (hasActiveGame) "${playState.movesSan.size} plies • ${playState.activeBot.name}"
                            else "Play with Coach, 20 personalities, 54 offline puzzles & 3,865+ openings.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = vm::quickPlay,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (hasActiveGame) "Resume" else "Quick Play", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Button(
                            onClick = { vm.openPlayMode(PlayMode.COACH) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Gold, contentColor = Color(0xFF241B08))
                        ) {
                            Icon(Icons.Rounded.School, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Play Coach", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        // Daily Puzzle & Mistake Drills row
        item {
            AnimatedCardSlot(visible = visibleStage >= 1) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassCard(onClick = vm::openDailyPuzzles, modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Extension, null, tint = ArchonColors.Gold, modifier = Modifier.size(22.dp))
                            Text("Daily Puzzle", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (puzzleState.lichessDaily != null || puzzleState.chessComDaily != null) "Online cached • Elo ${settings.puzzleElo}"
                                else "54 offline + Rush",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    GlassCard(onClick = { vm.selectTab(AppTab.MISTAKES) }, modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.TrackChanges, null, tint = ArchonColors.Danger, modifier = Modifier.size(22.dp))
                            Text("Your Mistakes", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (mistakes.isEmpty()) "Sync to drill blunders" else "${mistakes.size} logged • Drill",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 20 Bots showcase card
        item {
            AnimatedCardSlot(visible = visibleStage >= 2) {
                GlassCard(onClick = { vm.openPlayMode(PlayMode.BOTS) }, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("20 Bots & Legends", style = MaterialTheme.typography.titleMedium)
                                Text("Casual, Gambiteers, Creators, Tal, Kasparov, Fischer & Magnus", style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = ArchonColors.TextMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            showcaseBots.forEachIndexed { idx, bot ->
                                Image(
                                    painter = painterResource(botAvatarRes(bot.id)),
                                    contentDescription = bot.name,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .offset(x = (-8 * idx).dp)
                                        .clip(CircleShape)
                                        .border(2.dp, ArchonColors.Surface, CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Opening Courses progress card
        item {
            AnimatedCardSlot(visible = visibleStage >= 3) {
                GlassCard(onClick = { vm.selectTab(AppTab.OPENINGS) }, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(ArchonColors.Gold.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.MenuBook, null, tint = ArchonColors.Gold, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text("Openings Studio", style = MaterialTheme.typography.titleMedium)
                                    Text("$masteredCourses/$totalCourses Mastered • 3,865+ World Encyclopedia", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = ArchonColors.TextMuted)
                        }
                        LinearProgressIndicator(
                            progress = { masteredCourses.toFloat() / totalCourses.coerceAtLeast(1) },
                            color = ArchonColors.Gold,
                            trackColor = ArchonColors.SurfaceElevated,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }

        // Secondary Discovery Grid
        item {
            AnimatedCardSlot(visible = visibleStage >= 4) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompactModeTile("Pass & Play", "2P Tabletop & Clocks", Icons.Rounded.Groups, ArchonColors.Emerald, { vm.openPlayMode(PlayMode.PASS_AND_PLAY) }, Modifier.weight(1f))
                        CompactModeTile("Play Engine", "Custom Elo & FEN", Icons.Rounded.Bolt, ArchonColors.Info, { vm.openPlayMode(PlayMode.ENGINE) }, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompactModeTile("Review & PGN", "Coach & Accuracy", Icons.Rounded.Assessment, ArchonColors.Gold, { vm.openReviewImport() }, Modifier.weight(1f))
                        CompactModeTile("Analysis", "Multi-PV & Tablebase", Icons.Rounded.Search, ArchonColors.TextPrimary, { vm.selectTab(AppTab.ANALYZE) }, Modifier.weight(1f))
                    }
                }
            }
        }

        // Clean Recent Games list
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Recent Games", style = MaterialTheme.typography.titleMedium)
                if (savedGames.isNotEmpty()) {
                    Text(
                        "View all",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ArchonColors.Gold,
                        modifier = Modifier.clickable { vm.openReviewImport() }
                    )
                }
            }
        }

        item {
            AnimatedCardSlot(visible = visibleStage >= 5) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    if (savedGames.isEmpty()) {
                        Text(
                            "Your played and imported games will appear here for instant review.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(18.dp)
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val recent = savedGames.take(6)
                            recent.forEachIndexed { idx, rec ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { vm.loadSavedGameForReview(rec) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${rec.result} • ${rec.source}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    }
                                    val acc = if (rec.whiteAccuracy != null && rec.blackAccuracy != null) {
                                        "${"%.0f".format(rec.whiteAccuracy)}% / ${"%.0f".format(rec.blackAccuracy)}%"
                                    } else "Review"
                                    Text(
                                        acc,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (rec.whiteAccuracy != null) ArchonColors.Emerald else ArchonColors.Gold
                                    )
                                }
                                if (idx < recent.lastIndex) {
                                    HorizontalDivider(color = ArchonColors.SurfaceBorder, modifier = Modifier.padding(horizontal = 16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun CompactModeTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(onClick = onClick, modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AnimatedCardSlot(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) +
            slideInVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) { it / 16 }
    ) {
        content()
    }
}
