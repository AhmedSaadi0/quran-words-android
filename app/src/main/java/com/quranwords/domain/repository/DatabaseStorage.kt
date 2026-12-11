package com.quranwords.domain.repository

import com.quranwords.domain.model.DatabaseReadiness
import kotlinx.coroutines.flow.StateFlow

/**
 * Destructive corpus maintenance behind the install session (Decision #55).
 * Read paths stay on `QuranRepository`; this port exposes only lifecycle work
 * so the session is testable without a real SQLite file.
 */
interface DatabaseStorage {
    val readiness: StateFlow<DatabaseReadiness>

    /** Deletes the DB, its `-wal/-shm/-journal` sidecars and every temp file. */
    suspend fun delete(): Boolean

    /** Removes interrupted download/import leftovers; never touches the DB. */
    suspend fun cleanupTemps()
}
