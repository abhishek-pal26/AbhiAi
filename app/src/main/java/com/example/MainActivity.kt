package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.configureAppCheck
import com.example.ui.MainWorkspaceScreen
import com.example.ui.WorkspaceViewModel
import com.example.ui.theme.AbhiFlowTheme

class MainActivity : ComponentActivity() {
    private val workspaceViewModel: WorkspaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val state by workspaceViewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = state.darkThemeOverride ?: isSystemInDarkTheme()
            AbhiFlowTheme(darkTheme = darkTheme) {
                MainWorkspaceScreen(viewModel = workspaceViewModel)
            }
        }
    }
}
