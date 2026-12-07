package com.quranwords.ui.theme

import android.app.Activity
import android.view.View
import androidx.core.view.WindowInsetsControllerCompat
import com.quranwords.ui.surah.detail.ReaderSystemBarsController
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SystemBarsAppearanceTest {

    private fun controller(activity: Activity): WindowInsetsControllerCompat =
        WindowInsetsControllerCompat(activity.window, activity.window.decorView)

    @Test
    fun icon_lightness_follows_the_app_theme_not_the_system() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

        applySystemBarAppearance(activity.window, isDark = true)
        assertFalse(controller(activity).isAppearanceLightStatusBars)
        assertFalse(controller(activity).isAppearanceLightNavigationBars)

        applySystemBarAppearance(activity.window, isDark = false)
        assertTrue(controller(activity).isAppearanceLightStatusBars)
        assertTrue(controller(activity).isAppearanceLightNavigationBars)
    }

    @Test
    fun immersive_reader_hide_show_keeps_the_app_theme_appearance() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        applySystemBarAppearance(activity.window, isDark = false)

        val reader = ReaderSystemBarsController(activity, View(activity))
        reader.setImmersive(true)
        reader.setImmersive(false)
        reader.restore()

        assertTrue(controller(activity).isAppearanceLightStatusBars)
        assertTrue(controller(activity).isAppearanceLightNavigationBars)
    }
}
