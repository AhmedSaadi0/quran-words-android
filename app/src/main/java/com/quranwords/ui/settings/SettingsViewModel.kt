package com.quranwords.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.quranwords.core.util.AppLanguage
import com.quranwords.core.util.FontSizePreference
import com.quranwords.core.util.LanguageManager
import com.quranwords.core.util.PillTransparencyPreference
import com.quranwords.core.util.ReadingModePreference
import com.quranwords.core.util.nextDarkMode
import com.quranwords.domain.repository.UserPreferencesRepository
import com.quranwords.ui.theme.QuranFont
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Owns app appearance + language + reading preferences (Decision #56).
 * MainActivity reads the theme/language flows; the full Settings screen and
 * the reader sheet both write through this contract (the sheet uses its own
 * ViewModel for reader state, but the values live in DataStore).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val languageManager: LanguageManager
) : ViewModel() {

    private val _darkModeSetting = MutableStateFlow(0)
    private val _dynamicColorEnabled = MutableStateFlow(false)
    private val _language = MutableStateFlow(AppLanguage.SYSTEM)
    private val _fontSize = MutableStateFlow(FontSizePreference.DEFAULT)
    private val _quranFont = MutableStateFlow(QuranFont.KFGQPC_HAFS_1441)
    private val _readingMode = MutableStateFlow(ReadingModePreference.DEFAULT)
    private val _pillTransparency = MutableStateFlow(PillTransparencyPreference.DEFAULT)
    private val _swapWordGestures = MutableStateFlow(false)

    private data class AppearanceState(
        val darkMode: Int,
        val dynamicColor: Boolean,
        val language: String
    )

    private data class ReadingState(
        val fontSize: Float,
        val quranFont: QuranFont,
        val readingMode: Int,
        val pillTransparency: Float,
        val swapWordGestures: Boolean
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(_darkModeSetting, _dynamicColorEnabled, _language) { dark, dynamic, language ->
            AppearanceState(dark, dynamic, language)
        },
        combine(_fontSize, _quranFont, _readingMode, _pillTransparency, _swapWordGestures) {
                size, font, mode, pill, swap ->
            ReadingState(size, font, mode, pill, swap)
        }
    ) { appearance, reading ->
        SettingsUiState(
            darkModeSetting = appearance.darkMode,
            dynamicColorEnabled = appearance.dynamicColor,
            language = appearance.language,
            fontSize = reading.fontSize,
            quranFont = reading.quranFont,
            readingMode = reading.readingMode,
            pillTransparency = reading.pillTransparency,
            swapWordGestures = reading.swapWordGestures
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    init {
        viewModelScope.launch {
            preferences.darkModeSetting.collect { _darkModeSetting.value = it }
        }
        viewModelScope.launch {
            preferences.dynamicColorEnabled.collect { _dynamicColorEnabled.value = it }
        }
        viewModelScope.launch {
            preferences.language.collect { tag ->
                _language.value = tag
                languageManager.apply(tag)
            }
        }
        viewModelScope.launch {
            preferences.fontSize.collect { _fontSize.value = it }
        }
        viewModelScope.launch {
            preferences.quranFontKey.collect { _quranFont.value = QuranFont.fromKey(it) }
        }
        viewModelScope.launch {
            preferences.readingMode.collect { _readingMode.value = it }
        }
        viewModelScope.launch {
            preferences.pillTransparency.collect { _pillTransparency.value = it }
        }
        viewModelScope.launch {
            preferences.swapWordGestures.collect { _swapWordGestures.value = it }
        }
    }

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.DarkModeChanged -> setDarkMode(event.mode)
            SettingsEvent.ToggleDarkMode -> setDarkMode(nextDarkMode(_darkModeSetting.value))
            is SettingsEvent.DynamicColorChanged -> setDynamicColor(event.enabled)
            SettingsEvent.ToggleDynamicColor -> setDynamicColor(!_dynamicColorEnabled.value)
            is SettingsEvent.LanguageChanged -> setLanguage(event.tag)
            is SettingsEvent.QuranFontChanged -> setQuranFont(event.key)
            is SettingsEvent.FontSizeChanged ->
                viewModelScope.launch {
                    preferences.setFontSize(FontSizePreference.clamp(event.size))
                }
            is SettingsEvent.PillTransparencyChanged ->
                viewModelScope.launch {
                    preferences.setPillTransparency(
                        PillTransparencyPreference.clamp(event.transparency)
                    )
                }
            is SettingsEvent.ReadingModeChanged ->
                viewModelScope.launch {
                    preferences.setReadingMode(ReadingModePreference.fromValue(event.mode))
                }
            is SettingsEvent.SwapWordGesturesChanged ->
                viewModelScope.launch { preferences.setSwapWordGestures(event.swapped) }
        }
    }

    private fun setDarkMode(mode: Int) {
        viewModelScope.launch { preferences.setDarkModeSetting(mode) }
    }

    private fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColorEnabled(enabled) }
    }

    private fun setLanguage(tag: String) {
        viewModelScope.launch { preferences.setLanguage(tag) }
    }

    private fun setQuranFont(key: String) {
        viewModelScope.launch { preferences.setQuranFontKey(key) }
    }
}
