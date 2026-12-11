package com.quranwords.fake

import com.quranwords.domain.model.Ayah
import com.quranwords.domain.model.AyahOccurrenceModel
import com.quranwords.domain.model.DatabaseReadiness
import com.quranwords.domain.model.DerivativeModel
import com.quranwords.domain.model.MasdarModel
import com.quranwords.domain.model.RootDetail
import com.quranwords.domain.model.RootItem
import com.quranwords.domain.model.RootWordModel
import com.quranwords.domain.model.SearchResult
import com.quranwords.domain.model.Surah
import com.quranwords.domain.repository.UserPreferencesRepository
import com.quranwords.domain.repository.QuranRepository
import com.quranwords.core.util.Result
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** Ready-by-default DB flow for fakes that do not exercise install state. */
internal fun readyReadiness(): StateFlow<DatabaseReadiness> = MutableStateFlow(
    DatabaseReadiness(isReady = true, initialized = true)
)

/** StateFlow-backed fake of the preferences contract for VM tests. */
class FakeUserPreferences(
    initialSurahBookmarks: Set<String> = emptySet(),
    initialAyahBookmarks: Set<String> = emptySet(),
    initialLastReadSurah: Int = 1,
    initialLastReadAyah: Int = 1
) : UserPreferencesRepository {

    val surahBookmarkState = MutableStateFlow(initialSurahBookmarks)
    val ayahBookmarkState = MutableStateFlow(initialAyahBookmarks)
    val lastReadSurahState = MutableStateFlow(initialLastReadSurah)
    val lastReadAyahState = MutableStateFlow(initialLastReadAyah)
    val fontSizeState = MutableStateFlow(24f)
    val pillTransparencyState = MutableStateFlow(0.4f)
    val readingModeState = MutableStateFlow(0)
    val swapWordGesturesState = MutableStateFlow(false)
    val quranFontKeyState = MutableStateFlow("kfgqpc_hafs_1441")
    val darkModeState = MutableStateFlow(0)
    val dynamicColorState = MutableStateFlow(false)
    val languageState = MutableStateFlow("system")
    val recentSearchesState = MutableStateFlow<List<String>>(emptyList())
    var lastAyahBookmarkWrite: Pair<Set<String>, Boolean>? = null
        private set

    override val language: Flow<String> = languageState
    override val fontSize: Flow<Float> = fontSizeState
    override val pillTransparency: Flow<Float> = pillTransparencyState
    override val readingMode: Flow<Int> = readingModeState
    override val swapWordGestures: Flow<Boolean> = swapWordGesturesState
    override val quranFontKey: Flow<String> = quranFontKeyState
    override val darkModeSetting: Flow<Int> = darkModeState
    override val dynamicColorEnabled: Flow<Boolean> = dynamicColorState
    override val lastReadSurah: Flow<Int> = lastReadSurahState
    override val lastReadAyah: Flow<Int> = lastReadAyahState
    override val bookmarkedSurahs: Flow<Set<String>> = surahBookmarkState
    override val bookmarkedAyat: Flow<Set<String>> = ayahBookmarkState
    override val recentSearches: Flow<List<String>> = recentSearchesState
    override val dbVersionCode: Flow<Int> = MutableStateFlow(0)
    override val dbVersionName: Flow<String> = MutableStateFlow("")
    override val dismissedDbVersionCode: Flow<Int> = MutableStateFlow(0)

    override suspend fun setInstalledDbVersion(code: Int, name: String) = Unit
    override suspend fun setDismissedDbVersion(code: Int) = Unit
    override suspend fun setLastDbCheckAt(timestamp: Long) = Unit

    override suspend fun setFontSize(size: Float) {
        fontSizeState.value = size
    }

    override suspend fun setPillTransparency(transparency: Float) {
        pillTransparencyState.value = transparency
    }

    override suspend fun setReadingMode(mode: Int) {
        readingModeState.value = mode
    }

    override suspend fun setSwapWordGestures(swapped: Boolean) {
        swapWordGesturesState.value = swapped
    }

    override suspend fun setQuranFontKey(key: String) {
        quranFontKeyState.value = key
    }

    override suspend fun setDarkModeSetting(mode: Int) {
        darkModeState.value = mode
    }

    override suspend fun setLanguage(tag: String) {
        languageState.value = tag
    }

    override suspend fun setDynamicColorEnabled(enabled: Boolean) {
        dynamicColorState.value = enabled
    }

    override suspend fun setLastRead(surahId: Int, ayahNum: Int) {
        lastReadSurahState.value = surahId
        lastReadAyahState.value = ayahNum
    }

    override suspend fun toggleSurahBookmark(surahId: Int) {
        val key = surahId.toString()
        surahBookmarkState.value =
            if (key in surahBookmarkState.value) surahBookmarkState.value - key
            else surahBookmarkState.value + key
    }

    override suspend fun toggleAyahBookmark(surahId: Int, ayahNum: Int) {
        val key = "$surahId:$ayahNum"
        ayahBookmarkState.value =
            if (key in ayahBookmarkState.value) ayahBookmarkState.value - key
            else ayahBookmarkState.value + key
    }

    override suspend fun setAyahBookmarked(keys: Set<String>, bookmarked: Boolean) {
        lastAyahBookmarkWrite = keys to bookmarked
        ayahBookmarkState.value = if (bookmarked) ayahBookmarkState.value + keys else ayahBookmarkState.value - keys
    }

    override suspend fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        recentSearchesState.value = (listOf(q) + recentSearchesState.value.filterNot { it == q }).take(10)
    }

    override suspend fun removeRecentSearch(query: String) {
        recentSearchesState.value = recentSearchesState.value.filterNot { it == query }
    }

    override suspend fun clearRecentSearches() {
        recentSearchesState.value = emptyList()
    }
}

/**
 * Configurable fake of the Quran repository: empty by default, with optional
 * roots/search fixtures and fault injection for error paths.
 */
class FakeQuranRepository(
    val roots: List<RootItem> = emptyList(),
    val searchResult: SearchResult = SearchResult(),
    val searchPageSize: Int = 20,
    val topRoots: List<RootItem> = emptyList(),
    val ayatBySurah: Map<Int, List<Ayah>> = emptyMap(),
    val ayatByPage: Map<Int, List<Ayah>> = emptyMap(),
    var failGetAyatOfPage: Boolean = false,
    /** Specific pages that fail once; clear to simulate a successful retry. */
    val failPages: MutableSet<Int> = mutableSetOf(),
    val pageLoadDelayMs: Long = 0L,
    val pageRangeFetchCalls: MutableList<Pair<Int, Int>> = mutableListOf(),
    var failGetAllRoots: Boolean = false,
    var failSearch: Boolean = false
) : QuranRepository {

    override fun getSurahs(): Flow<List<Surah>> = flowOf(emptyList())
    override suspend fun getSurahById(id: Int): Surah? = null
    override fun getAyatBySurah(surahId: Int): Flow<List<Ayah>> = flowOf(emptyList())
    override suspend fun getAyatBySurahFull(surahId: Int): List<Ayah> = ayatBySurah[surahId].orEmpty()
    override suspend fun getAyatByPageRangeFull(firstPage: Int, lastPage: Int): Result<List<Ayah>> {
        pageRangeFetchCalls += firstPage to lastPage
        if (failGetAyatOfPage || (firstPage == lastPage && firstPage in failPages)) {
            return Result.Error("page read failed")
        }
        if (pageLoadDelayMs > 0L) delay(pageLoadDelayMs)
        return Result.Success(
            ayatByPage.filterKeys { it in firstPage..lastPage }.values.flatten()
                .sortedWith(compareBy<Ayah> { it.surah }.thenBy { it.ayah })
        )
    }
    override suspend fun getAyatOfPageFull(pageNumber: Int): Result<List<Ayah>> =
        getAyatByPageRangeFull(pageNumber, pageNumber)
    override suspend fun getMaxPageNumber(): Int = maxPageNumber

    var maxPageNumber: Int = 604
    override suspend fun getAyahWithWords(surahId: Int, ayahNum: Int): Ayah? = null

    override suspend fun getRootsPaged(limit: Int, offset: Int): List<RootItem> =
        roots.drop(offset).take(limit)

    override suspend fun getAllRoots(): List<RootItem> {
        if (failGetAllRoots) throw IllegalStateException("db not ready")
        return roots
    }

    override suspend fun getRootDetail(rootId: Int): RootDetail? = null
    override suspend fun getRootByText(rootText: String): RootDetail? = null
    override suspend fun getRootOccurrencesPaged(rootId: Int, limit: Int, offset: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getAllRootOccurrences(rootId: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getRootOccurrencesCount(rootId: Int): Int = 0
    override suspend fun getRootWords(rootId: Int): List<RootWordModel> = emptyList()
    override suspend fun getWordOccurrencesPaged(rootId: Int, wordIds: List<Int>, limit: Int, offset: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getAllWordOccurrences(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getAllOccurrencesForWords(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> = emptyList()

    override suspend fun searchAll(query: String): SearchResult {
        if (failSearch) throw IllegalStateException("search failed")
        return searchResult
    }

    override suspend fun searchRootsPaged(query: String, limit: Int, offset: Int): List<RootItem> {
        if (failSearch) throw IllegalStateException("search failed")
        return searchResult.roots.drop(offset).take(limit)
    }

    override suspend fun searchMasadirPaged(query: String, limit: Int, offset: Int): List<MasdarModel> {
        if (failSearch) throw IllegalStateException("search failed")
        return searchResult.masadir.drop(offset).take(limit)
    }

    override suspend fun searchDerivativesPaged(query: String, limit: Int, offset: Int): List<DerivativeModel> {
        if (failSearch) throw IllegalStateException("search failed")
        return searchResult.derivatives.drop(offset).take(limit)
    }

    override suspend fun searchAyatPaged(query: String, limit: Int, offset: Int, surahFilter: Set<Int>): List<Ayah> {
        if (failSearch) throw IllegalStateException("search failed")
        val filtered = searchResult.ayat.filter { surahFilter.isEmpty() || it.surah in surahFilter }
        return filtered.drop(offset).take(limit)
    }

    override suspend fun countSearch(query: String, surahFilter: Set<Int>): com.quranwords.domain.model.SearchTotals {
        if (failSearch) throw IllegalStateException("search failed")
        return com.quranwords.domain.model.SearchTotals(
            roots = searchResult.roots.size,
            masadir = searchResult.masadir.size,
            derivatives = searchResult.derivatives.size,
            ayat = searchResult.ayat.count { surahFilter.isEmpty() || it.surah in surahFilter },
            words = searchResult.words.size
        )
    }

    override suspend fun searchWordsPaged(query: String, limit: Int, offset: Int): List<com.quranwords.domain.model.WordToken> {
        if (failSearch) throw IllegalStateException("search failed")
        return searchResult.words.drop(offset).take(limit)
    }

    override suspend fun getAyahDirect(surahId: Int, ayahNum: Int): Ayah? =
        searchResult.ayat.firstOrNull { it.surah == surahId && it.ayah == ayahNum }
            ?: searchResult.exactReference?.takeIf { it.surah == surahId && it.ayah == ayahNum }

    override suspend fun getSurahForPage(pageNumber: Int): Pair<Int, Int>? =
        searchResult.ayat.firstOrNull { it.pageNumber == pageNumber }?.let { it.surah to it.ayah }

    override suspend fun getTopRoots(limit: Int): List<RootItem> =
        (topRoots.ifEmpty { roots }).take(limit)

    override suspend fun getPagesForSurah(surahId: Int): List<Int> = emptyList()
    override val dbReadiness: StateFlow<DatabaseReadiness> = readyReadiness()
}