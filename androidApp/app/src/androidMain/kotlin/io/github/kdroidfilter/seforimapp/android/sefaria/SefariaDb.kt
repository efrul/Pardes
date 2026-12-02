// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/sefaria/SefariaDb.kt (fce2c7d4), same package
// and names. Android: the file is read through Android's own SQLite (android.database.sqlite, opened read-only) rather
// than JDBC, which Android has not; a row is read by [SefariaRow], whose getters are ResultSet's (from 1), so desktop's
// SefariaData.kt reads its rows as it does there. The schema and the checks are desktop's.
package io.github.kdroidfilter.seforimapp.features.sefaria

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import io.github.kdroidfilter.seforimapp.logger.warnln
import java.io.File

/** A row of a query, read as a JDBC ResultSet is: its columns counted from 1. */
class SefariaRow internal constructor(
    private val cursor: Cursor,
) {
    fun getString(column: Int): String = cursor.getString(column - 1).orEmpty()

    fun getInt(column: Int): Int = cursor.getInt(column - 1)

    fun getLong(column: Int): Long = cursor.getLong(column - 1)
}

/**
 * Sefaria's data file, opened read-only: its tables are [SCHEMA]'s, a line's topics and mentions read by its heRef, and
 * the small tables (the topics, the persons, their relations) read whole by the classes that hold them (SefariaData.kt).
 * One connection; a query at a time. Once closed, or when the file can't be read, a query gives no rows: a screen still
 * showing the data while its file is replaced or taken out shows none rather than failing.
 */
class SefariaDb private constructor(
    private val database: SQLiteDatabase,
) : AutoCloseable {
    private var closed = false

    /** The pack the file is ([META_PACK]), 0 when it doesn't say. */
    val pack: Int by lazy { meta(META_PACK)?.toIntOrNull() ?: 0 }

    fun meta(key: String): String? = rows("SELECT value FROM meta WHERE key = ?", key) { it.getString(1) }.firstOrNull()

    /** The rows [sql] gives with [args], each read by [read]. */
    @Synchronized
    fun <T> rows(
        sql: String,
        vararg args: Any,
        read: (SefariaRow) -> T,
    ): List<T> {
        if (closed) return emptyList()
        return try {
            // Android: the arguments bound as text, which SQLite compares with an INTEGER column as the number it says
            database.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { cursor ->
                val row = SefariaRow(cursor)
                buildList { while (cursor.moveToNext()) add(read(row)) }
            }
        } catch (e: SQLiteException) {
            warnln { "[SefariaDb] Not read: ${e.message}" }
            emptyList()
        }
    }

    @Synchronized
    override fun close() {
        closed = true
        runCatching { database.close() }
    }

    companion object {
        /** The file's format, its meta's [META_FORMAT]: a file of another format is not read. */
        const val FORMAT = 1
        const val META_FORMAT = "format"
        const val META_PACK = "pack"

        /** Sefaria's data's tables (desktop's, which build the file): a line by its heRef once, names joined by `|`. */
        val SCHEMA =
            listOf(
                "CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)",
                "CREATE TABLE line (id INTEGER PRIMARY KEY, heref TEXT NOT NULL UNIQUE)",
                "CREATE TABLE topic (id INTEGER PRIMARY KEY, name TEXT NOT NULL, others TEXT NOT NULL, description TEXT NOT NULL, " +
                    "sources INTEGER NOT NULL)",
                "CREATE TABLE topic_root (topic INTEGER NOT NULL, ord INTEGER NOT NULL)",
                "CREATE TABLE topic_relation (src INTEGER NOT NULL, kind TEXT NOT NULL, dst INTEGER NOT NULL, ord INTEGER NOT NULL)",
                "CREATE TABLE topic_line (line INTEGER NOT NULL, topic INTEGER NOT NULL, source INTEGER NOT NULL, ord INTEGER NOT NULL)",
                "CREATE INDEX topic_line_by_line ON topic_line (line)",
                "CREATE INDEX topic_line_by_topic ON topic_line (topic, source, ord)",
                "CREATE TABLE sage (id INTEGER PRIMARY KEY, name TEXT NOT NULL, others TEXT NOT NULL, description TEXT NOT NULL, " +
                    "generation TEXT NOT NULL, wiki TEXT NOT NULL, places INTEGER NOT NULL)",
                "CREATE TABLE ambiguous (id INTEGER PRIMARY KEY, name TEXT NOT NULL, options TEXT NOT NULL)",
                "CREATE TABLE sage_relation (src INTEGER NOT NULL, kind TEXT NOT NULL, dst INTEGER NOT NULL, ord INTEGER NOT NULL)",
                "CREATE TABLE mention (line INTEGER NOT NULL, sage INTEGER NOT NULL, text TEXT NOT NULL, ord INTEGER NOT NULL)",
                "CREATE INDEX mention_by_line ON mention (line)",
                "CREATE INDEX mention_by_sage ON mention (sage, ord)",
                "CREATE TABLE sugya (id INTEGER PRIMARY KEY, kind TEXT NOT NULL, source TEXT NOT NULL, lines TEXT NOT NULL)",
                "CREATE TABLE sugya_line (line INTEGER PRIMARY KEY, sugya INTEGER NOT NULL)",
                "CREATE TABLE krupnik (ord INTEGER PRIMARY KEY, headword TEXT NOT NULL, text TEXT NOT NULL)",
            )

        /** [file] opened read-only, or null when it is missing, can't be read or is of another format. */
        fun open(file: File): SefariaDb? {
            if (!file.isFile) return null
            return runCatching {
                // SQLite's SQLITE_OPEN_READONLY, as desktop opens it; no journal written beside the file
                val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                val database = SQLiteDatabase.openDatabase(file.absolutePath, null, flags)
                val db = SefariaDb(database)
                if (db.meta(META_FORMAT)?.toIntOrNull() == FORMAT) {
                    db
                } else {
                    db.close()
                    warnln { "[SefariaDb] $file is not of format $FORMAT" }
                    null
                }
            }.onFailure { warnln { "[SefariaDb] $file not read: ${it.message}" } }
                .getOrNull()
        }
    }
}
