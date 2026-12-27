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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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

    val masteredCourses = OpeningCourseRepository.masteredCourseCount(settings.masteredLineIds)
    val totalCourses = OpeningCourseRepository.courses.size
    val showcaseBots = remember { listOf("levy", "hikaru", "magnus", "tal", "alexandra", "maya").mapNotNull { id -> BOT_PRESETS.firstOrNull { it.id == id } } }

    // Subtle staggered entrance for editorial cards
    var visibleStage by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        for (i in 1..4) {
            visibleStage = i
            delay(45)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ArchonColors.Bg),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Minimal editorial top header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ArchonEmblem(size = 44.dp)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(if (engineReady) ArchonColors.Emerald else ArchonColors.Gold, CircleShape)
                    )
                    Text(
                        if (engineReady) "Ready" else "Loading",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ArchonColors.TextSecondary
                    )
                }
            }
        }

        // Clean Primary Action Card (Continue or Quick Play)
        item {
            val hasActiveGame = playState.gameActive && playState.movesUci.isNotEmpty()
            GlassCard(
                accentBorder = ArchonColors.Gold.copy(alpha = 0.28f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (hasActiveGame) "Continue your game" else "Ready for a match?",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            if (hasActiveGame) {
                                "${playState.movesSan.size} plies played • ${playState.activeBot.name}"
                            } else {
                                "Play 12 personalities, study openings, or analyze games offline."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Button(
                        onClick = vm::quickPlay,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ArchonColors.Emerald,
                            contentColor = Color(0xFF071E13)
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (hasActiveGame) "Resume Game" else "Start Playing",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }

        // Bots Discovery Card with mini portrait row
        item {
            AnimatedCardSlot(visible = visibleStage >= 1) {
                GlassCard(onClick = { vm.openPlayMode(PlayMode.BOTS) }, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bots", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "6 ARCHON Originals & 6 Legends including Levy, Hikaru, Magnus & Tal",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = ArchonColors.TextMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            showcaseBots.forEachIndexed { idx, bot ->
                                Image(
                                    painter = painterResource(botAvatarRes(bot.id)),
                                    contentDescription = bot.name,
                                    modifier = Modifier
                                        .size(40.dp)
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

        // Opening Courses Card with clean mastery progress
        item {
            AnimatedCardSlot(visible = visibleStage >= 2) {
                GlassCard(onClick = { vm.selectTab(AppTab.OPENINGS) }, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ArchonColors.Gold.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.MenuBook, null, tint = ArchonColors.Gold, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text("Opening Courses", style = MaterialTheme.typography.titleMedium)
                                    Text("$masteredCourses/$totalCourses Mastered • Learn & Practice", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = ArchonColors.TextMuted)
                        }
                        LinearProgressIndicator(
                            progress = { masteredCourses.toFloat() / totalCourses.coerceAtLeast(1) },
                            color = ArchonColors.Gold,
                            trackColor = ArchonColors.SurfaceElevated,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }
        }

        // Secondary discovery grid (Pass & Play / Play Engine / Review & PGN / Analysis)
        item {
            AnimatedCardSlot(visible = visibleStage >= 3) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompactModeTile("Pass & Play", "2P Tabletop & Clocks", Icons.Rounded.Groups, ArchonColors.Emerald, { vm.openPlayMode(PlayMode.PASS_AND_PLAY) }, Modifier.weight(1f))
                        CompactModeTile("Play Engine", "Custom Elo & FEN", Icons.Rounded.Bolt, ArchonColors.Info, { vm.openPlayMode(PlayMode.ENGINE) }, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompactModeTile("Review & PGN", "Coach & Accuracy", Icons.Rounded.Assessment, ArchonColors.Gold, { vm.openReviewImport() }, Modifier.weight(1f))
                        CompactModeTile("Analysis", "Multi-PV & ECO Book", Icons.Rounded.Search, ArchonColors.TextPrimary, { vm.selectTab(AppTab.ANALYZE) }, Modifier.weight(1f))
                    }
                }
            }
        }

        // Clean Recent Games list with subtle hairline dividers
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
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
            AnimatedCardSlot(visible = visibleStage >= 4) {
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
