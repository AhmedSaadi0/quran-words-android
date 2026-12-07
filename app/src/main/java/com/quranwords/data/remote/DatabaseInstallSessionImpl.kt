package com.quranwords.data.remote

import android.util.Log
import com.quranwords.core.di.ApplicationScope
import com.quranwords.core.util.BuildInfo
import com.quranwords.domain.model.DatabaseInstallState
import com.quranwords.domain.model.DbInstalledVersion
import com.quranwords.domain.model.DownloadError
import com.quranwords.domain.model.DownloadState
import com.quranwords.domain.model.requiresNewerApp
import com.quranwords.domain.repository.DatabaseDownloadRepository
import com.quranwords.domain.repository.DatabaseInstallRepository
import com.quranwords.domain.repository.DatabaseStorage
import com.quranwords.domain.repository.DbCheckResult
import com.quranwords.domain.repository.DbUpdateRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * App-scoped install session (Decision #54). The cold download flow is
 * collected here, under [ApplicationScope], so leaving a screen never cancels
 * the transfer. The foreground service only mirrors [state].
 */
@Singleton
class DatabaseInstallSessionImpl @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val downloadRepository: DatabaseDownloadRepository,
    private val dbUpdateRepository: DbUpdateRepository,
    private val dbStorage: DatabaseStorage,
    private val buildInfo: BuildInfo,
    private val serviceLauncher: DatabaseDownloadServiceLauncher
) : DatabaseInstallRepository {

    private val _state = MutableStateFlow(DatabaseInstallState())
    override val state: StateFlow<DatabaseInstallState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        scope.launch {
            dbStorage.readiness.collect { readiness ->
                _state.update {
                    it.copy(
                        isReady = readiness.isReady,
                        initialized = readiness.initialized,
                        generation = readiness.generation
                    )
                }
            }
        }
        scope.launch { refreshInstalled() }
    }

    override fun startDownload() {
        if (job?.isActive == true || _state.value.isDeleting) return
        val serviceStarted = serviceLauncher.start()
        _state.update {
            it.copy(
                backgroundLimited = !serviceStarted,
                download = DownloadState.Progress(0, 0L, 0L, 0)
            )
        }
        job = scope.launch {
            try {
                val info = when (val result = dbUpdateRepository.getLatestRelease()) {
                    is DbCheckResult.Success -> result.data
                    is DbCheckResult.Error -> {
                        _state.update {
                            it.copy(download = DownloadState.Error(DownloadError.MANIFEST_FAILED, result.message))
                        }
                        return@launch
                    }
                }
                if (info.requiresNewerApp(buildInfo.appVersionCode)) {
                    _state.update {
                        it.copy(download = DownloadState.Error(DownloadError.APP_UPDATE_REQUIRED))
                    }
                    return@launch
                }
                downloadRepository.downloadRelease(info).collect { download ->
                    if (download is DownloadState.Completed && download.versionCode > 0) {
                        writeInstalled(DbInstalledVersion(download.versionCode, download.versionName))
                    }
                    _state.update { it.copy(download = download) }
                }
                if (_state.value.download is DownloadState.Progress ||
                    _state.value.download is DownloadState.Extracting
                ) {
                    // The flow ended without a terminal state — never leave a ghost spinner.
                    _state.update { it.copy(download = DownloadState.Error(DownloadError.UNKNOWN)) }
                }
            } finally {
                if (job === currentCoroutineContext()[Job]) job = null
                refreshInstalled()
            }
        }
    }

    override fun importDatabase(uri: String) {
        if (job?.isActive == true || _state.value.isDeleting) return
        val serviceStarted = serviceLauncher.start()
        _state.update {
            it.copy(
                backgroundLimited = !serviceStarted,
                download = DownloadState.Progress(0, 0L, 0L, 0)
            )
        }
        job = scope.launch {
            try {
                downloadRepository.importDatabase(uri).collect { download ->
                    _state.update { it.copy(download = download) }
                }
                if (_state.value.download is DownloadState.Completed) {
                    // A hand-picked file carries no version metadata (Decision #4).
                    writeInstalled(DbInstalledVersion(0, ""))
                    dbUpdateRepository.setDismissedVersionCode(0)
                } else if (_state.value.download is DownloadState.Progress ||
                    _state.value.download is DownloadState.Extracting
                ) {
                    _state.update { it.copy(download = DownloadState.Error(DownloadError.UNKNOWN)) }
                }
            } finally {
                if (job === currentCoroutineContext()[Job]) job = null
                refreshInstalled()
            }
        }
    }

    override fun deleteDatabase() {
        val active = job
        job = null
        _state.update { it.copy(download = DownloadState.Idle, isDeleting = true) }
        scope.launch {
            try {
                active?.cancelAndJoin()
                serviceLauncher.stop()
                dbStorage.delete()
                writeInstalled(DbInstalledVersion(0, ""))
                dbUpdateRepository.setDismissedVersionCode(0)
                refreshInstalled()
            } finally {
                _state.update { it.copy(isDeleting = false) }
            }
        }
    }

    override fun cancel() {
        val active = job
        job = null
        _state.update { it.copy(download = DownloadState.Cancelled) }
        serviceLauncher.stop()
        scope.launch {
            active?.cancelAndJoin()
            dbStorage.cleanupTemps()
        }
    }

    private suspend fun refreshInstalled() {
        _state.update { it.copy(installed = dbUpdateRepository.getInstalledVersion()) }
    }

    @Suppress("TooGenericExceptionCaught") // DataStore write failure must not kill the install job.
    private suspend fun writeInstalled(version: DbInstalledVersion) {
        try {
            dbUpdateRepository.setInstalledVersion(version.versionCode, version.versionName)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to persist installed DB version", e)
        }
    }

    private companion object {
        const val TAG = "DatabaseInstallSession"
    }
}
