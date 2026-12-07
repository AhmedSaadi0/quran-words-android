package com.quranwords.data.remote

import com.quranwords.core.util.BuildInfo
import com.quranwords.domain.model.DatabaseReadiness
import com.quranwords.domain.model.DbInstalledVersion
import com.quranwords.domain.model.DbReleaseInfo
import com.quranwords.domain.model.DbUpdateState
import com.quranwords.domain.model.DownloadError
import com.quranwords.domain.model.DownloadPhase
import com.quranwords.domain.model.DownloadState
import com.quranwords.domain.repository.DatabaseDownloadRepository
import com.quranwords.domain.repository.DatabaseStorage
import com.quranwords.domain.repository.DbCheckResult
import com.quranwords.domain.repository.DbUpdateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DatabaseInstallSessionTest {

    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private class FakeDownloadRepository : DatabaseDownloadRepository {
        var downloads = 0
            private set
        var imports = 0
            private set

        override fun downloadRelease(info: DbReleaseInfo): Flow<DownloadState> = flow {
            downloads++
            emit(DownloadState.Progress(10, 100L, 1000L, 50L, DownloadPhase.DOWNLOAD))
            emit(DownloadState.Completed(info.versionCode, info.versionName))
        }

        override fun importDatabase(uri: String): Flow<DownloadState> = flow {
            imports++
            emit(DownloadState.Completed())
        }
    }

    private class FakeStorage : DatabaseStorage {
        private val _readiness = MutableStateFlow(DatabaseReadiness(true, true))
        override val readiness: StateFlow<DatabaseReadiness> = _readiness
        var deletes = 0
            private set
        var cleanups = 0
            private set

        override suspend fun delete(): Boolean {
            deletes++
            _readiness.value = _readiness.value.copy(isReady = false, generation = _readiness.value.generation + 1)
            return true
        }

        override suspend fun cleanupTemps() {
            cleanups++
        }
    }

    private class FakeUpdateRepository(
        private val latest: DbCheckResult<DbReleaseInfo> = DbCheckResult.Success(
            DbReleaseInfo(2, "v2", "https://x/db.zip")
        )
    ) : DbUpdateRepository {
        var installed = DbInstalledVersion(1, "v1")
        var dismissed = 0
        override suspend fun getInstalledVersion(): DbInstalledVersion = installed
        override suspend fun setInstalledVersion(code: Int, name: String) {
            installed = DbInstalledVersion(code, name)
        }
        override suspend fun getDismissedVersionCode(): Int = dismissed
        override suspend fun setDismissedVersionCode(code: Int) {
            dismissed = code
        }
        override suspend fun getLatestRelease(): DbCheckResult<DbReleaseInfo> = latest
        override suspend fun checkForUpdate(): DbCheckResult<DbUpdateState> =
            DbCheckResult.Success(DbUpdateState.Unknown)
    }

    private class FakeLauncher(private val available: Boolean = true) : DatabaseDownloadServiceLauncher {
        var starts = 0
            private set
        var stops = 0
            private set
        override fun start(): Boolean {
            starts++
            return available
        }
        override fun stop() {
            stops++
        }
    }

    private fun session(
        dispatcher: UnconfinedTestDispatcher,
        download: FakeDownloadRepository = FakeDownloadRepository(),
        update: FakeUpdateRepository = FakeUpdateRepository(),
        storage: FakeStorage = FakeStorage(),
        launcher: FakeLauncher = FakeLauncher(),
        appVersionCode: Int = 100
    ): DatabaseInstallSessionImpl {
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        scopes += scope
        return DatabaseInstallSessionImpl(
            scope,
            download,
            update,
            storage,
            BuildInfo("1.0", "14", "en", appVersionCode = appVersionCode),
            launcher
        )
    }

    @Test
    fun download_completes_under_the_app_scope_and_persists_the_version() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val download = FakeDownloadRepository()
        val update = FakeUpdateRepository()
        val launcher = FakeLauncher()
        val session = session(dispatcher, download, update, launcher = launcher)

        session.startDownload()
        testScheduler.advanceUntilIdle()

        assertEquals(1, download.downloads)
        assertEquals(DownloadState.Completed(2, "v2"), session.state.value.download)
        assertEquals(DbInstalledVersion(2, "v2"), session.state.value.installed)
        assertEquals(1, launcher.starts)
        // The service must post the result notification itself; the session never stops it early.
        assertEquals(0, launcher.stops)
    }

    @Test
    fun manifest_failure_and_app_gate_end_in_explicit_errors() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val failingManifest = session(
            dispatcher,
            update = FakeUpdateRepository(latest = DbCheckResult.Error("boom"))
        )
        failingManifest.startDownload()
        testScheduler.advanceUntilIdle()
        val manifestError = failingManifest.state.value.download as DownloadState.Error
        assertEquals(DownloadError.MANIFEST_FAILED, manifestError.error)

        val gatedDownload = FakeDownloadRepository()
        val gated = session(
            dispatcher,
            download = gatedDownload,
            update = FakeUpdateRepository(
                latest = DbCheckResult.Success(
                    DbReleaseInfo(9, "v9", "https://x/db.zip", minAppVersionCode = 200)
                )
            ),
            appVersionCode = 100
        )
        gated.startDownload()
        testScheduler.advanceUntilIdle()
        val gate = gated.state.value.download as DownloadState.Error
        assertEquals(DownloadError.APP_UPDATE_REQUIRED, gate.error)
        assertEquals(0, gatedDownload.downloads)
    }

    @Test
    fun cancel_marks_the_session_cancelled_and_stops_the_service() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val launcher = FakeLauncher()
        val session = session(dispatcher, launcher = launcher)

        session.startDownload()
        session.cancel()
        assertEquals(DownloadState.Cancelled, session.state.value.download)
        assertEquals(1, launcher.stops)
    }

    @Test
    fun delete_resets_version_and_readiness_and_import_marks_version_unknown() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val storage = FakeStorage()
        val update = FakeUpdateRepository()
        val session = session(dispatcher, storage = storage, update = update)
        testScheduler.advanceUntilIdle()

        session.deleteDatabase()
        testScheduler.advanceUntilIdle()
        assertEquals(1, storage.deletes)
        assertFalse(session.state.value.isReady)
        assertEquals(DbInstalledVersion(0, ""), session.state.value.installed)
        assertEquals(0, update.dismissed)

        session.importDatabase("content://picked/db")
        testScheduler.advanceUntilIdle()
        assertEquals(DownloadState.Completed(), session.state.value.download)
        assertEquals(DbInstalledVersion(0, ""), session.state.value.installed)
    }

    @Test
    fun refused_foreground_service_keeps_the_download_running_in_process() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val download = FakeDownloadRepository()
        val session = session(dispatcher, download, launcher = FakeLauncher(available = false))
        session.startDownload()
        testScheduler.advanceUntilIdle()

        assertTrue(session.state.value.backgroundLimited)
        assertEquals(1, download.downloads)
        assertEquals(DownloadState.Completed(2, "v2"), session.state.value.download)
    }
}
