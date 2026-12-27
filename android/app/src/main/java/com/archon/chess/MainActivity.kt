package com.archon.chess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.navigation.ArchonScaffold
import com.archon.chess.ui.theme.ArchonTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ArchonTheme {
                val vm: ArchonViewModel = viewModel()
                ArchonScaffold(vm)
            }
        }
    }
}
