package com.quranwords.domain.model

/**
 * File-level readiness of the offline corpus, published by the single DB
 * connection owner (Decision #55).
 *
 * [initialized] stays false until the first IO probe finishes, so screens do
 * not flash a "database missing" banner while the async check is running.
 * [generation] increments on every install/delete; screens use it to reload.
 */
data class DatabaseReadiness(
    val isReady: Boolean = false,
    val initialized: Boolean = false,
    val generation: Int = 0
)
