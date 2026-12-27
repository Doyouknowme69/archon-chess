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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.archon.chess.ui.BOT_SHEET_TIME_CONTROLS
import com.archon.chess.ui.BotCategory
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayBotsScreen(vm: ArchonViewModel) {
    val st by vm.playState.collectAsState()
    val settings by vm.settings.collectAsState()
    val brainBusy by vm.brainBusy.collectAsState()
    val hapticTick by vm.lowTimeHapticTick.collectAsState()
    val haptics = LocalHapticFeedback.current

    var sheetBot by remember { mutableStateOf<BotPreset?>(null) }
    var sheetSide by remember { mutableStateOf(SidePreference.WHITE) }
    var sheetTimeControl by remember { mutableStateOf(TimeControlPreset.RAPID_10_0) }

    LaunchedEffect(hapticTick) {
        if (hapticTick > 0 && settings.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val isPassAndPlay = st.mode == PlayMode.PASS_AND_PLAY
    val showClock = st.timeControl != TimeControlPreset.UNLIMITED
    val captured = remember(st.position) { PlaySessionLogic.computeCaptured(st.position) }
    val interactive = PlaySessionLogic.isInteractive(st)

    val hintArrows = remember(st.hintMoveUci, isPassAndPlay) {
        val h = st.hintMoveUci
        if (h != null && h.length >= 4 && !isPassAndPlay) {
            val f = Squares.parse(h.substring(0, 2))
            val t = Squares.parse(h.substring(2, 4))
            if (f != Squares.NONE && t != Squares.NONE) listOf(BoardArrow(f, t, Color(0xCC38C985), 0.16f)) else emptyList()
        } else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 4-way mode selector (Coach / Bots / Engine / 2P)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ArchonColors.Surface)
                .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PlayMode.entries.forEach { mode ->
                val selected = st.mode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ArchonColors.Gold.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { vm.setPlayMode(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        mode.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) ArchonColors.Gold else ArchonColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        if (st.mode == PlayMode.COACH) {
            PlayCoachContent(vm)
            Spacer(Modifier.height(10.dp))
            return@Column
        }

        // Fixed-height 52.dp bot speech bubble (ZERO vertical board jump)
        if (st.mode == PlayMode.BOTS) {
            BotSpeechBubble(
                text = st.botSpeech ?: st.activeBot.quote,
                accentColor = Color(st.activeBot.accentHex),
                key = st.botSpeechId
            )
        }

        // Player HUD coordinates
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
                "${st.activeBot.elo} • ${st.activeBot.subtitle}",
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

        // Zero-allocation 60 FPS Chessboard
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

        PlayerHudBar(
            name = botName,
            subtitle = botSub,
            color = bottomColor,
            isActive = st.gameActive && !st.paused && st.position.sideToMove == bottomColor,
            avatarRes = botAvatar,
            captured = botCaptured,
            materialAdvantage = (-topAdv).coerceAtLeast(0),
            showClock = showClock,
            clockMs = if (bottomColor == ChessColor.WHITE) st.whiteTimeMs else st.blackTimeMs,
            isThinking = st.engineThinking && bottomColor != st.playerColor && !isPassAndPlay
        )

        if (st.paused) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ArchonColors.Gold.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.Gold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            ) {
                Text(
                    "Paused — tap Resume to continue clocks",
                    fontSize = 12.sp,
                    color = ArchonColors.Gold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Action Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isPassAndPlay) {
                IconButton(onClick = vm::togglePausePlay, enabled = st.gameActive && showClock) {
                    Icon(if (st.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, "Pause", tint = if (st.paused) ArchonColors.Gold else ArchonColors.TextPrimary)
                }
                IconButton(onClick = vm::offerDraw, enabled = st.gameActive) {
                    Icon(Icons.Rounded.Handshake, "Offer Draw", tint = ArchonColors.Info)
                }
            } else {
                IconButton(onClick = vm::requestHint, enabled = st.gameActive && !st.engineThinking) {
                    Icon(Icons.Rounded.Lightbulb, "Hint", tint = ArchonColors.Gold)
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
                onClick = {
                    if (st.mode == PlayMode.BOTS && !st.gameActive) {
                        sheetBot = st.activeBot
                        sheetSide = st.sidePreference
                        sheetTimeControl = st.timeControl
                    } else {
                        vm.startNewPlayGame()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (st.gameActive) "Restart" else "Start", fontWeight = FontWeight.SemiBold)
            }
            if (st.gameActive) {
                IconButton(onClick = vm::resignBotGame) {
                    Icon(Icons.Rounded.Flag, "Resign", tint = ArchonColors.Danger)
                }
            }
        }

        // Move Strip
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
                            .background(if (isLast) ArchonColors.Emerald.copy(alpha = 0.2f) else ArchonColors.Surface)
                            .border(1.dp, if (isLast) ArchonColors.Emerald.copy(alpha = 0.5f) else ArchonColors.SurfaceBorder, RoundedCornerShape(7.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(label, fontSize = 12.sp, fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal, color = ArchonColors.TextPrimary)
                    }
                }
            }
        }

        if (!isPassAndPlay && st.coachMessage != null) {
            GlassCard(accentBorder = ArchonColors.Emerald.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                Text(st.coachMessage!!, modifier = Modifier.padding(11.dp), style = MaterialTheme.typography.bodySmall, color = ArchonColors.Emerald)
            }
        }

        if (st.gameResult != null || st.movesUci.size >= 4) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = vm::reviewCurrentBotGame,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Gold, contentColor = Color(0xFF241B08))
                        ) {
                            Icon(Icons.Rounded.Assessment, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPassAndPlay) "Review Match" else "Review Game", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (!isPassAndPlay) {
                            Button(
                                onClick = vm::saveBotGameToMemory,
                                enabled = !brainBusy,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                            ) {
                                Icon(Icons.Rounded.Psychology, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Teach ARCHON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    st.lastSavedMemoryCount?.let { count ->
                        Text("Saved $count corrections to archon.exp.", style = MaterialTheme.typography.bodySmall, color = ArchonColors.Emerald)
                    }
                }
            }
        }

        // Mode-specific browser / setup
        when (st.mode) {
            PlayMode.COACH -> Unit
            PlayMode.BOTS -> BotsHubCard(
                st = st,
                liveCoach = settings.liveCoachEnabled,
                onSelectCategory = vm::setBotCategory,
                onTapBot = { bot ->
                    sheetBot = bot
                    sheetSide = st.sidePreference
                    sheetTimeControl = st.timeControl
                },
                onToggleCoach = { enabled -> vm.updateSettings { it.copy(liveCoachEnabled = enabled) } }
            )
            PlayMode.ENGINE -> EngineSetupCard(st, vm)
            PlayMode.PASS_AND_PLAY -> PassAndPlaySetupCard(st, vm)
        }
        Spacer(Modifier.height(10.dp))
    }

    // Sleek Bot Pre-Game Match Sheet
    val pendingBot = sheetBot
    if (pendingBot != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { sheetBot = null },
            sheetState = sheetState,
            containerColor = ArchonColors.SurfaceElevated
        ) {
            val accent = Color(pendingBot.accentHex)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Image(
                        painter = painterResource(botAvatarRes(pendingBot.id)),
                        contentDescription = pendingBot.name,
                        modifier = Modifier.size(72.dp).clip(CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(pendingBot.name, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${pendingBot.subtitle} • ${if (pendingBot.limitStrength) "Elo ${pendingBot.elo}" else "Max NNUE"} • ${pendingBot.playstyleTag}",
                            fontSize = 12.sp,
                            color = accent,
                            fontWeight = FontWeight.Medium
                        )
                        Text(pendingBot.quote, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Text("Play As", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SidePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = sheetSide == pref,
                            onClick = { sheetSide = pref },
                            label = { Text(pref.label) }
                        )
                    }
                }

                Text("Time Control", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BOT_SHEET_TIME_CONTROLS) { tc ->
                        FilterChip(
                            selected = sheetTimeControl == tc,
                            onClick = { sheetTimeControl = tc },
                            label = { Text(tc.label) }
                        )
                    }
                }

                Button(
                    onClick = {
                        sheetBot = null
                        vm.startBotMatch(pendingBot, sheetSide, sheetTimeControl)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                ) {
                    Text("Start Match vs ${pendingBot.name}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }

    if (st.showDrawOfferDialog) {
        val offerer = if (st.drawOfferedBy == ChessColor.WHITE) st.whitePlayerName else st.blackPlayerName
        val receiver = if (st.drawOfferedBy == ChessColor.WHITE) st.blackPlayerName else st.whitePlayerName
        AlertDialog(
            onDismissRequest = { vm.respondDrawOffer(false) },
            containerColor = ArchonColors.SurfaceElevated,
            title = { Text("Draw Offered", color = ArchonColors.TextPrimary) },
            text = { Text("$offerer offers a draw. Does $receiver accept?", color = ArchonColors.TextSecondary) },
            confirmButton = {
                Button(onClick = { vm.respondDrawOffer(true) }, colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))) {
                    Text("Accept")
                }
            },
            dismissButton = { TextButton(onClick = { vm.respondDrawOffer(false) }) { Text("Decline") } }
        )
    }

    if (st.showResultModal && st.gameResult != null) {
        AlertDialog(
            onDismissRequest = vm::dismissResultModal,
            containerColor = ArchonColors.SurfaceElevated,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        when (st.gameResult) {
                            "1-0" -> "White Wins (1-0)"
                            "0-1" -> "Black Wins (0-1)"
                            else -> "Draw (½-½)"
                        },
                        color = ArchonColors.Gold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(st.resultReason ?: "", style = MaterialTheme.typography.bodySmall)
                }
            },
            text = {
                Text(
                    if (isPassAndPlay) "Send this match straight into Game Review to compare Accuracy % and blunders."
                    else "Inspect key turning points in Game Review or start a rematch.",
                    color = ArchonColors.TextPrimary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(onClick = vm::reviewCurrentBotGame, colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Gold, contentColor = Color(0xFF241B08))) {
                    Text(if (isPassAndPlay) "Review This Match" else "Review Game", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = vm::startNewPlayGame) { Text("Rematch") } }
        )
    }
}

@Composable
private fun BotsHubCard(
    st: PlayState,
    liveCoach: Boolean,
    onSelectCategory: (BotCategory) -> Unit,
    onTapBot: (BotPreset) -> Unit,
    onToggleCoach: (Boolean) -> Unit
) {
    val bots = remember(st.botCategory) { BOT_PRESETS.filter { it.category == st.botCategory } }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(BotCategory.entries) { cat ->
                    FilterChip(
                        selected = st.botCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat.label, fontSize = 11.5.sp) }
                    )
                }
            }
            Text("Tap any bot to choose White / Black / Random & time control.", style = MaterialTheme.typography.bodySmall)
            // Crisp 2-column portrait grid
            for (rowBots in bots.chunked(2)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowBots.forEach { bot ->
                        BotRosterTile(
                            preset = bot,
                            selected = st.activeBot.id == bot.id,
                            onClick = { onTapBot(bot) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowBots.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Live Coach Hints", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = liveCoach, onCheckedChange = onToggleCoach)
            }
        }
    }
}

@Composable
private fun BotRosterTile(
    preset: BotPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(preset.accentHex)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.12f) else ArchonColors.SurfaceElevated)
            .border(1.dp, if (selected) accent.copy(alpha = 0.65f) else ArchonColors.SurfaceBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Image(
            painter = painterResource(botAvatarRes(preset.id)),
            contentDescription = preset.name,
            modifier = Modifier.size(62.dp).clip(CircleShape)
        )
        Text(preset.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = ArchonColors.TextPrimary, maxLines = 1)
        Text(
            "${if (preset.limitStrength) preset.elo else "MAX"} • ${preset.playstyleTag}",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
            maxLines = 1,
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
                Text(if (st.customElo >= 2800) "Unchained" else "Elo ${st.customElo}", fontWeight = FontWeight.SemiBold, color = ArchonColors.Gold)
            }
            Slider(value = st.customElo.toFloat(), onValueChange = { vm.setCustomBotElo(it.toInt()) }, valueRange = 500f..2850f)
            SideAndClockSelector(st, vm)
            Text("Starting Opening", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ENGINE_OPENINGS, key = { it.id }) { op ->
                    FilterChip(
                        selected = st.selectedOpeningId == op.id && st.customFenInput.isBlank(),
                        onClick = { vm.setCustomFenInput(""); vm.setSelectedOpening(op.id) },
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
            FilterChip(selected = st.sidePreference == pref, onClick = { vm.setSidePreference(pref) }, label = { Text(pref.label, fontSize = 12.sp) })
        }
    }
    Text("Time Control", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(TimeControlPreset.entries) { tc ->
            FilterChip(selected = st.timeControl == tc, onClick = { vm.selectTimeControl(tc) }, label = { Text(tc.label, fontSize = 12.sp) })
        }
    }
}

@Composable
private fun PassAndPlaySetupCard(st: PlayState, vm: ArchonViewModel) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Pass & Play (2 Players)", style = MaterialTheme.typography.titleMedium)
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
            Text("Board Orientation", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OrientationMode.entries) { mode ->
                    FilterChip(selected = st.orientationMode == mode, onClick = { vm.setOrientationMode(mode) }, label = { Text(mode.label, fontSize = 12.sp) })
                }
            }
            Text(
                when (st.orientationMode) {
                    OrientationMode.FACE_TO_FACE -> "Tabletop: Black's pieces, name & clock flip 180° for opposite seating."
                    OrientationMode.AUTO_FLIP -> "Auto-Flip: Board turns smoothly after every move."
                    OrientationMode.FIXED -> "Fixed: Standard orientation for side-by-side play."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Text("Dual Chess Clocks", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TimeControlPreset.entries) { tc ->
                    FilterChip(selected = st.timeControl == tc, onClick = { vm.selectTimeControl(tc) }, label = { Text(tc.label, fontSize = 12.sp) })
                }
            }
        }
    }
}
