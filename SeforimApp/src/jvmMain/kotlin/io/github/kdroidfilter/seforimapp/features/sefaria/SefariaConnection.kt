package io.github.kdroidfilter.seforimapp.features.sefaria

import io.github.kdroidfilter.seforimapp.logger.warnln
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.util.Properties

/** A row of a query of Sefaria's data file ([SefariaDb.rows]), its columns counted from 1. */
typealias SefariaRow = ResultSet

/** The connection to Sefaria's data file (SefariaDb), read-only, its statements prepared once. */
internal class SefariaConnection private constructor(
    private val connection: Connection,
) {
    private val statements = HashMap<String, PreparedStatement>()

    /** The rows [sql] gives with [args], each read by [read]; none when they can't be read. */
    fun <T> rows(
        sql: String,
        args: Array<out Any>,
        read: (SefariaRow) -> T,
    ): List<T> =
        try {
            val statement = statements.getOrPut(sql) { connection.prepareStatement(sql) }
            args.forEachIndexed { index, arg ->
                when (arg) {
                    is Int -> statement.setInt(index + 1, arg)
                    is Long -> statement.setLong(index + 1, arg)
                    else -> statement.setString(index + 1, arg.toString())
                }
            }
            statement.executeQuery().use { result -> buildList { while (result.next()) add(read(result)) } }
        } catch (e: SQLException) {
            warnln { "[SefariaDb] Not read: ${e.message}" }
            emptyList()
        }

    fun close() {
        statements.values.forEach { runCatching { it.close() } }
        statements.clear()
        runCatching { connection.close() }
    }

    companion object {
        fun open(file: File): SefariaConnection =
            // SQLite's SQLITE_OPEN_READONLY, as the library is read (LibraryReader)
            SefariaConnection(
                DriverManager.getConnection(
                    "jdbc:sqlite:${file.absolutePath}",
                    Properties().apply { setProperty("open_mode", "1") },
                ),
            )
    }
}
