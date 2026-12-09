// Android's side of Pardes desktop's features/sefaria/SefariaConnection.kt, which Android compiles SefariaDb.kt beside:
// the same names, in the same package.
package io.github.kdroidfilter.seforimapp.features.sefaria

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import io.github.kdroidfilter.seforimapp.logger.warnln
import java.io.File

/** A row of a query of Sefaria's data file ([SefariaDb.rows]), read as a JDBC ResultSet is: its columns counted from 1. */
class SefariaRow internal constructor(
    private val cursor: Cursor,
) {
    fun getString(column: Int): String = cursor.getString(column - 1).orEmpty()

    fun getInt(column: Int): Int = cursor.getInt(column - 1)

    fun getLong(column: Int): Long = cursor.getLong(column - 1)

    fun getBytes(column: Int): ByteArray = cursor.getBlob(column - 1) ?: ByteArray(0)
}

/**
 * The connection to Sefaria's data file (SefariaDb), read-only: Android's own SQLite (android.database.sqlite) rather
 * than JDBC, which Android has not.
 */
internal class SefariaConnection private constructor(
    private val database: SQLiteDatabase,
) {
    /** The rows [sql] gives with [args], each read by [read]; none when they can't be read. */
    fun <T> rows(
        sql: String,
        args: Array<out Any>,
        read: (SefariaRow) -> T,
    ): List<T> =
        try {
            // The arguments bound as text, which SQLite compares with an INTEGER column as the number it says
            database.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { cursor ->
                val row = SefariaRow(cursor)
                buildList { while (cursor.moveToNext()) add(read(row)) }
            }
        } catch (e: SQLiteException) {
            warnln { "[SefariaDb] Not read: ${e.message}" }
            emptyList()
        }

    fun close() {
        runCatching { database.close() }
    }

    companion object {
        fun open(file: File): SefariaConnection =
            // SQLite's SQLITE_OPEN_READONLY, as desktop opens it; no journal written beside the file
            SefariaConnection(
                SQLiteDatabase.openDatabase(
                    file.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                ),
            )
    }
}
