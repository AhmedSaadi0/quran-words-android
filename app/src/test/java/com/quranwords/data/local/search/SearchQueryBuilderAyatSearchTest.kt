package com.quranwords.data.local.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ayat query backs both the AYAHS scope and every paged load, so the
 * multi-surah filter must reach the SQL as bound terms.
 */
class SearchQueryBuilderAyatSearchTest {

    @Test
    fun `empty filter leaves the select unfiltered`() {
        val built = SearchQueryBuilder.ayatSearchQuery("كتب", "كتب", 20, 0, emptySet())

        assertFalse(built.sql.contains("surah IN"))
        assertEquals(4, built.args.size)
    }

    @Test
    fun `several surahs become an IN list of bound terms`() {
        val built = SearchQueryBuilder.ayatSearchQuery("كتب", "كتب", 20, 40, setOf(2, 18))

        assertTrue(built.sql.contains("surah IN (?,?) AND"))
        assertEquals(listOf("2", "18"), built.args.take(2).map { it.toString() })
        assertEquals(6, built.args.size)
        assertEquals("20", built.args[built.args.size - 2].toString())
        assertEquals("40", built.args.last().toString())
    }

    @Test
    fun `multi word queries AND every term after the filter`() {
        val built = SearchQueryBuilder.ayatSearchQuery("ربي رحيم", "ربي رحيم", 20, 0, setOf(3))

        assertEquals(2, built.sql.split("text_uthmani_plain LIKE ?").size - 1)
        // filter + 2 terms × 2 columns + limit + offset
        assertEquals(7, built.args.size)
    }

    @Test
    fun `like wildcards in the query are escaped`() {
        val built = SearchQueryBuilder.ayatSearchQuery("%_", "%_", 20, 0, emptySet())

        assertTrue(built.args.take(2).all { it.toString().contains("\\%") && it.toString().contains("\\_") })
    }

    @Test
    fun `count query mirrors the search filter without limit or offset`() {
        val count = SearchQueryBuilder.ayatCountQuery("كتب", "كتب", setOf(2, 18))
        val page = SearchQueryBuilder.ayatSearchQuery("كتب", "كتب", 20, 40, setOf(2, 18))

        assertTrue(count.sql.startsWith("SELECT COUNT(*) FROM ayat WHERE "))
        assertFalse(count.sql.contains("LIMIT"))
        assertTrue(count.sql.contains("surah IN (?,?) AND"))
        // Same bind args, minus the paging pair.
        assertEquals(page.args.take(3).toList(), count.args.toList())
    }

    @Test
    fun `every scope count uses the same terms as its paged query`() {
        val pairs = listOf(
            SearchQueryBuilder.wordsCountQuery("كتب", "كتب") to
                SearchQueryBuilder.wordsSearchQuery("كتب", "كتب", 20, 40),
            SearchQueryBuilder.rootsCountQuery("كتب", "كتب") to
                SearchQueryBuilder.rootsSearchQuery("كتب", "كتب", 20, 40),
            SearchQueryBuilder.masadirCountQuery("كتب", "كتب") to
                SearchQueryBuilder.masadirSearchQuery("كتب", "كتب", 20, 40),
            SearchQueryBuilder.derivativesCountQuery("كتب", "كتب") to
                SearchQueryBuilder.derivativesSearchQuery("كتب", "كتب", 20, 40)
        )

        pairs.forEach { (count, page) ->
            assertTrue(count.sql.contains("COUNT("))
            assertFalse(count.sql.contains("LIMIT"))
            assertEquals(page.args.dropLast(2).toList(), count.args.toList())
        }
    }
}
