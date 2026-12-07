package com.quranwords.data.remote

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.quranwords.domain.model.DownloadError
import com.quranwords.domain.model.DownloadPhase
import com.quranwords.domain.model.DownloadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseNotificationsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Test
    fun channels_are_created_for_progress_and_results() {
        DatabaseNotifications.ensureChannels(context)
        assertNotNull(shadowOf(manager).getNotificationChannel(DatabaseNotifications.CHANNEL_PROGRESS))
        assertNotNull(shadowOf(manager).getNotificationChannel(DatabaseNotifications.CHANNEL_RESULT))
    }

    @Test
    fun progress_notification_mirrors_the_percentage() {
        val notification = DatabaseNotifications.progress(
            context,
            DownloadState.Progress(42, 42L, 100L, 10L, DownloadPhase.DOWNLOAD)
        )
        assertEquals(42, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(1, notification.actions.size)
    }

    @Test
    fun completion_posts_an_auto_cancel_result_notification() {
        val notification = DatabaseNotifications.result(context, DownloadState.Completed(3, "v3"))
        assertNotNull(notification)
        assertTrue(notification!!.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertTrue(notification.extras.getString(Notification.EXTRA_TITLE)!!.isNotBlank())
    }

    @Test
    fun errors_have_a_result_but_cancellation_has_none() {
        assertNotNull(DatabaseNotifications.result(context, DownloadState.Error(DownloadError.NETWORK)))
        assertNull(DatabaseNotifications.result(context, DownloadState.Cancelled))
        assertNull(DatabaseNotifications.result(context, DownloadState.Idle))
    }
}
