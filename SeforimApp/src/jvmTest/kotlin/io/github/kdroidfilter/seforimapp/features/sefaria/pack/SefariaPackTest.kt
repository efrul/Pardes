package io.github.kdroidfilter.seforimapp.features.sefaria.pack

import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafDownloads
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.Dictionary
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.readDictionaries
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.SemanticPackReleases
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaPackBuilder
import io.github.kdroidfilter.seforimapp.testAppGraph
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sefaria's pack: the release chosen, its file downloaded, checked and put beside the library, read, and taken out. */
class SefariaPackTest {
    private val dir = Files.createTempDirectory("pardes-library").toFile()

    @BeforeTest
    fun inTheFolder() {
        SefariaData.close()
        SefariaData.locate = { SefariaData.fileIn(dir) }
    }

    @AfterTest
    fun cleanUp() {
        SefariaPackBuilder.hideData()
        dir.deleteRecursively()
    }

    private fun release(
        tag: String,
        prerelease: Boolean = false,
        manifest: Boolean = true,
    ) = SemanticPackReleases.Release(
        tag = tag,
        prerelease = prerelease,
        assets =
            listOfNotNull(
                SemanticPackReleases.Asset(SefariaPack.FILE_NAME, 10, "https://x/$tag/data"),
                if (manifest) SemanticPackReleases.Asset(SefariaPack.MANIFEST_NAME, 10, "https://x/$tag/manifest") else null,
            ),
    )

    @Test
    fun `the newest published pack with a manifest is chosen`() {
        val chosen =
            SefariaPack.select(
                listOf(
                    release("sefaria-3", prerelease = true),
                    release("sefaria-2"),
                    release("sefaria-4", manifest = false),
                    release("daf-9"),
                    release("sefaria-1"),
                ),
            )
        assertEquals(2, assertNotNull(chosen).number)
        assertNull(SefariaPack.select(listOf(release("semantic-2-v3"), release("daf-1"))))
        assertNull(SefariaManifest.parseOrNull("""{"format":2,"pack":1,"file":"a","size":1,"sha256":"a","dbSize":1,"dbSha256":"b"}"""))
    }

    @Test
    fun `the packs are read from the site's copy when the API can't be`() {
        val site =
            """{"generated_at":"2026-11-27T10:00:00Z","releases":[{"tag_name":"sefaria-1","prerelease":false,""" +
                """"html_url":"https://x/sefaria-1","assets":[{"name":"${SefariaPack.FILE_NAME}","size":10,""" +
                """"browser_download_url":"https://x/data"},{"name":"${SefariaPack.MANIFEST_NAME}","size":1,""" +
                """"browser_download_url":"https://x/manifest"}]}]}"""
        val releases =
            runBlocking {
                SemanticPackReleases { url -> if (url == SefariaPack.SITE_URL) site else throw IOException("HTTP 403") }
                    .list(SefariaPack.SITE_URL)
            }
        assertEquals(1, assertNotNull(SefariaPack.select(releases)).number)
    }

    // A pack of [number] with a topic, served from memory: its manifest and its file gzipped
    private fun downloads(
        number: Int,
        scope: TestScope,
    ): SefariaDownloads {
        val db = File(dir.parentFile, "${dir.name}-pack-$number.db").apply { deleteOnExit() }
        SefariaPackBuilder.build(db, pack = number, topics = sequenceOf("T\t1\tתפילה\t\t", "A\t1\tברכות ב., א\t1\t1"))
        val gz = File(dir.parentFile, "${dir.name}-pack-$number.db.gz").apply { deleteOnExit() }
        GZIPOutputStream(gz.outputStream()).use { zip -> db.inputStream().use { it.copyTo(zip) } }
        val manifest =
            """{"format":1,"pack":$number,"file":"${SefariaPack.FILE_NAME}","size":${gz.length()},"sha256":"${DafDownloads.sha256(
                gz,
            )}",""" +
                """"dbSize":${db.length()},"dbSha256":"${DafDownloads.sha256(db)}","dump":"2026-11-25"}"""
        return SefariaDownloads(
            dir = { dir },
            releases = { listOf(release("sefaria-$number")) },
            fetchText = { url ->
                assertEquals("https://x/sefaria-$number/manifest", url)
                manifest
            },
            fetchFile = { url, dest, size, sha256, onBytes ->
                assertEquals("https://x/sefaria-$number/data", url)
                assertEquals(gz.length(), size)
                assertEquals(DafDownloads.sha256(gz), sha256)
                gz.copyTo(dest, overwrite = true)
                onBytes(size)
            },
            scope = scope,
            io = StandardTestDispatcher(scope.testScheduler),
        )
    }

    @Test
    fun `a pack is downloaded, put beside the library, read, replaced by a newer one and taken out`() {
        val scope = TestScope()
        val first = downloads(1, scope)
        first.refresh()
        scope.advanceUntilIdle()
        assertNull(first.state.value.installed)
        assertTrue(first.state.value.newer)
        val revision = SefariaData.revision.value
        first.download()
        scope.advanceUntilIdle()
        assertNull(first.state.value.problem)
        assertEquals(1, first.state.value.installed)
        assertEquals(1, SefariaPack.installedIn(dir))
        assertTrue(SefariaData.revision.value > revision, "the screens are told to read the data again")
        assertEquals(listOf("תפילה"), assertNotNull(SefariaData.current()).topics.of("ברכות ב., א").map { it.name })
        assertFalse(File(dir, SefariaPack.DOWNLOAD_DIR).exists(), "the download's folder goes once the pack is in place")

        // A newer pack is offered and takes the old one's place, though the old one is open
        val second = downloads(2, scope)
        second.refresh()
        scope.advanceUntilIdle()
        assertTrue(second.state.value.newer)
        second.download()
        scope.advanceUntilIdle()
        assertEquals(2, SefariaPack.installedIn(dir))
        assertEquals(2, assertNotNull(SefariaData.current()).pack)
        assertFalse(second.state.value.newer)

        second.remove()
        scope.advanceUntilIdle()
        assertNull(SefariaPack.installedIn(dir))
        assertNull(SefariaData.current())
        assertFalse(File(dir, SefariaPack.DIR_NAME).exists())
    }

    @Test
    fun `Krupnik's dictionary is read again once the pack is put in place or taken out`() =
        runBlocking {
            val graph = testAppGraph()
            val krupnik = listOf(Dictionary.KRUPNIK)
            SefariaData.changed()
            assertEquals(0, readDictionaries(graph, krupnik).getValue(Dictionary.KRUPNIK).size, "no pack, no entries")
            // The dictionary card read it before the pack came: it has its entries once the pack is in place
            SefariaPackBuilder.showRepositoryData()
            SefariaData.changed()
            assertTrue(readDictionaries(graph, krupnik).getValue(Dictionary.KRUPNIK).size > 18_000)
            SefariaPackBuilder.hideData()
            SefariaData.changed()
            assertEquals(0, readDictionaries(graph, krupnik).getValue(Dictionary.KRUPNIK).size, "the pack taken out")
        }

    // What is asked of the network when it can't be reached
    private fun offline(): Nothing = throw IOException("offline")

    @Test
    fun `a pack's file brought from another computer is imported offline, gzipped or not, and what is none is said`() {
        val scope = TestScope()
        val offline =
            SefariaDownloads(
                dir = { dir },
                releases = { offline() },
                fetchText = { offline() },
                fetchFile = { _, _, _, _, _ -> offline() },
                scope = scope,
                io = StandardTestDispatcher(scope.testScheduler),
            )
        offline.refresh()
        scope.advanceUntilIdle()
        assertNotNull(offline.state.value.problem, "nothing is read offline")
        // The release's file, gzipped
        val db = File(dir.parentFile, "${dir.name}-import-3.db").apply { deleteOnExit() }
        SefariaPackBuilder.build(db, pack = 3, topics = sequenceOf("T\t1\tתפילה\t\t", "A\t1\tברכות ב., א\t1\t1"))
        val gz = File(dir.parentFile, "${dir.name}-import-3.db.gz").apply { deleteOnExit() }
        GZIPOutputStream(gz.outputStream()).use { zip -> db.inputStream().use { it.copyTo(zip) } }
        offline.importFile(gz)
        scope.advanceUntilIdle()
        assertNull(offline.state.value.problem)
        assertFalse(offline.state.value.importing)
        assertEquals(3, offline.state.value.installed)
        assertEquals(3, SefariaPack.installedIn(dir))
        assertEquals(listOf("תפילה"), assertNotNull(SefariaData.current()).topics.of("ברכות ב., א").map { it.name })
        assertFalse(File(dir, SefariaPack.DOWNLOAD_DIR).exists())
        assertTrue(gz.isFile, "the file picked is left as it was")

        // The data's own file, unzipped
        val plain = File(dir.parentFile, "${dir.name}-import-4.db").apply { deleteOnExit() }
        SefariaPackBuilder.build(plain, pack = 4, topics = sequenceOf("T\t1\tשבת\t\t"))
        offline.importFile(plain)
        scope.advanceUntilIdle()
        assertEquals(4, offline.state.value.installed)
        assertEquals(4, assertNotNull(SefariaData.current()).pack)

        // What is not Sefaria's data is said, and the folder's pack stays
        val other = File(dir.parentFile, "${dir.name}-import-other.db.gz").apply { deleteOnExit() }
        GZIPOutputStream(other.outputStream()).use { it.write("nope".toByteArray()) }
        offline.importFile(other)
        scope.advanceUntilIdle()
        assertTrue(assertNotNull(offline.state.value.problem).contains(other.name))
        assertEquals(4, SefariaPack.installedIn(dir))
        assertFalse(File(dir, SefariaPack.DOWNLOAD_DIR).exists())
    }

    @Test
    fun `a file that is not the manifest's is not put in place`() {
        val scope = TestScope()
        val downloads = downloads(1, scope)
        val broken =
            SefariaDownloads(
                dir = { dir },
                releases = { listOf(release("sefaria-1")) },
                fetchText = {
                    """{"format":1,"pack":1,"file":"${SefariaPack.FILE_NAME}","size":4,"sha256":"x","dbSize":4,"dbSha256":"x"}"""
                },
                fetchFile = { _, dest, _, _, _ -> GZIPOutputStream(dest.outputStream()).use { it.write("nope".toByteArray()) } },
                scope = scope,
                io = StandardTestDispatcher(scope.testScheduler),
            )
        broken.refresh()
        scope.advanceUntilIdle()
        broken.download()
        scope.advanceUntilIdle()
        assertNotNull(broken.state.value.problem)
        assertNull(SefariaPack.installedIn(dir))
        assertFalse(File(dir, SefariaPack.DOWNLOAD_DIR).exists())
        assertNull(downloads.state.value.installed)
    }
}
