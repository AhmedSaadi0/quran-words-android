package com.quranwords.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import android.util.Log
import com.quranwords.core.di.ApplicationScope
import com.quranwords.core.di.IoDispatcher
import com.quranwords.core.util.DatabaseConstants
import com.quranwords.domain.model.DatabaseReadiness
import com.quranwords.domain.repository.DatabaseStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.locks.ReentrantReadWriteLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single owner of the raw `quran_words.db` connection (AGENTS §8.3, Decision #55).
 *
 * Every query holds the shared lock for its whole duration, so installing,
 * replacing or deleting the file waits for in-flight cursors instead of closing
 * a handle under them. Handles are reopened lazily on the next query; Room's
 * [QuranDatabase] remains schema-only and is never opened here.
 *
 * Construction performs no disk I/O: the first probe and temp cleanup run on
 * the injected IO dispatcher, so the main thread never stats the 118 MB file.
 */
@Singleton
class QuranDbConnection @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope scope: CoroutineScope
) : DatabaseStorage {
    private val lock = ReentrantReadWriteLock()
    private var db: SQLiteDatabase? = null
    private var lastModified: Long = -1L
    private var lastLength: Long = -1L

    private val _readiness = MutableStateFlow(DatabaseReadiness())
    override val readiness: StateFlow<DatabaseReadiness> = _readiness.asStateFlow()

    /** Test seam: production uses the canonical ready threshold. */
    internal var minReadyBytes: Long = DatabaseConstants.DB_MIN_READY_SIZE

    private val dbFile: File
        get() = context.getDatabasePath(DatabaseConstants.DB_NAME)

    init {
        // No file checks in the constructor — they run on IO (Decision #55).
        scope.launch(ioDispatcher) {
            refreshReadiness()
            cleanupTempsNow()
        }
    }

    /**
     * Runs [block] with the live handle under the shared lock. Returns null when
     * no usable database file exists. Must be called from an IO thread.
     */
    fun <T> withDb(block: (SQLiteDatabase) -> T): T? {
        check(Looper.myLooper() != Looper.getMainLooper()) { "quran db accessed on main thread" }
        repeat(2) {
            lock.readLock().lock()
            try {
                val current = db
                if (current != null && current.isOpen && isSameFile()) return block(current)
            } finally {
                lock.readLock().unlock()
            }
            if (!reopenIfChanged()) return null
        }
        return null
    }

    /** IO-safe readiness probe used by repositories on a suspend path. */
    suspend fun isReadyNow(): Boolean = withContext(ioDispatcher) { refreshReadiness() }

    /**
     * Installs a fully validated staging file. In-flight queries finish first;
     * the new handle is opened lazily by the next query.
     */
    @Suppress("TooGenericExceptionCaught") // install boundary: any failure must map to INSTALL_FAILED.
    fun replaceFrom(staging: File): Boolean {
        lock.writeLock().lock()
        try {
            closeLocked()
            val target = dbFile
            val parent = target.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            deleteSidecars(parent)
            if (target.exists()) target.delete()
            val installed = if (staging.renameTo(target)) {
                true
            } else {
                staging.copyTo(target, overwrite = true)
                staging.delete()
                true
            }
            val ready = installed && target.exists() && target.length() >= minReadyBytes
            lastModified = if (ready) target.lastModified() else -1L
            lastLength = if (ready) target.length() else -1L
            publish(ready, _readiness.value.generation + 1)
            return ready
        } catch (e: Exception) {
            Log.w(TAG, "Database install failed", e)
            dbFile.takeIf { it.exists() }?.delete()
            lastModified = -1L
            lastLength = -1L
            publish(false, _readiness.value.generation + 1)
            return false
        } finally {
            lock.writeLock().unlock()
        }
    }

    /** Deletes the corpus, its sidecars and every staging temp file. */
    override suspend fun delete(): Boolean =
        withContext(ioDispatcher) { deleteDatabaseNow() }

    /** Removes interrupted download/import leftovers. Never touches the DB. */
    override suspend fun cleanupTemps() =
        withContext(ioDispatcher) { cleanupTempsNow() }

    private fun deleteDatabaseNow(): Boolean {
        lock.writeLock().lock()
        try {
            closeLocked()
            val target = dbFile
            val parent = target.parentFile
            var removed = true
            if (target.exists() && !target.delete()) removed = false
            deleteSidecars(parent)
            cleanupTempsLocked(parent)
            lastModified = -1L
            lastLength = -1L
            publish(false, _readiness.value.generation + 1)
            return removed
        } finally {
            lock.writeLock().unlock()
        }
    }

    private fun cleanupTempsNow() {
        lock.readLock().lock()
        try {
            cleanupTempsLocked(dbFile.parentFile)
        } finally {
            lock.readLock().unlock()
        }
    }

    private fun refreshReadiness(): Boolean {
        lock.writeLock().lock()
        try {
            val file = dbFile
            val ready = file.exists() && file.length() >= minReadyBytes
            if (!ready) {
                closeLocked()
                lastModified = -1L
                lastLength = -1L
            } else if (db?.isOpen == true && !isSameFileLocked()) {
                closeLocked()
                lastModified = file.lastModified()
                lastLength = file.length()
            } else if (db == null) {
                lastModified = file.lastModified()
                lastLength = file.length()
            }
            publish(ready, _readiness.value.generation)
            return ready
        } finally {
            lock.writeLock().unlock()
        }
    }

    @Suppress("TooGenericExceptionCaught") // open failures are reported as not-ready.
    private fun reopenIfChanged(): Boolean {
        lock.writeLock().lock()
        try {
            closeLocked()
            val file = dbFile
            if (!file.exists() || file.length() < minReadyBytes) {
                lastModified = -1L
                lastLength = -1L
                publish(false, _readiness.value.generation)
                return false
            }
            return try {
                db = SQLiteDatabase.openDatabase(
                    file.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
                lastModified = file.lastModified()
                lastLength = file.length()
                publish(true, _readiness.value.generation)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Unable to open database", e)
                lastModified = -1L
                lastLength = -1L
                publish(false, _readiness.value.generation)
                false
            }
        } finally {
            lock.writeLock().unlock()
        }
    }

    private fun isSameFile(): Boolean = isSameFileLocked()

    private fun isSameFileLocked(): Boolean {
        val file = dbFile
        return file.exists() &&
            file.length() >= minReadyBytes &&
            file.lastModified() == lastModified &&
            file.length() == lastLength
    }

    @Suppress("TooGenericExceptionCaught") // a closed/stale handle must never crash a query.
    private fun closeLocked() {
        try {
            db?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Ignoring close failure", e)
        }
        db = null
    }

    private fun deleteSidecars(parent: File?) {
        if (parent == null) return
        for (suffix in SIDECARS) {
            val sidecar = File(parent, "${DatabaseConstants.DB_NAME}$suffix")
            sidecar.takeIf { it.exists() }?.delete()
        }
    }

    private fun cleanupTempsLocked(parent: File?) {
        if (parent == null || !parent.isDirectory) return
        parent.listFiles { file ->
            file.isFile && file.name.startsWith(DatabaseConstants.DB_NAME) && file.name.endsWith(".tmp")
        }?.forEach { it.delete() }
    }

    private fun publish(isReady: Boolean, generation: Int) {
        val next = DatabaseReadiness(isReady = isReady, initialized = true, generation = generation)
        if (_readiness.value != next) _readiness.value = next
    }

    private companion object {
        const val TAG = "QuranDbConnection"
        val SIDECARS = listOf("-wal", "-shm", "-journal")
    }
}
