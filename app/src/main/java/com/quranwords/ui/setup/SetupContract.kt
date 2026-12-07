package com.quranwords.ui.setup

import com.quranwords.domain.model.DbInstalledVersion
import com.quranwords.domain.model.DbReleaseInfo

/**
 * UI mirror of the download machine (P1-1). The ViewModel maps the domain
 * [com.quranwords.domain.model.DownloadState] 1:1 onto [SetupDownload].
 */
sealed interface SetupDownload {
    data object Idle : SetupDownload
    data class Progress(
        val percentage: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedKbps: Long,
        val isExtractPhase: Boolean
    ) : SetupDownload
    data class Extracting(val percentage: Int) : SetupDownload
    data class Completed(val versionCode: Int = 0, val versionName: String = "") : SetupDownload
    data class Error(val error: SetupError, val detail: String?) : SetupDownload
}

enum class SetupError {
    NETWORK,
    NOT_ZIP,
    CHECKSUM_MISMATCH,
    EXTRACT_FAILED,
    INVALID_DB,
    INCOMPLETE_FILE,
    INSTALL_FAILED,
    BAD_PICK,
    IMPORT_FAILED,
    MANIFEST_FAILED,
    APP_UPDATE_REQUIRED,
    UNKNOWN
}

data class SetupUiState(
    val download: SetupDownload = SetupDownload.Idle,
    val latestRelease: DbReleaseInfo? = null,
    val installedVersion: DbInstalledVersion = DbInstalledVersion(),
    /** File readiness from the app-scoped session (Decision #55). */
    val isReady: Boolean = false,
    /** Android refused the FGS; the job still runs while the app is alive. */
    val backgroundLimited: Boolean = false,
    val isDeleting: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    /** Failure of the manual "check for update" action, with Retry in the UI. */
    val manifestError: String? = null,
    val importDialogVisible: Boolean = false,
    val releaseNotesExpanded: Boolean = false,
    val deleteDialogVisible: Boolean = false
) {
    val isBusy: Boolean
        get() = download is SetupDownload.Progress || download is SetupDownload.Extracting
}

sealed interface SetupEvent {
    data object StartDownload : SetupEvent
    data object CancelDownload : SetupEvent
    data object DeleteDatabase : SetupEvent
    data object CheckForUpdate : SetupEvent
    data class ImportDatabase(val uri: android.net.Uri) : SetupEvent
    data class SetImportDialogVisible(val visible: Boolean) : SetupEvent
    data class SetReleaseNotesExpanded(val expanded: Boolean) : SetupEvent
    data class SetDeleteDialogVisible(val visible: Boolean) : SetupEvent
}
