package com.quranwords.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranwords.R
import com.quranwords.core.util.AppLanguage
import com.quranwords.core.util.ReadingModePreference
import com.quranwords.ui.components.FontSizeControls
import com.quranwords.ui.components.reading.PillTransparencyControl
import com.quranwords.ui.components.reading.QuranFontPicker
import com.quranwords.ui.components.reading.ReadingModeControl
import com.quranwords.ui.components.reading.WordGestureControl
import com.quranwords.ui.setup.DatabaseStatusSection
import com.quranwords.ui.setup.SetupEvent
import com.quranwords.ui.setup.SetupUiState
import com.quranwords.ui.settings.components.RadioChoiceRow
import com.quranwords.ui.settings.components.SettingsSection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    databaseState: SetupUiState,
    onEvent: (SettingsEvent) -> Unit,
    onDatabaseEvent: (SetupEvent) -> Unit,
    onPickImportFile: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("settings_back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(innerPadding)
                .testTag("settings_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "appearance") {
                AppearanceSection(uiState, onEvent)
            }
            item(key = "reading") {
                ReadingSection(uiState, onEvent)
            }
            item(key = "language") {
                LanguageSection(uiState, onEvent)
            }
            item(key = "database") {
                DatabaseSection(databaseState, onDatabaseEvent, onPickImportFile)
            }
        }
    }
}

@Composable
private fun AppearanceSection(uiState: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    SettingsSection(title = stringResource(R.string.theme_title)) {
        RadioChoiceRow(
            label = stringResource(R.string.theme_system),
            selected = uiState.darkModeSetting == 0,
            onClick = { onEvent(SettingsEvent.DarkModeChanged(0)) },
            tag = "settings_theme_system"
        )
        RadioChoiceRow(
            label = stringResource(R.string.theme_light),
            selected = uiState.darkModeSetting == 1,
            onClick = { onEvent(SettingsEvent.DarkModeChanged(1)) },
            tag = "settings_theme_light"
        )
        RadioChoiceRow(
            label = stringResource(R.string.theme_dark),
            selected = uiState.darkModeSetting == 2,
            onClick = { onEvent(SettingsEvent.DarkModeChanged(2)) },
            tag = "settings_theme_dark"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.theme_colors),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        RadioChoiceRow(
            label = stringResource(R.string.theme_colors_app),
            subLabel = stringResource(R.string.theme_colors_app_sub),
            selected = !uiState.dynamicColorEnabled,
            onClick = { onEvent(SettingsEvent.DynamicColorChanged(false)) },
            tag = "settings_dynamic_app"
        )
        val supportsDynamic = Build.VERSION.SDK_INT >= 31
        RadioChoiceRow(
            label = stringResource(R.string.theme_colors_system),
            subLabel = if (supportsDynamic) {
                stringResource(R.string.theme_colors_system_sub)
            } else {
                stringResource(R.string.theme_colors_unsupported)
            },
            selected = uiState.dynamicColorEnabled,
            enabled = supportsDynamic,
            onClick = { if (supportsDynamic) onEvent(SettingsEvent.DynamicColorChanged(true)) },
            tag = "settings_dynamic_system"
        )
    }
}

@Composable
private fun ReadingSection(uiState: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    SettingsSection(title = stringResource(R.string.settings_section_reading)) {
        Text(
            text = stringResource(R.string.reading_font_size_title),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        FontSizeControls(
            fontSize = uiState.fontSize,
            onFontSizeChange = { onEvent(SettingsEvent.FontSizeChanged(it)) },
            modifier = Modifier.fillMaxWidth()
        )
        if (uiState.readingMode == ReadingModePreference.PAGES) {
            Text(
                text = stringResource(R.string.reading_font_pages_auto_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = stringResource(R.string.font_preview_sample),
            fontFamily = uiState.quranFont.fontFamily,
            fontSize = uiState.fontSize.sp,
            lineHeight = (uiState.fontSize * uiState.quranFont.lineHeightMultiplier).sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.font_title),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        QuranFontPicker(
            selectedFont = uiState.quranFont,
            onFontSelected = { onEvent(SettingsEvent.QuranFontChanged(it)) }
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.reading_mode_title),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.reading_mode_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ReadingModeControl(
            readingMode = uiState.readingMode,
            onReadingModeChange = { onEvent(SettingsEvent.ReadingModeChanged(it)) }
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.reading_pill_transparency_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.reading_pill_transparency_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PillTransparencyControl(
            transparency = uiState.pillTransparency,
            onTransparencyChange = { onEvent(SettingsEvent.PillTransparencyChanged(it)) }
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = stringResource(R.string.reading_gestures_title),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.reading_gestures_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        WordGestureControl(
            swapWordGestures = uiState.swapWordGestures,
            onSwapWordGesturesChange = { onEvent(SettingsEvent.SwapWordGesturesChanged(it)) }
        )
    }
}

@Composable
private fun LanguageSection(uiState: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    SettingsSection(title = stringResource(R.string.lang_title)) {
        RadioChoiceRow(
            label = stringResource(R.string.lang_system),
            selected = uiState.language == AppLanguage.SYSTEM,
            onClick = { onEvent(SettingsEvent.LanguageChanged(AppLanguage.SYSTEM)) },
            tag = "settings_language_system"
        )
        RadioChoiceRow(
            label = stringResource(R.string.lang_arabic),
            selected = uiState.language == AppLanguage.ARABIC,
            onClick = { onEvent(SettingsEvent.LanguageChanged(AppLanguage.ARABIC)) },
            tag = "settings_language_arabic"
        )
        RadioChoiceRow(
            label = stringResource(R.string.lang_english),
            selected = uiState.language == AppLanguage.ENGLISH,
            onClick = { onEvent(SettingsEvent.LanguageChanged(AppLanguage.ENGLISH)) },
            tag = "settings_language_english"
        )
    }
}

@Composable
private fun DatabaseSection(
    databaseState: SetupUiState,
    onDatabaseEvent: (SetupEvent) -> Unit,
    onPickImportFile: () -> Unit
) {
    SettingsSection(title = stringResource(R.string.db_setup_title)) {
        DatabaseStatusSection(
            uiState = databaseState,
            onEvent = onDatabaseEvent,
            modifier = Modifier.testTag("settings_db_section"),
            onPickImportFile = onPickImportFile,
            onRequestDelete = { onDatabaseEvent(SetupEvent.SetDeleteDialogVisible(true)) }
        )
    }
}
