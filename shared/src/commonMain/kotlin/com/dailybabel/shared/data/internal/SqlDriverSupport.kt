package com.dailybabel.shared.data.internal

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement

/**
 * Thin synchronous helpers over [SqlDriver].
 *
 * Why raw SQL: the frozen `BabelDatabase.sq` (M1 contract, commit `2b66308`)
 * declares tables only — it ships no named queries — and the M3A brief forbids
 * touching it. These helpers therefore use the SQLDelight driver API directly
 * while still going through the generated `BabelDatabase` schema/version.
 *
 * Android and native drivers are synchronous, so [syncValue] always succeeds
 * there. A future Web `web-worker-driver` should switch these calls to the
 * `async-extensions` artifact.
 */

@Suppress("UNCHECKED_CAST")
internal fun <T> QueryResult<T>.syncValue(): T = when (this) {
    is QueryResult.Value -> value
    is QueryResult.AsyncValue -> error(
        "This repository requires a synchronous SQLDelight driver; " +
            "the Web worker driver must use async-extensions.",
    )
}

internal fun SqlCursor.nextRow(): Boolean = next().syncValue()

internal fun SqlCursor.getLongOr(index: Int, fallback: Long = 0L): Long =
    getLong(index) ?: fallback

internal fun SqlCursor.getIntOr(index: Int, fallback: Int = 0): Int =
    (getLong(index) ?: fallback.toLong()).toInt()

internal fun SqlCursor.getStringOr(index: Int, fallback: String = ""): String =
    getString(index) ?: fallback

internal fun SqlDriver.runUpdate(
    sql: String,
    parameters: Int = 0,
    binders: (SqlPreparedStatement.() -> Unit)? = null,
) {
    execute(identifier = null, sql = sql, parameters = parameters, binders = binders).syncValue()
}

/**
 * Execute a write and return the number of affected rows.
 *
 * Used for the SQLite 3.18-safe "update, else insert" pattern instead of
 * `INSERT OR REPLACE` (which deletes + re-inserts the row, churning
 * `AUTOINCREMENT` ids and firing `ON DELETE CASCADE` on any child table).
 */
internal fun SqlDriver.runUpdateCount(
    sql: String,
    parameters: Int = 0,
    binders: (SqlPreparedStatement.() -> Unit)? = null,
): Long = execute(identifier = null, sql = sql, parameters = parameters, binders = binders)
    .syncValue()

internal fun <T> SqlDriver.runQuery(
    sql: String,
    parameters: Int = 0,
    binders: (SqlPreparedStatement.() -> Unit)? = null,
    mapper: (SqlCursor) -> T,
): List<T> = executeQuery(
    identifier = null,
    sql = sql,
    mapper = { cursor ->
        val rows = ArrayList<T>()
        while (cursor.nextRow()) {
            rows += mapper(cursor)
        }
        QueryResult.Value(rows)
    },
    parameters = parameters,
    binders = binders,
).syncValue()
