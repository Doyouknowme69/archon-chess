package com.archon.chess.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.coach.COACH_PERSONAS
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.PlaySessionLogic
import com.archon.chess.ui.SidePreference
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.board.ChessBoardCanvas
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.board.PlayerHudBar
import com.archon.chess.ui.board.botAvatarRes
import com.archon.chess.ui.theme.ArchonColors

/**
 * Play With Coach experience with 6 selectable iconic Coach Personas,
 * fixed-height non-jumping Coach feedback bar, Smart Blunder Pause ("Take Back & Retry"),
 * and on-demand "Ask Coach" threat (red arrow) & plan (gold arrow) radar.
 */
@Composable
fun PlayCoachContent(vm: ArchonViewModel) {
    val st by vm.coachState.collectAsState()
    val settings by vm.settings.collectAsState()
    var sidePref by remember { mutableStateOf(SidePreference.WHITE) }
    val coach = st.selectedCoach
    val accent = Color(coach.accentHex)
    val slidePx = with(LocalDensity.current) { 6.dp.roundToPx() }
    val captured = remember(st.position) { PlaySessionLogic.computeCaptured(st.position) }

    val coachArrows = remember(st.planAdvice) {
        val adv = st.planAdvice ?: return@remember emptyList()
        buildList {
            if (adv.threatFromSq != null && adv.threatToSq != null) {
                add(BoardArrow(adv.threatFromSq, adv.threatToSq, Color(0xCCE26161), 0.16f))
            }
            if (adv.planFromSq != null && adv.planToSq != null) {
                add(BoardArrow(adv.planFromSq, adv.planToSq, Color(0xCCE6B85C), 0.16f))
            }
        }
    }

    val interactive = st.gameActive && !st.engineThinking && !st.blunderPausePending && st.position.sideToMove == st.playerColor

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Fixed-height 56.dp Coach Feedback Bar (ZERO vertical board jump)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ArchonColors.Surface)
                .border(
                    1.dp,
                    if (st.lastFeedback != null) Color(st.lastFeedback!!.moveClass.colorHex).copy(alpha = 0.5f) else accent.copy(alpha = 0.35f),
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Image(
                painter = painterResource(botAvatarRes(coach.id)),
                contentDescription = coach.name,
                modifier = Modifier.size(38.dp).clip(CircleShape)
            )
            AnimatedContent(
                targetState = st.feedbackKey to (st.planAdvice?.explanation ?: st.lastFeedback?.message ?: coach.tagline),
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(180)) { slidePx })
                        .togetherWith(fadeOut(tween(110)) + slideOutVertically(tween(110)) { -slidePx })
                        .using(SizeTransform(clip = true))
                },
                label = "coachBarText",
                modifier = Modifier.weight(1f)
            ) { (_, text) ->
                Text(
                    text = text,
                    fontSize = 12.sp,
                    lineHeight = 15.5.sp,
                    color = ArchonColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            st.lastFeedback?.let { fb ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(Color(fb.moveClass.colorHex), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(fb.moveClass.glyph, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        // Smart Blunder Pause card (gentle retry prompt without blocking flow)
        if (st.blunderPausePending && st.lastFeedback != null) {
            GlassCard(accentBorder = ArchonColors.Danger.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${coach.name}: ${st.lastFeedback!!.moveClass.displayName} on ${st.lastFeedback!!.san}",
                        style = MaterialTheme.typography.titleSmall,
                        color = ArchonColors.Danger
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = vm::coachRetryLastMove,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Take Back & Retry", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(onClick = vm::coachPlayOnAfterBlunder, modifier = Modifier.weight(1f)) {
                            Text("Play On", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        val topColor = if (st.flipped) ChessColor.WHITE else ChessColor.BLACK
        val botColor = topColor.opposite()
        PlayerHudBar(
            name = if (topColor == st.playerColor) "You" else "Sparring (${st.opponentElo})",
            subtitle = if (topColor == st.playerColor) null else coach.name,
            color = topColor,
            isActive = st.gameActive && st.position.sideToMove == topColor,
            avatarRes = if (topColor == st.playerColor) null else botAvatarRes(coach.id),
            captured = if (topColor == ChessColor.WHITE) captured.whiteCaptured else captured.blackCaptured,
            materialAdvantage = (if (topColor == ChessColor.WHITE) captured.whiteMaterialDiff else -captured.whiteMaterialDiff).coerceAtLeast(0),
            isThinking = st.engineThinking && topColor != st.playerColor
        )

        ChessBoardCanvas(
            position = st.position,
            boardTheme = settings.boardTheme,
            flipped = st.flipped,
            showCoordinates = settings.showCoordinates,
            interactive = interactive,
            hapticsEnabled = settings.hapticsEnabled,
            lastMoveUci = st.movesUci.lastOrNull(),
            engineArrows = coachArrows,
            onMoveAttempt = vm::onCoachUserMove,
            modifier = Modifier.fillMaxWidth()
        )

        PlayerHudBar(
            name = if (botColor == st.playerColor) "You" else "Sparring (${st.opponentElo})",
            subtitle = if (botColor == st.playerColor) null else coach.name,
            color = botColor,
            isActive = st.gameActive && st.position.sideToMove == botColor,
            avatarRes = if (botColor == st.playerColor) null else botAvatarRes(coach.id),
            captured = if (botColor == ChessColor.WHITE) captured.whiteCaptured else captured.blackCaptured,
            materialAdvantage = (if (botColor == ChessColor.WHITE) captured.whiteMaterialDiff else -captured.whiteMaterialDiff).coerceAtLeast(0),
            isThinking = st.engineThinking && botColor != st.playerColor
        )

        // Controls row (Ask Coach • Start/Restart • Resign)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = vm::askCoachForPlan,
                enabled = st.gameActive && !st.engineThinking,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Lightbulb, null, tint = ArchonColors.Gold, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ask Coach", fontSize = 12.sp, color = ArchonColors.Gold)
            }
            Button(
                onClick = { vm.startCoachGame(sidePref) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
            ) {
                Icon(if (st.gameActive) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (st.gameActive) "New Lesson" else "Start Lesson", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (st.gameActive) {
                IconButton(onClick = vm::resignCoachGame) {
                    Icon(Icons.Rounded.Flag, "Finish", tint = ArchonColors.Danger)
                }
            }
        }

        // End-of-game summary -> 1-tap Full Game Review
        if (st.gameResult != null || st.movesUci.size >= 6) {
            GlassCard(accentBorder = ArchonColors.Gold.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(st.resultReason ?: "Session in progress", style = MaterialTheme.typography.titleSmall)
                        Text("Great ${st.greatCount} • Blunders ${st.blunderCount}", fontSize = 11.sp, color = ArchonColors.TextSecondary)
                    }
                    Button(
                        onClick = vm::reviewCurrentCoachGame,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Gold, contentColor = Color(0xFF241B08))
                    ) {
                        Icon(Icons.Rounded.Assessment, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Full Game Review", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }

        // Coach Persona Picker & Strength Setup
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select Your Coach", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(COACH_PERSONAS, key = { it.id }) { persona ->
                        val selected = st.selectedCoach.id == persona.id
                        val pAccent = Color(persona.accentHex)
                        Column(
                            modifier = Modifier
                                .width(114.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) pAccent.copy(alpha = 0.14f) else ArchonColors.SurfaceElevated)
                                .border(1.dp, if (selected) pAccent.copy(alpha = 0.7f) else ArchonColors.SurfaceBorder, RoundedCornerShape(14.dp))
                                .clickable { vm.selectCoachPersona(persona) }
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Image(
                                painter = painterResource(botAvatarRes(persona.id)),
                                contentDescription = persona.name,
                                modifier = Modifier.size(54.dp).clip(CircleShape)
                            )
                            Text(persona.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = ArchonColors.TextPrimary)
                            Text(persona.specialty, fontSize = 10.sp, color = pAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Text("Your Side", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SidePreference.entries.forEach { pref ->
                        FilterChip(selected = sidePref == pref, onClick = { sidePref = pref }, label = { Text(pref.label, fontSize = 12.sp) })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Opponent Strength", style = MaterialTheme.typography.titleSmall)
                    Text("Elo ${st.opponentElo}", fontWeight = FontWeight.SemiBold, color = ArchonColors.Gold)
                }
                Slider(
                    value = st.opponentElo.toFloat(),
                    onValueChange = { vm.setCoachOpponentElo(it.toInt()) },
                    valueRange = 600f..2600f
                )
            }
        }
    }
}
