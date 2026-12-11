package com.quranwords

import androidx.lifecycle.SavedStateHandle
import com.quranwords.domain.model.Ayah
import com.quranwords.domain.model.AyahOccurrenceModel
import com.quranwords.domain.model.DatabaseReadiness
import com.quranwords.domain.model.RootDetail
import com.quranwords.domain.model.RootItem
import com.quranwords.domain.model.RootWordModel
import com.quranwords.domain.model.SearchResult
import com.quranwords.domain.model.Surah
import com.quranwords.domain.repository.QuranRepository
import com.quranwords.fake.FakeUserPreferences
import com.quranwords.ui.navigation.SurahDetail
import com.quranwords.ui.roots.detail.RootDetailEvent
import com.quranwords.ui.roots.detail.RootDetailViewModel
import com.quranwords.ui.roots.word.WordAyatViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeQuranRepository(
    val words: List<RootWordModel> = listOf(
        RootWordModel(10, "كَتَبَ", 5),
        RootWordModel(11, "كِتَاب", 3),
        RootWordModel(12, "كَاتِب", 1)
    ),
    val wordOccurrences: Map<Int, List<AyahOccurrenceModel>> = mapOf(
        10 to listOf(
            AyahOccurrenceModel(2, "البقرة", 183, "نص 183", "كَتَبَ"),
            AyahOccurrenceModel(2, "البقرة", 282, "نص 282", "كَتَبَ"),
            AyahOccurrenceModel(4, "النساء", 103, "نص مشترك", "كَتَبَ")
        ),
        11 to listOf(
            AyahOccurrenceModel(2, "البقرة", 2, "نص الكتاب", "كِتَاب"),
            AyahOccurrenceModel(4, "النساء", 103, "نص مشترك", "كِتَاب")
        )
    )
) : QuranRepository {
    override fun getSurahs(): Flow<List<Surah>> = flowOf(emptyList())
    override suspend fun getSurahById(id: Int): Surah? = null
    override fun getAyatBySurah(surahId: Int): Flow<List<Ayah>> = flowOf(emptyList())
    override suspend fun getAyatBySurahFull(surahId: Int): List<Ayah> = emptyList()
    override suspend fun getAyatByPageRangeFull(firstPage: Int, lastPage: Int): com.quranwords.core.util.Result<List<Ayah>> =
        com.quranwords.core.util.Result.Success(emptyList())
    override suspend fun getAyatOfPageFull(pageNumber: Int): com.quranwords.core.util.Result<List<Ayah>> =
        com.quranwords.core.util.Result.Success(emptyList())
    override suspend fun getMaxPageNumber(): Int = 604
    override suspend fun getAyahWithWords(surahId: Int, ayahNum: Int): Ayah? = null
    override suspend fun getRootsPaged(limit: Int, offset: Int): List<RootItem> = emptyList()
    override suspend fun getAllRoots(): List<RootItem> = emptyList()
    override suspend fun getRootDetail(rootId: Int): RootDetail? = RootDetail(
        item = RootItem(rootId, "كتب", occurrencesCount = 5)
    )
    override suspend fun getRootOccurrencesPaged(rootId: Int, limit: Int, offset: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getAllRootOccurrences(rootId: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getRootOccurrencesCount(rootId: Int): Int = 0
    override suspend fun getRootByText(rootText: String): RootDetail? = null
    override suspend fun searchAll(query: String): SearchResult = SearchResult()
    override suspend fun searchRootsPaged(query: String, limit: Int, offset: Int): List<RootItem> = emptyList()
    override suspend fun searchMasadirPaged(query: String, limit: Int, offset: Int): List<com.quranwords.domain.model.MasdarModel> = emptyList()
    override suspend fun searchDerivativesPaged(query: String, limit: Int, offset: Int): List<com.quranwords.domain.model.DerivativeModel> = emptyList()
    override suspend fun searchAyatPaged(query: String, limit: Int, offset: Int, surahFilter: Set<Int>): List<Ayah> = emptyList()
    override suspend fun countSearch(query: String, surahFilter: Set<Int>): com.quranwords.domain.model.SearchTotals = com.quranwords.domain.model.SearchTotals()
    override suspend fun searchWordsPaged(query: String, limit: Int, offset: Int): List<com.quranwords.domain.model.WordToken> = emptyList()
    override suspend fun getAyahDirect(surahId: Int, ayahNum: Int): Ayah? = null
    override suspend fun getSurahForPage(pageNumber: Int): Pair<Int, Int>? = null
    override suspend fun getTopRoots(limit: Int): List<RootItem> = emptyList()
    override suspend fun getPagesForSurah(surahId: Int): List<Int> = emptyList()
    override val dbReadiness: StateFlow<DatabaseReadiness> = MutableStateFlow(DatabaseReadiness(true, true))

    override suspend fun getRootWords(rootId: Int): List<RootWordModel> = words

    override suspend fun getWordOccurrencesPaged(rootId: Int, wordIds: List<Int>, limit: Int, offset: Int): List<AyahOccurrenceModel> {
        val all = wordIds.flatMap { wordOccurrences[it] ?: emptyList() }
            .distinctBy { it.surahId to it.ayahNum }
            .sortedWith(compareBy({ it.surahId }, { it.ayahNum }))
        if (offset >= all.size) return emptyList()
        return all.drop(offset).take(limit)
    }

    override suspend fun getAllWordOccurrences(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> =
        wordIds.flatMap { wordOccurrences[it] ?: emptyList() }
            .distinctBy { it.surahId to it.ayahNum }
            .sortedWith(compareBy({ it.surahId }, { it.ayahNum }))

    override suspend fun getAllOccurrencesForWords(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> {
        // Mirror SQL: GROUP BY ayah (dedupe), ORDER BY surah, ayah
        return wordIds.flatMap { wordOccurrences[it] ?: emptyList() }
            .distinctBy { it.surahId to it.ayahNum }
            .sortedWith(compareBy({ it.surahId }, { it.ayahNum }))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RootWordsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `typed SurahDetail route defaults ayah to one`() {
        assertEquals(1, SurahDetail(surahId = 5).ayah)
        assertEquals(5, SurahDetail(surahId = 5).surahId)
        assertFalse(SurahDetail(surahId = 5).initialImmersive)
        assertTrue(SurahDetail(surahId = 5, initialImmersive = true).initialImmersive)
    }

    @Test
    fun `root words are most frequent first`() = runTest {
        val repo = FakeQuranRepository()
        val words = repo.getRootWords(1)
        assertEquals(listOf(10, 11, 12), words.map { it.wordId })
        assertTrue(words[0].occurrencesCount >= words[1].occurrencesCount)
    }

    @Test
    fun `multi-word occurrences dedupe shared ayat`() = runTest {
        val repo = FakeQuranRepository()
        // word 10 has {2:183, 2:282, 4:103}, word 11 has {2:2, 4:103} -> union is 4 distinct ayat
        val combined = repo.getAllOccurrencesForWords(1, listOf(10, 11))
        assertEquals(4, combined.size)
        assertEquals(1, combined.count { it.surahId == 4 && it.ayahNum == 103 })
        // sorted by surah, ayah
        val keys = combined.map { it.surahId to it.ayahNum }
        assertEquals(keys.sortedWith(compareBy({ it.first }, { it.second })), keys)
    }

    @Test
    fun `empty word selection returns empty`() = runTest {
        val repo = FakeQuranRepository()
        assertTrue(repo.getAllOccurrencesForWords(1, emptyList()).isEmpty())
    }

    @Test
    fun `RootDetailViewModel word selection transitions`() = runTest {
        val vm = RootDetailViewModel(FakeQuranRepository(), FakeUserPreferences(), SavedStateHandle())
        advanceUntilIdle()

        assertFalse(vm.uiState.value.words.isSelectionMode)
        vm.onEvent(RootDetailEvent.WordLongPressed(10))
        assertTrue(vm.uiState.value.words.isSelectionMode)
        assertEquals(setOf(10), vm.uiState.value.words.selectedIds)

        vm.onEvent(RootDetailEvent.WordClicked(rootId = 1, wordId = 11))
        assertEquals(setOf(10, 11), vm.uiState.value.words.selectedIds)

        vm.onEvent(RootDetailEvent.WordClicked(rootId = 1, wordId = 10))
        assertEquals(setOf(11), vm.uiState.value.words.selectedIds)

        vm.clearWordSelection()
        assertTrue(vm.uiState.value.words.selectedIds.isEmpty())
        assertFalse(vm.uiState.value.words.isSelectionMode)
    }

    @Test
    fun `RootDetailViewModel selectAllWords selects every loaded word`() = runTest {
        val vm = RootDetailViewModel(FakeQuranRepository(), FakeUserPreferences(), SavedStateHandle())
        vm.loadRootDetail(1)
        advanceUntilIdle()
        vm.onEvent(RootDetailEvent.SelectAllWords)
        assertEquals(setOf(10, 11, 12), vm.uiState.value.words.selectedIds)
        assertTrue(vm.uiState.value.words.isSelectionMode)
    }

    @Test
    fun `RootDetailViewModel loads words on detail load`() = runTest {
        val vm = RootDetailViewModel(FakeQuranRepository(), FakeUserPreferences(), SavedStateHandle())
        vm.loadRootDetail(1)
        advanceUntilIdle()
        assertEquals(3, vm.rootWords.value.size)
        assertEquals("كَتَبَ", vm.rootWords.value.first().text)
    }

    @Test
    fun `WordAyatViewModel paginates word occurrences`() = runTest {
        val vm = WordAyatViewModel(FakeQuranRepository())
        vm.loadWord(1, 10)
        advanceUntilIdle()
        assertEquals("كَتَبَ", vm.uiState.value.wordText)
        assertEquals(3, vm.uiState.value.ayat.occurrences.size)
        assertFalse(vm.uiState.value.hasMore)
        val formatted = (vm.getAllFormatted() as com.quranwords.core.util.Result.Success).data
        assertTrue(formatted.contains("[سورة البقرة: 183]"))
        assertTrue(formatted.contains("[سورة البقرة: 282]"))
        assertTrue(formatted.contains("[سورة النساء: 103]"))
    }

    @Test
    fun `grouped model exposes every variant id`() {
        assertEquals(listOf(10), RootWordModel(10, "كَتَبَ", 5).allIds)
        assertEquals(
            listOf(10, 13),
            RootWordModel(10, "كتب", 4, wordIds = listOf(10, 13)).allIds
        )
    }

    @Test
    fun `WordAyatViewModel expands diacritized group into one list`() = runTest {
        val repo = FakeQuranRepository(
            words = listOf(RootWordModel(10, "كتب", 3, wordIds = listOf(10, 13))),
            wordOccurrences = mapOf(
                10 to listOf(
                    AyahOccurrenceModel(2, "البقرة", 183, "نص 183", "كَتَبَ"),
                    AyahOccurrenceModel(2, "البقرة", 282, "نص 282", "كَتَبَ")
                ),
                13 to listOf(
                    AyahOccurrenceModel(2, "البقرة", 282, "نص 282", "كَتَبُ"),
                    AyahOccurrenceModel(4, "النساء", 103, "نص مشترك", "كَتَبُ")
                )
            )
        )
        val vm = WordAyatViewModel(repo)
        vm.loadWord(1, 10)
        advanceUntilIdle()
        // Clean group title, shared ayah counted once across variants
        assertEquals("كتب", vm.uiState.value.wordText)
        assertEquals(3, vm.uiState.value.ayat.occurrences.size)
        assertEquals(3, vm.uiState.value.totalCount)
    }
}
