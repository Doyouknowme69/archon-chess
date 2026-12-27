package com.archon.chess.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.BOT_PRESETS
import com.archon.chess.ui.PlayMode
import com.archon.chess.ui.board.ArchonEmblem
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.board.botAvatarRes
import com.archon.chess.ui.theme.ArchonColors

@Composable
fun HomeScreen(vm: ArchonViewModel) {
    val engineReady by vm.engineReady.collectAsState()
    val savedGames by vm.savedGames.collectAsState()
    val expCount by vm.expCount.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Flagship Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ArchonColors.HeroGradient)
                    .border(1.dp, ArchonColors.AccentAmber.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArchonEmblem(size = 54.dp)
                            Column {
                                Text(
                                    "ARCHON CHESS",
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.4.sp,
                                    color = ArchonColors.TextPrimary
                                )
                                Text(
                                    "Offline Neural Chess Studio",
                                    fontSize = 12.sp,
                                    color = ArchonColors.TextSecondary
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val statusColor = if (engineReady) ArchonColors.AccentEmerald else ArchonColors.AccentAmber
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(statusColor.copy(alpha = 0.14f))
                                .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(7.dp).background(statusColor, CircleShape))
                            Text(
                                if (engineReady) "ARM NEON • Ready" else "Engine Initializing…",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                        }
                        if (expCount > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(ArchonColors.AccentAmber.copy(alpha = 0.12f))
                                    .border(1.dp, ArchonColors.AccentAmber.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    "$expCount Learned",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ArchonColors.AccentAmber
                                )
                            }
                        }
                    }

                    Button(
                        onClick = vm::quickPlay,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ArchonColors.AccentEmerald,
                            contentColor = Color(0xFF052016)
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Quick Play", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                }
            }
        }

        // Play vs Bots flagship card with overlapping illustrated portraits
        item {
            GlassCard(
                accentBorder = ArchonColors.AccentAmber.copy(alpha = 0.32f),
                onClick = { vm.openPlayMode(PlayMode.BOTS) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF172030), Color(0xFF1A1F2D))
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Play vs Bots", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "6 personalities from Milo (600) to ARCHON Unchained",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text("6 Rivals", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ArchonColors.AccentAmber)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BOT_PRESETS.forEachIndexed { idx, bot ->
                                Image(
                                    painter = painterResource(botAvatarRes(bot.id)),
                                    contentDescription = bot.name,
                                    modifier = Modifier
                                        .size(44.dp)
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

        // 2x2 Mode Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeGridCard(
                    title = "Pass & Play",
                    subtitle = "2-Player Tabletop & clocks",
                    icon = Icons.Rounded.Groups,
                    accent = ArchonColors.AccentEmerald,
                    onClick = { vm.openPlayMode(PlayMode.PASS_AND_PLAY) },
                    modifier = Modifier.weight(1f)
                )
                ModeGridCard(
                    title = "Play vs Engine",
                    subtitle = "Custom Elo & openings",
                    icon = Icons.Rounded.Bolt,
                    accent = ArchonColors.Accent,
                    onClick = { vm.openPlayMode(PlayMode.ENGINE) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeGridCard(
                    title = "Game Review",
                    subtitle = "Coach + PGN / FEN import",
                    icon = Icons.Rounded.Assessment,
                    accent = ArchonColors.AccentAmber,
                    onClick = { vm.openReviewImport() },
                    modifier = Modifier.weight(1f)
                )
                ModeGridCard(
                    title = "Analysis Board",
                    subtitle = "Multi-PV & ECO explorer",
                    icon = Icons.Rounded.Search,
                    accent = ArchonColors.AccentViolet,
                    onClick = { vm.selectTab(AppTab.ANALYZE) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Recent Games / Saved Reviews Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.History, null, tint = ArchonColors.TextSecondary, modifier = Modifier.size(18.dp))
                    Text("Recent Games & Reviews", style = MaterialTheme.typography.titleMedium)
                }
                if (savedGames.isNotEmpty()) {
                    Text(
                        "See All",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ArchonColors.AccentEmerald,
                        modifier = Modifier.clickable { vm.openReviewImport() }
                    )
                }
            }
        }

        if (savedGames.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ArchonColors.Accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Memory, null, tint = ArchonColors.Accent)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Your match history starts here", style = MaterialTheme.typography.titleSmall)
                            Text("Finish a match or paste a PGN in Review to inspect accuracy.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(savedGames.take(10), key = { it.id }) { rec ->
                        GlassCard(
                            onClick = { vm.loadSavedGameForReview(rec) },
                            modifier = Modifier.width(210.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    rec.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${rec.result} • ${rec.source}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ArchonColors.TextMuted,
                                    maxLines = 1
                                )
                                val accLabel = if (rec.whiteAccuracy != null && rec.blackAccuracy != null) {
                                    "W ${"%.0f".format(rec.whiteAccuracy)}%  •  B ${"%.0f".format(rec.blackAccuracy)}%"
                                } else "Tap to Review"
                                Text(
                                    accLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (rec.whiteAccuracy != null) ArchonColors.AccentEmerald else ArchonColors.Accent
                                )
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
private fun ModeGridCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        accentBorder = accent.copy(alpha = 0.25f),
        onClick = onClick,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2, lineHeight = 15.sp)
            }
        }
    }
}
