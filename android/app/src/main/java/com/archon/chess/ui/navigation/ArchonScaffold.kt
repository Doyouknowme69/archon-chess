package com.archon.chess.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.unit.sp
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.screens.AnalysisScreen
import com.archon.chess.ui.screens.BrainSettingsScreen
import com.archon.chess.ui.screens.GameReviewScreen
import com.archon.chess.ui.screens.PasteImportScreen
import com.archon.chess.ui.screens.PlayBotsScreen
import com.archon.chess.ui.theme.ArchonColors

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
            NavigationBar(containerColor = ArchonColors.Surface) {
                AppTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AppTab.PASTE -> Icons.Rounded.ContentPaste
                        AppTab.REVIEW -> Icons.Rounded.Assessment
                        AppTab.PLAY -> Icons.Rounded.SmartToy
                        AppTab.ANALYZE -> Icons.Rounded.Search
                        AppTab.BRAIN -> Icons.Rounded.Tune
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { vm.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ArchonColors.Accent,
                            selectedTextColor = ArchonColors.Accent,
                            indicatorColor = ArchonColors.Accent.copy(alpha = 0.14f),
                            unselectedIconColor = ArchonColors.TextMuted,
                            unselectedTextColor = ArchonColors.TextMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                AppTab.PASTE -> PasteImportScreen(vm)
                AppTab.REVIEW -> GameReviewScreen(vm)
                AppTab.PLAY -> PlayBotsScreen(vm)
                AppTab.ANALYZE -> AnalysisScreen(vm)
                AppTab.BRAIN -> BrainSettingsScreen(vm)
            }
        }
    }
}
