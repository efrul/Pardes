// Android's side of Pardes desktop's framework/search/LexiconConnection.kt (JDBC), for its PardesLexicon.kt, which
// Android compiles as it is: the same names, in the same package, on Android's own SQLite (android.database.sqlite),
// as JDBC Android has not.
package io.github.kdroidfilter.seforimapp.framework.search

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.nio.file.Path

/** A row of a query of Pardes's dictionary ([LexiconConnection.rows]), read as a JDBC ResultSet is: its columns counted from 1. */
class LexiconRow internal constructor(
    private val cursor: Cursor,
) {
    fun getString(column: Int): String? = cursor.getString(column - 1)

    fun getLong(column: Int): Long = cursor.getLong(column - 1)
}

/** A connection to Pardes's dictionary (PardesLexicon) or to the copy being built. */
internal class LexiconConnection private constructor(
    private val database: SQLiteDatabase,
    private val file: File,
    private val readOnly: Boolean,
) : AutoCloseable {
    /** Runs [sql]'s statements, split at their semicolons. */
    fun exec(sql: String) {
        sql
            .split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach(database::execSQL)
    }

    /** The rows [sql] gives with [args], each read by [read]. */
    fun <T> rows(
        sql: String,
        vararg args: Any,
        read: (LexiconRow) -> T,
    ): List<T> =
        database.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { cursor ->
            val row = LexiconRow(cursor)
            buildList { while (cursor.moveToNext()) add(read(row)) }
        }

    /** Runs [sql] once for each of [rows], its values bound in order. */
    fun insert(
        sql: String,
        rows: Sequence<Array<out Any>>,
    ) {
        database.compileStatement(sql).use { statement ->
            rows.forEach { row ->
                row.forEachIndexed { column, value ->
                    when (value) {
                        is Long -> statement.bindLong(column + 1, value)
                        is Int -> statement.bindLong(column + 1, value.toLong())
                        else -> statement.bindString(column + 1, value.toString())
                    }
                }
                statement.executeInsert()
                statement.clearBindings()
            }
        }
    }

    /** Begins a transaction, which [commit] ends; one not committed is rolled back on [close]. */
    fun begin() = database.beginTransaction()

    fun commit() {
        database.setTransactionSuccessful()
        database.endTransaction()
    }

    override fun close() {
        if (database.inTransaction()) database.endTransaction()
        database.close()
        // The journal Android's SQLite truncates rather than deletes after each transaction
        if (!readOnly) File(file.path + "-journal").delete()
    }

    companion object {
        /** Opens [file], created when missing unless [readOnly]. */
        fun open(
            file: Path,
            readOnly: Boolean = false,
        ): LexiconConnection {
            val path = file.toFile()
            // A file made anew starts with no journal of an older one
            if (!readOnly && !path.exists()) File(path.path + "-journal").delete()
            val flags = if (readOnly) SQLiteDatabase.OPEN_READONLY else SQLiteDatabase.CREATE_IF_NECESSARY
            return LexiconConnection(
                SQLiteDatabase.openDatabase(path.path, null, flags or SQLiteDatabase.NO_LOCALIZED_COLLATORS),
                path,
                readOnly,
            )
        }
    }
}
