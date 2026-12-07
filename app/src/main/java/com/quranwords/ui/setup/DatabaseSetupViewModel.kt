package com.quranwords.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.quranwords.domain.model.DbReleaseInfo
import com.quranwords.domain.model.DownloadError
import com.quranwords.domain.model.DownloadPhase
import com.quranwords.domain.model.DownloadState
import com.quranwords.domain.repository.DatabaseInstallRepository
import com.quranwords.domain.repository.DbCheckResult
import com.quranwords.domain.repository.DbUpdateRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Stateful shell for the database section. Download work lives in the
 * app-scoped [DatabaseInstallRepository] (Decision #54); this ViewModel only
 * maps its state and runs the manual manifest check.
 */
@HiltViewModel
class DatabaseSetupViewModel @Inject constructor(
    private val installRepository: DatabaseInstallRepository,
    private val dbUpdateRepository: DbUpdateRepository
) : ViewModel() {

    private val _latestRelease = MutableStateFlow<DbReleaseInfo?>(null)
    private val _isCheckingUpdate = MutableStateFlow(false)
    private val _manifestError = MutableStateFlow<String?>(null)
    private val _importDialogVisible = MutableStateFlow(false)
    private val _releaseNotesExpanded = MutableStateFlow(false)
    private val _deleteDialogVisible = MutableStateFlow(false)

    private data class InstallCore(
        val latestRelease: DbReleaseInfo?,
        val isCheckingUpdate: Boolean,
        val manifestError: String?,
        val importDialogVisible: Boolean,
        val releaseNotesExpanded: Boolean
    )

    val uiState: StateFlow<SetupUiState> = run {
        val local = combine(
            _latestRelease,
            _isCheckingUpdate,
            _manifestError,
            _importDialogVisible,
            _releaseNotesExpanded
        ) { latest, checking, error, importDialog, notes ->
            InstallCore(latest, checking, error, importDialog, notes)
        }
        combine(installRepository.state, local, _deleteDialogVisible) { install, core, deleteDialog ->
            SetupUiState(
                // A finished download is represented by the installed state, not a
                // stale success card when the screen is reopened (Decision #54).
                download = if (install.download is DownloadState.Completed && install.isReady) {
                    SetupDownload.Idle
                } else {
                    install.download.toUi()
                },
                latestRelease = core.latestRelease,
                installedVersion = install.installed,
                isReady = install.isReady,
                backgroundLimited = install.backgroundLimited,
                isDeleting = install.isDeleting,
                isCheckingUpdate = core.isCheckingUpdate,
                manifestError = core.manifestError,
                importDialogVisible = core.importDialogVisible,
                releaseNotesExpanded = core.releaseNotesExpanded,
                deleteDialogVisible = deleteDialog
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SetupUiState())

    fun onEvent(event: SetupEvent) {
        when (event) {
            SetupEvent.StartDownload -> installRepository.startDownload()
            SetupEvent.CancelDownload -> installRepository.cancel()
            SetupEvent.DeleteDatabase -> installRepository.deleteDatabase()
            SetupEvent.CheckForUpdate -> checkForUpdate()
            is SetupEvent.ImportDatabase -> installRepository.importDatabase(event.uri.toString())
            is SetupEvent.SetImportDialogVisible -> _importDialogVisible.value = event.visible
            is SetupEvent.SetReleaseNotesExpanded -> _releaseNotesExpanded.value = event.expanded
            is SetupEvent.SetDeleteDialogVisible -> _deleteDialogVisible.value = event.visible
        }
    }

    fun checkForUpdate() {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            _manifestError.value = null
            try {
                when (val r = dbUpdateRepository.getLatestRelease()) {
                    is DbCheckResult.Success -> _latestRelease.value = r.data
                    is DbCheckResult.Error -> _manifestError.value = r.message
                }
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    private fun DownloadState.toUi(): SetupDownload = when (this) {
        DownloadState.Idle -> SetupDownload.Idle
        is DownloadState.Progress -> SetupDownload.Progress(
            percentage = percentage,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speedKbps = speedKbps,
            isExtractPhase = phase == DownloadPhase.EXTRACT
        )
        is DownloadState.Extracting -> SetupDownload.Extracting(percentage)
        is DownloadState.Completed -> SetupDownload.Completed(versionCode, versionName)
        is DownloadState.Error -> SetupDownload.Error(error.toUi(), detail)
        DownloadState.Cancelled -> SetupDownload.Idle
    }

    private fun DownloadError.toUi(): SetupError = when (this) {
        DownloadError.NETWORK -> SetupError.NETWORK
        DownloadError.NOT_ZIP -> SetupError.NOT_ZIP
        DownloadError.CHECKSUM_MISMATCH -> SetupError.CHECKSUM_MISMATCH
        DownloadError.EXTRACT_FAILED -> SetupError.EXTRACT_FAILED
        DownloadError.INVALID_DB -> SetupError.INVALID_DB
        DownloadError.INCOMPLETE_FILE -> SetupError.INCOMPLETE_FILE
        DownloadError.INSTALL_FAILED -> SetupError.INSTALL_FAILED
        DownloadError.BAD_PICK -> SetupError.BAD_PICK
        DownloadError.IMPORT_FAILED -> SetupError.IMPORT_FAILED
        DownloadError.MANIFEST_FAILED -> SetupError.MANIFEST_FAILED
        DownloadError.APP_UPDATE_REQUIRED -> SetupError.APP_UPDATE_REQUIRED
        DownloadError.UNKNOWN -> SetupError.UNKNOWN
    }
}
