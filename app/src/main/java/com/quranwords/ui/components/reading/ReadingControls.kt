package com.quranwords.ui.components.reading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranwords.R
import com.quranwords.core.util.PillTransparencyPreference
import com.quranwords.core.util.ReadingModePreference
import com.quranwords.ui.theme.AppTextSize
import com.quranwords.ui.theme.QuranFont

/**
 * Reading preferences shared by the reader sheet and the Settings screen
 * (Decision #56) so the two surfaces cannot drift.
 */

@Composable
fun PillTransparencyControl(
    transparency: Float,
    onTransparencyChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val value = transparency.coerceIn(PillTransparencyPreference.MIN, PillTransparencyPreference.MAX)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Slider(
            value = value,
            onValueChange = onTransparencyChange,
            valueRange = PillTransparencyPreference.MIN..PillTransparencyPreference.MAX,
            steps = 15,
            modifier = Modifier
                .weight(1f)
                .testTag("pill_transparency_slider")
        )
        Text(
            text = stringResource(R.string.reading_pill_transparency_percent, (value * 100).toInt()),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("pill_transparency_value")
        )
    }
}

@Composable
fun ReadingModeControl(
    readingMode: Int,
    onReadingModeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = readingMode == ReadingModePreference.SCROLL,
            onClick = { onReadingModeChange(ReadingModePreference.SCROLL) },
            label = { Text(stringResource(R.string.reading_mode_scroll)) },
            modifier = Modifier.testTag("reading_mode_scroll_chip")
        )
        FilterChip(
            selected = readingMode == ReadingModePreference.PAGES,
            onClick = { onReadingModeChange(ReadingModePreference.PAGES) },
            label = { Text(stringResource(R.string.reading_mode_pages)) },
            modifier = Modifier.testTag("reading_mode_pages_chip")
        )
    }
}

@Composable
fun WordGestureControl(
    swapWordGestures: Boolean,
    onSwapWordGesturesChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        GestureOptionRow(
            title = stringResource(R.string.reading_gestures_default_title),
            description = stringResource(R.string.reading_gestures_default_desc),
            selected = !swapWordGestures,
            onClick = { onSwapWordGesturesChange(false) },
            tag = "reader_gestures_default_option"
        )
        GestureOptionRow(
            title = stringResource(R.string.reading_gestures_swap_title),
            description = stringResource(R.string.reading_gestures_swap_desc),
            selected = swapWordGestures,
            onClick = { onSwapWordGesturesChange(true) },
            tag = "reader_gestures_swap_option"
        )
        Text(
            text = stringResource(R.string.reading_gestures_ayah_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun QuranFontPicker(
    selectedFont: QuranFont,
    onFontSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewSample = stringResource(R.string.font_preview_sample)
    Column(modifier = modifier.fillMaxWidth()) {
        QuranFont.entries.forEach { font ->
            FontOptionRow(
                name = font.arabicName,
                preview = previewSample,
                font = font,
                selected = selectedFont == font,
                onClick = { onFontSelected(font.key) }
            )
        }
    }
}

@Composable
private fun FontOptionRow(
    name: String,
    preview: String,
    font: QuranFont,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("font_option_${font.key}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                fontFamily = font.fontFamily,
                fontSize = AppTextSize.Title,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = preview,
                fontFamily = font.fontFamily,
                fontSize = AppTextSize.Emphasized,
                lineHeight = (16f * font.lineHeightMultiplier).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GestureOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
            .testTag(tag),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
