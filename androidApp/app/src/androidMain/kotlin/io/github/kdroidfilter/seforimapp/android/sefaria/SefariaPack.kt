// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/sefaria/pack/SefariaPack.kt (fce2c7d4, 6f428ae5,
// 7b4a91e9), same package and names. Android: the file is downloaded with Android's HttpURLConnection (desktop's
// HttpFileDownloader is Ktor's), its sha256 read here (desktop's DafDownloads); the two settings of the start's offer
// (desktop's SefariaPackSettings) are AppPrefs' (sefariaPackPrompt, offeredSefariaPack). The release's choice, the
// manifest, the checks and the start's prompt (SefariaPackPrompt) are desktop's.
package io.github.kdroidfilter.seforimapp.features.sefaria.pack

import io.github.kdroidfilter.seforimapp.android.data.USER_AGENT
import io.github.kdroidfilter.seforimapp.android.ui.settings.SettingsPage
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.SemanticPackReleases
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaDb
import io.github.kdroidfilter.seforimapp.features.settings.downloads.StartOffers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream
import kotlin.coroutines.coroutineContext

/**
 * The pack: its release's manifest ([SefariaManifest]) names its one file, the data's SQLite file gzipped, with its
 * sha256 and the file's own; the app puts the file in [DIR_NAME] beside the library.
 */
object SefariaPack {
    const val DIR_NAME = "pardes-sefaria"
    const val DB_NAME = "sefaria.db"
    const val MANIFEST_NAME = "pardes-sefaria.manifest.json"

    /** The release's file: the data's SQLite file gzipped. */
    const val FILE_NAME = "pardes-sefaria.db.gz"

    /** Where a download waits beside the library until it is checked and put in place. */
    const val DOWNLOAD_DIR = ".pardes-sefaria-download"

    /** The site's copy of the pack's releases (.github/workflows/android-site.yml), read when the API can't be. */
    const val SITE_URL = "https://efrul.github.io/Pardes/sefaria.json"

    private val TAG = Regex("""sefaria-(\d+)""")

    /** A release of the pack: its number, its page and its files by name. */
    data class Available(
        val tag: String,
        val number: Int,
        val page: String?,
        val assets: Map<String, SemanticPackReleases.Asset>,
    )

    /** Of [releases], the published one of the highest number with a manifest; null when none is out. */
    fun select(releases: List<SemanticPackReleases.Release>): Available? =
        releases
            .asSequence()
            .filter { !it.draft && !it.prerelease }
            .mapNotNull { release ->
                TAG.matchEntire(release.tag)?.let { match ->
                    Available(release.tag, match.groupValues[1].toInt(), release.page, release.assets.associateBy { it.name })
                }
            }.filter { MANIFEST_NAME in it.assets }
            .maxByOrNull { it.number }

    /**
     * The repository's releases, the API's list (shared with the semantic packs, ReleaseLists), or the site's copy of the
     * pack's when the API can't be read ([SITE_URL]): some filters block api.github.com.
     */
    suspend fun releases(): List<SemanticPackReleases.Release> = SemanticPackReleases().list(SITE_URL)

    /** The pack the library's folder [dir] has, its number (0 when its file doesn't say); null when it has none. */
    fun installedIn(dir: File): Int? = SefariaDb.open(SefariaData.fileIn(dir))?.use { it.pack }
}

/** A pack's manifest: its number, its file (the data gzipped), its size and sha256, and the data file's own. */
@Serializable
data class SefariaManifest(
    val format: Int,
    val pack: Int,
    val file: String,
    val size: Long,
    val sha256: String,
    val dbSize: Long,
    val dbSha256: String,
    /** The day of Sefaria's data, as its export names it. */
    val dump: String = "",
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parseOrNull(text: String): SefariaManifest? =
            runCatching { json.decodeFromString(serializer(), text) }.getOrNull()?.takeIf { it.format == SefariaDb.FORMAT }
    }
}

/**
 * A start that offers Sefaria's data opens Settings › ניהול נתונים on its card (StartOffers), as the semantic search's
 * (SemanticPackPrompt): set as the settings open, taken once by the card to come into view.
 */
object SefariaPackPrompt {
    private val focus = AtomicBoolean(false)

    fun takeFocus(): Boolean = focus.getAndSet(false).also { StartOffers.take(SettingsPage.Data) }

    internal fun opened() = focus.set(true)
}

/**
 * Downloading the pack into the library's folder ([dir], read when asked): the newest release and its manifest, the
 * pack the folder has, its file downloaded, checked, unzipped, checked again and put in place, the data in use closed
 * and read again ([SefariaData]). One for the app ([shared]): a download goes on when the card that started it closes.
 */
class SefariaDownloads(
    private val dir: () -> File?,
    private val releases: suspend () -> List<SemanticPackReleases.Release> = { SefariaPack.releases() },
    private val fetchText: suspend (url: String) -> String = ::downloadText,
    private val fetchFile: suspend (url: String, dest: File, size: Long, sha256: String, onBytes: (Long) -> Unit) -> Unit = ::downloadFile,
    // The app's lifetime: a download goes on when the screen that started it closes
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    /** A download under way, its bytes. */
    data class Work(
        val done: Long,
        val total: Long,
    )

    data class State(
        val checking: Boolean = false,
        /** Whether the releases were read: [release] null after it means none is out. */
        val checked: Boolean = false,
        val release: SefariaPack.Available? = null,
        val manifest: SefariaManifest? = null,
        /** The pack the folder has; null when it has none. */
        val installed: Int? = null,
        val work: Work? = null,
        /** Why the last check, download or removal stopped. */
        val problem: String? = null,
    ) {
        /** Whether a newer pack than the folder's is out (or one is, and the folder has none). */
        val newer: Boolean get() = manifest != null && (installed == null || manifest.pack > installed)
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    /** Reads what the folder has, and the newest release and its manifest unless they were read and [force] is false. */
    fun refresh(force: Boolean = false) {
        val now = _state.value
        if (now.checking || now.work != null) return
        scope.launch { recount() }
        if (now.checked && now.problem == null && !force) return
        _state.update { it.copy(checking = true, problem = null) }
        scope.launch {
            val result =
                runCatching {
                    val release = SefariaPack.select(releases())
                    val manifest =
                        release?.let { r ->
                            val asset = r.assets.getValue(SefariaPack.MANIFEST_NAME)
                            SefariaManifest.parseOrNull(fetchText(asset.url)) ?: throw IOException("Unknown manifest format")
                        }
                    release to manifest
                }.onFailure { if (it is CancellationException) throw it }
            _state.update { s ->
                result.fold(
                    { (release, manifest) -> s.copy(checking = false, checked = true, release = release, manifest = manifest) },
                    { s.copy(checking = false, checked = true, problem = it.message ?: it.toString()) },
                )
            }
        }
    }

    /** Reads again the pack the folder has: one may have been put in place or taken out since. */
    suspend fun recount() {
        val installed = withContext(Dispatchers.IO) { dir()?.let(SefariaPack::installedIn) }
        _state.update { it.copy(installed = installed) }
    }

    /** Downloads the newest pack and puts it in place of the folder's; a failure is said, the folder's left as it was. */
    fun download() {
        val now = _state.value
        val release = now.release ?: return
        val manifest = now.manifest ?: return
        val folder = dir() ?: return
        if (now.work != null) return
        _state.update { it.copy(problem = null, work = Work(0, manifest.size)) }
        job =
            scope.launch {
                try {
                    val asset = release.assets[manifest.file] ?: throw IOException("${manifest.file} is not in ${release.tag}")
                    install(folder, manifest, asset) { read -> _state.update { it.copy(work = Work(read, manifest.size)) } }
                    _state.update { it.copy(work = null, installed = manifest.pack) }
                } catch (e: CancellationException) {
                    _state.update { it.copy(work = null) }
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(work = null, problem = e.message ?: e.toString()) }
                }
            }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Takes the folder's pack out: its features show nothing until one is downloaded again. */
    fun remove() {
        val folder = dir() ?: return
        if (_state.value.work != null) return
        scope.launch {
            val removed =
                withContext(Dispatchers.IO) {
                    SefariaData.close()
                    File(folder, SefariaPack.DIR_NAME).deleteRecursively()
                }
            SefariaData.changed()
            _state.update { it.copy(installed = null, problem = if (removed) null else "${SefariaPack.DIR_NAME} not removed") }
        }
    }

    /** The pack's file downloaded beside the folder, checked, unzipped, checked again and put in place of the folder's. */
    private suspend fun install(
        folder: File,
        manifest: SefariaManifest,
        asset: SemanticPackReleases.Asset,
        onBytes: (Long) -> Unit,
    ) {
        val work = File(folder, SefariaPack.DOWNLOAD_DIR).apply { mkdirs() }
        val gz = File(work, manifest.file)
        val db = File(work, SefariaPack.DB_NAME)
        try {
            fetchFile(asset.url, gz, manifest.size, manifest.sha256, onBytes)
            withContext(Dispatchers.IO) {
                GZIPInputStream(gz.inputStream()).use { input -> db.outputStream().use { input.copyTo(it) } }
                check(sha256(db).equals(manifest.dbSha256, ignoreCase = true)) { "${manifest.file}: the data is not the manifest's" }
                checkNotNull(SefariaDb.open(db)?.use { it.pack }) { "${manifest.file} is not Sefaria's data of format ${SefariaDb.FORMAT}" }
                SefariaData.close()
                val target = File(folder, SefariaPack.DIR_NAME).apply { mkdirs() }
                val placed = File(target, SefariaPack.DB_NAME)
                // Android: a rename within the folder, the old file gone first
                if (!db.renameTo(placed)) {
                    placed.delete()
                    if (!db.renameTo(placed)) throw IOException("${SefariaPack.DB_NAME} not put in place")
                }
            }
            SefariaData.changed()
        } finally {
            work.deleteRecursively()
        }
    }

    companion object {
        /** The downloads into the library's folder (SefariaData's, read when asked), one for the app. */
        val shared: SefariaDownloads by lazy { SefariaDownloads(dir = { SefariaData.libraryDir() }) }
    }
}

// Android: a text read with the app's user agent
private suspend fun downloadText(url: String): String =
    withContext(Dispatchers.IO) {
        val connection = open(url)
        try {
            connection.inputStream.use { String(it.readBytes(), Charsets.UTF_8) }
        } finally {
            connection.disconnect()
        }
    }

// Android: [url] written to [dest], its bytes told to [onBytes] as they come, its [size] and [sha256] checked at its end
private suspend fun downloadFile(
    url: String,
    dest: File,
    size: Long,
    sha256: String,
    onBytes: (Long) -> Unit,
) = withContext(Dispatchers.IO) {
    val connection = open(url)
    val digest = MessageDigest.getInstance("SHA-256")
    var read = 0L
    try {
        connection.inputStream.use { input ->
            dest.outputStream().use { output ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    read += n
                    onBytes(read)
                }
            }
        }
    } finally {
        connection.disconnect()
    }
    if (read != size) throw IOException("${dest.name}: $read bytes, the manifest says $size")
    if (!digest.digest().toHex().equals(sha256, ignoreCase = true)) throw IOException("${dest.name}: not the manifest's file")
}

private fun open(url: String): HttpURLConnection {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.setRequestProperty("User-Agent", USER_AGENT)
    connection.connectTimeout = 15_000
    connection.readTimeout = 60_000
    val code = connection.responseCode
    if (code != HttpURLConnection.HTTP_OK) {
        connection.disconnect()
        throw IOException("HTTP $code")
    }
    return connection
}

// A file's sha256, as desktop's DafDownloads.sha256 reads it
private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(BUFFER)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().toHex()
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private const val BUFFER = 64 * 1024
