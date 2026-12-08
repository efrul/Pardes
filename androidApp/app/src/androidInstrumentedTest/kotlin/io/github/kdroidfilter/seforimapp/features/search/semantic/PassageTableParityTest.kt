// Android variant of Pardes desktop's SeforimApp/src/jvmTest/.../features/search/semantic/PassageTableParityTest.kt: the
// same cases and checks, on a device, so on Android's own regex (ICU), normalizer and file mapping, where the passages
// are weighed. The fixtures are desktop's (app/build.gradle.kts copies them into the test's assets): read as assets, as
// HfTokenizerParityTest reads its own, and the table copied out to a file, as PassageTable maps one.
package io.github.kdroidfilter.seforimapp.features.search.semantic

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The passage table in Kotlin against the Python one (pardes-semantic/pardes_semantic/passage_table.py, which the
 * table was measured with): a cut of the real table, and what it gives for lines of the base books, each against the
 * model's vector of a query of its own words (highlight_table.py fixtures). The fixtures of one model, with its
 * tokenizer, are in the assets' folder [fixtures].
 */
abstract class TableParityTest(
    private val fixtures: String,
) {
    private val assets = InstrumentationRegistry.getInstrumentation().context.assets
    private val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    // A fixture as the APK holds it: unzipped by AGP, or still gzipped
    private fun fixture(name: String): InputStream =
        runCatching { assets.open("$fixtures/$name") }.getOrNull() ?: GZIPInputStream(assets.open("$fixtures/$name.gz"))

    // A fixture copied out to a file: the tokenizer and the table are read from files, as the app reads the pack's
    private fun file(name: String): File =
        File(cacheDir, "parity-${fixtures.replace('/', '-')}-$name").also { file ->
            fixture(name).use { input -> file.outputStream().use { input.copyTo(it) } }
        }

    private val parity = JSONObject(fixture("passage-table-parity.json").bufferedReader().use { it.readText() })
    private val cases: List<JSONObject> = parity.getJSONArray("cases").let { array -> (0 until array.length()).map(array::getJSONObject) }
    private val tokenizer: HfTokenizer = file("tokenizer.json").let { file -> HfTokenizer.fromFile(file.toPath()).also { file.delete() } }
    private val table: PassageTable = PassageTable.open(file("passage-table.bin").toPath(), parity.getString("model"), DIMENSION)

    private fun pieces(passage: String): IntArray = tokenizer.pieces(OpenModelCleaner.clean(passage))

    @Test
    fun aPassagesPiecesMatchTheTokenizersLibrary() {
        assertTrue(cases.size >= 10, "too few cases: ${cases.size}")
        for (case in cases) {
            val passages = case.getJSONArray("passages").strings()
            val expected = case.getJSONArray("pieces").let { lists -> (0 until lists.length()).map { lists.getJSONArray(it).ints() } }
            assertEquals(expected, passages.map { pieces(it).toList() }, case.getString("text").take(60))
        }
    }

    @Test
    fun theLinesAreCutIntoThePassagesTheTableWasMeasuredOn() {
        for (case in cases) {
            val text = case.getString("text")
            assertEquals(case.getJSONArray("passages").strings(), Passages.split(text).map(text::substring), text.take(60))
        }
    }

    @Test
    fun eachPassageIsAsCloseToTheQueryAsThePythonTableHoldsIt() {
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
    fun thePassagesLeftToTheModelAreThePythonRules() {
        val picks = PassagePicks(table, ::pieces, parity.getDouble("gap"), parity.getInt("top"))
        val narrowed =
            cases.map { case ->
                picks.narrow(case.getJSONArray("query").floats(), listOf(case.getJSONArray("passages").strings())).single()
            }
        assertEquals(cases.map { it.getJSONArray("closest").ints() }, narrowed)
        // The fixtures hold both kinds: a line the table picks alone, and one it leaves to the model
        assertTrue(narrowed.any { it.size == 1 } && narrowed.any { it.size > 1 })
    }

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
@RunWith(AndroidJUnit4::class)
class PassageTableParityTest : TableParityTest("semantic")

/**
 * The table of a model on BEREL alone, with BEREL's tokenizer: its pieces have ids past their count (two ids name no
 * piece), so a table sized by the count would have no row for the last ones.
 */
@RunWith(AndroidJUnit4::class)
class BerelPassageTableParityTest : TableParityTest("semantic/berel")
