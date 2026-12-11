package com.quranwords.ui.surah.detail.components

import com.quranwords.domain.model.Ayah
import com.quranwords.domain.model.WordToken
import org.junit.Assert.assertEquals
import org.junit.Test

/** The swap preference and the always-on ayah-marker rule, without Compose. */
class ReaderGestureActionTest {

    private val word = WordToken(
        wordId = 1, wordAyahId = 1, position = 1,
        text = "كلمة", textClean = "كلمة", translation = ""
    )
    private val ayah = Ayah(1, 1, 1, "نص", "نص", "نص", 1)
    private val wordHit = MushafHit.Word(WordHit(word, ayah))
    private val markerHit = MushafHit.AyahMarker(1)

    private fun action(hit: MushafHit?, long: Boolean, swap: Boolean) =
        readerGestureAction(hit, isLongPress = long, swapWordGestures = swap)

    @Test
    fun `default tap toggles chrome`() {
        assertEquals(ReaderGestureAction.ToggleChrome, action(null, long = false, swap = false))
        assertEquals(ReaderGestureAction.ToggleChrome, action(wordHit, long = false, swap = false))
        assertEquals(ReaderGestureAction.ToggleChrome, action(markerHit, long = false, swap = false))
    }

    @Test
    fun `default long press opens the word`() {
        assertEquals(ReaderGestureAction.OpenWord, action(wordHit, long = true, swap = false))
    }

    @Test
    fun `default long press on the ayah marker enters selection`() {
        assertEquals(ReaderGestureAction.EnterSelection, action(markerHit, long = true, swap = false))
    }

    @Test
    fun `default long press on blank does nothing`() {
        assertEquals(ReaderGestureAction.None, action(null, long = true, swap = false))
    }

    @Test
    fun `swapped tap opens the word`() {
        assertEquals(ReaderGestureAction.OpenWord, action(wordHit, long = false, swap = true))
    }

    @Test
    fun `swapped tap on the marker or blank keeps chrome`() {
        assertEquals(ReaderGestureAction.ToggleChrome, action(markerHit, long = false, swap = true))
        assertEquals(ReaderGestureAction.ToggleChrome, action(null, long = false, swap = true))
    }

    @Test
    fun `swapped long press toggles chrome`() {
        assertEquals(ReaderGestureAction.ToggleChrome, action(wordHit, long = true, swap = true))
        assertEquals(ReaderGestureAction.ToggleChrome, action(null, long = true, swap = true))
    }

    @Test
    fun `ayah marker long press always selects, even swapped`() {
        assertEquals(ReaderGestureAction.EnterSelection, action(markerHit, long = true, swap = true))
    }
}
