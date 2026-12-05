package com.quranwords.ui.surah.detail.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import com.quranwords.core.util.AyahRef
import com.quranwords.domain.model.Ayah

/** Stable gesture lambdas; inputs are read fresh so layout-only keys stay put. */
internal data class MushafGestures(
    val onTap: (Offset) -> Unit,
    val onLongPress: (Offset) -> Unit
)

/** What a press does outside selection mode (the ayah marker never swaps). */
internal enum class ReaderGestureAction { ToggleChrome, OpenWord, EnterSelection, None }

/**
 * Pure map of one press to its action. Outside selection mode a single tap
 * toggles the chrome and a long press opens the word; swapping the two is the
 * user preference, except that a long press on the ayah marker always enters
 * selection. A swapped tap on the marker keeps the chrome so no tap is dead.
 */
internal fun readerGestureAction(
    hit: MushafHit?,
    isLongPress: Boolean,
    swapWordGestures: Boolean
): ReaderGestureAction = when {
    hit is MushafHit.AyahMarker && isLongPress -> ReaderGestureAction.EnterSelection
    isLongPress -> when {
        swapWordGestures -> ReaderGestureAction.ToggleChrome
        hit is MushafHit.Word -> ReaderGestureAction.OpenWord
        else -> ReaderGestureAction.None
    }
    !swapWordGestures -> ReaderGestureAction.ToggleChrome
    hit is MushafHit.Word -> ReaderGestureAction.OpenWord
    else -> ReaderGestureAction.ToggleChrome
}

private data class GestureInputs(
    val isSelectionMode: Boolean,
    val swapWordGestures: Boolean,
    val wordInteraction: WordInteractionCallbacks,
    val layoutResult: TextLayoutResult?,
    val annotated: AnnotatedString,
    val justification: LastLineJustification?,
    val ayahByNumber: Map<Int, Ayah>,
    val group: AyahFlowGroup,
    val outerMarginSlopPx: Float,
    val onToggleSelection: (AyahRef) -> Unit,
    val onEnterSelection: (AyahRef) -> Unit,
    val haptic: HapticFeedback
)

@Composable
internal fun rememberMushafGestures(
    isSelectionMode: Boolean,
    swapWordGestures: Boolean,
    wordInteraction: WordInteractionCallbacks,
    layoutResult: TextLayoutResult?,
    annotated: AnnotatedString,
    justification: LastLineJustification?,
    ayahByNumber: Map<Int, Ayah>,
    group: AyahFlowGroup,
    outerMarginSlopPx: Float,
    onToggleSelection: (AyahRef) -> Unit,
    onEnterSelection: (AyahRef) -> Unit
): MushafGestures {
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(
        GestureInputs(
            isSelectionMode, swapWordGestures, wordInteraction, layoutResult, annotated,
            justification, ayahByNumber, group, outerMarginSlopPx,
            onToggleSelection, onEnterSelection, haptic
        )
    )
    return remember {
        MushafGestures(
            onTap = tap@{ offset ->
                val input = current
                if (input.isSelectionMode) {
                    val result = input.layoutResult
                    if (result != null) {
                        val position = result.remapForLastLine(input.justification, offset)
                        val ayahNum = result.ayahAt(input.annotated, position)
                        val ayah = ayahNum?.let { num ->
                            input.group.ayat.firstOrNull { it.ayah == num }
                        }
                        ayah?.let { input.onToggleSelection(AyahRef(it.surah, it.ayah)) }
                    }
                    return@tap
                }
                val hit = if (input.swapWordGestures) input.hitAt(offset) else null
                when (readerGestureAction(hit, isLongPress = false, input.swapWordGestures)) {
                    ReaderGestureAction.OpenWord -> (hit as? MushafHit.Word)?.let {
                        input.wordInteraction.onOpenWord(it.hit.word, it.hit.ayah)
                    }
                    ReaderGestureAction.ToggleChrome -> input.wordInteraction.onToggleChrome()
                    else -> Unit
                }
            },
            onLongPress = longPress@{ offset ->
                val input = current
                val hit = input.hitAt(offset)
                if (input.isSelectionMode) {
                    input.refFor(hit ?: return@longPress)?.let {
                        input.haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        input.onEnterSelection(it)
                    }
                    return@longPress
                }
                when (readerGestureAction(hit, isLongPress = true, input.swapWordGestures)) {
                    ReaderGestureAction.ToggleChrome -> input.wordInteraction.onToggleChrome()
                    ReaderGestureAction.OpenWord -> {
                        input.haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        (hit as? MushafHit.Word)?.let {
                            input.wordInteraction.onOpenWord(it.hit.word, it.hit.ayah)
                        }
                    }
                    ReaderGestureAction.EnterSelection -> (hit as? MushafHit.AyahMarker)?.let {
                        input.haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        input.refFor(it)?.let { ref -> input.onEnterSelection(ref) }
                    }
                    ReaderGestureAction.None -> Unit
                }
            }
        )
    }
}

private fun GestureInputs.hitAt(offset: Offset): MushafHit? {
    val result = layoutResult ?: return null
    return result.mushafHitAtPoint(
        text = annotated,
        ayahByNumber = ayahByNumber,
        position = offset,
        lastLineJustification = justification,
        lastLineEmptySpace = result.lastLineEmptySpace(),
        outerMarginSlopPx = outerMarginSlopPx
    )
}

/** AyahRef of a resolved marker (by number) or word hit. */
private fun GestureInputs.refFor(hit: MushafHit): AyahRef? = when (hit) {
    is MushafHit.AyahMarker ->
        group.ayat.firstOrNull { it.ayah == hit.ayahNum }?.let { AyahRef(it.surah, it.ayah) }
    is MushafHit.Word -> AyahRef(hit.hit.ayah.surah, hit.hit.ayah.ayah)
}
