package com.quranwords.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * App-theme-driven system bar icon appearance (Decision #57).
 *
 * `enableEdgeToEdge()`'s default `SystemBarStyle.auto` reads the *system* night
 * mode, so a dark app on a light device kept dark icons on a dark bar. This is
 * the only place that decides icon lightness; the reader's hide/show calls
 * never touch these flags, so immersive mode keeps the correct appearance.
 */
fun applySystemBarAppearance(window: Window, isDark: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.isAppearanceLightStatusBars = !isDark
    controller.isAppearanceLightNavigationBars = !isDark
    // API 24–25 cannot render dark navigation icons; keep a dark bar behind
    // the white ones instead of leaving them invisible on a light surface.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        window.navigationBarColor = 0xFF000000.toInt()
    }
}

/** Re-applies the appearance whenever the app theme changes. */
@Composable
fun SystemBarsAppearanceEffect(isDark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findActivity(view.context)?.window ?: return
    SideEffect { applySystemBarAppearance(window, isDark) }
}

/** Resolves the hosting Activity from the CompositionLocal context. */
private fun findActivity(context: Context): Activity? {
    var current: Context = context
    while (current is ContextWrapper && current !is Activity) {
        current = current.baseContext
    }
    return current as? Activity
}
