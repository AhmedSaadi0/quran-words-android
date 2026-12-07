package com.quranwords.ui.settings

import com.quranwords.core.util.FontSizePreference
import com.quranwords.core.util.PillTransparencyPreference
import com.quranwords.core.util.ReadingModePreference
import com.quranwords.ui.theme.QuranFont

data class SettingsUiState(
    val darkModeSetting: Int = 0,
    val dynamicColorEnabled: Boolean = false,
    val language: String = "",
    val fontSize: Float = FontSizePreference.DEFAULT,
    val quranFont: QuranFont = QuranFont.KFGQPC_HAFS_1441,
    val readingMode: Int = ReadingModePreference.DEFAULT,
    val pillTransparency: Float = PillTransparencyPreference.DEFAULT,
    val swapWordGestures: Boolean = false
)

sealed interface SettingsEvent {
    data class DarkModeChanged(val mode: Int) : SettingsEvent
    data object ToggleDarkMode : SettingsEvent
    data class DynamicColorChanged(val enabled: Boolean) : SettingsEvent
    data object ToggleDynamicColor : SettingsEvent
    data class LanguageChanged(val tag: String) : SettingsEvent
    data class QuranFontChanged(val key: String) : SettingsEvent
    data class FontSizeChanged(val size: Float) : SettingsEvent
    data class PillTransparencyChanged(val transparency: Float) : SettingsEvent
    data class ReadingModeChanged(val mode: Int) : SettingsEvent
    data class SwapWordGesturesChanged(val swapped: Boolean) : SettingsEvent
}
