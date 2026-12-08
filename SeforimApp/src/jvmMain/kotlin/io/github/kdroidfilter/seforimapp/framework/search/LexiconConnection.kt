package io.github.kdroidfilter.seforimapp.framework.search

import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.util.Properties

/** A row of a query of Pardes's dictionary ([LexiconConnection.rows]), its columns counted from 1. */
typealias LexiconRow = ResultSet

/**
 * A connection to Pardes's dictionary (PardesLexicon) or to the copy being built, over JDBC. Kept apart from
 * PardesLexicon, which Pardes for Android compiles as it is, with Android's own SQLite.
 */
internal class LexiconConnection private constructor(
    private val connection: Connection,
) : AutoCloseable {
    /** Runs [sql]'s statements, split at their semicolons. */
    fun exec(sql: String) {
        connection.createStatement().use { st ->
            sql
                .split(";")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { st.execute(it) }
        }
    }

    /** The rows [sql] gives with [args], each read by [read]. */
    fun <T> rows(
        sql: String,
        vararg args: Any,
        read: (LexiconRow) -> T,
    ): List<T> =
        connection.prepareStatement(sql).use { ps ->
            args.forEachIndexed { i, arg -> ps.bind(i + 1, arg) }
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(read(rs)) } }
        }

    /** Runs [sql] once for each of [rows], its values bound in order, in batches. */
    fun insert(
        sql: String,
        rows: Sequence<Array<out Any>>,
    ) {
        connection.prepareStatement(sql).use { ps ->
            rows.forEachIndexed { i, row ->
                row.forEachIndexed { column, value -> ps.bind(column + 1, value) }
                ps.addBatch()
                if (i % BATCH == 0) ps.executeBatch()
            }
            ps.executeBatch()
        }
    }

    /** Begins a transaction, which [commit] ends; one not committed is rolled back on [close]. */
    fun begin() {
        connection.autoCommit = false
    }

    fun commit() {
        connection.commit()
        connection.autoCommit = true
    }

    override fun close() = connection.close()

    private fun PreparedStatement.bind(
        index: Int,
        value: Any,
    ) = when (value) {
        is Long -> setLong(index, value)
        is Int -> setInt(index, value)
        else -> setString(index, value.toString())
    }

    companion object {
        private const val BATCH = 5_000

        /** Opens [file], created when missing unless [readOnly]. */
        fun open(
            file: Path,
            readOnly: Boolean = false,
        ): LexiconConnection {
            // SQLite's SQLITE_OPEN_READONLY, as the library is read (LibraryReader)
            val properties = Properties().apply { if (readOnly) setProperty("open_mode", "1") }
            return LexiconConnection(DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}", properties))
        }
    }
}
