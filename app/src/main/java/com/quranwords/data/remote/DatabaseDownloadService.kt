package com.quranwords.data.remote

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.quranwords.domain.model.DownloadState
import com.quranwords.domain.repository.DatabaseInstallRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground shell around the app-scoped install session (Decision #54).
 * It owns no download logic: it mirrors [DatabaseInstallRepository.state] into
 * notifications and stops itself on a terminal state.
 */
@AndroidEntryPoint
class DatabaseDownloadService : Service() {

    @Inject
    lateinit var session: DatabaseInstallRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observer: Job? = null

    override fun onCreate() {
        super.onCreate()
        DatabaseNotifications.ensureChannels(this)
        startForegroundCompat(DatabaseNotifications.progress(this, DownloadState.Idle))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == DatabaseNotifications.ACTION_CANCEL) {
            session.cancel()
            return START_NOT_STICKY
        }
        startForegroundCompat(DatabaseNotifications.progress(this, session.state.value.download))
        observe()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Android 15 dataSync timeout: stop safely instead of being killed. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        session.cancel()
        NotificationManagerCompat.from(this).cancel(DatabaseNotifications.PROGRESS_ID)
        stopForegroundCompat()
        stopSelf(startId)
    }

    override fun onDestroy() {
        scope.cancel()
        NotificationManagerCompat.from(this).cancel(DatabaseNotifications.PROGRESS_ID)
        super.onDestroy()
    }

    private fun observe() {
        if (observer?.isActive == true) return
        observer = scope.launch {
            session.state.collect { state ->
                when (val download = state.download) {
                    is DownloadState.Progress, is DownloadState.Extracting -> {
                        notifyCompat(
                            DatabaseNotifications.PROGRESS_ID,
                            DatabaseNotifications.progress(this@DatabaseDownloadService, download)
                        )
                    }
                    is DownloadState.Completed, is DownloadState.Error -> {
                        DatabaseNotifications.result(this@DatabaseDownloadService, download)?.let {
                            notifyCompat(DatabaseNotifications.RESULT_ID, it)
                        }
                        stopForegroundCompat()
                        stopSelf()
                    }
                    DownloadState.Cancelled -> {
                        NotificationManagerCompat.from(this@DatabaseDownloadService)
                            .cancel(DatabaseNotifications.PROGRESS_ID)
                        stopForegroundCompat()
                        stopSelf()
                    }
                    DownloadState.Idle -> Unit // keep the "preparing" notification
                }
            }
        }
    }

    private fun notifyCompat(id: Int, notification: android.app.Notification) {
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (canNotify) NotificationManagerCompat.from(this).notify(id, notification)
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                DatabaseNotifications.PROGRESS_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(DatabaseNotifications.PROGRESS_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }
}
