package com.quranwords.data.remote

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.quranwords.MainActivity
import com.quranwords.R
import com.quranwords.domain.model.DownloadError
import com.quranwords.domain.model.DownloadPhase
import com.quranwords.domain.model.DownloadState

/**
 * Progress + result notifications for the corpus download (Decision #54).
 * Progress is ongoing and quiet; the terminal result is a separate,
 * auto-cancel notification so users returning to the app see the outcome.
 */
object DatabaseNotifications {
    const val CHANNEL_PROGRESS = "db_download_progress"
    const val CHANNEL_RESULT = "db_download_result"
    const val PROGRESS_ID = 4101
    const val RESULT_ID = 4102
    const val ACTION_CANCEL = "com.quranwords.action.CANCEL_DB_DOWNLOAD"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_PROGRESS, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.db_notif_channel_progress))
                .setDescription(context.getString(R.string.db_notif_channel_progress_desc))
                .setShowBadge(false)
                .build()
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_RESULT, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.db_notif_channel_result))
                .setDescription(context.getString(R.string.db_notif_channel_result_desc))
                .build()
        )
    }

    fun progress(context: Context, state: DownloadState): android.app.Notification {
        val builder = base(context, CHANNEL_PROGRESS)
            .setContentTitle(context.getString(R.string.db_notif_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .addAction(
                0,
                context.getString(R.string.db_notif_cancel),
                cancelIntent(context)
            )
        when (state) {
            is DownloadState.Progress -> {
                val percent = state.percentage.coerceIn(0, 100)
                builder
                    .setContentText(
                        if (state.phase == DownloadPhase.EXTRACT) {
                            context.getString(R.string.db_extracting, percent)
                        } else {
                            context.getString(R.string.db_downloading, percent)
                        }
                    )
                    .setProgress(100, percent, false)
            }
            is DownloadState.Extracting -> builder
                .setContentText(context.getString(R.string.db_extracting, state.percentage.coerceIn(0, 100)))
                .setProgress(100, state.percentage.coerceIn(0, 100), false)
            else -> builder
                .setContentText(context.getString(R.string.db_notif_preparing))
                .setProgress(0, 0, true)
        }
        return builder.build()
    }

    /** Result notification for Completed/Error only; null for every other state. */
    fun result(context: Context, state: DownloadState): android.app.Notification? {
        val builder = when (state) {
            is DownloadState.Completed -> base(context, CHANNEL_RESULT)
                .setContentTitle(context.getString(R.string.db_notif_done_title))
                .setContentText(
                    if (state.versionName.isNotBlank()) {
                        context.getString(R.string.db_notif_done_body, state.versionName)
                    } else {
                        context.getString(R.string.db_install_success_body)
                    }
                )
            is DownloadState.Error -> base(context, CHANNEL_RESULT)
                .setContentTitle(context.getString(R.string.db_notif_failed_title))
                .setContentText(errorMessage(context, state.error))
            else -> return null
        }
        return builder
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(openApp(context))
            .build()
    }

    private fun base(context: Context, channel: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelIntent(context: Context): PendingIntent {
        val intent = Intent(context, DatabaseDownloadService::class.java).setAction(ACTION_CANCEL)
        return PendingIntent.getService(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Keep in sync with ui/setup/SetupFormatters.downloadErrorMessage.
    private fun errorMessage(context: Context, error: DownloadError): String {
        val res = when (error) {
            DownloadError.NETWORK -> R.string.dl_err_download
            DownloadError.NOT_ZIP -> R.string.dl_err_not_zip
            DownloadError.CHECKSUM_MISMATCH -> R.string.dl_err_checksum
            DownloadError.EXTRACT_FAILED -> R.string.dl_err_extract
            DownloadError.INVALID_DB -> R.string.dl_err_invalid_db
            DownloadError.INCOMPLETE_FILE -> R.string.dl_err_incomplete
            DownloadError.INSTALL_FAILED -> R.string.dl_err_install
            DownloadError.BAD_PICK -> R.string.dl_err_bad_pick
            DownloadError.IMPORT_FAILED -> R.string.dl_err_import
            DownloadError.MANIFEST_FAILED -> R.string.dl_err_manifest
            DownloadError.APP_UPDATE_REQUIRED -> R.string.dl_err_app_update
            DownloadError.UNKNOWN -> R.string.dl_err_unknown
        }
        return context.getString(res)
    }
}
