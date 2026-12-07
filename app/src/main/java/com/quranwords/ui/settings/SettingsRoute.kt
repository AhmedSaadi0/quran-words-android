package com.quranwords.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quranwords.ui.components.database.rememberDownloadStarter
import com.quranwords.ui.setup.DatabaseSetupViewModel
import com.quranwords.ui.setup.DeleteDatabaseDialog
import com.quranwords.ui.setup.SetupEvent
import com.quranwords.ui.setup.SetupImportDialog

/**
 * Stateful entry point: theme/language/reading prefs through [SettingsViewModel]
 * and the corpus section through [DatabaseSetupViewModel]. Both read shared
 * app-level state, so no value is duplicated.
 */
@Composable
fun SettingsRoute(
    onNavigateBack: () -> Unit,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    databaseViewModel: DatabaseSetupViewModel = hiltViewModel()
) {
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val databaseState by databaseViewModel.uiState.collectAsStateWithLifecycle()

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) databaseViewModel.onEvent(SetupEvent.ImportDatabase(uri))
    }

    val startDownload = rememberDownloadStarter {
        databaseViewModel.onEvent(SetupEvent.StartDownload)
    }

    LaunchedEffect(Unit) { databaseViewModel.checkForUpdate() }

    SettingsScreen(
        uiState = uiState,
        databaseState = databaseState,
        onEvent = settingsViewModel::onEvent,
        onDatabaseEvent = { event ->
            if (event == SetupEvent.StartDownload) startDownload()
            else databaseViewModel.onEvent(event)
        },
        onPickImportFile = { importPicker.launch(arrayOf("*/*")) },
        onNavigateBack = onNavigateBack
    )

    if (databaseState.importDialogVisible) {
        SetupImportDialog(
            onDismiss = { databaseViewModel.onEvent(SetupEvent.SetImportDialogVisible(false)) },
            onPickFile = { importPicker.launch(arrayOf("*/*")) }
        )
    }

    if (databaseState.deleteDialogVisible) {
        DeleteDatabaseDialog(
            onConfirm = {
                databaseViewModel.onEvent(SetupEvent.SetDeleteDialogVisible(false))
                databaseViewModel.onEvent(SetupEvent.DeleteDatabase)
            },
            onDismiss = { databaseViewModel.onEvent(SetupEvent.SetDeleteDialogVisible(false)) }
        )
    }
}
