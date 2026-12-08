package io.github.kdroidfilter.seforimapp.features.search.semantic

import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream
import kotlin.io.path.createTempDirectory
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The passage table in Kotlin against the Python one (pardes-semantic/pardes_semantic/passage_table.py, which the
 * table was measured with): a cut of the real table, and what it gives for lines of the base books, each against the
 * model's vector of a query of its own words (highlight_table.py fixtures). A passage's pieces, how close the table
 * holds it and the passages left to the model must be the same here, or the app highlights other passages than those
 * measured, without any error. The fixtures of one model, with its tokenizer, are in [fixtures].
 */
abstract class TableParityTest(
    fixtures: String,
) {
    private val dir: Path = Path.of(javaClass.getResource("$fixtures/passage-table-parity.json.gz")!!.toURI()).parent
    private val parity = JSONObject(gunzip(dir.resolve("passage-table-parity.json.gz")).toString(StandardCharsets.UTF_8))
    private val cases: List<JSONObject> = parity.getJSONArray("cases").let { array -> (0 until array.length()).map(array::getJSONObject) }
    private val tokenizer = HfTokenizer.fromFile(dir.resolve("tokenizer.json.gz"))
    private val root = createTempDirectory()

    // The table is mapped from a file: the fixture unpacked
    private val table: PassageTable =
        root.resolve("passage-table.bin").let { file ->
            Files.write(file, gunzip(dir.resolve("passage-table.bin.gz")))
            PassageTable.open(file, parity.getString("model"), DIMENSION)
        }

    @AfterTest
    fun tearDown() {
        root.toFile().deleteRecursively()
    }

    private fun pieces(passage: String): IntArray = tokenizer.pieces(OpenModelCleaner.clean(passage))

    @Test
    fun `a passage's pieces match the tokenizers library`() {
        assertTrue(cases.size >= 10, "too few cases: ${cases.size}")
        for (case in cases) {
            val passages = case.getJSONArray("passages").strings()
            val expected = case.getJSONArray("pieces").let { lists -> (0 until lists.length()).map { lists.getJSONArray(it).ints() } }
            assertEquals(expected, passages.map { pieces(it).toList() }, case.getString("text").take(60))
        }
    }

    @Test
    fun `the lines are cut into the passages the table was measured on`() {
        for (case in cases) {
            val text = case.getString("text")
            assertEquals(case.getJSONArray("passages").strings(), Passages.split(text).map(text::substring), text.take(60))
        }
    }

    @Test
    fun `each passage is as close to the query as the Python table holds it`() {
        for (case in cases) {
            val expected = case.getJSONArray("scores").floats()
            val scores = table.scores(case.getJSONArray("query").floats(), case.getJSONArray("passages").strings().map(::pieces))
            assertEquals(expected.size, scores.size)
            for (i in expected.indices) {
                val line = case.getString("text").take(60)
                assertTrue(abs(expected[i] - scores[i]) < TOLERANCE, "passage $i of $line: ${scores[i]}, not ${expected[i]}")
            }
        }
    }

    @Test
    fun `the passages left to the model are the Python rule's`() {
        val picks = PassagePicks(table, ::pieces, parity.getDouble("gap"), parity.getInt("top"))
        val lines = cases.map { it.getJSONArray("passages").strings() }
        val queries = cases.map { it.getJSONArray("query").floats() }
        val narrowed = cases.indices.map { i -> picks.narrow(queries[i], listOf(lines[i])).single() }
        assertEquals(cases.map { it.getJSONArray("closest").ints() }, narrowed)
        // The fixtures hold both kinds: a line the table picks alone, and one it leaves to the model
        assertTrue(narrowed.any { it.size == 1 } && narrowed.any { it.size > 1 })
    }

    private fun gunzip(file: Path): ByteArray = GZIPInputStream(Files.newInputStream(file)).use { it.readBytes() }

    private fun JSONArray.strings(): List<String> = (0 until length()).map(::getString)

    private fun JSONArray.ints(): List<Int> = (0 until length()).map(::getInt)

    private fun JSONArray.floats(): FloatArray = FloatArray(length()) { getDouble(it).toFloat() }

    private companion object {
        // Of both models the fixtures' tables were learnt from
        const val DIMENSION = 384
        const val TOLERANCE = 1e-6f
    }
}

/** The table of tune14, the open model on Dicta's tokenizer (pack 7). */
class PassageTableParityTest : TableParityTest("/semantic")

/**
 * The table of a model on BEREL alone, with BEREL's tokenizer: its pieces have ids past their count (two ids name no
 * piece), so a table sized by the count would have no row for the last ones.
 */
class BerelPassageTableParityTest : TableParityTest("/semantic/berel")
