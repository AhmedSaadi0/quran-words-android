package com.quranwords.ui

import com.quranwords.domain.model.DatabaseInstallState
import com.quranwords.domain.model.DbInstalledVersion
import com.quranwords.domain.model.DbReleaseInfo
import com.quranwords.domain.model.DbUpdateState
import com.quranwords.domain.model.DownloadPhase
import com.quranwords.domain.model.DownloadState
import com.quranwords.domain.repository.DatabaseInstallRepository
import com.quranwords.domain.repository.DbCheckResult as RepoCheckResult
import com.quranwords.domain.repository.DbUpdateRepository
import com.quranwords.ui.setup.DatabaseSetupViewModel
import com.quranwords.ui.setup.SetupDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DatabaseSetupViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private class FakeInstallRepository : DatabaseInstallRepository {
        private val _state = MutableStateFlow(DatabaseInstallState())
        override val state: StateFlow<DatabaseInstallState> = _state

        var started = false
        var cancelled = false

        override fun startDownload() {
            started = true
            _state.value = _state.value.copy(
                download = DownloadState.Progress(10, 100L, 1000L, 50L, DownloadPhase.DOWNLOAD)
            )
            _state.value = _state.value.copy(
                download = DownloadState.Completed(2, "v2"),
                installed = DbInstalledVersion(2, "v2"),
                isReady = true
            )
        }

        override fun importDatabase(uri: String) {
            _state.value = _state.value.copy(
                download = DownloadState.Completed(),
                installed = DbInstalledVersion(0, ""),
                isReady = true
            )
        }

        override fun deleteDatabase() {
            _state.value = DatabaseInstallState()
        }

        override fun cancel() {
            cancelled = true
            _state.value = _state.value.copy(download = DownloadState.Cancelled)
        }
    }

    private class FakeUpdateRepository : DbUpdateRepository {
        var fail = false
        override suspend fun getInstalledVersion(): DbInstalledVersion = DbInstalledVersion(1, "v1")
        override suspend fun setInstalledVersion(code: Int, name: String) = Unit
        override suspend fun getDismissedVersionCode(): Int = 0
        override suspend fun setDismissedVersionCode(code: Int) = Unit
        override suspend fun getLatestRelease(): RepoCheckResult<DbReleaseInfo> =
            if (fail) RepoCheckResult.Error("manifest boom") else RepoCheckResult.Success(
                DbReleaseInfo(2, "v2", "https://x/db.zip", minAppVersionCode = 200)
            )
        override suspend fun checkForUpdate(): RepoCheckResult<DbUpdateState> =
            RepoCheckResult.Success(DbUpdateState.Unknown)
    }

    private fun viewModel(
        install: FakeInstallRepository = FakeInstallRepository(),
        update: FakeUpdateRepository = FakeUpdateRepository()
    ) = DatabaseSetupViewModel(install, update)

    @Test
    fun session_progress_and_completion_map_to_ui_without_data_types() = runTest {
        val install = FakeInstallRepository()
        val vm = viewModel(install)
        vm.onEvent(com.quranwords.ui.setup.SetupEvent.StartDownload)
        advanceUntilIdle()

        assertTrue(install.started)
        val state = vm.uiState.value
        // A finished install is represented by readiness + version, not a stale card.
        assertEquals(SetupDownload.Idle, state.download)
        assertEquals(DbInstalledVersion(2, "v2"), state.installedVersion)
        assertTrue(state.isReady)
    }

    @Test
    fun manifest_check_error_is_exposed_and_retry_clears_it() = runTest {
        val update = FakeUpdateRepository().apply { fail = true }
        val vm = viewModel(update = update)

        vm.onEvent(com.quranwords.ui.setup.SetupEvent.CheckForUpdate)
        advanceUntilIdle()
        assertEquals("manifest boom", vm.uiState.value.manifestError)

        update.fail = false
        vm.onEvent(com.quranwords.ui.setup.SetupEvent.CheckForUpdate)
        advanceUntilIdle()
        assertNull(vm.uiState.value.manifestError)
    }

    @Test
    fun cancel_is_forwarded_to_the_session() = runTest {
        val install = FakeInstallRepository()
        val vm = viewModel(install)
        vm.onEvent(com.quranwords.ui.setup.SetupEvent.CancelDownload)
        advanceUntilIdle()
        assertTrue(install.cancelled)
    }
}
