package com.quranwords

import androidx.lifecycle.SavedStateHandle
import com.quranwords.domain.model.Ayah
import com.quranwords.domain.model.AyahOccurrenceModel
import com.quranwords.domain.model.DatabaseReadiness
import com.quranwords.domain.model.DerivativeModel
import com.quranwords.domain.model.MasdarModel
import com.quranwords.domain.model.RootDetail
import com.quranwords.domain.model.RootItem
import com.quranwords.domain.model.RootMeaningModel
import com.quranwords.domain.model.RootWordModel
import com.quranwords.domain.model.SearchResult
import com.quranwords.domain.model.Surah
import com.quranwords.domain.repository.QuranRepository
import com.quranwords.fake.FakeUserPreferences
import com.quranwords.ui.roots.detail.RootDetailEvent
import com.quranwords.ui.roots.detail.RootDetailViewModel
import com.quranwords.ui.theme.QuranFont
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

private class FakeMeaningsRepository(
    val meanings: List<RootMeaningModel> = listOf(
        RootMeaningModel(1, "تعريف أول", "لسان العرب"),
        RootMeaningModel(2, "تعريف ثان", "الصحاح"),
        RootMeaningModel(3, "تعريف ثالث", "المقاييس")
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
        item = RootItem(rootId, "كتب", occurrencesCount = 5),
        meanings = meanings
    )
    override suspend fun getRootOccurrencesPaged(rootId: Int, limit: Int, offset: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getAllRootOccurrences(rootId: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getRootOccurrencesCount(rootId: Int): Int = 0
    override suspend fun getRootWords(rootId: Int): List<RootWordModel> = emptyList()
    override suspend fun getWordOccurrencesPaged(rootId: Int, wordIds: List<Int>, limit: Int, offset: Int): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getAllWordOccurrences(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getAllOccurrencesForWords(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> = emptyList()
    override suspend fun getRootByText(rootText: String): RootDetail? = null
    override suspend fun searchAll(query: String): SearchResult = SearchResult()
    override suspend fun searchRootsPaged(query: String, limit: Int, offset: Int): List<RootItem> = emptyList()
    override suspend fun searchMasadirPaged(query: String, limit: Int, offset: Int): List<MasdarModel> = emptyList()
    override suspend fun searchDerivativesPaged(query: String, limit: Int, offset: Int): List<DerivativeModel> = emptyList()
    override suspend fun searchAyatPaged(query: String, limit: Int, offset: Int, surahFilter: Set<Int>): List<Ayah> = emptyList()
    override suspend fun countSearch(query: String, surahFilter: Set<Int>): com.quranwords.domain.model.SearchTotals = com.quranwords.domain.model.SearchTotals()
    override suspend fun searchWordsPaged(query: String, limit: Int, offset: Int): List<com.quranwords.domain.model.WordToken> = emptyList()
    override suspend fun getAyahDirect(surahId: Int, ayahNum: Int): Ayah? = null
    override suspend fun getSurahForPage(pageNumber: Int): Pair<Int, Int>? = null
    override suspend fun getTopRoots(limit: Int): List<RootItem> = emptyList()
    override suspend fun getPagesForSurah(surahId: Int): List<Int> = emptyList()
    override val dbReadiness: StateFlow<DatabaseReadiness> = MutableStateFlow(DatabaseReadiness(true, true))
}

@OptIn(ExperimentalCoroutinesApi::class)
class RootMeaningsTest {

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
    fun `meaning selection transitions mirror words`() = runTest {
        val vm = RootDetailViewModel(FakeMeaningsRepository(), FakeUserPreferences(), SavedStateHandle())
        advanceUntilIdle()

        assertFalse(vm.uiState.value.meanings.isSelectionMode)
        vm.onEvent(RootDetailEvent.EnterMeaningSelection(1))
        assertTrue(vm.uiState.value.meanings.isSelectionMode)
        assertEquals(setOf(1), vm.uiState.value.meanings.selectedIds)

        vm.onEvent(RootDetailEvent.ToggleMeaning(2))
        assertEquals(setOf(1, 2), vm.uiState.value.meanings.selectedIds)

        vm.onEvent(RootDetailEvent.ToggleMeaning(1))
        assertEquals(setOf(2), vm.uiState.value.meanings.selectedIds)

        vm.onEvent(RootDetailEvent.ClearMeaningSelection)
        assertTrue(vm.uiState.value.meanings.selectedIds.isEmpty())
        assertFalse(vm.uiState.value.meanings.isSelectionMode)
    }

    @Test
    fun `selectAllMeanings selects every loaded meaning`() = runTest {
        val vm = RootDetailViewModel(FakeMeaningsRepository(), FakeUserPreferences(), SavedStateHandle())
        vm.loadRootDetail(1)
        advanceUntilIdle()
        vm.onEvent(RootDetailEvent.SelectAllMeanings)
        assertEquals(setOf(1, 2, 3), vm.uiState.value.meanings.selectedIds)
        assertTrue(vm.uiState.value.meanings.isSelectionMode)
    }

    @Test
    fun `getAllMeaningsFormatted covers every meaning`() = runTest {
        val vm = RootDetailViewModel(FakeMeaningsRepository(), FakeUserPreferences(), SavedStateHandle())
        vm.loadRootDetail(1)
        advanceUntilIdle()
        val formatted = (vm.getAllMeaningsFormatted() as com.quranwords.core.util.Result.Success).data
        assertTrue(formatted.contains("[معاني الجذر: كتب]"))
        assertTrue(formatted.contains("▪ لسان العرب"))
        assertTrue(formatted.contains("▪ الصحاح"))
        assertTrue(formatted.contains("▪ المقاييس"))
    }

    @Test
    fun `getSelectedMeaningsFormatted filters by selection`() = runTest {
        val vm = RootDetailViewModel(FakeMeaningsRepository(), FakeUserPreferences(), SavedStateHandle())
        vm.loadRootDetail(1)
        advanceUntilIdle()
        vm.onEvent(RootDetailEvent.EnterMeaningSelection(2))
        val formatted = (vm.getSelectedMeaningsFormatted() as com.quranwords.core.util.Result.Success).data
        assertTrue(formatted.contains("▪ الصحاح"))
        assertFalse(formatted.contains("▪ لسان العرب"))
        assertFalse(formatted.contains("▪ المقاييس"))
    }

    @Test
    fun `empty selection returns empty`() = runTest {
        val vm = RootDetailViewModel(FakeMeaningsRepository(), FakeUserPreferences(), SavedStateHandle())
        vm.loadRootDetail(1)
        advanceUntilIdle()
        assertEquals("", (vm.getSelectedMeaningsFormatted() as com.quranwords.core.util.Result.Success).data)
    }

    @Test
    fun `quranFontKey surfaces selected typeface in uiState`() = runTest {
        val prefs = FakeUserPreferences()
        val vm = RootDetailViewModel(FakeMeaningsRepository(), prefs, SavedStateHandle())
        advanceUntilIdle()
        assertEquals(QuranFont.KFGQPC_HAFS_1441, vm.uiState.value.quranFont)

        prefs.quranFontKeyState.value = "amiri_quran"
        advanceUntilIdle()
        assertEquals(QuranFont.AMIRI_QURAN, vm.uiState.value.quranFont)
    }
}
