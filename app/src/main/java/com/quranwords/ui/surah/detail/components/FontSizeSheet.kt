package com.quranwords.ui.surah.detail.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranwords.R
import com.quranwords.core.util.FontSizePreference
import com.quranwords.core.util.ReadingModePreference
import com.quranwords.ui.components.FontSizeControls
import com.quranwords.ui.components.reading.PillTransparencyControl
import com.quranwords.ui.components.reading.ReadingModeControl
import com.quranwords.ui.components.reading.WordGestureControl
import com.quranwords.ui.theme.QuranFont

/**
 * Reading-chrome settings as a modal bottom sheet, opened from the reading
 * top bar. The controls themselves are shared with the Settings screen
 * (Decision #56); this file only arranges them with a live mushaf preview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontSizeSheet(
    fontSize: Float,
    quranFont: QuranFont,
    pillTransparency: Float,
    readingMode: Int,
    swapWordGestures: Boolean,
    onFontSizeChange: (Float) -> Unit,
    onPillTransparencyChange: (Float) -> Unit,
    onReadingModeChange: (Int) -> Unit,
    onSwapWordGesturesChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("font_size_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.reading_font_size_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            FontSizeControls(
                fontSize = fontSize,
                onFontSizeChange = onFontSizeChange,
                modifier = Modifier.fillMaxWidth()
            )

            // Pages mode auto-fits the mushaf font to the screen (see
            // SurahPagesPager) — say so explicitly, so the slider's apparent
            // no-op in this mode reads as intent, not a bug.
            if (readingMode == ReadingModePreference.PAGES) {
                Text(
                    text = stringResource(R.string.reading_font_pages_auto_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("reading_font_pages_auto_note")
                )
            }

            // Live preview rendered exactly like the mushaf (same cut and
            // leading), so what the reader sees here is what the list becomes.
            val previewSize = fontSize.coerceIn(FontSizePreference.MIN, FontSizePreference.MAX)
            Text(
                text = stringResource(R.string.reading_font_preview_sample),
                fontFamily = quranFont.fontFamily,
                fontSize = previewSize.sp,
                lineHeight = (previewSize * quranFont.lineHeightMultiplier).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("font_size_preview_sample")
            )

            Text(
                text = stringResource(R.string.reading_pill_transparency_label),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.reading_pill_transparency_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PillTransparencyControl(
                transparency = pillTransparency,
                onTransparencyChange = onPillTransparencyChange
            )

            Text(
                text = stringResource(R.string.reading_mode_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.reading_mode_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ReadingModeControl(
                readingMode = readingMode,
                onReadingModeChange = onReadingModeChange
            )

            Text(
                text = stringResource(R.string.reading_gestures_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.reading_gestures_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            WordGestureControl(
                swapWordGestures = swapWordGestures,
                onSwapWordGesturesChange = onSwapWordGesturesChange
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
