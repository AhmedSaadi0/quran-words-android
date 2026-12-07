package com.quranwords.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.quranwords.core.util.DatabaseConstants
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuranDbConnectionTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dbFile().takeIf { it.exists() }?.delete()
        sidecar("-wal").delete()
        sidecar("-shm").delete()
        sidecar("-journal").delete()
        tempFile().delete()
    }

    private fun dbFile() = context.getDatabasePath(DatabaseConstants.DB_NAME)

    private fun sidecar(suffix: String) =
        File(dbFile().parentFile, "${DatabaseConstants.DB_NAME}$suffix")

    private fun tempFile() =
        File(dbFile().parentFile, "${DatabaseConstants.DB_NAME}.zip.tmp")

    private fun connection(
        dispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
    ): QuranDbConnection {
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        scopes += scope
        return QuranDbConnection(context, dispatcher, scope).apply { minReadyBytes = 1 }
    }

    private fun writeDb(version: Int, target: File = dbFile()) {
        target.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(target, null)
        db.execSQL("CREATE TABLE IF NOT EXISTS t (v INTEGER)")
        db.delete("t", null, null)
        db.execSQL("INSERT INTO t (v) VALUES ($version)")
        db.close()
    }

    private fun readVersion(connection: QuranDbConnection): Int? =
        connection.withDb { db ->
            db.rawQuery("SELECT v FROM t LIMIT 1", null).use { c ->
                if (c.moveToNext()) c.getInt(0) else null
            }
        }

    @Test
    fun constructor_does_no_disk_io_and_initializes_on_the_dispatcher() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        // File exists, but the constructor must not report ready before IO runs.
        writeDb(7)
        val connection = connection(dispatcher)

        assertFalse(connection.readiness.value.initialized)
        advanceUntilIdle()
        assertTrue(connection.readiness.value.initialized)
        assertTrue(connection.readiness.value.isReady)
    }

    @Test
    fun replacement_waits_for_inflight_readers_then_serves_new_content() {
        runBlocking(Dispatchers.IO) {
            writeDb(1)
            val connection = connection()
            assertEquals(1, readVersion(connection) ?: -1)

            val staging = File(dbFile().parentFile, "staging.db")
            writeDb(2, staging)

            val readerEntered = CountDownLatch(1)
            val releaseReader = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            val readFuture = executor.submit<Int?> {
                connection.withDb { db ->
                    readerEntered.countDown()
                    releaseReader.await(5, TimeUnit.SECONDS)
                    db.rawQuery("SELECT v FROM t LIMIT 1", null).use { c ->
                        if (c.moveToNext()) c.getInt(0) else null
                    }
                }
            }
            assertTrue(readerEntered.await(5, TimeUnit.SECONDS))

            val replaceFuture = executor.submit<Boolean> { connection.replaceFrom(staging) }
            // The writer must wait for the reader holding the shared lock.
            try {
                replaceFuture.get(150, TimeUnit.MILLISECONDS)
                throw AssertionError("replace finished while a reader held the lock")
            } catch (_: TimeoutException) {
                // expected
            }

            releaseReader.countDown()
            assertEquals(1, readFuture.get(5, TimeUnit.SECONDS) ?: -1)
            assertTrue(replaceFuture.get(5, TimeUnit.SECONDS))
            assertEquals(2, readVersion(connection) ?: -1)
            assertEquals(1, connection.readiness.value.generation)

            executor.shutdownNow()
        }
    }

    @Test
    fun delete_removes_file_sidecars_and_temps_and_reports_not_ready() {
        runBlocking(Dispatchers.IO) {
            writeDb(3)
            sidecar("-wal").writeBytes(byteArrayOf(1))
            tempFile().writeBytes(byteArrayOf(2))

            val connection = connection()
            assertEquals(3, readVersion(connection) ?: -1)

            assertTrue(connection.delete())
            assertFalse(dbFile().exists())
            assertFalse(sidecar("-wal").exists())
            assertFalse(tempFile().exists())
            assertFalse(connection.readiness.value.isReady)
            assertNull(connection.withDb { 1 })
            assertTrue(connection.readiness.value.generation > 0)
        }
    }

    @Test
    fun delete_then_reinstall_in_the_same_session_serves_the_new_content() {
        runBlocking(Dispatchers.IO) {
            writeDb(1)
            val connection = connection()
            assertEquals(1, readVersion(connection) ?: -1)

            assertTrue(connection.delete())
            assertNull(connection.withDb { 1 })

            val staging = File(dbFile().parentFile, "reinstall.db")
            writeDb(4, staging)
            assertTrue(connection.replaceFrom(staging))
            assertTrue(connection.readiness.value.isReady)
            assertEquals(4, readVersion(connection) ?: -1)
        }
    }
}
