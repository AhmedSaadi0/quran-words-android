package com.quranwords.domain.model

data class Surah(
    val id: Int,
    val nameAr: String,
    val nameEn: String,
    val ayahCount: Int,
    val revelationType: String,
    val juzStart: Int
)

data class Ayah(
    val id: Int,
    val surah: Int,
    val ayah: Int,
    val textUthmani: String,
    val textUthmaniPlain: String,
    val textImlaei: String,
    val wordCount: Int,
    val words: List<WordToken> = emptyList(),
    val juz: Int? = null,
    val hizb: Int? = null,
    val rubElHizb: Int? = null,
    val pageNumber: Int? = null
)

data class WordToken(
    val wordId: Int,
    val wordAyahId: Int,
    val position: Int,
    val text: String,
    val textClean: String,
    val translation: String,
    val rootId: Int? = null,
    val rootText: String? = null,
    val pos: String? = null,
    val posNameAr: String? = null,
    val form: String? = null,
    val formNameAr: String? = null,
    val aspect: String? = null,
    val mood: String? = null,
    val voice: String? = null,
    val person: String? = null,
    val gender: String? = null,
    val number: String? = null,
    val grammaticalCase: String? = null,
    val state: String? = null,
    val derivation: String? = null,
    val special: String? = null,
    val segments: String? = null
)

data class RootItem(
    val id: Int,
    val root: String,
    val glossAr: String? = null,
    val glossEn: String? = null,
    /**
     * AI model that produced the root summary (`root_ai_summary.model`) — the
     * raw value as stored in the database, never mapped to friendly names
     * because the model list changes with every corpus release.
     */
    val aiModel: String? = null,
    val masadirCount: Int = 0,
    val derivativesCount: Int = 0,
    val occurrencesCount: Int = 0
)

data class RootDetail(
    val item: RootItem,
    val aiModel: String? = null,
    val aiGeneratedAt: String? = null,
    val aiExtended: AiExtendedSummary = AiExtendedSummary(),
    val meanings: List<RootMeaningModel> = emptyList(),
    val masadir: List<MasdarModel> = emptyList(),
    val derivatives: List<DerivativeModel> = emptyList(),
    val words: List<WordToken> = emptyList(),
    val ayatOccurrences: List<AyahOccurrenceModel> = emptyList()
)

data class AiExtendedSection(
    val text: String? = null,
    val refs: List<String> = emptyList()
) {
    fun isNotBlank(): Boolean = !text.isNullOrBlank()
}

data class AiExtendedSummary(
    val hissi: AiExtendedSection = AiExtendedSection(),
    val tatawwur: AiExtendedSection = AiExtendedSection(),
    val furuq: AiExtendedSection = AiExtendedSection()
) {
    fun sections(): List<AiExtendedSection> = listOf(hissi, tatawwur, furuq)

    /** Tag of the first non-blank section in display order, or null when empty. */
    fun firstVisibleTag(): String? = when {
        hissi.isNotBlank() -> "hissi"
        tatawwur.isNotBlank() -> "tatawwur"
        furuq.isNotBlank() -> "furuq"
        else -> null
    }

    /** The section behind a tag used by copy/report events. */
    fun section(tag: String): AiExtendedSection? = when (tag) {
        "hissi" -> hissi
        "tatawwur" -> tatawwur
        "furuq" -> furuq
        else -> null
    }
}

data class RootMeaningModel(
    val id: Int,
    val definition: String,
    val bookName: String,
    val sourceUrl: String? = null
)

data class MasdarModel(
    val id: Int,
    val form: String?,
    val masdarAr: String,
    val pattern: String?,
    val isAttested: Boolean,
    val source: String? = null,
    /** Owning root — lets search results open the root detail directly. */
    val rootId: Int? = null
)

data class DerivativeModel(
    val id: Int,
    val formAr: String,
    val pattern: String,
    val derivativeType: String,
    val isQuranic: Boolean,
    val source: String? = null,
    /** Owning root — lets search results open the root detail directly. */
    val rootId: Int? = null
)

data class AyahOccurrenceModel(
    val surahId: Int,
    val surahNameAr: String,
    val ayahNum: Int,
    val textUthmani: String,
    val matchedWordText: String
)

data class RootWordModel(
    val wordId: Int,
    val text: String,
    val occurrencesCount: Int,
    /**
     * All diacritized variant ids merged into this group (same clean text).
     * [wordId] is the smallest id and acts as the stable group key.
     * Defaults to [wordId] alone so single-variant call sites keep working.
     */
    val wordIds: List<Int> = emptyList()
) {
    /** Effective id list: explicit group or the single representative id. */
    val allIds: List<Int> get() = if (wordIds.isEmpty()) listOf(wordId) else wordIds
}

data class SearchResult(
    val roots: List<RootItem> = emptyList(),
    val masadir: List<MasdarModel> = emptyList(),
    val derivatives: List<DerivativeModel> = emptyList(),
    val ayat: List<Ayah> = emptyList(),
    val words: List<WordToken> = emptyList(),
    val surahs: List<Surah> = emptyList(),
    val exactReference: Ayah? = null,
    /** Real hit totals from COUNT queries — never the loaded page size. */
    val totals: SearchTotals = SearchTotals()
)

data class SearchTotals(
    val roots: Int = 0,
    val masadir: Int = 0,
    val derivatives: Int = 0,
    val ayat: Int = 0,
    val words: Int = 0
)
