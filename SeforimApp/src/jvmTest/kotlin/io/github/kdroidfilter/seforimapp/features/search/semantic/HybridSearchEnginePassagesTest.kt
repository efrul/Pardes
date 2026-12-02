package io.github.kdroidfilter.seforimapp.features.search.semantic

import io.github.kdroidfilter.seforimlibrary.search.LineHit
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import io.github.kdroidfilter.seforimlibrary.search.SearchFacets
import io.github.kdroidfilter.seforimlibrary.search.SearchSession
import kotlinx.coroutines.runBlocking
import org.apache.lucene.document.Document
import org.apache.lucene.document.IntPoint
import org.apache.lucene.document.KnnByteVectorField
import org.apache.lucene.document.StoredField
import org.apache.lucene.index.IndexWriter
import org.apache.lucene.index.IndexWriterConfig
import org.apache.lucene.index.VectorSimilarityFunction
import org.apache.lucene.store.FSDirectory
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The passage a page of [HybridSearchEngine] shows in bold: with a passage table, as the page is made where the table
 * decides alone, and the model's pick once it has read the lines it has to; without one, the model's once it has read
 * the page. A passage shown in bold is never taken back.
 */
class HybridSearchEnginePassagesTest {
    private val root = createTempDirectory().toFile()

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    /**
     * Two dimensions: whether a text holds "שבת". With [table], a passage table that holds a line's last passage
     * closest, and its first one close to it in a line of three.
     */
    private class Provider(
        private val table: Boolean,
    ) : EmbeddingProvider {
        /** Passages that went through the model. */
        var read = 0
        override val dimension = 2

        override fun embed(text: String): ByteArray = byteArrayOf(127, 0)

        override fun embedQuery(text: String): FloatArray = vector(text)

        override fun embedPassages(
            texts: List<String>,
            keepGoing: () -> Boolean,
        ): List<FloatArray> {
            read += texts.size
            return texts.map(::vector)
        }

        override val narrowsPassages: Boolean get() = table

        override fun narrowPassages(
            query: FloatArray,
            lines: List<List<String>>,
        ): List<List<Int>>? =
            if (table) {
                lines.map { passages -> if (passages.size > 2) listOf(passages.lastIndex, 0) else listOf(passages.lastIndex) }
            } else {
                null
            }

        private fun vector(text: String) = if ("שבת" in text) floatArrayOf(1f, 0f) else floatArrayOf(0f, 1f)

        override fun close() = Unit
    }

    /** Finds no line by its words; a snippet is its text with each range in brackets. */
    private object Words : SearchEngine {
        override fun openSession(
            query: String,
            near: Int,
            bookFilter: Long?,
            categoryFilter: Long?,
            bookIds: Collection<Long>?,
            lineIds: Collection<Long>?,
            baseBookOnly: Boolean,
        ): SearchSession? = null

        override fun rangeSnippet(
            text: String,
            ranges: List<IntRange>,
            lineStart: Int,
            lineEnd: Int,
        ): String = ranges.foldRight(text) { range, marked -> marked.replaceRange(range, "[" + marked.substring(range) + "]") }

        override fun computeFacets(
            query: String,
            near: Int,
            bookFilter: Long?,
            categoryFilter: Long?,
            bookIds: Collection<Long>?,
            lineIds: Collection<Long>?,
            baseBookOnly: Boolean,
        ): SearchFacets? = null

        override fun searchBooksByTitlePrefix(
            query: String,
            limit: Int,
        ): List<Long> = emptyList()

        override fun buildSnippet(
            rawText: String,
            query: String,
            near: Int,
        ): String = rawText

        override fun close() = Unit
    }

    /** A vector index of [LINES], the first the closest to every query. */
    private fun index(): Path =
        root.toPath().resolve("vectors").also { dir ->
            FSDirectory.open(dir).use { directory ->
                IndexWriter(directory, IndexWriterConfig()).use { writer ->
                    for (id in LINES.keys) {
                        writer.addDocument(
                            Document().apply {
                                add(StoredField("line_id", id))
                                add(IntPoint("line_id", id.toInt()))
                                add(StoredField("book_id", 1L))
                                add(IntPoint("book_id", 1))
                                add(KnnByteVectorField("vec", byteArrayOf(127, id.toByte()), VectorSimilarityFunction.COSINE))
                            },
                        )
                    }
                }
            }
        }

    private fun engine(provider: Provider): HybridSearchEngine {
        val dir = index()
        return HybridSearchEngine(
            Words,
            dir,
            { id, _ -> LineHit(1, "", id, 0, "", 0f, LINES.getValue(id)) },
            semanticConfigured = true,
            library = null,
            openSemantic = { IndependentSemanticSearch(dir, provider) },
        )
    }

    @Test
    fun `with a passage table a page comes with the passages the table is sure of in bold, and the model's follow where it picks`(): Unit =
        runBlocking {
            val provider = Provider(table = true)
            engine(provider).use { engine ->
                val session = engine.openSession("שבת", 5)!!
                val page = session.nextPage(25)!!.hits
                // Nothing in bold yet in the first line, where the table holds two passages close
                assertEquals(
                    listOf(
                        LINES.getValue(1L),
                        "ובשבת אומרים מזמור שיר ליום השבת. [ובחול אומרים מזמור אחר לגמרי.]",
                        "[אין כאן אלא משפט אחד ויחיד בלבד]",
                    ),
                    page.map { it.snippet },
                )
                assertEquals(0, provider.read)
                // The model read those two passages, and picked between them; the other lines stay as they came
                val refined = session.refinedSnippets(page)
                assertEquals(
                    mapOf(1L to "[ובשבת ויום טוב אומרים מזמורים אחרים.] דיני תפילה ותחנונים בכל יום. וכן נוהגים בכל המקומות."),
                    refined,
                )
                assertEquals(2, provider.read)
                // Asked again of the page as it now stands, nothing is left to change
                val shown = page.map { hit -> refined[hit.lineId]?.let { hit.copy(snippet = it) } ?: hit }
                assertEquals(emptyMap(), session.refinedSnippets(shown))
                session.close()
            }
        }

    @Test
    fun `without a passage table a page comes with nothing in bold, and the model's passages follow`(): Unit =
        runBlocking {
            val provider = Provider(table = false)
            engine(provider).use { engine ->
                val session = engine.openSession("שבת", 5)!!
                val page = session.nextPage(25)!!.hits
                assertEquals(LINES.values.toList(), page.map { it.snippet })
                assertEquals(
                    mapOf(
                        1L to "[ובשבת ויום טוב אומרים מזמורים אחרים.] דיני תפילה ותחנונים בכל יום. וכן נוהגים בכל המקומות.",
                        2L to "[ובשבת אומרים מזמור שיר ליום השבת.] ובחול אומרים מזמור אחר לגמרי.",
                        3L to "[אין כאן אלא משפט אחד ויחיד בלבד]",
                    ),
                    session.refinedSnippets(page),
                )
                assertEquals(5, provider.read)
                session.close()
            }
        }

    private companion object {
        val LINES =
            mapOf(
                1L to "ובשבת ויום טוב אומרים מזמורים אחרים. דיני תפילה ותחנונים בכל יום. וכן נוהגים בכל המקומות.",
                2L to "ובשבת אומרים מזמור שיר ליום השבת. ובחול אומרים מזמור אחר לגמרי.",
                3L to "אין כאן אלא משפט אחד ויחיד בלבד",
            )
    }
}
