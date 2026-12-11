package com.quranwords.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.quranwords.R
import com.quranwords.ui.theme.ShapeSmall

/**
 * Database status, progress and actions — the single surface shared by the
 * first-run Setup screen and the Settings database section (Decision #56).
 */
@Composable
fun DatabaseStatusSection(
    uiState: SetupUiState,
    onEvent: (SetupEvent) -> Unit,
    modifier: Modifier = Modifier,
    onPickImportFile: (() -> Unit)? = null,
    onRequestDelete: (() -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val actionsEnabled = !uiState.isBusy && !uiState.isDeleting
        VersionStatusCard(
            installedCode = uiState.installedVersion.versionCode,
            installedName = uiState.installedVersion.versionName,
            latestRelease = uiState.latestRelease,
            isReady = uiState.isReady,
            isChecking = uiState.isCheckingUpdate,
            manifestError = uiState.manifestError,
            showNotes = uiState.releaseNotesExpanded,
            onToggleNotes = { onEvent(SetupEvent.SetReleaseNotesExpanded(!uiState.releaseNotesExpanded)) },
            onCheckClick = { onEvent(SetupEvent.CheckForUpdate) }
        )

        if (uiState.backgroundLimited && uiState.isBusy) {
            Text(
                text = stringResource(R.string.db_background_limited),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("db_background_limited")
            )
        }

        SetupDownloadStates(
            state = uiState.download,
            latestRelease = uiState.latestRelease,
            installedVersion = uiState.installedVersion,
            isReady = uiState.isReady,
            onEvent = onEvent,
            onNavigateBack = onNavigateBack,
            enabled = actionsEnabled
        )

        if (actionsEnabled && onPickImportFile != null) {
            OutlinedButton(
                onClick = onPickImportFile,
                shape = ShapeSmall,
                modifier = Modifier.fillMaxWidth().testTag("import_db_button")
            ) { Text(stringResource(R.string.db_import_title)) }
        }

        if (uiState.isReady && actionsEnabled && onRequestDelete != null) {
            OutlinedButton(
                onClick = onRequestDelete,
                shape = ShapeSmall,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth().testTag("delete_db_button")
            ) { Text(stringResource(R.string.db_delete_action)) }
        }
    }
}
