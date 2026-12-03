package io.github.kdroidfilter.seforimapp.android.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.util.Log
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.core.annotations.HighlightStore
import io.github.kdroidfilter.seforimapp.core.annotations.NoteStore
import io.github.kdroidfilter.seforimapp.core.favorites.FavoritesStore
import io.github.kdroidfilter.seforimapp.core.history.HistoryStore
import io.github.kdroidfilter.seforimapp.core.settings.CategoryDisplaySettingsStore
import io.github.kdroidfilter.seforimapp.core.shnayimmikra.ShnayimMikraStore
import io.github.kdroidfilter.seforimapp.core.study.StudyPlanStore
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorDefaults
import io.github.kdroidfilter.seforimapp.features.search.domain.LibraryCategories
import io.github.kdroidfilter.seforimapp.db.UserSettingsDb
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import io.requery.android.database.sqlite.SQLiteDatabase as BundledDatabase

/**
 * A write to the user database launched from the UI. One the database refuses (a full disk: SQLiteFullException) loses
 * that edit and is logged, instead of closing the app from a coroutine nothing handles. True when it went through.
 */
suspend fun guardedWrite(what: String, block: suspend () -> Unit): Boolean = try {
    block()
    true
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w("Zayit", "$what failed", e)
    false
}

/**
 * The user database, `user_settings.db`, with desktop's schema (SeforimApp/src/commonMain/sqldelight, compiled as it is:
 * syncDesktopUserSchema), and its stores on one shared connection (desktop AppCoreBindings): the highlights, notes,
 * visit history and favorites (Zayit's HighlightStore, NoteStore, HistoryStore and FavoritesStore, as they are), and
 * the others below. Below Android 11 it is opened with the bundled SQLite ([usesBundledSqlite]). Constructing it opens
 * the database: do it off the main thread (MainActivity does).
 */
class UserDataStore(context: Context) {
    init {
        adoptImportedDatabase(context)
    }

    private val driver = AndroidSqliteDriver(UserSettingsDb.Schema, context, DB_NAME, factory = openHelperFactory())
    // The feedback's store and source read its tables too (Pardes desktop's SearchFeedbackStore, FeedbackSource)
    internal val db = UserSettingsDb(driver)

    init {
        // As desktop: new tables reach existing databases (an older Android one, or a desktop one imported) through
        // Schema.create, where every statement is CREATE … IF NOT EXISTS. The open helper only runs it on a new file.
        runCatching { UserSettingsDb.Schema.create(driver) }.onFailure { Log.w(TAG, "Schema update failed", it) }
    }

    /** Visit history: opened books and executed searches (Pardes desktop's HistoryStore, as it is). */
    val history = HistoryStore(db)

    /** Favorites and their folders (Zayit's FavoritesStore, as it is). */
    val favorites = FavoritesStore(db)

    /** Shnayim mikra ticks (Zayit's ShnayimMikraStore, as it is). */
    val shnayimMikra = ShnayimMikraStore(db)

    /**
     * The diacritics mode of each root category, and the changes another tab of the same corpus follows (Zayit's
     * CategoryDisplaySettingsStore, as it is).
     */
    val categoryDisplay = CategoryDisplaySettingsStore(db)

    /** How long each book was read, per day (Pardes's own, for the Home's learning split). */
    val readingTime = ReadingTimeStore(db)

    /** The daily study plans of the Home's "הלימוד שלי" (Pardes desktop's StudyPlanStore, as it is). */
    val studyPlans = StudyPlanStore(db)

    /** The reader's default commentators (Pardes desktop's CommentatorDefaults, as it is), read with the library's categories. */
    val commentatorDefaults =
        CommentatorDefaults(db, LibraryCategories { (context.applicationContext as ZayitApplication).search.categories() })

    /** The user's highlights, read once per book into the reader's cache (Zayit's HighlightStore, as it is). */
    val highlights = HighlightStore(db)

    /** The user's notes, read once per book into the reader's cache (Zayit's NoteStore, as it is). */
    val notes = NoteStore(db)

    /** Deletes every note and highlight, for the app's reset: the app then starts again, and the stores' caches with it. */
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        // The generated queries delete per book, so clear the tables through the driver.
        db.userNotesQueries.transaction {
            driver.execute(null, "DELETE FROM user_notes", 0)
            driver.execute(null, "DELETE FROM user_highlights", 0)
        }
    }

    companion object {
        private const val TAG = "UserDataStore"
        private const val DB_NAME = "user_settings.db"
        private const val IMPORT_STAMP = "imported_user_db"
        private val SIDECARS = listOf("", "-wal", "-shm", "-journal")

        /**
         * Whether the user database is opened with the bundled SQLite (requery's 3.49, the library's below Android 9:
         * SplitDatabase) rather than Android's: below Android 11, whose SQLite (3.18 to 3.22) has neither the UPSERT that
         * desktop's HistoryStore and FavoritesStore write with (3.24) nor the backup's VACUUM INTO (3.27). Every opener of
         * the file asks this (the store and [openConnection]): two SQLite builds in one process must not open the same
         * file, as each keeps its own POSIX locks and one closing the file drops the other's.
         */
        val usesBundledSqlite: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.R

        // Android's own above: what AndroidSqliteDriver takes when given none
        private fun openHelperFactory(): SupportSQLiteOpenHelper.Factory =
            if (usesBundledSqlite) RequerySQLiteOpenHelperFactory() else FrameworkSQLiteOpenHelperFactory()

        /** A connection of its own to the user database [db] (the backup's), with the store's SQLite ([usesBundledSqlite]). */
        fun openConnection(db: File): UserDbConnection =
            if (usesBundledSqlite) {
                val sql = BundledDatabase.openDatabase(db.path, null, BundledDatabase.OPEN_READWRITE)
                UserDbConnection(sql::execSQL, { sql.rawQuery(it, null) }, sql::close)
            } else {
                val sql = SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
                UserDbConnection(sql::execSQL, { sql.rawQuery(it, null) }, sql::close)
            }

        /**
         * `tools/push-desktop-library.sh --with-notes` drops the desktop user_settings.db in
         * `<external files>/import/`. It replaces this app's database before the driver opens it (its history and
         * favorites come along, and tables Android does not use stay unchanged), then the import file is deleted. The
         * stamp stops a file that could not be deleted (shell-owned folder) from overwriting newer data later.
         */
        private fun adoptImportedDatabase(context: Context) {
            val import = context.getExternalFilesDir(null)?.let { File(it, "import/$DB_NAME") }?.takeIf { it.isFile && it.length() > 0 } ?: return
            val prefs = context.getSharedPreferences("user_data_import", Context.MODE_PRIVATE)
            val stamp = "${import.length()}:${import.lastModified()}"
            if (prefs.getString(IMPORT_STAMP, null) != stamp) {
                // Checked on an app-owned copy: SQLite may need to write next to a file pushed by adb.
                val copy = File(context.cacheDir, "import_$DB_NAME")
                runCatching {
                    import.copyTo(copy, overwrite = true)
                    val valid = SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                        db.rawQuery(
                            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('user_notes', 'user_highlights', 'visit_history', 'favorite')",
                            null,
                        ).use { it.moveToFirst() && it.getInt(0) > 0 }
                    }
                    require(valid) { "no user tables" }
                    val target = context.getDatabasePath(DB_NAME)
                    target.parentFile?.mkdirs()
                    SIDECARS.forEach { File(target.path + it).delete() }
                    copy.copyTo(target, overwrite = true)
                    Log.i(TAG, "Imported the desktop user database from ${import.path}")
                }.onFailure { Log.w(TAG, "Ignored ${import.path}", it) }
                SIDECARS.forEach { File(copy.path + it).delete() }
            }
            SIDECARS.forEach { File(import.path + it).delete() }
            // Only a file that is still there keeps its stamp: the same desktop file pushed again later (adb keeps
            // its size and mtime) must be imported again.
            prefs.edit().apply { if (import.exists()) putString(IMPORT_STAMP, stamp) else remove(IMPORT_STAMP) }.apply()
        }
    }
}

/** A connection's statements and close, whichever SQLite opened it ([UserDataStore.openConnection]). */
class UserDbConnection(
    private val exec: (String) -> Unit,
    private val rows: (String) -> Cursor,
    private val onClose: () -> Unit,
) : AutoCloseable {
    fun execSQL(sql: String) = exec(sql)

    /** Runs [sql], a statement that returns rows (a PRAGMA's): execSQL refuses those. */
    fun query(sql: String) {
        rows(sql).use { it.moveToFirst() }
    }

    override fun close() = onClose()
}
