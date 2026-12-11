package com.quranwords.ui.components.database

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Requests POST_NOTIFICATIONS (Android 13+) before a user-initiated download,
 * then always starts: the FGS still runs when the notification is denied, and
 * the UI explains the background limitation.
 */
@Composable
fun rememberDownloadStarter(onStart: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentStart = rememberUpdatedState(onStart)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { currentStart.value() }
    return {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else currentStart.value()
    }
}
