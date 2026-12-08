// Android variant of Pardes desktop's SeforimApp/src/jvmTest/.../features/search/semantic/HfTokenizerParityTest.kt: the
// same cases and checks, on a device, so on Android's own regex (ICU) and normalizer, where the queries are tokenized.
// The fixtures are desktop's (app/build.gradle.kts copies them into the test's assets): read as assets, as the test APK
// has no file path for its resources (desktop finds them with Path.of, API 34 here). AGP unzips a .gz asset as it
// packages it and drops the extension, so each is opened under its own name, else gzipped.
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The open model's cleaner and tokenizer in Kotlin against the Python ones (the corpus is embedded in Python, the
 * queries in Kotlin): the cases are written by pardes-semantic/make_parity_fixtures.py with the tokenizers library, in
 * the assets' folder [fixtures].
 */
abstract class TokenizerParityTest(
    private val fixtures: String,
) {
    private val assets = InstrumentationRegistry.getInstrumentation().context.assets

    // A fixture as the APK holds it: unzipped by AGP, or still gzipped
    private fun fixture(name: String): InputStream =
        runCatching { assets.open("$fixtures/$name") }.getOrNull() ?: GZIPInputStream(assets.open("$fixtures/$name.gz"))

    // HfTokenizer reads a file, as the app reads the pack's: the asset copied out
    private val tokenizer: HfTokenizer =
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "parity-tokenizer.json").let { file ->
            fixture("tokenizer.json").use { input -> file.outputStream().use { input.copyTo(it) } }
            HfTokenizer.fromFile(file.toPath()).also { file.delete() }
        }

    private val cases: List<JSONObject> =
        fixture("parity.jsonl").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.map(::JSONObject).toList()
        }

    @Test
    fun cleanerMatchesCleanPy() {
        val wrong = cases.filter { OpenModelCleaner.clean(it.getString("text")) != it.getString("clean") }
        assertTrue(wrong.isEmpty(), "${wrong.size}/${cases.size} differ, first: ${wrong.firstOrNull()?.getString("text")}")
    }

    @Test
    fun queryIdsMatchTheTokenizersLibrary() = assertIds("query", QUERY_PREFIX, QUERY_MAX_TOKENS)

    @Test
    fun documentIdsMatchTheTokenizersLibrary() = assertIds("doc", "", DOCUMENT_MAX_TOKENS)

    private fun assertIds(
        key: String,
        prefix: String,
        maxTokens: Int,
    ) {
        assertTrue(cases.size > 50, "too few cases: ${cases.size}")
        var first: String? = null
        var wrong = 0
        for (case in cases) {
            val expected = case.getJSONArray(key).toLongs()
            val actual = tokenizer.encode(prefix + case.getString("clean"), maxTokens).toList()
            if (expected != actual) {
                wrong++
                if (first == null) first = "${case.getString("clean").take(80)}\n expected $expected\n actual   $actual"
            }
        }
        assertEquals(0, wrong, "$wrong/${cases.size} differ, first: $first")
    }

    private fun JSONArray.toLongs(): List<Long> = (0 until length()).map { getLong(it) }

    private companion object {
        // The values of pardes-semantic/pardes_semantic/model.py, as in the model's pardes-model.json
        const val QUERY_PREFIX = "query: "
        const val QUERY_MAX_TOKENS = 128
        const val DOCUMENT_MAX_TOKENS = 512
    }
}

/** Dicta's tokenizer, the open model's. */
@RunWith(AndroidJUnit4::class)
class HfTokenizerParityTest : TokenizerParityTest("semantic")

/**
 * BEREL's tokenizer (Dicta's BEREL_3.0, Apache 2.0) on the same texts: its normalizer (NFD, two replacements) and
 * pre-tokenizer are not Dicta's.
 */
@RunWith(AndroidJUnit4::class)
class BerelTokenizerParityTest : TokenizerParityTest("semantic/berel")
