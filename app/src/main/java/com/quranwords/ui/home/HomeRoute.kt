package com.quranwords.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quranwords.domain.model.DbUpdateState
import com.quranwords.ui.appstate.DbUpdateViewModel

/**
 * Stateful entry point: the ONLY layer aware of the home ViewModels. Settings
 * is a full destination now (Decision #56), so this route only delegates.
 */
@Composable
fun HomeRoute(
    onNavigateToSurahIndex: () -> Unit,
    onNavigateToSurahDetail: (Int, Int) -> Unit,
    onNavigateToRoots: () -> Unit,
    onNavigateToRootDetail: (Int) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToGuide: () -> Unit,
    onNavigateToSetup: () -> Unit,
    onNavigateToBookmarks: () -> Unit = {},
    onOpenSettings: () -> Unit,
    homeViewModel: HomeViewModel = hiltViewModel(),
    dbUpdateViewModel: DbUpdateViewModel = hiltViewModel()
) {
    val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by dbUpdateViewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isDbReady) {
        if (uiState.isDbReady) dbUpdateViewModel.checkOnce()
    }

    HomeScreen(
        uiState = uiState,
        updateState = updateState,
        onOpenSettings = onOpenSettings,
        onNavigateToSurahIndex = onNavigateToSurahIndex,
        onNavigateToSurahDetail = onNavigateToSurahDetail,
        onNavigateToRoots = onNavigateToRoots,
        onNavigateToRootDetail = onNavigateToRootDetail,
        onNavigateToSearch = onNavigateToSearch,
        onNavigateToGuide = onNavigateToGuide,
        onNavigateToSetup = onNavigateToSetup,
        onNavigateToBookmarks = onNavigateToBookmarks,
        onDismissUpdate = { available ->
            when (available) {
                is DbUpdateState.UpdateAvailable -> dbUpdateViewModel.dismiss(available.info)
                else -> Unit
            }
        },
        onRetryDbCheck = { dbUpdateViewModel.checkOnce() }
    )
}
