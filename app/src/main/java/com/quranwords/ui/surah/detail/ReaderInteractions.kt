package com.quranwords.ui.surah.detail

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.quranwords.ui.surah.detail.components.WordInteractionCallbacks

/** Reader chrome/word callbacks, kept stable across recompositions (P3-2). */
@Composable
internal fun rememberReaderWordInteraction(
    onEvent: (SurahDetailEvent) -> Unit,
    isImmersive: Boolean
): WordInteractionCallbacks {
    val current by rememberUpdatedState(onEvent to isImmersive)
    return remember {
        WordInteractionCallbacks(
            onOpenWord = { word, ayah -> current.first(SurahDetailEvent.WordSelected(word, ayah)) },
            onToggleChrome = { current.first(SurahDetailEvent.SetImmersive(!current.second)) }
        )
    }
}

/** Back priority: sheet → selection → exit, owned by the shell. */
@Composable
internal fun ReaderBackHandlers(uiState: SurahDetailUiState, onEvent: (SurahDetailEvent) -> Unit) {
    BackHandler(enabled = uiState.isSelectionMode && uiState.selectedWord == null) {
        onEvent(SurahDetailEvent.ClearSelection)
    }
    BackHandler(enabled = uiState.selectedWord != null) { onEvent(SurahDetailEvent.DismissWord) }
}
