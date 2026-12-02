// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/settings/feedback/FeedbackSender.kt (193ede83,
// 57bd7418, e59525f5), same package and names, word for word but for where it reads and writes: the app's preferences
// under desktop's keys (AppPrefs, desktop's AppSettings), the library open now (its release_info.txt), the app's version
// from its package, and a package saved to the document the user picked (Android's file picker gives a stream, where
// desktop writes into a folder). No other app's searches are read (FeedbackSource). The kinds, the parts, the times
// sent and the statuses are desktop's.
package io.github.kdroidfilter.seforimapp.features.settings.feedback

import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.packageInfoCompat
import io.github.kdroidfilter.seforimapp.db.UserSettingsDb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Sending feedback, for the card (Settings › משוב) and the automatic sending ([FeedbackAutoSender]): what there is
 * since the last package ([FeedbackSource]), the kinds the user sends (kept in the settings), and the package sent to
 * the service in parts ([FeedbackService], [parts]) or saved to a file. Each kind a package held is then sent up to the
 * newest time it read, those the user left out too, so the next package holds only what is newer. One at a time.
 */
class FeedbackSender(
    private val app: ZayitApplication,
    database: UserSettingsDb,
    val service: FeedbackService,
) {
    sealed interface Status {
        data object Idle : Status

        data class Sending(
            val part: Int,
            val parts: Int,
        ) : Status

        /** Sent at [at] (epoch millis), in [packages] parts. */
        data class Sent(
            val packages: Int,
            val at: Long,
        ) : Status

        data class Failed(
            val problem: Throwable,
        ) : Status
    }

    private val prefs get() = app.prefs
    private val source by lazy {
        FeedbackSource(database) { app.libraryStore.libraryDir?.let(FeedbackSource::dafFolderOf) }
    }
    private val mutex = Mutex()
    private val _status = MutableStateFlow<Status>(Status.Idle)

    /** The last sending's, by the card or by itself. */
    val status: StateFlow<Status> = _status.asStateFlow()

    /** The kinds the user sends, as the settings keep them: all three, at first; of publishing, nothing until the user says. */
    fun choice(): FeedbackChoice =
        FeedbackChoice(
            grades = prefs.isFeedbackKindSent(GRADES, true),
            searches = prefs.isFeedbackKindSent(SEARCHES, true),
            daf = prefs.isFeedbackKindSent(DAF, true),
            publish = prefs.isFeedbackKindSent(PUBLISH, false),
        )

    /** The kinds of [choice] kept as the ones the user sends. */
    fun keep(choice: FeedbackChoice) {
        prefs.setFeedbackKindSent(GRADES, choice.grades)
        prefs.setFeedbackKindSent(SEARCHES, choice.searches)
        prefs.setFeedbackKindSent(DAF, choice.daf)
        prefs.setFeedbackKindSent(PUBLISH, choice.publish)
    }

    /** Whether the user was asked about publishing (the question's second time on desktop, of the other apps too). */
    fun isAskedOfOthers(): Boolean = prefs.isFeedbackKindSent(ASKED_OF_OTHERS, false)

    fun setAskedOfOthers() = prefs.setFeedbackKindSent(ASKED_OF_OTHERS, true)

    /** When the last package was sent or saved, epoch millis, 0 for never. */
    fun lastSent(): Long = prefs.getFeedbackSentAt(LAST)

    fun sender(): String = prefs.getFeedbackSender()

    /** What there is to send: what is newer than the last package, or [all] of it. */
    suspend fun read(all: Boolean = false): FeedbackContents =
        withContext(Dispatchers.IO) { source.read(if (all) FeedbackSent() else sent()) }

    /**
     * Sends [contents] as [choice] keeps them, in parts, and the kinds it held as sent; how many parts, 0 when there
     * was nothing to send. Throws what stopped it (an IOException without a network, a [FeedbackServiceProblem]).
     */
    suspend fun send(
        contents: FeedbackContents,
        choice: FeedbackChoice,
    ): Int =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                if (contents.kept(choice).isEmpty) return@withContext 0
                val now = Instant.now()
                val parts = made(contents, choice, now).parts()
                try {
                    parts.forEachIndexed { index, part ->
                        _status.value = Status.Sending(index + 1, parts.size)
                        service.send(part.toJson())
                    }
                } catch (e: CancellationException) {
                    _status.value = Status.Idle
                    throw e
                } catch (e: Exception) {
                    _status.value = Status.Failed(e)
                    throw e
                }
                markSent(contents, choice, now.toEpochMilli())
                _status.value = Status.Sent(parts.size, now.toEpochMilli())
                parts.size
            }
        }

    /** What is new of the kinds the user sends, sent: the automatic sending's. */
    suspend fun sendNew(): Int = send(read(), choice())

    /** Saves [contents] as [choice] keeps them into [out] (the document picked, named [fileName]); the kinds as sent. */
    suspend fun save(
        contents: FeedbackContents,
        choice: FeedbackChoice,
        out: OutputStream,
    ): Unit =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val now = Instant.now()
                out.use { it.write(made(contents, choice, now).toJson().toByteArray(Charsets.UTF_8)) }
                markSent(contents, choice, now.toEpochMilli())
            }
        }

    /** Deletes from the service everything this sender sent; how many packages there were. */
    suspend fun deleteSent(): Int = withContext(Dispatchers.IO) { service.delete(sender()) }

    private fun made(
        contents: FeedbackContents,
        choice: FeedbackChoice,
        now: Instant,
    ): FeedbackPackage {
        val library = app.libraryStore.libraryDir?.let { libraryVersion(it) }
        return feedbackPackage(contents, choice, sender(), appVersion(), library, now)
    }

    private fun sent(): FeedbackSent =
        FeedbackSent(
            grades = prefs.getFeedbackSentAt(GRADES),
            searches = prefs.getFeedbackSentAt(SEARCHES),
            daf = prefs.getFeedbackSentAt(DAF),
        )

    /** The kinds [choice] sent, up to the newest of [contents] (what the user left out of them is not offered again). */
    private fun markSent(
        contents: FeedbackContents,
        choice: FeedbackChoice,
        now: Long,
    ) {
        val newest = contents.newest()
        if (choice.grades) advance(GRADES, newest.grades)
        if (choice.searches) advance(SEARCHES, newest.searches)
        if (choice.daf) advance(DAF, newest.daf)
        prefs.setFeedbackSentAt(LAST, now)
    }

    private fun advance(
        kind: String,
        to: Long,
    ) {
        if (to > prefs.getFeedbackSentAt(kind)) prefs.setFeedbackSentAt(kind, to)
    }

    private fun appVersion(): String? =
        runCatching { app.packageManager.packageInfoCompat(app.packageName, 0).versionName }.getOrNull()?.ifBlank { null }

    companion object {
        /** The kinds, as the settings keep whether each is sent and up to when it was. */
        const val GRADES = "grades"
        const val SEARCHES = "searches"
        const val DAF = "daf"

        /** Kept with the kinds: whether the service may show what is sent to everyone, and whether that was asked. */
        const val PUBLISH = "publish"
        const val ASKED_OF_OTHERS = "asked-of-others"

        /** When the last package was made. */
        const val LAST = "package"

        private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault())

        /** A package's file: the sender's id begins it, so that packages from many senders keep apart in one folder. */
        fun fileName(
            sender: String,
            at: Instant,
        ): String = "pardes-feedback-${sender.take(8)}-${stamp.format(at)}.json"

        // The library's release (its release_info.txt), as desktop's LibraryLocation.version reads it
        private fun libraryVersion(dir: File): String? =
            runCatching { File(dir, "release_info.txt").readText().trim() }.getOrNull()?.ifBlank { null }
    }
}
