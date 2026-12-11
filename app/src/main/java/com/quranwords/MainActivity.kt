package com.quranwords

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import com.quranwords.ui.navigation.AppNavigation
import com.quranwords.ui.settings.SettingsViewModel
import com.quranwords.ui.theme.MyApplicationTheme
import com.quranwords.ui.theme.SystemBarsAppearanceEffect
import com.quranwords.ui.update.AppUpdateFlowLauncher
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val settingsViewModel: SettingsViewModel by viewModels()

    /** UI-owned launch port implemented by the data layer (Decision #29). */
    @Inject
    lateinit var updateFlowLauncher: AppUpdateFlowLauncher

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsViewModel.uiState.collectAsStateWithLifecycle()
            val isDark = when (settings.darkModeSetting) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }

            MyApplicationTheme(darkTheme = isDark, useDynamicColor = settings.dynamicColorEnabled) {
                // Icon lightness follows the app theme, not the system night mode
                // (Decision #57). Locale changes recreate the activity, so there is
                // no key(language) wrapper: NavController state survives restoration.
                SystemBarsAppearanceEffect(isDark)
                // No forced LayoutDirection here: the shell follows the app locale
                // (RTL for Arabic, LTR for English). Arabic data blocks opt into
                // RTL locally at their own call sites.
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavigation(
                        updateFlowStarter = updateFlowLauncher,
                        readingMode = settings.readingMode
                    )
                }
            }
        }
    }
}
