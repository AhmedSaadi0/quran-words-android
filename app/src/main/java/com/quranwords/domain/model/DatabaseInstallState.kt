package com.quranwords.domain.model

/**
 * Single app-level view of the corpus install machine (Decision #54): the
 * download runs in an app scope, so every screen and the foreground service
 * read the same state.
 */
data class DatabaseInstallState(
    val download: DownloadState = DownloadState.Idle,
    val installed: DbInstalledVersion = DbInstalledVersion(),
    val isReady: Boolean = false,
    val initialized: Boolean = false,
    val generation: Int = 0,
    /** True while the delete job tears down the file; blocks new starts. */
    val isDeleting: Boolean = false,
    /** True when Android refused to start the FGS; the job still runs in-process. */
    val backgroundLimited: Boolean = false
)
