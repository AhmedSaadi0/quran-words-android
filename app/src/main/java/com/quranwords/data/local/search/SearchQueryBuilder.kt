package com.quranwords.data.local.search

import com.quranwords.data.local.db.RootProjection

/**
 * Safe dynamic query builder (Full Plan v2, Fix #2).
 *
 * Every LIKE term goes through bind args — user input NEVER enters the
 * SQL string — so multi-word AND queries are 100% injection-proof.
 * The Room DAO wraps the built SQL in a SimpleSQLiteQuery; the
 * repository reaches the same SQL/args via android rawQuery.
 * Pure + unit-testable.
 */
data class BuiltQuery(val sql: String, val args: Array<Any>)

object SearchQueryBuilder {
    /** Escapes LIKE wildcards so % / _ in user input cannot fan out. */
    fun escapeLike(term: String): String =
        term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun likeArg(term: String) = "%${escapeLike(term)}%"
    private val WORD_SPLIT = Regex("\\s+")

    fun ayatSearchQuery(
        trimmed: String,
        normalized: String,
        limit: Int,
        offset: Int,
        surahFilter: Set<Int> = emptySet()
    ): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = ayatWhere(trimmed, normalized, surahFilter, args)
        args.add(limit.toString())
        args.add(offset.toString())
        return BuiltQuery(
            "SELECT id, surah, ayah, text_uthmani, text_uthmani_plain, text_imlaei, " +
                "word_count, juz, hizb, rub_el_hizb, page_number FROM ayat WHERE $where " +
                "ORDER BY surah ASC, ayah ASC LIMIT ? OFFSET ?",
            args.toTypedArray()
        )
    }

    /** True hit count for the same WHERE as [ayatSearchQuery] — never the page size. */
    fun ayatCountQuery(
        trimmed: String,
        normalized: String,
        surahFilter: Set<Int> = emptySet()
    ): BuiltQuery {
        val args = mutableListOf<Any>()
        return BuiltQuery("SELECT COUNT(*) FROM ayat WHERE ${ayatWhere(trimmed, normalized, surahFilter, args)}", args.toTypedArray())
    }

    private fun ayatWhere(
        trimmed: String,
        normalized: String,
        surahFilter: Set<Int>,
        args: MutableList<Any>
    ): String {
        val words = normalized.split(WORD_SPLIT).filter { it.length >= 2 }
        val where = StringBuilder()
        if (surahFilter.isNotEmpty()) {
            where.append("surah IN (").append(surahFilter.joinToString(",") { "?" }).append(") AND ")
            surahFilter.forEach { args.add(it.toString()) }
        }
        if (words.size > 1) {
            // Multi-word AND — each word as bind arg (never concatenated).
            where.append(words.joinToString(" AND ") {
                "(text_uthmani_plain LIKE ? OR text_imlaei LIKE ?)"
            })
            for (w in words) {
                args.add(likeArg(w))
                args.add(likeArg(w))
            }
        } else {
            where.append("(text_uthmani_plain LIKE ? OR text_imlaei LIKE ?)")
            args.add(likeArg(normalized))
            args.add(likeArg(trimmed))
        }
        return where.toString()
    }

    /** True hit count for the same WHERE as [wordsSearchQuery]. */
    fun wordsCountQuery(trimmed: String, normalized: String): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = wordsWhere(trimmed, normalized, args)
        return BuiltQuery("SELECT COUNT(*) FROM words w WHERE $where", args.toTypedArray())
    }

    /**
     * Words search: clean/plain/translation + English LIKE (D5), plus the
     * word's root via a correlated probe through the morphology chain
     * (word_ayah → word_morphology → roots) so every result row can open its
     * root detail. The filtered words run as an inner subselect first, so the
     * probe executes only for the page's ≤limit rows (indexed by word_ayah's
     * word_id) — never a per-full-table join.
     */
    fun wordsSearchQuery(trimmed: String, normalized: String, limit: Int, offset: Int): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = wordsWhere(trimmed, normalized, args)
        args.add(limit.toString())
        args.add(offset.toString())
        return BuiltQuery(
            "SELECT t.id, t.text, t.text_clean, t.text_plain, t.translation, r.id, r.root " +
                "FROM (" +
                "SELECT w.id, w.text, w.text_clean, w.text_plain, w.translation FROM words w " +
                "WHERE $where ORDER BY w.id ASC LIMIT ? OFFSET ?" +
                ") t " +
                "LEFT JOIN roots r ON r.id = (" +
                "SELECT wm.root_id FROM word_morphology wm " +
                "JOIN word_ayah wa ON wa.id = wm.word_ayah_id " +
                "WHERE wa.word_id = t.id AND wm.root_id IS NOT NULL LIMIT 1" +
                ")",
            args.toTypedArray()
        )
    }

    private fun wordsWhere(trimmed: String, normalized: String, args: MutableList<Any>): String {
        args.add(likeArg(normalized))
        args.add(likeArg(normalized))
        args.add(likeArg(trimmed))
        args.add(likeArg(trimmed))
        return "(w.text_plain LIKE ? OR w.text_clean LIKE ? OR w.text LIKE ? OR w.translation LIKE ?)"
    }

    fun topRootsQuery(limit: Int): BuiltQuery =
        BuiltQuery(
            "SELECT ${RootProjection.COLUMNS} ${RootProjection.FROM} " +
                "ORDER BY r.occurrences_count DESC LIMIT ?",
            arrayOf(limit.toString())
        )

    /** True hit count for the same WHERE as [rootsSearchQuery] (joins can 1:N). */
    fun rootsCountQuery(trimmed: String, normalized: String): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = rootsWhere(trimmed, normalized, args)
        return BuiltQuery("SELECT COUNT(DISTINCT r.id) ${RootProjection.FROM} WHERE $where", args.toTypedArray())
    }

    /**
     * Roots search: root text OR the AI model that produced the summary.
     *
     * The model column (`root_ai_summary.model`) is Latin ("muse-spark-1.3"),
     * and SQLite's `LIKE` is case-insensitive for ASCII by default — so
     * "muse" matches "Muse Spark 1.3 …" without any extra lowering. Every
     * term goes through bind args (never concatenated).
     */
    fun rootsSearchQuery(trimmed: String, normalized: String, limit: Int, offset: Int): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = rootsWhere(trimmed, normalized, args)
        args.add(limit.toString())
        args.add(offset.toString())
        return BuiltQuery(
            "SELECT ${RootProjection.COLUMNS} ${RootProjection.FROM} " +
                "WHERE $where ORDER BY r.id ASC LIMIT ? OFFSET ?",
            args.toTypedArray()
        )
    }

    private fun rootsWhere(trimmed: String, normalized: String, args: MutableList<Any>): String {
        args.add(likeArg(normalized))
        args.add(likeArg(trimmed))
        args.add(likeArg(normalized))
        args.add(likeArg(trimmed))
        return "r.root LIKE ? OR r.root LIKE ? OR ra.model LIKE ? OR ra.model LIKE ?"
    }

    fun masadirSearchQuery(trimmed: String, normalized: String, limit: Int, offset: Int): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = masadirWhere(trimmed, normalized, args)
        args.add(limit.toString())
        args.add(offset.toString())
        return BuiltQuery(
            "SELECT id, form, masdar_ar, pattern, is_attested, source, root_id FROM masadir " +
                "WHERE $where ORDER BY id ASC LIMIT ? OFFSET ?",
            args.toTypedArray()
        )
    }

    fun masadirCountQuery(trimmed: String, normalized: String): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = masadirWhere(trimmed, normalized, args)
        return BuiltQuery("SELECT COUNT(*) FROM masadir WHERE $where", args.toTypedArray())
    }

    private fun masadirWhere(trimmed: String, normalized: String, args: MutableList<Any>): String {
        args.add(likeArg(normalized))
        args.add(likeArg(trimmed))
        return "(masdar_plain LIKE ? OR masdar_ar LIKE ?)"
    }

    fun derivativesSearchQuery(trimmed: String, normalized: String, limit: Int, offset: Int): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = derivativesWhere(trimmed, normalized, args)
        args.add(limit.toString())
        args.add(offset.toString())
        return BuiltQuery(
            "SELECT id, form_ar, pattern, derivative_type, is_quranic, source, root_id FROM derivatives " +
                "WHERE $where ORDER BY id ASC LIMIT ? OFFSET ?",
            args.toTypedArray()
        )
    }

    fun derivativesCountQuery(trimmed: String, normalized: String): BuiltQuery {
        val args = mutableListOf<Any>()
        val where = derivativesWhere(trimmed, normalized, args)
        return BuiltQuery("SELECT COUNT(*) FROM derivatives WHERE $where", args.toTypedArray())
    }

    private fun derivativesWhere(trimmed: String, normalized: String, args: MutableList<Any>): String {
        args.add(likeArg(normalized))
        args.add(likeArg(trimmed))
        return "(form_plain LIKE ? OR form_ar LIKE ?)"
    }
}
