package io.github.kdroidfilter.seforimapp.features.biographies

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** abaye's biographies brought from another computer: imported offline, gzipped or not, and a file that is not his bundle said. */
class BiographiesPackTest {
    private val dir = Files.createTempDirectory("pardes-library").toFile()

    @BeforeTest
    fun inTheFolder() {
        BiographiesData.close()
        BiographiesData.locate = { BiographiesData.fileIn(dir) }
    }

    @AfterTest
    fun cleanUp() {
        SyntheticBiographies.hide()
        dir.deleteRecursively()
    }

    // No release can be read
    private fun offline(scope: TestScope) =
        BiographiesDownloads(
            dir = { dir },
            fetch = { throw IOException("offline") },
            scope = scope,
            io = StandardTestDispatcher(scope.testScheduler),
        )

    // [bytes] as a file picked beside the library's folder
    private fun picked(
        name: String,
        bytes: ByteArray,
    ) = File(dir.parentFile, "${dir.name}-$name").apply {
        deleteOnExit()
        writeBytes(bytes)
    }

    @Test
    fun `the release's file is imported offline, gzipped as it is or unzipped`() {
        val scope = TestScope()
        val downloads = offline(scope)
        downloads.refresh()
        scope.advanceUntilIdle()
        assertNotNull(downloads.state.value.problem, "nothing is read offline")
        val gz = picked(BiographiesPack.FILE_NAME, BiographiesPack.gzip(SyntheticBiographies.file.readBytes()))
        val revision = BiographiesData.revision.value
        downloads.importFile(gz)
        scope.advanceUntilIdle()
        val state = downloads.state.value
        assertNull(state.problem)
        assertFalse(state.importing)
        assertEquals(40, state.cards)
        assertEquals(BiographiesPack.sha256(gz.readBytes()), state.installed, "the release's file is kept as it is")
        assertTrue(BiographiesData.revision.value > revision, "the screens are told to read the cards again")
        assertFalse(File(dir, BiographiesPack.DOWNLOAD_DIR).exists())

        // Unzipped, as a browser may have done it: kept gzipped, as its name says
        downloads.remove()
        scope.advanceUntilIdle()
        assertNull(BiographiesData.current())
        downloads.importFile(SyntheticBiographies.file)
        scope.advanceUntilIdle()
        assertNull(downloads.state.value.problem)
        assertEquals(40, downloads.state.value.cards)
        assertTrue(BiographiesPack.gzipped(BiographiesData.fileIn(dir).readBytes()))
        val cards = assertNotNull(BiographiesData.current())
        assertEquals("רבי ראובן בן יוסף", cards.byId["p0"]?.name)
    }

    @Test
    fun `a file that is not abaye's bundle is said, and the folder's cards stay`() {
        val scope = TestScope()
        val downloads = offline(scope)
        downloads.importFile(SyntheticBiographies.file)
        scope.advanceUntilIdle()
        val other = picked("other.json.gz", BiographiesPack.gzip("""{"format":"another","version":1}""".toByteArray()))
        downloads.importFile(other)
        scope.advanceUntilIdle()
        assertTrue(assertNotNull(downloads.state.value.problem).contains(other.name))
        assertFalse(downloads.state.value.importing)
        assertEquals(40, downloads.state.value.cards)
        assertEquals(40, assertNotNull(BiographiesData.current()).bundle.entries.size)
        assertFalse(File(dir, BiographiesPack.DOWNLOAD_DIR).exists())
    }
}
