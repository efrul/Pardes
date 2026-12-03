package io.github.kdroidfilter.seforimapp.android.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.core.annotations.HighlightStore
import io.github.kdroidfilter.seforimapp.core.annotations.NoteStore
import io.github.kdroidfilter.seforimapp.core.settings.CategoryDisplaySettingsStore
import io.github.kdroidfilter.seforimapp.core.shnayimmikra.ShnayimMikraStore
import io.github.kdroidfilter.seforimapp.core.study.StudyPlanStore
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorDefaults
import io.github.kdroidfilter.seforimapp.features.search.domain.LibraryCategories
import io.github.kdroidfilter.seforimapp.db.UserSettingsDb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
 * syncDesktopUserSchema), and its stores on one shared connection (desktop AppCoreBindings): the highlights and notes
 * (Zayit's HighlightStore and NoteStore, as they are), the visit history in [history] and the favorites in
 * [favorites]. Constructing it opens the database: do it off the main thread (MainActivity does).
 */
class UserDataStore(context: Context) {
    init {
        adoptImportedDatabase(context)
    }

    private val driver = AndroidSqliteDriver(UserSettingsDb.Schema, context, DB_NAME)
    // The feedback's store and source read its tables too (Pardes desktop's SearchFeedbackStore, FeedbackSource)
    internal val db = UserSettingsDb(driver)

    init {
        // As desktop: new tables reach existing databases (an older Android one, or a desktop one imported) through
        // Schema.create, where every statement is CREATE … IF NOT EXISTS. The open helper only runs it on a new file.
        runCatching { UserSettingsDb.Schema.create(driver) }.onFailure { Log.w(TAG, "Schema update failed", it) }
    }

    /** Visit history (desktop HistoryStore): opened books and executed searches. */
    val history = HistoryStore(db)

    /** Favorites and their folders (desktop FavoritesStore). */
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
