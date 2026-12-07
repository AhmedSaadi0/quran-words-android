package com.quranwords.domain.repository

import com.quranwords.domain.model.DatabaseInstallState
import kotlinx.coroutines.flow.StateFlow

/**
 * App-scoped install session (Decision #54). Work starts here, not in a
 * ViewModel, so leaving a screen never cancels a 118 MB download.
 */
interface DatabaseInstallRepository {
    val state: StateFlow<DatabaseInstallState>

    /** Resolves the latest manifest, applies the app-version gate, downloads. */
    fun startDownload()

    /** Installs a user-picked `.db`/`.zip`; version becomes "unknown" (code 0). */
    fun importDatabase(uri: String)

    /** Cancels any active job, then deletes the corpus, sidecars and temp files. */
    fun deleteDatabase()

    fun cancel()
}
