package com.quranwords.ui.roots.detail

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.quranwords.R
import com.quranwords.ui.roots.detail.components.RootDetailHeader
import com.quranwords.ui.roots.detail.tabs.AiSummaryTab
import com.quranwords.ui.roots.detail.tabs.AyatTab
import com.quranwords.ui.roots.detail.tabs.DerivativesTab
import com.quranwords.ui.roots.detail.tabs.MasadirTab
import com.quranwords.ui.roots.detail.tabs.MeaningsTab
import com.quranwords.ui.roots.detail.tabs.WordsTab
import com.quranwords.ui.roots.detail.util.RootDetailTab
import com.quranwords.ui.theme.AppMotion
import kotlinx.coroutines.launch

/**
 * Pure stateless coordinator: Scaffold + [RootDetailHeader] + pager of tabs.
 * Zero references to ViewModel, Context, clipboard or intents — all platform
 * work flows through [onEvent] to the Route. Previewable with mock [uiState].
 *
 * Static header (no collapsing toolbar, Decision #33): the AI summary lives
 * inside the AI_SUMMARY tab cards, so there is no scroll-linked header state.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RootDetailScreen(
    uiState: RootDetailUiState,
    rootId: Int,
    onEvent: (RootDetailEvent) -> Unit,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val pagerTabs = remember { RootDetailTab.entries.toList() }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pagerTabs.size })
    val scope = rememberCoroutineScope()
    val meaningsState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val aiSummaryState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val masadirState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val derivativesState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val ayatState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val wordsState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val copying = uiState.copyingAction
    val copyMeaningsAll = copying == CopyAction.COPY_MEANINGS_ALL || copying == CopyAction.SHARE_MEANINGS_ALL
    val copyMeaningsSel = copying == CopyAction.COPY_MEANINGS_SELECTED || copying == CopyAction.SHARE_MEANINGS_SELECTED
    val copyWordsSel = copying == CopyAction.COPY_WORDS_SELECTED || copying == CopyAction.SHARE_WORDS_SELECTED
    val copyOccAll = copying == CopyAction.COPY_OCCURRENCES_ALL || copying == CopyAction.SHARE_OCCURRENCES_ALL
    val tabCounts = remember(uiState.tabs) { uiState.tabs.associate { it.tab to it.count } }
    val detail = uiState.detail

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        when {
            uiState.error != null && detail == null && !uiState.isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = uiState.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(onClick = { onEvent(RootDetailEvent.Retry) }) {
                        Text(stringResource(R.string.common_retry))
                    }
                }
            }
            uiState.isLoading || detail == null -> {
                Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            else -> {
            Column(Modifier.fillMaxSize().padding(innerPadding)) {
                RootDetailHeader(
                    rootText = uiState.rootText,
                    tabCounts = tabCounts,
                    pagerTabs = pagerTabs,
                    selectedTabIndex = pagerState.currentPage,
                    onNavigateBack = onNavigateBack,
                    onReportClick = { onEvent(RootDetailEvent.ShowReport) },
                    onTabClick = { index ->
                        scope.launch {
                            pagerState.animateScrollToPage(
                                index,
                                animationSpec = tween(
                                    AppMotion.DurationMedium,
                                    easing = AppMotion.EasingStandard
                                )
                            )
                        }
                    }
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 1
                ) { page ->
                    when (pagerTabs[page]) {
                        RootDetailTab.AI_SUMMARY -> AiSummaryTab(
                            extended = detail.aiExtended,
                            aiMetaLine = uiState.aiMetaLine,
                            hasAiMeta = uiState.hasAiMeta,
                            fontSize = uiState.fontSize,
                            onCopySection = { onEvent(RootDetailEvent.CopyAiSection(it)) },
                            listState = aiSummaryState
                        )
                        RootDetailTab.MEANINGS -> MeaningsTab(
                            meanings = uiState.meanings.meanings,
                            selectedIds = uiState.meanings.selectedIds,
                            isSelectionMode = uiState.meanings.isSelectionMode,
                            isCopyingAll = copyMeaningsAll,
                            isCopyingSelected = copyMeaningsSel,
                            fontSize = uiState.fontSize,
                            onCopyAll = { onEvent(RootDetailEvent.CopyAllMeanings) },
                            onShareAll = { onEvent(RootDetailEvent.ShareAllMeanings) },
                            onCopySelected = { onEvent(RootDetailEvent.CopySelectedMeanings) },
                            onShareSelected = { onEvent(RootDetailEvent.ShareSelectedMeanings) },
                            onSelectAll = { onEvent(RootDetailEvent.SelectAllMeanings) },
                            onClearSelection = { onEvent(RootDetailEvent.ClearMeaningSelection) },
                            onToggleSelection = { onEvent(RootDetailEvent.ToggleMeaning(it)) },
                            onEnterSelection = { onEvent(RootDetailEvent.EnterMeaningSelection(it)) },
                            listState = meaningsState
                        )
                        RootDetailTab.MASADIR -> MasadirTab(
                            masadir = detail.masadir,
                            fontSize = uiState.fontSize,
                            quranFont = uiState.quranFont,
                            listState = masadirState
                        )
                        RootDetailTab.DERIVATIVES -> DerivativesTab(
                            derivatives = detail.derivatives,
                            fontSize = uiState.fontSize,
                            quranFont = uiState.quranFont,
                            listState = derivativesState
                        )
                        RootDetailTab.WORDS -> WordsTab(
                            words = uiState.words.words,
                            isLoading = uiState.words.isLoading,
                            selectedIds = uiState.words.selectedIds,
                            isSelectionMode = uiState.words.isSelectionMode,
                            isCopyingSelected = copyWordsSel,
                            fontSize = uiState.fontSize,
                            quranFont = uiState.quranFont,
                            onCopySelected = { onEvent(RootDetailEvent.CopySelectedWords) },
                            onShareSelected = { onEvent(RootDetailEvent.ShareSelectedWords) },
                            onSelectAll = { onEvent(RootDetailEvent.SelectAllWords) },
                            onClearSelection = { onEvent(RootDetailEvent.ClearWordSelection) },
                            onWordClick = { onEvent(RootDetailEvent.WordClicked(rootId, it)) },
                            onToggleSelection = { onEvent(RootDetailEvent.WordLongPressed(it)) },
                            onEnterSelection = { onEvent(RootDetailEvent.WordLongPressed(it)) },
                            listState = wordsState
                        )
                        RootDetailTab.AYAT -> AyatTab(
                            occurrences = uiState.ayat.occurrences,
                            totalCount = uiState.ayat.totalCount,
                            hasMore = uiState.ayat.hasMore,
                            isLoadingMore = uiState.ayat.isLoadingMore,
                            isCopyingAll = copyOccAll,
                            fontSize = uiState.fontSize,
                            quranFont = uiState.quranFont,
                            onCopyAll = { onEvent(RootDetailEvent.CopyAllOccurrences) },
                            onShareAll = { onEvent(RootDetailEvent.ShareAllOccurrences) },
                            onOccurrenceClick = { s, a -> onEvent(RootDetailEvent.OccurrenceClicked(s, a)) },
                            onNearEnd = { onEvent(RootDetailEvent.AyatNearingEnd(it)) },
                            listState = ayatState
                        )
                    }
                }
            }
            }
        }
    }
}
