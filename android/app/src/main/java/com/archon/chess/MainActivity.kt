package com.archon.chess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.ArchonSplashOverlay
import com.archon.chess.ui.navigation.ArchonScaffold
import com.archon.chess.ui.theme.ArchonTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ArchonTheme {
                val vm: ArchonViewModel = viewModel()
                var showIntro by rememberSaveable { mutableStateOf(true) }
                Box(modifier = Modifier.fillMaxSize()) {
                    ArchonScaffold(vm)
                    if (showIntro) {
                        ArchonSplashOverlay(onFinished = { showIntro = false })
                    }
                }
            }
        }
    }
}
