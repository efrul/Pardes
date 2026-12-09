package io.github.kdroidfilter.seforimapp.features.sefaria

import io.github.kdroidfilter.seforimapp.features.biographies.Biographies
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafDownloads
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaManifest
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPack
import kotlinx.serialization.json.Json
import java.io.File
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The pack's release files (.github/workflows/sefaria-release.yml), built from sefaria-data/ when SEFARIA_PACK_OUT names
 * where they go: the data's file gzipped ([SefariaPack.FILE_NAME]) and its manifest ([SefariaPack.MANIFEST_NAME]), of
 * the pack SEFARIA_PACK_NUMBER, on Sefaria's export of SEFARIA_PACK_DUMP, with abaye's biographies, the file of his
 * release that SEFARIA_PACK_BIOGRAPHIES names, every card the matching names in it. Nothing otherwise.
 */
class SefariaPackGen {
    @Test
    fun `the pack's release files`() {
        val out = System.getenv("SEFARIA_PACK_OUT") ?: return
        val number = System.getenv("SEFARIA_PACK_NUMBER")?.toIntOrNull() ?: error("SEFARIA_PACK_NUMBER")
        val dump = System.getenv("SEFARIA_PACK_DUMP").orEmpty()
        val biographies = File(System.getenv("SEFARIA_PACK_BIOGRAPHIES") ?: error("SEFARIA_PACK_BIOGRAPHIES")).readBytes()
        // His release's file, and the one the matching was made with: a card it names and the file has not would leave a
        // person without the card the review gave it
        val cards = assertNotNull(Biographies.parse(biographies), "SEFARIA_PACK_BIOGRAPHIES is not abaye's bundle").byId
        val matched = SageCards.read(File(SefariaPackBuilder.repositoryData, SageCards.FILE)).values.toSet()
        assertEquals(emptyList(), matched.filterNot { it in cards }, "Cards of the matching that the biographies have not")
        val dir = File(out).apply { mkdirs() }
        val db = File(dir, "${SefariaPack.DB_NAME}.build")
        SefariaPackBuilder.buildFrom(SefariaPackBuilder.repositoryData, db, number, dump, biographies)
        // The topics of a new export that no reviewer has put in either list yet, which the pack leaves out
        val topics = SefariaPackBuilder.read(File(SefariaPackBuilder.repositoryData, "topics.tsv.gz"))
        SefariaTopicReview.read(SefariaPackBuilder.repositoryData)?.unreviewed(topics)?.takeIf { it.isNotEmpty() }?.let {
            println("Sefaria's topics left out until reviewed: ${it.joinToString()}")
        }
        assertNotNull(SefariaDb.open(db)).use { written ->
            assertEquals(number, written.pack)
            assertEquals(cards.size, Biographies.read(written)?.byId?.size)
        }
        val gz = File(dir, SefariaPack.FILE_NAME)
        gz.outputStream().use { file -> best(file).use { zip -> db.inputStream().use { it.copyTo(zip) } } }
        val manifest =
            SefariaManifest(
                format = SefariaDb.FORMAT,
                pack = number,
                file = gz.name,
                size = gz.length(),
                sha256 = DafDownloads.sha256(gz),
                dbSize = db.length(),
                dbSha256 = DafDownloads.sha256(db),
                dump = dump,
            )
        File(dir, SefariaPack.MANIFEST_NAME).writeText(Json.encodeToString(SefariaManifest.serializer(), manifest))
        db.delete()
        println("Sefaria pack $number: ${gz.length()} bytes gzipped, ${manifest.dbSize} bytes of data, ${cards.size} biographies")
    }

    // The data gzipped at its tightest: it is downloaded by every user
    private fun best(out: OutputStream): GZIPOutputStream =
        object : GZIPOutputStream(out) {
            init {
                def.setLevel(Deflater.BEST_COMPRESSION)
            }
        }
}
