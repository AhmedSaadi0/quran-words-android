package com.quranwords.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Stateful entry point: the ONLY layer aware of the ViewModel. Collects
 * [SearchViewModel.uiState] once; navigation stays screen callbacks.
 */
@Composable
fun SearchRoute(
    autoFocus: Boolean = false,
    onNavigateBack: () -> Unit,
    onNavigateToRootDetail: (Int) -> Unit,
    onNavigateToSurahDetail: (Int, Int) -> Unit,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        autoFocus = autoFocus,
        onNavigateBack = onNavigateBack,
        onNavigateToRootDetail = onNavigateToRootDetail,
        onNavigateToSurahDetail = onNavigateToSurahDetail,
        onRecordRecent = { q -> viewModel.onEvent(SearchEvent.RecordRecent(q)) },
        onToggleAyahBookmark = { s, a -> viewModel.onEvent(SearchEvent.ToggleAyahBookmark(s, a)) }
    )
}