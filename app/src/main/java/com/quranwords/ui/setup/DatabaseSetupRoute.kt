package com.quranwords.ui.setup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quranwords.ui.components.database.rememberDownloadStarter

/**
 * Stateful entry point: the ONLY layer aware of the ViewModel and the
 * document-picker platform boundary.
 */
@Composable
fun DatabaseSetupRoute(
    onNavigateBack: () -> Unit,
    viewModel: DatabaseSetupViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onEvent(SetupEvent.ImportDatabase(uri))
        }
    }

    val startDownload = rememberDownloadStarter {
        viewModel.onEvent(SetupEvent.StartDownload)
    }

    LaunchedEffect(Unit) {
        viewModel.onEvent(SetupEvent.CheckForUpdate)
    }

    DatabaseSetupScreen(
        uiState = uiState,
        onEvent = { event ->
            if (event == SetupEvent.StartDownload) startDownload() else viewModel.onEvent(event)
        },
        onPickImportFile = { importPicker.launch(arrayOf("*/*")) },
        onNavigateBack = onNavigateBack
    )
}