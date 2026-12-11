package com.quranwords.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.quranwords.core.util.Result
import com.quranwords.core.util.runCatchingResult
import com.quranwords.domain.repository.UserPreferencesRepository
import com.quranwords.domain.model.RootItem
import com.quranwords.domain.repository.QuranRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: QuranRepository,
    private val preferences: UserPreferencesRepository
) : ViewModel() {

    private val _featuredRoots = MutableStateFlow<List<RootItem>>(emptyList())
    private val _isDbReady = MutableStateFlow(false)
    private val _isDbStateKnown = MutableStateFlow(false)

    private val _bookmarkedSurahs = MutableStateFlow<Set<String>>(emptySet())
    private val _bookmarkedAyat = MutableStateFlow<Set<String>>(emptySet())

    init {
        viewModelScope.launch {
            var lastGeneration: Int? = null
            repository.dbReadiness.collect { readiness ->
                val generationChanged = lastGeneration != null && lastGeneration != readiness.generation
                lastGeneration = readiness.generation
                val wasReady = _isDbReady.value
                _isDbReady.value = readiness.isReady
                _isDbStateKnown.value = readiness.initialized
                if (readiness.isReady && (!wasReady || generationChanged)) loadData()
            }
        }
        viewModelScope.launch {
            preferences.bookmarkedSurahs.collect { _bookmarkedSurahs.value = it }
        }
        viewModelScope.launch {
            preferences.bookmarkedAyat.collect { _bookmarkedAyat.value = it }
        }
    }

    fun loadData() {
        viewModelScope.launch {
            when (val result = runCatchingResult { repository.getRootsPaged(8, 0) }) {
                is Result.Success -> _featuredRoots.value = result.data
                is Result.Error -> Unit // featured roots are decorative; list stays empty
            }
        }
    }

    /**
     * Single-collection UiState; granular flows above stay as source of truth
     * (Decision 14). Last-read is combined reactively from DataStore so
     * returning to Home after reading updates the Continue card immediately.
     */
    private data class HomeFlowsA(
        val featuredRoots: List<RootItem>,
        val isDbReady: Boolean,
        val isDbStateKnown: Boolean,
        val lastSurah: Int,
        val lastAyah: Int
    )

    /** Typed state assembly (P2-1/P2-2). */
    val uiState: StateFlow<HomeUiState> = combine(
        _featuredRoots, _isDbReady, _isDbStateKnown,
        preferences.lastReadSurah, preferences.lastReadAyah
    ) { roots, ready, known, lastSurah, lastAyah ->
        HomeFlowsA(roots, ready, known, lastSurah, lastAyah)
    }.combine(_bookmarkedSurahs) { core, bookmarkedSurahs ->
        core to bookmarkedSurahs
    }.combine(_bookmarkedAyat) { (core, bookmarkedSurahs), bookmarkedAyat ->
        HomeUiState(
            featuredRoots = core.featuredRoots,
            isDbReady = core.isDbReady,
            isDbStateKnown = core.isDbStateKnown,
            lastReadSurah = core.lastSurah,
            lastReadAyah = core.lastAyah,
            bookmarkedSurahs = bookmarkedSurahs,
            bookmarkedAyat = bookmarkedAyat
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())
}