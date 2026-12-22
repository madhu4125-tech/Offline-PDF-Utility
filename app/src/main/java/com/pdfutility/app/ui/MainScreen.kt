package com.pdfutility.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfutility.app.ui.components.ProcessingOverlay
import com.pdfutility.app.ui.components.SuccessDialog
import com.pdfutility.app.ui.screens.MergeScreen
import com.pdfutility.app.ui.screens.OrganizeScreen
import com.pdfutility.app.ui.screens.SecurityScreen
import com.pdfutility.app.ui.screens.ToolsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: PdfViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.errorMessage) {
        val msg = state.errorMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Offline PDF Utility") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                PdfTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        PdfTab.MERGE -> Icons.Default.MergeType
                        PdfTab.ORGANIZE -> Icons.Default.GridView
                        PdfTab.TOOLS -> Icons.Default.Build
                        PdfTab.SECURITY -> Icons.Default.Lock
                    }
                    NavigationBarItem(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.title) },
                        label = { Text(tab.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.activeTab) {
                PdfTab.MERGE -> MergeScreen(state, viewModel)
                PdfTab.ORGANIZE -> OrganizeScreen(state, viewModel)
                PdfTab.TOOLS -> ToolsScreen(state, viewModel)
                PdfTab.SECURITY -> SecurityScreen(state, viewModel)
            }

            if (state.isProcessing) {
                ProcessingOverlay(label = state.processingLabel)
            }

            if (state.lastSavedUri != null && state.lastSavedFileName != null) {
                SuccessDialog(
                    fileName = state.lastSavedFileName!!,
                    fileUri = state.lastSavedUri!!,
                    onDismiss = { viewModel.dismissSuccessDialog() }
                )
            }
        }
    }
}
