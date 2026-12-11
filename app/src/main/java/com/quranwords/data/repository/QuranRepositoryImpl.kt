package com.quranwords.data.repository

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.quranwords.data.local.QuranDbConnection
import com.quranwords.data.local.db.RootProjection
import com.quranwords.data.local.search.BuiltQuery
import com.quranwords.data.local.search.SearchQueryBuilder
import com.quranwords.core.util.ArabicNormalizer
import com.quranwords.core.util.Result
import com.quranwords.core.util.runCatchingResult
import com.quranwords.core.util.sanitizeUthmanicText
import com.quranwords.core.util.AiRefsParser
import com.quranwords.core.util.MorphologyMaps
import com.quranwords.domain.model.AiExtendedSection
import com.quranwords.domain.model.AiExtendedSummary
import com.quranwords.domain.model.DatabaseReadiness
import com.quranwords.core.util.SurahMetadata
import com.quranwords.core.di.IoDispatcher
import com.quranwords.domain.model.Ayah
import com.quranwords.domain.model.AyahOccurrenceModel
import com.quranwords.domain.model.DerivativeModel
import com.quranwords.domain.model.MasdarModel
import com.quranwords.domain.model.RootDetail
import com.quranwords.domain.model.RootItem
import com.quranwords.domain.model.RootMeaningModel
import com.quranwords.domain.model.RootWordModel
import com.quranwords.domain.model.SearchResult
import com.quranwords.domain.model.SearchTotals
import com.quranwords.domain.model.Surah
import com.quranwords.domain.model.WordToken
import com.quranwords.domain.repository.QuranRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject

class QuranRepositoryImpl @Inject constructor(
    private val dbConnection: QuranDbConnection,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : QuranRepository {

    override val dbReadiness: StateFlow<DatabaseReadiness> = dbConnection.readiness

    override fun getSurahs(): Flow<List<Surah>> = flow {
        val surahs = dbConnection.withDb { db ->
            val list = mutableListOf<Surah>()
            try {
                val cursor = db.rawQuery(
                    "SELECT id, name_ar, name_en, ayah_count, revelation_type, juz_start FROM surahs ORDER BY id ASC",
                    null
                )
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            Surah(
                                id = it.getInt(0),
                                nameAr = it.getString(1) ?: "",
                                nameEn = it.getString(2) ?: "",
                                ayahCount = it.getInt(3),
                                revelationType = it.getString(4) ?: "",
                                juzStart = it.getInt(5)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                // Fallback to meta
            }
            list
        }

        if (!surahs.isNullOrEmpty()) {
            emit(surahs)
            return@flow
        }

        // Fallback Surahs
        emit(SurahMetadata.SURAHS.map {
            Surah(it.id, it.nameAr, it.nameEn, it.ayahCount, it.revelationType, it.juzStart)
        })
    }.flowOn(ioDispatcher)

    override suspend fun getSurahById(id: Int): Surah? = withContext(ioDispatcher) {
        val surah = dbConnection.withDb { db ->
            try {
                val cursor = db.rawQuery(
                    "SELECT id, name_ar, name_en, ayah_count, revelation_type, juz_start FROM surahs WHERE id = ? LIMIT 1",
                    arrayOf(id.toString())
                )
                cursor.use {
                    if (it.moveToNext()) {
                        return@withDb Surah(
                            id = it.getInt(0),
                            nameAr = it.getString(1) ?: "",
                            nameEn = it.getString(2) ?: "",
                            ayahCount = it.getInt(3),
                            revelationType = it.getString(4) ?: "",
                            juzStart = it.getInt(5)
                        )
                    }
                }
            } catch (e: Exception) {
                // fallback
            }
            null
        }
        surah ?: SurahMetadata.SURAHS.firstOrNull { it.id == id }?.let {
            Surah(it.id, it.nameAr, it.nameEn, it.ayahCount, it.revelationType, it.juzStart)
        }
    }

    override fun getAyatBySurah(surahId: Int): Flow<List<Ayah>> = flow {
        val ayatList = dbConnection.withDb { db ->
            val rows = mutableListOf<Ayah>()
            try {
                val cursor = db.rawQuery(
                    "SELECT id, surah, ayah, text_uthmani, text_uthmani_plain, text_imlaei, word_count, juz, hizb, rub_el_hizb, page_number FROM ayat WHERE surah = ? ORDER BY ayah ASC",
                    arrayOf(surahId.toString())
                )
                cursor.use { c ->
                    while (c.moveToNext()) {
                        val ayahId = c.getInt(0)
                        val ayahNum = c.getInt(2)
                        val textUth = sanitizeUthmanicText(c.getString(3) ?: "")
                        val textUthPlain = c.getString(4) ?: ""
                        val textIml = c.getString(5) ?: ""
                        val wCount = c.getInt(6)

                        val words = loadWordsForAyah(db, ayahId)
                        rows.add(
                            Ayah(
                                id = ayahId,
                                surah = surahId,
                                ayah = ayahNum,
                                textUthmani = textUth,
                                textUthmaniPlain = textUthPlain,
                                textImlaei = textIml,
                                wordCount = wCount,
                                words = words,
                                juz = if (c.isNull(7)) null else c.getInt(7),
                                hizb = if (c.isNull(8)) null else c.getInt(8),
                                rubElHizb = if (c.isNull(9)) null else c.getInt(9),
                                pageNumber = if (c.isNull(10)) null else c.getInt(10)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                // Fallback
            }
            rows
        }

        // No seed fallback - UI shows the download prompt for an empty corpus.
        emit(ayatList.orEmpty())
    }.flowOn(ioDispatcher)

    override suspend fun getAyatBySurahFull(surahId: Int): List<Ayah> = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            val rows = mutableListOf<Ayah>()
            val ayahIds = mutableListOf<Int>()
            try {
                val cursor = db.rawQuery(
                    "SELECT id, surah, ayah, text_uthmani, text_uthmani_plain, text_imlaei, word_count, juz, hizb, rub_el_hizb, page_number FROM ayat WHERE surah = ? ORDER BY ayah ASC",
                    arrayOf(surahId.toString())
                )
                cursor.use { c ->
                    while (c.moveToNext()) {
                        val ayahId = c.getInt(0)
                        ayahIds += ayahId
                        rows += Ayah(
                            id = ayahId,
                            surah = surahId,
                            ayah = c.getInt(2),
                            textUthmani = sanitizeUthmanicText(c.getString(3) ?: ""),
                            textUthmaniPlain = c.getString(4) ?: "",
                            textImlaei = c.getString(5) ?: "",
                            wordCount = c.getInt(6),
                            // Attached below in one batched query instead of per row.
                            words = emptyList(),
                            juz = if (c.isNull(7)) null else c.getInt(7),
                            hizb = if (c.isNull(8)) null else c.getInt(8),
                            rubElHizb = if (c.isNull(9)) null else c.getInt(9),
                            pageNumber = if (c.isNull(10)) null else c.getInt(10)
                        )
                    }
                }
            } catch (_: Exception) {
                // Keep whatever was read before the failure, as before.
            }
            if (rows.isEmpty()) return@withDb emptyList()
            val wordsByAyah = try {
                loadWordsForAyat(db, ayahIds)
            } catch (_: Exception) {
                emptyMap()
            }
            rows.map { ayah -> ayah.copy(words = wordsByAyah[ayah.id].orEmpty()) }
        }.orEmpty()
    }

    /**
     * All ayat of every mushaf page in the active surah's page range, across
     * surah boundaries. Page 604, for example, holds An-Nasr, Al-Masad, Al-Falaq
     * and An-Nas; the book-pages reader must show all of them on that page.
     * Uses the same 21-column word projection + batched morphology read as
     * [getAyatBySurahFull] so a page can never render with different word data
     * than the scrolling reader.
     */
    override suspend fun getAyatByPageRangeFull(firstPage: Int, lastPage: Int): Result<List<Ayah>> = withContext(ioDispatcher) {
        runCatchingResult {
            dbConnection.withDb { db ->
                val rows = mutableListOf<Ayah>()
                val ayahIds = mutableListOf<Int>()
                val cursor = db.rawQuery(
                    "SELECT id, surah, ayah, text_uthmani, text_uthmani_plain, text_imlaei, word_count, juz, hizb, rub_el_hizb, page_number " +
                        "FROM ayat WHERE page_number BETWEEN ? AND ? ORDER BY surah ASC, ayah ASC",
                    arrayOf(firstPage.toString(), lastPage.toString())
                )
                cursor.use { c ->
                    while (c.moveToNext()) {
                        val ayahId = c.getInt(0)
                        ayahIds += ayahId
                        rows += Ayah(
                            id = ayahId,
                            surah = c.getInt(1),
                            ayah = c.getInt(2),
                            textUthmani = sanitizeUthmanicText(c.getString(3) ?: ""),
                            textUthmaniPlain = c.getString(4) ?: "",
                            textImlaei = c.getString(5) ?: "",
                            wordCount = c.getInt(6),
                            words = emptyList(),
                            juz = if (c.isNull(7)) null else c.getInt(7),
                            hizb = if (c.isNull(8)) null else c.getInt(8),
                            rubElHizb = if (c.isNull(9)) null else c.getInt(9),
                            pageNumber = if (c.isNull(10)) null else c.getInt(10)
                        )
                    }
                }
                if (rows.isEmpty()) return@withDb emptyList()
                val wordsByAyah = loadWordsForAyat(db, ayahIds)
                rows.map { ayah -> ayah.copy(words = wordsByAyah[ayah.id].orEmpty()) }
            }.orEmpty()
        }
    }

    override suspend fun getAyatOfPageFull(pageNumber: Int): Result<List<Ayah>> =
        getAyatByPageRangeFull(pageNumber, pageNumber)

    override suspend fun getMaxPageNumber(): Int = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            try {
                val cursor = db.rawQuery("SELECT MAX(page_number) FROM ayat", null)
                cursor.use { c ->
                    if (c.moveToNext() && !c.isNull(0)) c.getInt(0).coerceIn(1, 604) else 604
                }
            } catch (_: Exception) {
                604
            }
        } ?: 604
    }

    /**
     * Morphology for a list of ayat, grouped by ayah. Ids are fetched in
     * chunks of 100 so no single cursor window ever holds a whole surah's
     * morphology at once (Al-Baqarah is ~6k word rows) — well under both the
     * SQLite bind-argument limit and the CursorWindow budget on low-end
     * devices. Ordering is preserved per ayah because every chunk sorts by
     * `ayah_id, position` and chunks never overlap.
     */
    private fun loadWordsForAyat(db: SQLiteDatabase, ayahIds: List<Int>): Map<Int, List<WordToken>> {
        if (ayahIds.isEmpty()) return emptyMap()
        val grouped = mutableMapOf<Int, MutableList<WordToken>>()
        for (chunk in ayahIds.chunked(100)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val sql = """
                SELECT wa.ayah_id, $WORD_COLUMNS
                $WORD_JOINS
                WHERE wa.ayah_id IN ($placeholders)
                ORDER BY wa.ayah_id ASC, wa.position ASC
            """.trimIndent()
            val cursor = db.rawQuery(sql, chunk.map { it.toString() }.toTypedArray())
            cursor.use { c ->
                while (c.moveToNext()) {
                    // Column 0 is wa.ayah_id; the shared projection starts at 1.
                    grouped.getOrPut(c.getInt(0)) { mutableListOf() }.add(readWordToken(c, base = 1))
                }
            }
        }
        return grouped
    }

    private fun loadWordsForAyah(db: SQLiteDatabase, ayahId: Int): List<WordToken> {
        val sql = """
            SELECT $WORD_COLUMNS
            $WORD_JOINS
            WHERE wa.ayah_id = ?
            ORDER BY wa.position ASC
        """.trimIndent()
        val cursor = db.rawQuery(sql, arrayOf(ayahId.toString()))
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) add(readWordToken(c, base = 0))
            }
        }
    }

    /**
     * Maps one row of [WORD_COLUMNS] starting at column [base] to a
     * [WordToken]. Shared by the single-ayah and batched loaders so the
     * 21-column projection can never drift between them.
     */
    private fun readWordToken(c: Cursor, base: Int): WordToken {
        val posCode = c.getString(base + 8)
        val formCode = c.getString(base + 9)
        return WordToken(
            wordId = c.getInt(base),
            wordAyahId = c.getInt(base + 1),
            position = c.getInt(base + 2),
            text = sanitizeUthmanicText(c.getString(base + 3) ?: ""),
            textClean = sanitizeUthmanicText(c.getString(base + 4) ?: ""),
            translation = c.getString(base + 5) ?: "",
            rootId = if (c.isNull(base + 6)) null else c.getInt(base + 6),
            rootText = c.getString(base + 7),
            pos = posCode,
            posNameAr = MorphologyMaps.POS_MAP[posCode] ?: posCode,
            form = formCode,
            formNameAr = MorphologyMaps.FORMS_MAP[formCode] ?: formCode,
            aspect = c.getString(base + 10),
            mood = c.getString(base + 11),
            voice = c.getString(base + 12),
            person = c.getString(base + 13),
            gender = c.getString(base + 14),
            number = c.getString(base + 15),
            grammaticalCase = c.getString(base + 16),
            state = c.getString(base + 17),
            derivation = c.getString(base + 18),
            special = c.getString(base + 19),
            segments = c.getString(base + 20)
        )
    }

    private companion object {
        /** Projection shared by every morphology read; see [readWordToken]. */
        const val WORD_COLUMNS = """
            w.id,
            wa.id,
            wa.position,
            w.text,
            w.text_clean,
            w.translation,
            wm.root_id,
            r.root,
            wm.pos,
            wm.form,
            wm.aspect,
            wm.mood,
            wm.voice,
            wm.person,
            wm.gender,
            wm.number,
            wm.grammatical_case,
            wm.state,
            wm.derivation,
            wm.special,
            wm.segments
        """

        const val WORD_JOINS = """
            FROM word_ayah wa
            JOIN words w ON w.id = wa.word_id
            LEFT JOIN word_morphology wm ON wm.word_ayah_id = wa.id
            LEFT JOIN roots r ON r.id = wm.root_id
        """
    }

    override suspend fun getAyahWithWords(surahId: Int, ayahNum: Int): Ayah? = withContext(ioDispatcher) {
        val ayah = dbConnection.withDb { db ->
            try {
                val cursor = db.rawQuery(
                    "SELECT id, surah, ayah, text_uthmani, text_uthmani_plain, text_imlaei, word_count, juz, hizb, rub_el_hizb, page_number FROM ayat WHERE surah = ? AND ayah = ? LIMIT 1",
                    arrayOf(surahId.toString(), ayahNum.toString())
                )
                cursor.use { c ->
                    if (c.moveToNext()) {
                        val ayahId = c.getInt(0)
                        val words = loadWordsForAyah(db, ayahId)
                        return@withDb Ayah(
                            id = ayahId,
                            surah = surahId,
                            ayah = ayahNum,
                            textUthmani = sanitizeUthmanicText(c.getString(3) ?: ""),
                            textUthmaniPlain = c.getString(4) ?: "",
                            textImlaei = c.getString(5) ?: "",
                            wordCount = c.getInt(6),
                            words = words,
                            juz = if (c.isNull(7)) null else c.getInt(7),
                            hizb = if (c.isNull(8)) null else c.getInt(8),
                            rubElHizb = if (c.isNull(9)) null else c.getInt(9),
                            pageNumber = if (c.isNull(10)) null else c.getInt(10)
                        )
                    }
                }
            } catch (e: Exception) {
                // fallback
            }
            null
        }
        ayah ?: getSeedAyat(surahId).firstOrNull { it.ayah == ayahNum }
    }

    override suspend fun getRootsPaged(limit: Int, offset: Int): List<RootItem> = withContext(ioDispatcher) {
        val roots = dbConnection.withDb { db ->
            val list = mutableListOf<RootItem>()
            try {
                val sql = """
                    SELECT ${RootProjection.COLUMNS}
                    ${RootProjection.FROM}
                    ORDER BY r.id ASC
                    LIMIT ? OFFSET ?
                """.trimIndent()

                val cursor = db.rawQuery(sql, arrayOf(limit.toString(), offset.toString()))
                cursor.use { c ->
                    while (c.moveToNext()) {
                        list.add(readRootItem(c))
                    }
                }
            } catch (e: Exception) {
                // fallback
            }
            list
        }
        if (!roots.isNullOrEmpty()) roots else getSeedRoots().drop(offset).take(limit)
    }

    override suspend fun getAllRoots(): List<RootItem> = withContext(ioDispatcher) {
        val roots = dbConnection.withDb { db ->
            val list = mutableListOf<RootItem>()
            try {
                val sql = """
                    SELECT ${RootProjection.COLUMNS}
                    ${RootProjection.FROM}
                    ORDER BY r.id ASC
                """.trimIndent()

                val cursor = db.rawQuery(sql, null)
                cursor.use { c ->
                    while (c.moveToNext()) {
                        list.add(readRootItem(c))
                    }
                }
            } catch (e: Exception) {
                // fallback
            }
            list
        }
        if (!roots.isNullOrEmpty()) roots else getSeedRoots()
    }

    /**
     * Single roots mapper — every roots cursor uses the shared projection
     * ([RootProjection]) so the model column can never be read from the
     * wrong index (AGENTS §8.4).
     */
    private fun readRootItem(c: Cursor): RootItem = RootItem(
        id = c.getInt(RootProjection.Col.ID),
        root = c.getString(RootProjection.Col.ROOT) ?: "",
        glossAr = c.getString(RootProjection.Col.GLOSS_AR),
        glossEn = c.getString(RootProjection.Col.GLOSS_EN),
        aiModel = c.getString(RootProjection.Col.MODEL),
        masadirCount = c.getInt(RootProjection.Col.MASADIR_COUNT),
        derivativesCount = c.getInt(RootProjection.Col.DERIVATIVES_COUNT),
        occurrencesCount = c.getInt(RootProjection.Col.OCCURRENCES_COUNT)
    )

    override suspend fun getRootDetail(rootId: Int): RootDetail? = withContext(ioDispatcher) {
        val detail = dbConnection.withDb { db ->
            try {
                var rootText = ""
                var glossAr: String? = null
                var glossEn: String? = null
                var summaryModel: String? = null
                var summaryGeneratedAt: String? = null

                val rCursor = db.rawQuery(
                    """
                    SELECT r.id, r.root, rg.gloss_ar, rg.gloss_en, ra.model, ra.generated_at
                    FROM roots r 
                    LEFT JOIN root_glosses rg ON rg.root_id = r.id
                    LEFT JOIN root_ai_summary ra ON ra.root_id = r.id
                    WHERE r.id = ? LIMIT 1
                    """.trimIndent(),
                    arrayOf(rootId.toString())
                )
                rCursor.use {
                    if (it.moveToNext()) {
                        rootText = it.getString(1) ?: ""
                        glossAr = it.getString(2)
                        glossEn = it.getString(3)
                        summaryModel = it.getString(4)
                        summaryGeneratedAt = it.getString(5)
                    }
                }

                if (rootText.isNotBlank()) {
                    // Meanings
                    val meanings = mutableListOf<RootMeaningModel>()
                    val mCursor = db.rawQuery(
                        "SELECT id, definition, book_name, source_url FROM root_meanings WHERE root_id = ? ORDER BY id ASC",
                        arrayOf(rootId.toString())
                    )
                    mCursor.use {
                        while (it.moveToNext()) {
                            meanings.add(
                                RootMeaningModel(
                                    id = it.getInt(0),
                                    definition = it.getString(1) ?: "",
                                    bookName = it.getString(2) ?: "",
                                    sourceUrl = it.getString(3)
                                )
                            )
                        }
                    }

                    // Masadir
                    val masadir = mutableListOf<MasdarModel>()
                    val masdarCursor = db.rawQuery(
                        "SELECT id, form, masdar_ar, pattern, is_attested, source FROM masadir WHERE root_id = ? ORDER BY id ASC",
                        arrayOf(rootId.toString())
                    )
                    masdarCursor.use {
                        while (it.moveToNext()) {
                            masadir.add(
                                MasdarModel(
                                    id = it.getInt(0),
                                    form = it.getString(1),
                                    masdarAr = it.getString(2) ?: "",
                                    pattern = it.getString(3),
                                    isAttested = it.getInt(4) == 1,
                                    source = it.getString(5),
                                    rootId = rootId
                                )
                            )
                        }
                    }

                    // Derivatives
                    val derivatives = mutableListOf<DerivativeModel>()
                    val derivCursor = db.rawQuery(
                        "SELECT id, form_ar, pattern, derivative_type, is_quranic, source FROM derivatives WHERE root_id = ? ORDER BY id ASC",
                        arrayOf(rootId.toString())
                    )
                    derivCursor.use {
                        while (it.moveToNext()) {
                            derivatives.add(
                                DerivativeModel(
                                    id = it.getInt(0),
                                    formAr = it.getString(1) ?: "",
                                    pattern = it.getString(2) ?: "",
                                    derivativeType = it.getString(3) ?: "",
                                    isQuranic = it.getInt(4) == 1,
                                    source = it.getString(5),
                                    rootId = rootId
                                )
                            )
                        }
                    }

                    // Ayat occurrences — first page only (30) with proper pagination support
                    val occurrencesPageSize = 30
                    val occurrences = mutableListOf<AyahOccurrenceModel>()
                    val occSql = """
                        SELECT a.surah, s.name_ar, a.ayah, a.text_uthmani, REPLACE(GROUP_CONCAT(DISTINCT w.text), ',', '، ')
                        FROM word_morphology wm
                        JOIN word_ayah wa ON wa.id = wm.word_ayah_id
                        JOIN ayat a ON a.id = wa.ayah_id
                        JOIN surahs s ON s.id = a.surah
                        JOIN words w ON w.id = wa.word_id
                        WHERE wm.root_id = ?
                        GROUP BY a.id
                        ORDER BY a.surah ASC, a.ayah ASC
                        LIMIT ? OFFSET ?
                    """.trimIndent()
                    val occCursor = db.rawQuery(occSql, arrayOf(rootId.toString(), occurrencesPageSize.toString(), "0"))
                    occCursor.use {
                        while (it.moveToNext()) {
                            occurrences.add(
                                AyahOccurrenceModel(
                                    surahId = it.getInt(0),
                                    surahNameAr = it.getString(1) ?: "",
                                    ayahNum = it.getInt(2),
                                    textUthmani = sanitizeUthmanicText(it.getString(3) ?: ""),
                                    matchedWordText = sanitizeUthmanicText(it.getString(4) ?: "")
                                )
                            )
                        }
                    }
                    // Total count for this root (not limited) — distinct ayat count
                    var totalOccurrences = occurrences.size
                    try {
                        val countCursor = db.rawQuery(
                            "SELECT COUNT(DISTINCT wa.ayah_id) FROM word_morphology wm JOIN word_ayah wa ON wa.id = wm.word_ayah_id WHERE wm.root_id = ?",
                            arrayOf(rootId.toString())
                        )
                        countCursor.use {
                            if (it.moveToNext()) totalOccurrences = it.getInt(0)
                        }
                    } catch (_: Exception) {}

                    // Extended AI sections — separate query so old DB files
                    // without the new columns keep working (fallback to empty).
                    var aiExtended = AiExtendedSummary()
                    try {
                        val eCursor = db.rawQuery(
                            "SELECT hissi, tatawwur, furuq, " +
                                "hissi_refs, tatawwur_refs, furuq_refs " +
                                "FROM root_ai_summary WHERE root_id = ? LIMIT 1",
                            arrayOf(rootId.toString())
                        )
                        eCursor.use {
                            if (it.moveToNext()) {
                                aiExtended = AiExtendedSummary(
                                    hissi = AiExtendedSection(it.getString(0), AiRefsParser.parse(it.getString(3))),
                                    tatawwur = AiExtendedSection(it.getString(1), AiRefsParser.parse(it.getString(4))),
                                    furuq = AiExtendedSection(it.getString(2), AiRefsParser.parse(it.getString(5)))
                                )
                            }
                        }
                    } catch (_: Exception) {
                        aiExtended = AiExtendedSummary()
                    }

                    val rootItem = RootItem(
                        id = rootId,
                        root = rootText,
                        glossAr = glossAr,
                        glossEn = glossEn,
                        aiModel = summaryModel,
                        masadirCount = masadir.size,
                        derivativesCount = derivatives.size,      
                        occurrencesCount = totalOccurrences
                    )

                    return@withDb RootDetail(
                        item = rootItem,
                        aiModel = summaryModel,
                        aiGeneratedAt = summaryGeneratedAt,
                        aiExtended = aiExtended,
                        meanings = meanings,
                        masadir = masadir,
                        derivatives = derivatives,
                        ayatOccurrences = occurrences
                    )
                }
            } catch (e: Exception) {
                // fallback
            }
            null
        }

        detail ?: getSeedRootDetail(rootId)
    }

    override suspend fun getRootOccurrencesPaged(rootId: Int, limit: Int, offset: Int): List<AyahOccurrenceModel> = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            val list = mutableListOf<AyahOccurrenceModel>()
            try {
                val sql = """
                    SELECT a.surah, s.name_ar, a.ayah, a.text_uthmani, REPLACE(GROUP_CONCAT(DISTINCT w.text), ',', '، ')
                    FROM word_morphology wm
                    JOIN word_ayah wa ON wa.id = wm.word_ayah_id
                    JOIN ayat a ON a.id = wa.ayah_id
                    JOIN surahs s ON s.id = a.surah
                    JOIN words w ON w.id = wa.word_id
                    WHERE wm.root_id = ?
                    GROUP BY a.id
                    ORDER BY a.surah ASC, a.ayah ASC
                    LIMIT ? OFFSET ?
                """.trimIndent()
                val cursor = db.rawQuery(sql, arrayOf(rootId.toString(), limit.toString(), offset.toString()))
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            AyahOccurrenceModel(
                                surahId = it.getInt(0),
                                surahNameAr = it.getString(1) ?: "",
                                ayahNum = it.getInt(2),
                                textUthmani = sanitizeUthmanicText(it.getString(3) ?: ""),
                                matchedWordText = sanitizeUthmanicText(it.getString(4) ?: "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
            list
        }.orEmpty()
    }

    override suspend fun getAllRootOccurrences(rootId: Int): List<AyahOccurrenceModel> = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            val list = mutableListOf<AyahOccurrenceModel>()
            try {
                val sql = """
                    SELECT a.surah, s.name_ar, a.ayah, a.text_uthmani, REPLACE(GROUP_CONCAT(DISTINCT w.text), ',', '، ')
                    FROM word_morphology wm
                    JOIN word_ayah wa ON wa.id = wm.word_ayah_id
                    JOIN ayat a ON a.id = wa.ayah_id
                    JOIN surahs s ON s.id = a.surah
                    JOIN words w ON w.id = wa.word_id
                    WHERE wm.root_id = ?
                    GROUP BY a.id
                    ORDER BY a.surah ASC, a.ayah ASC
                """.trimIndent()
                val cursor = db.rawQuery(sql, arrayOf(rootId.toString()))
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            AyahOccurrenceModel(
                                surahId = it.getInt(0),
                                surahNameAr = it.getString(1) ?: "",
                                ayahNum = it.getInt(2),
                                textUthmani = sanitizeUthmanicText(it.getString(3) ?: ""),
                                matchedWordText = sanitizeUthmanicText(it.getString(4) ?: "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
            list
        }.orEmpty()
    }

    override suspend fun getRootOccurrencesCount(rootId: Int): Int = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            try {
                val cursor = db.rawQuery(
                    "SELECT COUNT(DISTINCT wa.ayah_id) FROM word_morphology wm JOIN word_ayah wa ON wa.id = wm.word_ayah_id WHERE wm.root_id = ?",
                    arrayOf(rootId.toString())
                )
                cursor.use { if (it.moveToNext()) it.getInt(0) else 0 }
            } catch (_: Exception) {
                0
            }
        } ?: 0
    }

    override suspend fun getRootWords(rootId: Int): List<RootWordModel> = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            val list = mutableListOf<RootWordModel>()
            try {
                // Merge diacritized variants by clean text: كَتَبَ and كَتَبُ share one row.
                // Count is DISTINCT ayat across the whole group (shared ayat counted once).
                // Display text is the clean (undiacritized) group key itself.
                val sql = """
                    SELECT MIN(w.id), COALESCE(w.text_clean, w.text), COUNT(DISTINCT wa.ayah_id), GROUP_CONCAT(DISTINCT w.id)
                    FROM word_morphology wm
                    JOIN word_ayah wa ON wa.id = wm.word_ayah_id
                    JOIN words w ON w.id = wa.word_id
                    WHERE wm.root_id = ?
                    GROUP BY COALESCE(w.text_clean, w.text)
                    ORDER BY 3 DESC, 2 ASC
                """.trimIndent()
                val cursor = db.rawQuery(sql, arrayOf(rootId.toString()))
                cursor.use {
                    while (it.moveToNext()) {
                        val ids = (it.getString(3) ?: "")
                            .split(",")
                            .mapNotNull { id -> id.toIntOrNull() }
                            .distinct()
                            .sorted()
                        list.add(
                            RootWordModel(
                                wordId = it.getInt(0),
                                text = sanitizeUthmanicText(it.getString(1) ?: ""),
                                occurrencesCount = it.getInt(2),
                                wordIds = ids.ifEmpty { listOf(it.getInt(0)) }
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
            list
        }.orEmpty()
    }

    override suspend fun getWordOccurrencesPaged(rootId: Int, wordIds: List<Int>, limit: Int, offset: Int): List<AyahOccurrenceModel> = withContext(ioDispatcher) {
        if (wordIds.isEmpty()) return@withContext emptyList()
        dbConnection.withDb { db ->
            val list = mutableListOf<AyahOccurrenceModel>()
            try {
                val placeholders = wordIds.joinToString(",") { "?" }
                val sql = """
                    SELECT a.surah, s.name_ar, a.ayah, a.text_uthmani, w.text
                    FROM word_morphology wm
                    JOIN word_ayah wa ON wa.id = wm.word_ayah_id
                    JOIN ayat a ON a.id = wa.ayah_id
                    JOIN surahs s ON s.id = a.surah
                    JOIN words w ON w.id = wa.word_id
                    WHERE wm.root_id = ? AND wa.word_id IN ($placeholders)
                    GROUP BY a.id
                    ORDER BY a.surah ASC, a.ayah ASC
                    LIMIT ? OFFSET ?
                """.trimIndent()
                val cursor = db.rawQuery(
                    sql,
                    arrayOf(rootId.toString()) + wordIds.map { it.toString() }.toTypedArray() +
                        arrayOf(limit.toString(), offset.toString())
                )
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            AyahOccurrenceModel(
                                surahId = it.getInt(0),
                                surahNameAr = it.getString(1) ?: "",
                                ayahNum = it.getInt(2),
                                textUthmani = sanitizeUthmanicText(it.getString(3) ?: ""),
                                matchedWordText = sanitizeUthmanicText(it.getString(4) ?: "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
            list
        }.orEmpty()
    }

    override suspend fun getAllWordOccurrences(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> = withContext(ioDispatcher) {
        if (wordIds.isEmpty()) return@withContext emptyList()
        dbConnection.withDb { db ->
            val list = mutableListOf<AyahOccurrenceModel>()
            try {
                val placeholders = wordIds.joinToString(",") { "?" }
                val sql = """
                    SELECT a.surah, s.name_ar, a.ayah, a.text_uthmani, w.text
                    FROM word_morphology wm
                    JOIN word_ayah wa ON wa.id = wm.word_ayah_id
                    JOIN ayat a ON a.id = wa.ayah_id
                    JOIN surahs s ON s.id = a.surah
                    JOIN words w ON w.id = wa.word_id
                    WHERE wm.root_id = ? AND wa.word_id IN ($placeholders)
                    GROUP BY a.id
                    ORDER BY a.surah ASC, a.ayah ASC
                """.trimIndent()
                val cursor = db.rawQuery(
                    sql,
                    arrayOf(rootId.toString()) + wordIds.map { it.toString() }.toTypedArray()
                )
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            AyahOccurrenceModel(
                                surahId = it.getInt(0),
                                surahNameAr = it.getString(1) ?: "",
                                ayahNum = it.getInt(2),
                                textUthmani = sanitizeUthmanicText(it.getString(3) ?: ""),
                                matchedWordText = sanitizeUthmanicText(it.getString(4) ?: "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
            list
        }.orEmpty()
    }

    override suspend fun getAllOccurrencesForWords(rootId: Int, wordIds: List<Int>): List<AyahOccurrenceModel> = withContext(ioDispatcher) {
        if (wordIds.isEmpty()) return@withContext emptyList()
        dbConnection.withDb { db ->
            val list = mutableListOf<AyahOccurrenceModel>()
            try {
                val placeholders = wordIds.joinToString(",") { "?" }
                val sql = """
                    SELECT a.surah, s.name_ar, a.ayah, a.text_uthmani, REPLACE(GROUP_CONCAT(DISTINCT w.text), ',', '، ')
                    FROM word_morphology wm
                    JOIN word_ayah wa ON wa.id = wm.word_ayah_id
                    JOIN ayat a ON a.id = wa.ayah_id
                    JOIN surahs s ON s.id = a.surah
                    JOIN words w ON w.id = wa.word_id
                    WHERE wm.root_id = ? AND wa.word_id IN ($placeholders)
                    GROUP BY a.id
                    ORDER BY a.surah ASC, a.ayah ASC
                """.trimIndent()
                val args = arrayOf(rootId.toString()) + wordIds.map { it.toString() }.toTypedArray()
                val cursor = db.rawQuery(sql, args)
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            AyahOccurrenceModel(
                                surahId = it.getInt(0),
                                surahNameAr = it.getString(1) ?: "",
                                ayahNum = it.getInt(2),
                                textUthmani = sanitizeUthmanicText(it.getString(3) ?: ""),
                                matchedWordText = sanitizeUthmanicText(it.getString(4) ?: "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
            list
        }.orEmpty()
    }

    override suspend fun getRootByText(rootText: String): RootDetail? = withContext(ioDispatcher) {
        val rootId = dbConnection.withDb { db ->
            try {
                val clean = ArabicNormalizer.normalizeAr(rootText)
                val cursor = db.rawQuery(
                    "SELECT id FROM roots WHERE root = ? OR root = ? LIMIT 1",
                    arrayOf(rootText, clean)
                )
                cursor.use { if (it.moveToNext()) it.getInt(0) else null }
            } catch (e: Exception) {
                // fallback
                null
            }
        }
        if (rootId != null) return@withContext getRootDetail(rootId)
        getSeedRoots().firstOrNull { it.root == rootText }?.let {
            getRootDetail(it.id)
        }
    }

    override suspend fun searchAll(query: String): SearchResult = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext SearchResult()
        val pageSize = com.quranwords.core.util.DatabaseConstants.SEARCH_PAGE_SIZE
        SearchResult(
            roots = searchRootsPaged(trimmed, pageSize, 0),
            masadir = searchMasadirPaged(trimmed, pageSize, 0),
            derivatives = searchDerivativesPaged(trimmed, pageSize, 0),
            ayat = searchAyatPaged(trimmed, pageSize, 0),
            words = searchWordsPaged(trimmed, pageSize, 0)
        )
    }

    override suspend fun searchRootsPaged(query: String, limit: Int, offset: Int): List<RootItem> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val normalized = ArabicNormalizer.normalizeAr(trimmed)
        val roots = dbConnection.withDb { db ->
            val list = mutableListOf<RootItem>()
            try {
                val built = SearchQueryBuilder.rootsSearchQuery(trimmed, normalized, limit, offset)
                val cursor = db.rawQuery(built.sql, built.args.map { it.toString() }.toTypedArray())
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(readRootItem(it))
                    }
                }
            } catch (e: Exception) {
                // Return the partial list (if any), as before; seeds only when the DB is unavailable.
            }
            list
        }
        if (roots != null) return@withContext roots
        getSeedRoots().filter {
            it.root.contains(trimmed) ||
                it.root.contains(normalized) ||
                it.aiModel?.contains(trimmed, ignoreCase = true) == true
        }.drop(offset).take(limit)
    }

    override suspend fun searchMasadirPaged(query: String, limit: Int, offset: Int): List<MasdarModel> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val normalized = ArabicNormalizer.normalizeAr(trimmed)
        dbConnection.withDb { db ->
            val list = mutableListOf<MasdarModel>()
            try {
                val built = SearchQueryBuilder.masadirSearchQuery(trimmed, normalized, limit, offset)
                val cursor = db.rawQuery(built.sql, built.args.map { it.toString() }.toTypedArray())
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            MasdarModel(
                                id = it.getInt(0),
                                form = it.getString(1),
                                masdarAr = it.getString(2) ?: "",
                                pattern = it.getString(3),
                                isAttested = it.getInt(4) == 1,
                                source = it.getString(5),
                                rootId = if (it.isNull(6)) null else it.getInt(6)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                // return partial list
            }
            list
        }.orEmpty()
    }

    override suspend fun searchDerivativesPaged(query: String, limit: Int, offset: Int): List<DerivativeModel> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val normalized = ArabicNormalizer.normalizeAr(trimmed)
        dbConnection.withDb { db ->
            val list = mutableListOf<DerivativeModel>()
            try {
                val built = SearchQueryBuilder.derivativesSearchQuery(trimmed, normalized, limit, offset)
                val cursor = db.rawQuery(built.sql, built.args.map { it.toString() }.toTypedArray())
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            DerivativeModel(
                                id = it.getInt(0),
                                formAr = it.getString(1) ?: "",
                                pattern = it.getString(2) ?: "",
                                derivativeType = it.getString(3) ?: "",
                                isQuranic = it.getInt(4) == 1,
                                source = it.getString(5),
                                rootId = if (it.isNull(6)) null else it.getInt(6)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                // return partial list
            }
            list
        }.orEmpty()
    }

    override suspend fun searchAyatPaged(query: String, limit: Int, offset: Int, surahFilter: Set<Int>): List<Ayah> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val normalized = ArabicNormalizer.normalizeAr(trimmed)
        val ayat = dbConnection.withDb { db ->
            val list = mutableListOf<Ayah>()
            try {
                val built = SearchQueryBuilder.ayatSearchQuery(trimmed, normalized, limit, offset, surahFilter)
                val cursor = db.rawQuery(built.sql, built.args.map { it.toString() }.toTypedArray())
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(
                            Ayah(
                                id = it.getInt(0),
                                surah = it.getInt(1),
                                ayah = it.getInt(2),
                                textUthmani = sanitizeUthmanicText(it.getString(3) ?: ""),
                                textUthmaniPlain = it.getString(4) ?: "",
                                textImlaei = it.getString(5) ?: "",
                                wordCount = it.getInt(6),
                                juz = if (it.isNull(7)) null else it.getInt(7),
                                hizb = if (it.isNull(8)) null else it.getInt(8),
                                rubElHizb = if (it.isNull(9)) null else it.getInt(9),
                                pageNumber = if (it.isNull(10)) null else it.getInt(10)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                // Return the partial list (if any), as before; seeds only when the DB is unavailable.
            }
            list
        }
        if (ayat != null) return@withContext ayat
        getSeedAyat(1).filter {
            (surahFilter.isEmpty() || it.surah in surahFilter) &&
                (it.textUthmaniPlain.contains(normalized) || it.textImlaei.contains(trimmed))
        }.drop(offset).take(limit)
    }

    override suspend fun countSearch(query: String, surahFilter: Set<Int>): SearchTotals = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext SearchTotals()
        val normalized = ArabicNormalizer.normalizeAr(trimmed)
        dbConnection.withDb { db ->
            fun countOf(built: BuiltQuery): Int = try {
                db.rawQuery(built.sql, built.args.map { it.toString() }.toTypedArray()).use { c ->
                    if (c.moveToFirst()) c.getInt(0) else 0
                }
            } catch (e: Exception) {
                0 // A failed count must not hide results.
            }
            SearchTotals(
                roots = countOf(SearchQueryBuilder.rootsCountQuery(trimmed, normalized)),
                masadir = countOf(SearchQueryBuilder.masadirCountQuery(trimmed, normalized)),
                derivatives = countOf(SearchQueryBuilder.derivativesCountQuery(trimmed, normalized)),
                ayat = countOf(SearchQueryBuilder.ayatCountQuery(trimmed, normalized, surahFilter)),
                words = countOf(SearchQueryBuilder.wordsCountQuery(trimmed, normalized))
            )
        } ?: SearchTotals()
    }

    override suspend fun searchWordsPaged(query: String, limit: Int, offset: Int): List<WordToken> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val normalized = ArabicNormalizer.normalizeAr(trimmed)
        dbConnection.withDb { db ->
            val list = mutableListOf<WordToken>()
            try {
                val q = SearchQueryBuilder.wordsSearchQuery(trimmed, normalized, limit, offset)
                val cursor = db.rawQuery(q.sql, q.args.map { it.toString() }.toTypedArray())
                cursor.use { c ->
                    while (c.moveToNext()) {
                        list.add(
                            WordToken(
                                wordId = c.getInt(0),
                                wordAyahId = 0,
                                position = 0,
                                text = sanitizeUthmanicText(c.getString(1) ?: ""),
                                textClean = sanitizeUthmanicText(c.getString(2) ?: (c.getString(3) ?: "")),
                                translation = c.getString(4) ?: "",
                                // The root probe (wordsSearchQuery): words without a
                                // morphology row stay null and the UI explains it.
                                rootId = if (c.isNull(5)) null else c.getInt(5),
                                rootText = if (c.isNull(6)) null else c.getString(6)
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
            list
        }.orEmpty()
    }

    override suspend fun getAyahDirect(surahId: Int, ayahNum: Int): Ayah? = withContext(ioDispatcher) {
        if (surahId !in 1..114 || ayahNum < 1) return@withContext null
        dbConnection.withDb { db ->
            try {
                val cursor = db.rawQuery(
                    "SELECT id, surah, ayah, text_uthmani, text_uthmani_plain, text_imlaei, word_count, juz, hizb, rub_el_hizb, page_number FROM ayat WHERE surah = ? AND ayah = ? LIMIT 1",
                    arrayOf(surahId.toString(), ayahNum.toString())
                )
                cursor.use { c ->
                    if (c.moveToNext()) {
                        Ayah(
                            id = c.getInt(0),
                            surah = surahId,
                            ayah = ayahNum,
                            textUthmani = sanitizeUthmanicText(c.getString(3) ?: ""),
                            textUthmaniPlain = c.getString(4) ?: "",
                            textImlaei = c.getString(5) ?: "",
                            wordCount = c.getInt(6),
                            juz = if (c.isNull(7)) null else c.getInt(7),
                            hizb = if (c.isNull(8)) null else c.getInt(8),
                            rubElHizb = if (c.isNull(9)) null else c.getInt(9),
                            pageNumber = if (c.isNull(10)) null else c.getInt(10)
                        )
                    } else null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    override suspend fun getSurahForPage(pageNumber: Int): Pair<Int, Int>? = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            try {
                val cursor = db.rawQuery(
                    "SELECT surah, ayah FROM ayat WHERE page_number = ? ORDER BY surah ASC, ayah ASC LIMIT 1",
                    arrayOf(pageNumber.toString())
                )
                cursor.use { c ->
                    if (c.moveToNext()) c.getInt(0) to c.getInt(1) else null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    override suspend fun getTopRoots(limit: Int): List<RootItem> = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            val list = mutableListOf<RootItem>()
            try {
                val q = SearchQueryBuilder.topRootsQuery(limit)
                val cursor = db.rawQuery(q.sql, q.args.map { it.toString() }.toTypedArray())
                cursor.use { c ->
                    while (c.moveToNext()) {
                        list.add(readRootItem(c))
                    }
                }
            } catch (_: Exception) {
            }
            list
        }.orEmpty()
    }

    override suspend fun getPagesForSurah(surahId: Int): List<Int> = withContext(ioDispatcher) {
        dbConnection.withDb { db ->
            try {
                val cursor = db.rawQuery(
                    "SELECT DISTINCT page_number FROM ayat WHERE surah = ? AND page_number IS NOT NULL ORDER BY page_number ASC",
                    arrayOf(surahId.toString())
                )
                cursor.use {
                    val list = mutableListOf<Int>()
                    while (it.moveToNext()) {
                        val p = if (it.isNull(0)) null else it.getInt(0)
                        if (p != null) list.add(p)
                    }
                    list
                }
            } catch (_: Exception) {
                emptyList()
            }
        }.orEmpty()
    }

    // Seed Data Providers for offline preview / fallback
    private fun getSeedAyat(surahId: Int): List<Ayah> {
        return if (surahId == 1) {
            listOf(
                Ayah(1, 1, 1, "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", "بسم الله الرحمن الرحيم", "بسم الله الرحمن الرحيم", 4, listOf(
                    WordToken(1, 1, 1, "بِسْمِ", "بسم", "In the name of", 1, "سمو", "P+N", "اسم مجرور", null, null, null, null, null, null, null, null, "GEN", null, null, null),
                    WordToken(2, 2, 2, "اللَّهِ", "الله", "Allah", 2, "اله", "PN", "اسم علم", null, null, null, null, null, null, null, null, "GEN", "DEF", null, null),
                    WordToken(3, 3, 3, "الرَّحْمَٰنِ", "الرحمن", "The Most Gracious", 3, "رحم", "ADJ", "صفة مشبهة", null, null, null, null, null, null, null, null, "GEN", "DEF", null, null),
                    WordToken(4, 4, 4, "الرَّحِيمِ", "الرحيم", "The Most Merciful", 3, "رحم", "ADJ", "صفة مشبهة", null, null, null, null, null, null, null, null, "GEN", "DEF", null, null)
                )),
                Ayah(2, 1, 2, "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ", "الحمد لله رب العالمين", "الحمد لله رب العالمين", 4, listOf(
                    WordToken(5, 5, 1, "الْحَمْدُ", "الحمد", "All praise is due to", 4, "حمد", "N", "اسم", null, null, null, null, null, null, null, null, "NOM", "DEF", null, null),
                    WordToken(6, 6, 2, "لِلَّهِ", "لله", "Allah", 2, "اله", "P+PN", "جار ومجرور", null, null, null, null, null, null, null, null, "GEN", "DEF", null, null),
                    WordToken(7, 7, 3, "رَبِّ", "رب", "Lord of", 5, "ربب", "N", "صفة / نعت", null, null, null, null, null, null, null, null, "GEN", null, null, null),
                    WordToken(8, 8, 4, "الْعَالَمِينَ", "العالمين", "the worlds", 6, "علم", "N", "مضاف إليه", null, null, null, null, null, null, null, "MP", "GEN", "DEF", null, null)
                )),
                Ayah(3, 1, 3, "الرَّحْمَٰنِ الرَّحِيمِ", "الرحمن الرحيم", "الرحمن الرحيم", 2, listOf(
                    WordToken(9, 9, 1, "الرَّحْمَٰنِ", "الرحمن", "The Most Gracious", 3, "رحم", "ADJ", "صفة", null, null, null, null, null, null, null, null, "GEN", "DEF", null, null),
                    WordToken(10, 10, 2, "الرَّحِيمِ", "الرحيم", "The Most Merciful", 3, "رحم", "ADJ", "صفة", null, null, null, null, null, null, null, null, "GEN", "DEF", null, null)
                )),
                Ayah(4, 1, 4, "مَالِكِ يَوْمِ الدِّينِ", "مالك يوم الدين", "مالك يوم الدين", 3, listOf(
                    WordToken(11, 11, 1, "مَالِكِ", "مالك", "Master of", 7, "ملك", "ACTPCPL", "اسم فاعل", null, null, null, null, null, null, null, null, "GEN", null, "ACTPCPL", null),
                    WordToken(12, 12, 2, "يَوْمِ", "يوم", "the Day of", 8, "يوم", "N", "مضاف إليه", null, null, null, null, null, null, null, null, "GEN", null, null, null),
                    WordToken(13, 13, 3, "الدِّينِ", "الدين", "Judgment", 9, "دين", "N", "مضاف إليه", null, null, null, null, null, null, null, null, "GEN", "DEF", null, null)
                )),
                Ayah(5, 1, 5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", "إياك نعبد وإياك نستعين", "إياك نعبد وإياك نستعين", 4, listOf(
                    WordToken(14, 14, 1, "إِيَّاكَ", "إياك", "You alone", 10, null, "PRON", "ضمير نصب منفصل", null, null, null, null, null, null, null, null, "ACC", null, null, null),
                    WordToken(15, 15, 2, "نَعْبُدُ", "نعبد", "we worship", 11, "عبد", "V", "فعل مضارع", "I", "فعل ثلاثي مجرد", "IMPF", "IND", "ACT", "1", "M", "P", null, null, null, null),
                    WordToken(16, 16, 3, "وَإِيَّاكَ", "وإياك", "and You alone", 10, null, "CONJ+PRON", "معطوف", null, null, null, null, null, null, null, null, "ACC", null, null, null),
                    WordToken(17, 17, 4, "نَسْتَعِينُ", "نستعين", "we ask for help", 12, "عون", "V", "فعل استفعال", "X", "الاستفعال", "IMPF", "IND", "ACT", "1", "M", "P", null, null, null, null)
                )),
                Ayah(6, 1, 6, "اهْدِنَا الصِّرَاطَ الْمُسْتَقِيمَ", "اهدنا الصراط المستقيم", "اهدنا الصراط المستقيم", 3, listOf(
                    WordToken(18, 18, 1, "اهْدِنَا", "اهدنا", "Guide us to", 13, "هدي", "V+PRON", "فعل أمر دعائي", "I", "مجرد ثلاثي", "IMPV", null, "ACT", "2", "M", "S", null, null, null, null),
                    WordToken(19, 19, 2, "الصِّرَاطَ", "الصراط", "the straight path", 14, "صرط", "N", "مفعول به ثان", null, null, null, null, null, null, null, null, "ACC", "DEF", null, null),
                    WordToken(20, 20, 3, "الْمُسْتَقِيمَ", "المستقيم", "straight", 15, "قوم", "ACTPCPL", "اسم فاعل", "X", "الاستفعال", null, null, null, null, null, null, "ACC", "DEF", "ACTPCPL", null)
                )),
                Ayah(7, 1, 7, "صِرَاطَ الَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ الْمَغْضُوبِ عَلَيْهِمْ وَلَا الضَّالِّينَ", "صراط الذين أنعمت عليهم غير المغضوب عليهم ولا الضالين", "صراط الذين أنعمت عليهم غير المغضوب عليهم ولا الضالين", 9, listOf(
                    WordToken(21, 21, 1, "صِرَاطَ", "صراط", "The path of", 14, "صرط", "N", "بدل", null, null, null, null, null, null, null, null, "ACC", null, null, null),
                    WordToken(22, 22, 2, "الَّذِينَ", "الذين", "those", 16, null, "REL", "اسم موصول", null, null, null, null, null, null, null, null, "GEN", null, null, null),
                    WordToken(23, 23, 3, "أَنْعَمْتَ", "أنعمت", "You have blessed", 17, "نعم", "V", "فعل ماض", "IV", "الإفعال", "PERF", null, "ACT", "2", "M", "S", null, null, null, null),
                    WordToken(24, 24, 4, "عَلَيْهِمْ", "عليهم", "upon them", 18, null, "P+PRON", "جار ومجرور", null, null, null, null, null, null, null, null, null, null, null, null),
                    WordToken(25, 25, 5, "غَيْرِ", "غير", "not of", 19, "غير", "N", "بدل / نعت", null, null, null, null, null, null, null, null, "GEN", null, null, null),
                    WordToken(26, 26, 6, "الْمَغْضُوبِ", "المغضوب", "those who incurred anger", 20, "غضب", "PASSPCPL", "اسم مفعول", "I", "مجرد ثلاثي", null, null, null, null, null, null, "GEN", "DEF", "PASSPCPL", null),
                    WordToken(27, 27, 7, "عَلَيْهِمْ", "عليهم", "upon them", 18, null, "P+PRON", "جار ومجرور", null, null, null, null, null, null, null, null, null, null, null, null),
                    WordToken(28, 28, 8, "وَلَا", "ولا", "and not of", 21, null, "CONJ+NEG", "حرف عطف ونفي", null, null, null, null, null, null, null, null, null, null, null, null),
                    WordToken(29, 29, 9, "الضَّالِّينَ", "الضالين", "those who are astray", 22, "ضلل", "ACTPCPL", "اسم فاعل", "I", "مجرد ثلاثي", null, null, null, null, "M", "P", "GEN", "DEF", "ACTPCPL", null)
                ))
            )
        } else {
            listOf(
                Ayah(surahId * 1000 + 1, surahId, 1, "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", "بسم الله الرحمن الرحيم", "بسم الله الرحمن الرحيم", 4, listOf(
                    WordToken(1, 1, 1, "بِسْمِ", "بسم", "In the name of", 1, "سمو", "P+N", "اسم مجرور"),
                    WordToken(2, 2, 2, "اللَّهِ", "الله", "Allah", 2, "اله", "PN", "اسم علم"),
                    WordToken(3, 3, 3, "الرَّحْمَٰنِ", "الرحمن", "The Most Gracious", 3, "رحم", "ADJ", "صفة مشبهة"),
                    WordToken(4, 4, 4, "الرَّحِيمِ", "الرحيم", "The Most Merciful", 3, "رحم", "ADJ", "صفة مشبهة")
                ))
            )
        }
    }

    private fun getSeedRoots(): List<RootItem> {
        return listOf(
            RootItem(id = 1, root = "كتب", glossAr = "الكِتابة والخَطّ وفرض الشيء وإيجابه", glossEn = "To write, prescribe, record", masadirCount = 6, derivativesCount = 18, occurrencesCount = 319),
            RootItem(id = 2, root = "علم", glossAr = "إدراك الشيء بحقيقته واليقين والمعرفة", glossEn = "To know, perceive, learn", masadirCount = 9, derivativesCount = 24, occurrencesCount = 854),
            RootItem(id = 3, root = "رحم", glossAr = "الرِّقَّةُ والعَطْفُ والمَغْفِرَةُ والإحسان", glossEn = "To show mercy, have compassion", masadirCount = 4, derivativesCount = 12, occurrencesCount = 339),
            RootItem(id = 4, root = "حمد", glossAr = "الثَّناءُ بالجَمِيلِ على جِهَةِ التَّعْظِيم", glossEn = "To praise, commend, thank", masadirCount = 3, derivativesCount = 8, occurrencesCount = 68),
            RootItem(id = 5, root = "قرا", glossAr = "الجَمْعُ والضَّمُّ وتِلاوَةُ الكَلام", glossEn = "To read, recite, proclaim", masadirCount = 4, derivativesCount = 10, occurrencesCount = 88),
            RootItem(id = 6, root = "هدي", glossAr = "الإرْشادُ والدَّلالَةُ والتَّوْجِيهُ للحق", glossEn = "To guide, direct, lead", masadirCount = 5, derivativesCount = 15, occurrencesCount = 316),
            RootItem(id = 7, root = "نزل", glossAr = "الانْحِطاطُ مِن عُلْوٍ والوُرُودُ والضِّيافة", glossEn = "To descend, send down, reveal", masadirCount = 7, derivativesCount = 21, occurrencesCount = 293),
            RootItem(id = 8, root = "عبد", glossAr = "الخُضُوعُ والتَّذَلُّلُ والطَّاعَة", glossEn = "To worship, serve, obey", masadirCount = 4, derivativesCount = 14, occurrencesCount = 275),
            RootItem(id = 9, root = "خلق", glossAr = "التَّقْدِيرُ وإيجادُ الشَّيْءِ على غَيْرِ مِثال", glossEn = "To create, measure, fashion", masadirCount = 5, derivativesCount = 16, occurrencesCount = 261),
            RootItem(id = 10, root = "أمن", glossAr = "السَّكِينَةُ وطُمَأْنِينَةُ النَّفْسِ والتَّصْدِيق", glossEn = "To be safe, trust, believe", masadirCount = 8, derivativesCount = 22, occurrencesCount = 879)
        )
    }

    private fun getSeedRootDetail(rootId: Int): RootDetail {
        val rootItem = getSeedRoots().firstOrNull { it.id == rootId } ?: getSeedRoots()[0]
        return RootDetail(
            item = rootItem,
            aiModel = "seed-preview",
            aiGeneratedAt = "2026-08-25T00:00:00+00:00",
            meanings = listOf(
                RootMeaningModel(1, "لسان العرب: الكَتْبُ: الضم والجمع، وكَتَبَ الشيءَ يَكْتُبُهُ كَتْباً وكِتاباً وكِتابةً: خطه، وسُمّي الكِتابُ كِتاباً لاجتماع حُرُوفه وكَلِماته.", "لسان العرب لابن منظور"),
                RootMeaningModel(2, "الصحاح في اللغة: الكَتْبُ: الخَرزُ، والكِتابُ والكِتابَةُ معروفان، واستكتَبْته: سأَلته أَن يَكْتُبَ لي، والكَتيبةُ: الجَيشُ لاجتماعهم.", "الصحاح للجوهري"),
                RootMeaningModel(3, "معجم مقاييس اللغة: الكاف والتاء والباء أصلٌ صحيحٌ واحد يدلّ على جمع شيء إلى شيء، ومنه الكِتاب والكِتابة، والكَتيبة من الخيل.", "مقاييس اللغة لابن فارس")
            ),
            masadir = listOf(
                MasdarModel(1, "I", "كِتَابَة", "فِعَالَة", true, "quran_vn"),
                MasdarModel(2, "I", "كَتْب", "فَعْل", true, "quran_vn"),
                MasdarModel(3, "II", "تَكْتِيب", "تَفْعِيل", false, "pattern"),
                MasdarModel(4, "III", "مُكَاتَبَة", "مُفَاعَلَة", true, "quran_vn"),
                MasdarModel(5, "VIII", "اكْتِتَاب", "افْتِعَال", true, "quran_vn"),
                MasdarModel(6, "X", "اسْتِكْتَاب", "اسْتِفْعَال", false, "pattern")
            ),
            derivatives = listOf(
                DerivativeModel(1, "كَاتِب", "فَاعِل", "اسم فاعل", true, "quranic"),
                DerivativeModel(2, "مَكْتُوب", "مَفْعُول", "اسم مفعول", true, "quranic"),
                DerivativeModel(3, "كِتَاب", "فِعَال", "اسم عين / مصدر", true, "quranic"),
                DerivativeModel(4, "كُتُب", "فُعُل", "جمع تكسير", true, "quranic"),
                DerivativeModel(5, "مَكْتَبَة", "مَفْعَلَة", "اسم مكان", false, "camel"),
                DerivativeModel(6, "مُكْتَتِب", "مُفْتَعِل", "اسم فاعل مزيد", false, "pattern")
            ),
            ayatOccurrences = listOf(
                AyahOccurrenceModel(2, "البقرة", 183, "يَا أَيُّهَا الَّذِينَ آمَنُوا كُتِبَ عَلَيْكُمُ الصِّيَامُ كَمَا كُتِبَ عَلَى الَّذِينَ مِن قَبْلِكُمْ", "كُتِبَ"),
                AyahOccurrenceModel(2, "البقرة", 282, "يَا أَيُّهَا الَّذِينَ آمَنُوا إِذَا تَدَايَنتُم بِدَيْنٍ إِلَىٰ أَجَلٍ مُّسَمًّى فَاكْتُبُوهُ ۚ وَلْيَكْتُب بَّيْنَكُمْ كَاتِبٌ بِالْعَدْلِ", "فَاكْتُبُوهُ"),
                AyahOccurrenceModel(2, "البقرة", 2, "ذَٰلِكَ الْكِتَابُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى لِّلْمُتَّقِينَ", "الْكِتَابُ"),
                AyahOccurrenceModel(4, "النساء", 103, "إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَّوْقُوتًا", "كِتَابًا"),
                AyahOccurrenceModel(6, "الأنعام", 12, "قُل لِّمَن مَّا فِي السَّمَاوَاتِ وَالْأَرْضِ ۖ قُل لِّلَّهِ ۚ كَتَبَ عَلَىٰ نَفْسِهِ الرَّحْمَةَ", "كَتَبَ")
            )
        )
    }
}
