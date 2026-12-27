package com.archon.chess.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.screens.AnalysisScreen
import com.archon.chess.ui.screens.BrainSettingsScreen
import com.archon.chess.ui.screens.GameReviewScreen
import com.archon.chess.ui.screens.HomeScreen
import com.archon.chess.ui.screens.OpeningCoursesScreen
import com.archon.chess.ui.screens.PlayBotsScreen
import com.archon.chess.ui.screens.PuzzlesScreen
import com.archon.chess.ui.screens.YourMistakesScreen
import com.archon.chess.ui.theme.ArchonColors

private val BOTTOM_TABS = listOf(AppTab.HOME, AppTab.PLAY, AppTab.PUZZLES, AppTab.OPENINGS, AppTab.REVIEW)

@Composable
fun ArchonScaffold(vm: ArchonViewModel) {
    val selectedTab by vm.selectedTab.collectAsState()
    val banner by vm.statusBanner.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        val msg = banner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearBanner()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ArchonColors.Bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(ArchonColors.SurfaceBorder))
                NavigationBar(containerColor = ArchonColors.Surface, tonalElevation = 0.dp) {
                    BOTTOM_TABS.forEach { tab ->
                        val icon = when (tab) {
                            AppTab.HOME -> Icons.Rounded.Home
                            AppTab.PLAY -> Icons.Rounded.SmartToy
                            AppTab.PUZZLES -> Icons.Rounded.Extension
                            AppTab.OPENINGS -> Icons.Rounded.MenuBook
                            AppTab.REVIEW -> Icons.Rounded.Assessment
                            else -> Icons.Rounded.Home
                        }
                        val isSelected = selectedTab == tab ||
                            (tab == AppTab.HOME && (selectedTab == AppTab.ANALYZE || selectedTab == AppTab.BRAIN || selectedTab == AppTab.MISTAKES))
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { vm.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 10.5.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ArchonColors.Gold,
                                selectedTextColor = ArchonColors.Gold,
                                indicatorColor = ArchonColors.Gold.copy(alpha = 0.14f),
                                unselectedIconColor = ArchonColors.TextMuted,
                                unselectedTextColor = ArchonColors.TextMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    (fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) +
                        slideInVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) { it / 16 })
                        .togetherWith(fadeOut(tween(110)))
                },
                label = "editorialTabSwitch"
            ) { tab ->
                when (tab) {
                    AppTab.HOME -> HomeScreen(vm)
                    AppTab.PLAY -> PlayBotsScreen(vm)
                    AppTab.PUZZLES -> PuzzlesScreen(vm)
                    AppTab.OPENINGS -> OpeningCoursesScreen(vm)
                    AppTab.REVIEW -> GameReviewScreen(vm)
                    AppTab.BRAIN -> BrainSettingsScreen(vm)
                    AppTab.ANALYZE -> AnalysisScreen(vm)
                    AppTab.MISTAKES -> YourMistakesScreen(vm)
                }
            }
        }
    }
}
