package com.archon.chess.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.analysis.ExpectedPoints
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.engine.Squares
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.BOT_PRESETS
import com.archon.chess.ui.BotPreset
import com.archon.chess.ui.ENGINE_OPENINGS
import com.archon.chess.ui.OrientationMode
import com.archon.chess.ui.PlayMode
import com.archon.chess.ui.PlaySessionLogic
import com.archon.chess.ui.PlayState
import com.archon.chess.ui.SidePreference
import com.archon.chess.ui.TimeControlPreset
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.board.BotSpeechBubble
import com.archon.chess.ui.board.ChessBoardCanvas
import com.archon.chess.ui.board.EvalBar
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.board.PlayerHudBar
import com.archon.chess.ui.board.botAvatarRes
import com.archon.chess.ui.theme.ArchonColors

@Composable
fun PlayBotsScreen(vm: ArchonViewModel) {
    val st by vm.playState.collectAsState()
    val settings by vm.settings.collectAsState()
    val brainBusy by vm.brainBusy.collectAsState()
    val hapticTick by vm.lowTimeHapticTick.collectAsState()
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(hapticTick) {
        if (hapticTick > 0 && settings.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val isPassAndPlay = st.mode == PlayMode.PASS_AND_PLAY
    val showClock = st.timeControl != TimeControlPreset.UNLIMITED
    val captured = PlaySessionLogic.computeCaptured(st.position)
    val interactive = PlaySessionLogic.isInteractive(st)

    val hintArrows = buildList {
        val h = st.hintMoveUci
        if (h != null && h.length >= 4 && !isPassAndPlay) {
            val f = Squares.parse(h.substring(0, 2))
            val t = Squares.parse(h.substring(2, 4))
            if (f != Squares.NONE && t != Squares.NONE) {
                add(BoardArrow(f, t, Color(0xCC34D399), 0.16f))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 3-way Mode Selector (Bots / Engine / Pass & Play)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ArchonColors.Surface)
                .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PlayMode.entries.forEach { mode ->
                val selected = st.mode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) ArchonColors.AccentEmerald.copy(alpha = 0.2f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (selected) ArchonColors.AccentEmerald.copy(alpha = 0.55f) else Color.Transparent,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { vm.setPlayMode(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        mode.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) ArchonColors.AccentEmerald else ArchonColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Animated Bot Speech Bubble above board in Bots mode
        if (st.mode == PlayMode.BOTS) {
            BotSpeechBubble(
                text = st.botSpeech ?: st.activeBot.quote,
                accentColor = Color(st.activeBot.accentHex),
                key = st.botSpeechId
            )
        }

        // Determine top vs bottom HUD players based on flip / mode
        val topColor = if (st.flipped) ChessColor.WHITE else ChessColor.BLACK
        val bottomColor = topColor.opposite()
        val faceToFaceActive = isPassAndPlay && st.orientationMode == OrientationMode.FACE_TO_FACE

        fun playerInfo(c: ChessColor): Triple<String, String?, Int?> = when {
            isPassAndPlay -> Triple(
                if (c == ChessColor.WHITE) st.whitePlayerName else st.blackPlayerName,
                if (c == ChessColor.WHITE) "White" else "Black",
                null
            )
            c == st.playerColor -> Triple("You", null, null)
            st.mode == PlayMode.BOTS -> Triple(
                st.activeBot.name,
                "${st.activeBot.elo} • ${st.activeBot.playstyleTag}",
                botAvatarRes(st.activeBot.id)
            )
            else -> Triple(
                "ARCHON",
                if (st.customElo >= 2800) "Unchained NNUE" else "Elo ${st.customElo}",
                botAvatarRes("archon")
            )
        }

        val (topName, topSub, topAvatar) = playerInfo(topColor)
        val (botName, botSub, botAvatar) = playerInfo(bottomColor)
        val topCaptured = if (topColor == ChessColor.WHITE) captured.whiteCaptured else captured.blackCaptured
        val botCaptured = if (bottomColor == ChessColor.WHITE) captured.whiteCaptured else captured.blackCaptured
        val topAdv = if (topColor == ChessColor.WHITE) captured.whiteMaterialDiff else -captured.whiteMaterialDiff
        val botAdv = -topAdv

        // Top Player HUD Bar (rotated 180° in Face-to-Face tabletop mode!)
        PlayerHudBar(
            name = topName,
            subtitle = topSub,
            color = topColor,
            isActive = st.gameActive && !st.paused && st.position.sideToMove == topColor,
            avatarRes = topAvatar,
            captured = topCaptured,
            materialAdvantage = topAdv.coerceAtLeast(0),
            showClock = showClock,
            clockMs = if (topColor == ChessColor.WHITE) st.whiteTimeMs else st.blackTimeMs,
            rotated180 = faceToFaceActive && topColor == ChessColor.BLACK,
            isThinking = st.engineThinking && topColor != st.playerColor && !isPassAndPlay
        )

        // Chessboard (with optional Live Eval Bar in Engine mode)
        val showEval = st.mode == PlayMode.ENGINE && st.showLiveEvalBar
        if (showEval) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val boardSize = (maxWidth - 34.dp).coerceAtLeast(180.dp)
                Row(
                    modifier = Modifier.fillMaxWidth().height(boardSize),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EvalBar(
                        whiteEp = ExpectedPoints.fromScore(st.liveEvalWhite),
                        labelScore = st.liveEvalWhite,
                        flipped = st.flipped
                    )
                    ChessBoardCanvas(
                        position = st.position,
                        boardTheme = settings.boardTheme,
                        flipped = st.flipped,
                        faceToFace = false,
                        showCoordinates = settings.showCoordinates,
                        interactive = interactive,
                        hapticsEnabled = settings.hapticsEnabled,
                        lastMoveUci = st.movesUci.lastOrNull(),
                        engineArrows = hintArrows,
                        onMoveAttempt = vm::onPlayerBotMove,
                        modifier = Modifier.size(boardSize)
                    )
                }
            }
        } else {
            ChessBoardCanvas(
                position = st.position,
                boardTheme = settings.boardTheme,
                flipped = st.flipped,
                faceToFace = faceToFaceActive,
                showCoordinates = settings.showCoordinates,
                interactive = interactive,
                hapticsEnabled = settings.hapticsEnabled,
                lastMoveUci = st.movesUci.lastOrNull(),
                engineArrows = hintArrows,
                onMoveAttempt = vm::onPlayerBotMove,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Bottom Player HUD Bar
        PlayerHudBar(
            name = botName,
            subtitle = botSub,
            color = bottomColor,
            isActive = st.gameActive && !st.paused && st.position.sideToMove == bottomColor,
            avatarRes = botAvatar,
            captured = botCaptured,
            materialAdvantage = botAdv.coerceAtLeast(0),
            showClock = showClock,
            clockMs = if (bottomColor == ChessColor.WHITE) st.whiteTimeMs else st.blackTimeMs,
            rotated180 = false,
            isThinking = st.engineThinking && bottomColor != st.playerColor && !isPassAndPlay
        )

        // Status / turn indicator + Action bar
        if (st.paused) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ArchonColors.AccentAmber.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.AccentAmber.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            ) {
                Text(
                    "Match Paused — Tap Resume to continue clocks",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ArchonColors.AccentAmber,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Match Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isPassAndPlay) {
                IconButton(onClick = vm::togglePausePlay, enabled = st.gameActive && showClock) {
                    Icon(
                        if (st.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        if (st.paused) "Resume" else "Pause",
                        tint = if (st.paused) ArchonColors.AccentAmber else ArchonColors.TextPrimary
                    )
                }
                IconButton(onClick = vm::offerDraw, enabled = st.gameActive) {
                    Icon(Icons.Rounded.Handshake, "Offer Draw", tint = ArchonColors.Accent)
                }
            } else {
                IconButton(onClick = vm::requestHint, enabled = st.gameActive && !st.engineThinking) {
                    Icon(Icons.Rounded.Lightbulb, "Hint", tint = ArchonColors.AccentAmber)
                }
            }
            IconButton(
                onClick = vm::takebackBotMove,
                enabled = !st.engineThinking && st.movesUci.size >= (if (isPassAndPlay) 1 else 2)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, "Takeback", tint = ArchonColors.TextPrimary)
            }
            IconButton(onClick = vm::togglePlayFlip) {
                Icon(Icons.Rounded.SwapVert, "Flip", tint = ArchonColors.TextSecondary)
            }
            Button(
                onClick = vm::startNewPlayGame,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ArchonColors.AccentEmerald,
                    contentColor = Color(0xFF052016)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (st.gameActive) "Restart" else "Start", fontWeight = FontWeight.Bold)
            }
            if (st.gameActive) {
                IconButton(onClick = vm::resignBotGame) {
                    Icon(Icons.Rounded.Flag, "Resign", tint = ArchonColors.Danger)
                }
            }
        }

        // Scrollable Move History Strip
        if (st.movesSan.isNotEmpty()) {
            val moveListState = rememberLazyListState()
            LaunchedEffect(st.movesSan.size) {
                moveListState.animateScrollToItem((st.movesSan.size - 1).coerceAtLeast(0))
            }
            LazyRow(state = moveListState, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                itemsIndexed(st.movesSan) { idx, san ->
                    val label = if (idx % 2 == 0) "${idx / 2 + 1}.$san" else san
                    val isLast = idx == st.movesSan.lastIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isLast) ArchonColors.AccentEmerald.copy(alpha = 0.22f) else ArchonColors.Surface)
                            .border(
                                1.dp,
                                if (isLast) ArchonColors.AccentEmerald.copy(alpha = 0.6f) else ArchonColors.SurfaceBorder,
                                RoundedCornerShape(7.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(label, fontSize = 12.sp, fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal, color = ArchonColors.TextPrimary)
                    }
                }
            }
        }

        // Live Coach Note (Bots/Engine)
        if (!isPassAndPlay && st.coachMessage != null) {
            GlassCard(accentBorder = ArchonColors.AccentEmerald.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                Text(
                    st.coachMessage!!,
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = ArchonColors.AccentEmerald
                )
            }
        }

        // Post-game / mid-game Review & Teach ARCHON card
        if (st.gameResult != null || st.movesUci.size >= 4) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = vm::reviewCurrentBotGame,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ArchonColors.Accent,
                                contentColor = Color(0xFF061523)
                            )
                        ) {
                            Icon(Icons.Rounded.Assessment, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPassAndPlay) "Review Match" else "Review Game", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (!isPassAndPlay) {
                            Button(
                                onClick = vm::saveBotGameToMemory,
                                enabled = !brainBusy,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ArchonColors.AccentEmerald,
                                    contentColor = Color(0xFF052016)
                                )
                            ) {
                                Icon(Icons.Rounded.Psychology, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Teach ARCHON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    st.lastSavedMemoryCount?.let { count ->
                        Text(
                            "Saved $count learned corrections to archon.exp!",
                            style = MaterialTheme.typography.bodySmall,
                            color = ArchonColors.AccentEmerald
                        )
                    }
                }
            }
        }

        // Mode-specific Setup Card
        when (st.mode) {
            PlayMode.BOTS -> BotsSetupCard(st, settings.liveCoachEnabled, vm)
            PlayMode.ENGINE -> EngineSetupCard(st, vm)
            PlayMode.PASS_AND_PLAY -> PassAndPlaySetupCard(st, vm)
        }

        Spacer(Modifier.height(10.dp))
    }

    // Draw Offer Confirmation Dialog (Pass & Play opponent confirmation)
    if (st.showDrawOfferDialog) {
        val offerer = if (st.drawOfferedBy == ChessColor.WHITE) st.whitePlayerName else st.blackPlayerName
        val receiver = if (st.drawOfferedBy == ChessColor.WHITE) st.blackPlayerName else st.whitePlayerName
        AlertDialog(
            onDismissRequest = { vm.respondDrawOffer(false) },
            containerColor = ArchonColors.SurfaceElevated,
            title = { Text("Draw Offered", color = ArchonColors.TextPrimary) },
            text = { Text("$offerer offers a draw. Does $receiver accept?", color = ArchonColors.TextSecondary) },
            confirmButton = {
                Button(
                    onClick = { vm.respondDrawOffer(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.AccentEmerald, contentColor = Color(0xFF052016))
                ) { Text("Accept Draw") }
            },
            dismissButton = {
                TextButton(onClick = { vm.respondDrawOffer(false) }) { Text("Decline") }
            }
        )
    }

    // Match Result / Flag Timeout Modal
    if (st.showResultModal && st.gameResult != null) {
        AlertDialog(
            onDismissRequest = vm::dismissResultModal,
            containerColor = ArchonColors.SurfaceElevated,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = when (st.gameResult) {
                            "1-0" -> "White Wins (1-0)"
                            "0-1" -> "Black Wins (0-1)"
                            else -> "Draw (½-½)"
                        },
                        color = ArchonColors.AccentAmber,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(st.resultReason ?: "", style = MaterialTheme.typography.bodySmall)
                }
            },
            text = {
                Text(
                    if (isPassAndPlay) "Send this match straight into Game Review to compare Accuracy % and blunders!"
                    else "Review the game with Multi-PV 3 Coach analysis or rematch right away.",
                    color = ArchonColors.TextPrimary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = vm::reviewCurrentBotGame,
                    colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Accent, contentColor = Color(0xFF061523))
                ) {
                    Text(if (isPassAndPlay) "Review This Match" else "Review Game", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::startNewPlayGame) { Text("Rematch") }
            }
        )
    }
}

@Composable
private fun BotsSetupCard(st: PlayState, liveCoach: Boolean, vm: ArchonViewModel) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Choose Your Bot Rival", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(BOT_PRESETS, key = { it.id }) { preset ->
                    BotPortraitCard(
                        preset = preset,
                        selected = st.activeBot.id == preset.id,
                        onClick = { vm.selectBotPreset(preset) }
                    )
                }
            }
            SideAndClockSelector(st, vm)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Live Coach Hints", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = liveCoach, onCheckedChange = { enabled -> vm.updateSettings { it.copy(liveCoachEnabled = enabled) } })
            }
        }
    }
}

@Composable
private fun BotPortraitCard(preset: BotPreset, selected: Boolean, onClick: () -> Unit) {
    val accent = Color(preset.accentHex)
    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else ArchonColors.SurfaceElevated)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else ArchonColors.SurfaceBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Image(
            painter = painterResource(botAvatarRes(preset.id)),
            contentDescription = preset.name,
            modifier = Modifier.size(64.dp).clip(CircleShape)
        )
        Text(preset.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ArchonColors.TextPrimary, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.22f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    if (preset.limitStrength) "${preset.elo}" else "NNUE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
            }
            Text(preset.playstyleTag, fontSize = 10.sp, color = ArchonColors.TextMuted, maxLines = 1)
        }
        Text(
            preset.quote,
            fontSize = 10.sp,
            color = ArchonColors.TextSecondary,
            maxLines = 2,
            lineHeight = 13.sp,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EngineSetupCard(st: PlayState, vm: ArchonViewModel) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ARCHON NNUE Sparring", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (st.customElo >= 2800) "Unchained" else "Elo ${st.customElo}",
                    fontWeight = FontWeight.ExtraBold,
                    color = ArchonColors.AccentAmber
                )
            }
            Slider(
                value = st.customElo.toFloat(),
                onValueChange = { vm.setCustomBotElo(it.toInt()) },
                valueRange = 600f..2800f
            )
            SideAndClockSelector(st, vm)
            Text("Starting Opening", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ENGINE_OPENINGS, key = { it.id }) { op ->
                    FilterChip(
                        selected = st.selectedOpeningId == op.id && st.customFenInput.isBlank(),
                        onClick = {
                            vm.setCustomFenInput("")
                            vm.setSelectedOpening(op.id)
                        },
                        label = { Text(op.label, fontSize = 12.sp) }
                    )
                }
            }
            OutlinedTextField(
                value = st.customFenInput,
                onValueChange = vm::setCustomFenInput,
                placeholder = { Text("Optional starting FEN…", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = ArchonColors.TextPrimary),
                shape = RoundedCornerShape(12.dp)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Show Live Eval Bar", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = st.showLiveEvalBar, onCheckedChange = vm::setShowLiveEvalBar)
            }
        }
    }
}

@Composable
private fun SideAndClockSelector(st: PlayState, vm: ArchonViewModel) {
    Text("Side", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SidePreference.entries.forEach { pref ->
            FilterChip(
                selected = st.sidePreference == pref,
                onClick = { vm.setSidePreference(pref) },
                label = { Text(pref.label, fontSize = 12.sp) }
            )
        }
    }
    Text("Time Control", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(TimeControlPreset.entries) { tc ->
            FilterChip(
                selected = st.timeControl == tc,
                onClick = { vm.selectTimeControl(tc) },
                label = { Text(tc.label, fontSize = 12.sp) }
            )
        }
    }
}

@Composable
private fun PassAndPlaySetupCard(st: PlayState, vm: ArchonViewModel) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Pass & Play Setup (2 Players)", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = st.whitePlayerName,
                    onValueChange = { vm.setPlayerNames(it, st.blackPlayerName) },
                    label = { Text("White") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = st.blackPlayerName,
                    onValueChange = { vm.setPlayerNames(st.whitePlayerName, it) },
                    label = { Text("Black") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
            }
            Text("Board Orientation (toggle anytime)", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OrientationMode.entries) { mode ->
                    FilterChip(
                        selected = st.orientationMode == mode,
                        onClick = { vm.setOrientationMode(mode) },
                        label = { Text(mode.label, fontSize = 12.sp) }
                    )
                }
            }
            Text(
                when (st.orientationMode) {
                    OrientationMode.FACE_TO_FACE -> "Tabletop: Black's pieces, name & clock flip 180° so both players sit opposite."
                    OrientationMode.AUTO_FLIP -> "Auto-Flip: Board turns 180° smoothly after every move."
                    OrientationMode.FIXED -> "Fixed: Standard orientation for sitting side-by-side."
                },
                style = MaterialTheme.typography.bodySmall,
                color = ArchonColors.TextMuted
            )
            Text("Dual Chess Clocks (with increment)", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TimeControlPreset.entries) { tc ->
                    FilterChip(
                        selected = st.timeControl == tc,
                        onClick = { vm.selectTimeControl(tc) },
                        label = { Text(tc.label, fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}
