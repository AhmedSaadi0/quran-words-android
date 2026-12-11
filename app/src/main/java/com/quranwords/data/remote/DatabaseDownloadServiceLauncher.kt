package com.quranwords.data.remote

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Platform boundary for the FGS, fakeable in session tests. */
interface DatabaseDownloadServiceLauncher {
    /** @return false when Android refuses to start the FGS (API 31+ background rules). */
    fun start(): Boolean
    fun stop()
}

@Singleton
class AndroidDatabaseDownloadServiceLauncher @Inject constructor(
    @ApplicationContext private val context: Context
) : DatabaseDownloadServiceLauncher {

    override fun start(): Boolean = try {
        ContextCompat.startForegroundService(
            context,
            Intent(context, DatabaseDownloadService::class.java)
        )
        true
    } catch (e: IllegalStateException) {
        // ForegroundServiceStartNotAllowedException (API 31+) extends this:
        // the session keeps running in-process and the UI reports the limitation.
        Log.w(TAG, "Foreground service unavailable; continuing in-process", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Foreground service permission missing; continuing in-process", e)
        false
    }

    override fun stop() {
        context.stopService(Intent(context, DatabaseDownloadService::class.java))
    }

    private companion object {
        const val TAG = "DbServiceLauncher"
    }
}
