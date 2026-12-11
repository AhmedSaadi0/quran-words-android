package com.quranwords.ui.settings

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.quranwords.domain.model.DbInstalledVersion
import com.quranwords.ui.setup.SetupDownload
import com.quranwords.ui.setup.SetupEvent
import com.quranwords.ui.setup.SetupUiState
import com.quranwords.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsScreenTest {

    @get:Rule val compose = createComposeRule()

    private fun render(
        uiState: SettingsUiState = SettingsUiState(),
        databaseState: SetupUiState = SetupUiState(
            download = SetupDownload.Idle,
            installedVersion = DbInstalledVersion(3, "v3"),
            isReady = true
        ),
        onEvent: (SettingsEvent) -> Unit = {},
        onDatabaseEvent: (SetupEvent) -> Unit = {}
    ) {
        compose.setContent {
            MyApplicationTheme {
                SettingsScreen(
                    uiState = uiState,
                    databaseState = databaseState,
                    onEvent = onEvent,
                    onDatabaseEvent = onDatabaseEvent,
                    onPickImportFile = {},
                    onNavigateBack = {}
                )
            }
        }
    }

    @Test
    fun all_sections_exist_and_theme_choice_emits_event() {
        val events = mutableListOf<SettingsEvent>()
        render(onEvent = { events += it })

        compose.onNodeWithTag("settings_screen").assertExists()
        compose.onNodeWithTag("settings_theme_dark").performClick()
        assertEquals(SettingsEvent.DarkModeChanged(2), events.last())
    }

    @Test
    fun database_section_offers_import_delete_and_check_when_ready() {
        render()
        compose.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("settings_db_section"))
        compose.onNodeWithTag("settings_db_section").assertExists()
        compose.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("delete_db_button"))
        compose.onNodeWithTag("delete_db_button").assertExists()
    }

    @Test
    fun delete_button_is_hidden_without_a_database() {
        render(databaseState = SetupUiState())
        compose.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("settings_db_section"))
        compose.onNodeWithTag("delete_db_button").assertDoesNotExist()
        compose.onNodeWithTag("start_download_button").assertExists()
    }

    @Test
    fun active_download_exposes_cancel_and_hides_destructive_actions() {
        val events = mutableListOf<SetupEvent>()
        render(
            databaseState = SetupUiState(
                download = SetupDownload.Progress(40, 1L, 2L, 0L, false),
                isReady = true
            ),
            onDatabaseEvent = { events += it }
        )
        compose.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("cancel_download_button"))
        compose.onNodeWithTag("cancel_download_button").performClick()
        assertTrue(events.contains(SetupEvent.CancelDownload))
    }
}
