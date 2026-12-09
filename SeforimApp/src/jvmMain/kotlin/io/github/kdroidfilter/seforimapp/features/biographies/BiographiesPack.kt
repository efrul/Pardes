package io.github.kdroidfilter.seforimapp.features.biographies

import io.github.kdroidfilter.seforimapp.branding.BrandInfo
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafDownloads
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.network.HttpsConnectionFactory
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

// Pardes: abaye's biographies (Biographies.kt) downloaded beside the library from his own releases: the file they make for
// applications as it is (biographies-app.json.gz), checked against the release's SHA256SUMS, from his repository or, when
// it can't be read, from Otzaria's fork, into which his mirror-release.yml copies each of his releases. Offered from
// Settings › ניהול נתונים (BiographiesPackCard) and in the tool while it is missing; a newer release is one whose file is
// not the folder's. Its file is imported there too, brought from another computer ("ושיוכלו הכל לייבא גם אופליין מקובץ",
// 2026-12-09).

/**
 * Where the biographies are: in [DIR_NAME] beside the library, which a library's full update leaves (it deletes the
 * folder's `*.db`) and a library's move carries (LibraryLocation.NAMES).
 */
object BiographiesPack {
    const val DIR_NAME = "pardes-biographies"
    const val FILE_NAME = "biographies-app.json.gz"
    const val SUMS_NAME = "SHA256SUMS"

    /** Where a download waits beside the library until it is checked and put in place. */
    const val DOWNLOAD_DIR = ".pardes-biographies-download"

    /** abaye's repository, whose page the card links to. */
    const val REPOSITORY = "https://github.com/abaye123/toldot-gedolei-yisrael"

    /** Where the latest release's files are: abaye's repository, then its mirror. */
    val SOURCES =
        listOf(
            "$REPOSITORY/releases/latest/download/",
            "https://github.com/Otzaria/toldot-gedolei-yisrael/releases/latest/download/",
        )

    // A release's files are a few megabytes: anything much larger is not one of them
    internal const val MAX_BYTES = 64 shl 20

    private val SPACES = Regex("""\s+""")

    /** The sha256 that [sums] (a SHA256SUMS file, as sha256sum writes it) gives the file [name]; null when it lists it not. */
    fun sumOf(
        sums: String,
        name: String,
    ): String? =
        sums
            .lineSequence()
            .map { it.trim().split(SPACES, limit = 2) }
            .firstOrNull { it.size == 2 && it[1].removePrefix("*") == name }
            ?.first()
            ?.lowercase()

    /** The sha256 of the biographies the library's folder [dir] has; null when it has none. Reads the disk. */
    fun installedIn(dir: File): String? = BiographiesData.fileIn(dir).takeIf { it.isFile }?.let { DafDownloads.sha256(it).lowercase() }

    /** The sha256 of [bytes], as SHA256SUMS writes it. */
    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    /** Whether [bytes] are gzipped, read from their first two. */
    fun gzipped(bytes: ByteArray): Boolean = bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    /** [bytes] gzipped. */
    fun gzip(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()
}

/**
 * Downloading the biographies into the library's folder ([dir], read when asked): the latest release's sums, the file the
 * folder has, the release's file downloaded, checked against its sum and read, then put in place, the cards in use read
 * again ([BiographiesData]). One for the app ([shared]): a download goes on when the screen that started it closes.
 */
class BiographiesDownloads(
    private val dir: () -> File?,
    private val sources: List<String> = BiographiesPack.SOURCES,
    private val fetch: suspend (url: String) -> ByteArray = ::fetchBytes,
    // The app's lifetime: a download goes on when the screen that started it closes
    @StructuredScope private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    // Where files are read and written: a test's own dispatcher, to wait for them
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    data class State(
        val checking: Boolean = false,
        /** Whether the release was read: [latest] null after it means it could not be. */
        val checked: Boolean = false,
        /** The sha256 of the latest release's file. */
        val latest: String? = null,
        /** The sha256 of the folder's file; null when it has none. */
        val installed: String? = null,
        /** The folder's cards: how many, and the release they are of. */
        val cards: Int = 0,
        val release: String? = null,
        val downloading: Boolean = false,
        /** Whether a file picked is read and put in place ([importFile]). */
        val importing: Boolean = false,
        /** Why the last check, download, import or removal stopped. */
        val problem: String? = null,
    ) {
        /** Whether the latest release's file is not the folder's (or the folder has none). */
        val newer: Boolean get() = latest != null && latest != installed
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    /** Reads what the folder has, and the latest release's sum unless it was read and [force] is false. */
    fun refresh(force: Boolean = false) {
        val now = _state.value
        if (now.checking || now.downloading) return
        scope.launch { recount() }
        if (now.checked && now.problem == null && !force) return
        _state.update { it.copy(checking = true, problem = null) }
        scope.launch {
            val result = runSuspendCatching { latest().second }
            _state.update { s ->
                result.fold(
                    { s.copy(checking = false, checked = true, latest = it) },
                    { s.copy(checking = false, checked = true, problem = it.message ?: it.toString()) },
                )
            }
        }
    }

    /** Reads again what the folder has: its file may have been put in place or taken out since. */
    suspend fun recount() {
        val (installed, cards) = withContext(io) { dir()?.let(BiographiesPack::installedIn) to BiographiesData.current() }
        _state.update { it.copy(installed = installed, cards = cards?.bundle?.entries?.size ?: 0, release = cards?.bundle?.release) }
    }

    /** Downloads the latest release's file and puts it in place of the folder's; a failure is said, the folder's left as it was. */
    fun download() {
        val folder = dir() ?: return
        if (_state.value.downloading || _state.value.importing) return
        _state.update { it.copy(problem = null, downloading = true) }
        job =
            scope.launch {
                try {
                    val sum = install(folder)
                    _state.update { it.copy(downloading = false, latest = sum, checked = true) }
                    recount()
                } catch (e: CancellationException) {
                    _state.update { it.copy(downloading = false) }
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(downloading = false, problem = e.message ?: e.toString()) }
                }
            }
    }

    fun cancel() {
        job?.cancel()
    }

    /**
     * Puts [source], a file picked (the release's file brought from another computer, gzipped as it is or not), in place
     * of the folder's when it is abaye's bundle; a failure is said, the folder's left as it was.
     */
    fun importFile(source: File) {
        val folder = dir() ?: return
        val now = _state.value
        if (now.downloading || now.importing) return
        _state.update { it.copy(problem = null, importing = true) }
        job =
            scope.launch {
                try {
                    val bytes =
                        withContext(io) {
                            if (source.length() > BiographiesPack.MAX_BYTES) {
                                throw IOException("${source.name} is larger than a release's file")
                            }
                            source.readBytes()
                        }
                    checkNotNull(Biographies.parse(bytes)) {
                        "${source.name} is not a bundle of format ${Biographies.FORMAT} ${Biographies.VERSION}"
                    }
                    // Kept gzipped, as its name says, whether it came so or not
                    place(folder, if (BiographiesPack.gzipped(bytes)) bytes else BiographiesPack.gzip(bytes))
                    _state.update { it.copy(importing = false) }
                    recount()
                } catch (e: CancellationException) {
                    _state.update { it.copy(importing = false) }
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(importing = false, problem = e.message ?: e.toString()) }
                }
            }
    }

    /** Takes the folder's biographies out: the tool shows none until they are downloaded again. */
    fun remove() {
        val folder = dir() ?: return
        if (_state.value.downloading || _state.value.importing) return
        scope.launch {
            val removed =
                withContext(io) {
                    BiographiesData.close()
                    File(folder, BiographiesPack.DIR_NAME).deleteRecursively()
                }
            BiographiesData.changed()
            _state.update {
                it.copy(
                    installed = null,
                    cards = 0,
                    release = null,
                    problem = if (removed) null else "${BiographiesPack.DIR_NAME} not removed",
                )
            }
        }
    }

    // The source whose latest release could be read, and its file's sum
    private suspend fun latest(): Pair<String, String> {
        var failure: Throwable? = null
        for (source in sources) {
            val sum =
                runSuspendCatching {
                    BiographiesPack.sumOf(fetch(source + BiographiesPack.SUMS_NAME).decodeToString(), BiographiesPack.FILE_NAME)
                }
            sum.getOrNull()?.let { return source to it }
            failure = sum.exceptionOrNull() ?: IOException("${BiographiesPack.FILE_NAME} is not in its release")
        }
        throw failure ?: IOException("No source")
    }

    // The latest release's file downloaded, checked, read and put in place of the folder's; its sum
    private suspend fun install(folder: File): String {
        val (source, sum) = latest()
        val bytes = fetch(source + BiographiesPack.FILE_NAME)
        check(BiographiesPack.sha256(bytes) == sum) { "${BiographiesPack.FILE_NAME} is not its release's" }
        checkNotNull(Biographies.parse(bytes)) {
            "${BiographiesPack.FILE_NAME} is not a bundle of format ${Biographies.FORMAT} ${Biographies.VERSION}"
        }
        place(folder, bytes)
        return sum
    }

    // [bytes], read and checked, put in place of the folder's file, the cards in use read again
    private suspend fun place(
        folder: File,
        bytes: ByteArray,
    ) {
        val work = File(folder, BiographiesPack.DOWNLOAD_DIR)
        try {
            withContext(io) {
                work.mkdirs()
                val file = File(work, BiographiesPack.FILE_NAME).apply { writeBytes(bytes) }
                val target = File(folder, BiographiesPack.DIR_NAME).apply { mkdirs() }
                BiographiesData.close()
                Files.move(file.toPath(), File(target, BiographiesPack.FILE_NAME).toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            BiographiesData.changed()
        } finally {
            // Not in a withContext: cancelled, it would throw before the folder is deleted (the scope's is IO)
            work.deleteRecursively()
        }
    }

    companion object {
        /** The downloads into the library's folder (that of Sefaria's data, read when asked), one for the app. */
        val shared: BiographiesDownloads by lazy { BiographiesDownloads(dir = { SefariaData.libraryDir() }) }
    }
}

// A release's file whole, following its redirect to GitHub's storage; one larger than any of them is refused
private suspend fun fetchBytes(url: String): ByteArray =
    withContext(Dispatchers.IO) {
        val connection =
            HttpsConnectionFactory.openConnection(url) {
                setRequestProperty("User-Agent", BrandInfo.USER_AGENT)
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
            }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    if (out.size() > BiographiesPack.MAX_BYTES) throw IOException("$url is larger than a release's file")
                }
                out.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

private const val TIMEOUT_MS = 30_000
private const val BUFFER_SIZE = 1 shl 16
