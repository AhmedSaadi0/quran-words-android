package com.quranwords.ui.surah.detail.components

import com.quranwords.domain.model.Ayah
import com.quranwords.domain.model.WordToken

/** Shared gesture seam passed from the screen to both reading modes. */
data class WordInteractionCallbacks(
    /** Opens the word's root & morphology sheet (tap or long press per user preference). */
    val onOpenWord: (WordToken, Ayah) -> Unit,
    /** Toggles the reading chrome (the other half of the same preference). */
    val onToggleChrome: () -> Unit
)
