package io.github.kdroidfilter.seforimapp.features.search.semantic

import org.json.JSONObject
import java.io.File
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** [PassagePicks]: which passages of a line the model reads, as its passage table weighs them. */
class PassagePicksTest {
    private val root = createTempDirectory().toFile()

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun `a passage that stands alone is the pick, and the model reads none`() {
        assertEquals(listOf(1), PassagePicks.closest(floatArrayOf(0.30f, 0.55f, 0.20f), gap = 0.12, top = 5))
        // At the gap exactly, the second is no longer close
        assertEquals(listOf(0), PassagePicks.closest(floatArrayOf(0.5f, 0.25f), gap = 0.25, top = 5))
    }

    @Test
    fun `the model reads the passages within the gap of the closest, the closest first`() {
        val scores = floatArrayOf(0.50f, 0.20f, 0.58f, 0.47f, 0.45f)
        assertEquals(listOf(2, 0, 3), PassagePicks.closest(scores, gap = 0.12, top = 5))
        assertEquals(listOf(2, 0, 3, 4), PassagePicks.closest(scores, gap = 0.14, top = 5))
        assertEquals(listOf(2, 0, 3, 4, 1), PassagePicks.closest(scores, gap = 1.0, top = 5))
    }

    @Test
    fun `no more passages than the top, and never fewer than one`() {
        val scores = floatArrayOf(0.50f, 0.51f, 0.52f, 0.53f)
        assertEquals(listOf(3, 2), PassagePicks.closest(scores, gap = 0.12, top = 2))
        assertEquals(listOf(3), PassagePicks.closest(scores, gap = 0.0, top = 5))
        assertEquals(listOf(3), PassagePicks.closest(scores, gap = 0.12, top = 0))
        assertEquals(emptyList(), PassagePicks.closest(floatArrayOf(), gap = 0.12, top = 5))
    }

    @Test
    fun `passages as close as each other stay in the line's order`() {
        assertEquals(listOf(0, 1, 2), PassagePicks.closest(floatArrayOf(0f, 0f, 0f), gap = 0.12, top = 5))
        assertEquals(listOf(1, 3, 0), PassagePicks.closest(floatArrayOf(0.4f, 0.5f, 0.1f, 0.5f), gap = 0.12, top = 5))
    }

    @Test
    fun `each line's passages are weighed by the table, a single passage by nothing`() {
        // A piece a word: its row by its place in the vocabulary
        val words = mapOf("שבת" to 1, "חול" to 2, "מועד" to 3)
        val file =
            PassageTableFixtures.write(
                File(root, "passage-table.bin").toPath(),
                MODEL,
                2,
                4,
                mapOf(1 to byteArrayOf(100, 0), 2 to byteArrayOf(0, 100), 3 to byteArrayOf(90, 44)),
            )
        val picks = PassagePicks(PassageTable.open(file, MODEL, 2), { text -> pieces(text, words) }, gap = 0.12, top = 5)
        val lines =
            listOf(
                // 1, then 0.9: within the gap
                listOf("חול", "שבת", "מועד"),
                // 1 against 0: alone
                listOf("שבת שבת", "חול"),
                listOf("חול"),
                emptyList(),
            )
        assertEquals(listOf(listOf(1, 2), listOf(0), listOf(0), emptyList()), picks.narrow(floatArrayOf(1f, 0f), lines))
    }

    @Test
    fun `a model's table comes with its rule, or with the one measured`() {
        val dir = root.toPath()
        val described = PassagePicks.Spec.read(dir, JSONObject().put("file", "passage-table.bin").put("gap", 0.08).put("top", 3))
        assertEquals(PassagePicks.Spec(dir.resolve("passage-table.bin"), 0.08, 3), described)
        assertEquals(PassagePicks.Spec(dir.resolve("t.bin"), 0.15, 5), PassagePicks.Spec.read(dir, JSONObject().put("file", "t.bin")))
    }

    @Test
    fun `a model without a table has no picks, and another model's table is refused`() {
        val tokenizer = HfTokenizerFixtures.words("שבת")
        assertNull(PassagePicks.open(spec(root.toPath(), table = null), tokenizer))
        val file = PassageTableFixtures.write(File(root, "other.bin").toPath(), "another@model/pardes-clean-1", 2, 4, emptyMap())
        assertFailsWith<IllegalArgumentException> { PassagePicks.open(spec(root.toPath(), PassagePicks.Spec(file, 0.12, 5)), tokenizer) }
        assertFailsWith<java.io.IOException> {
            PassagePicks.open(spec(root.toPath(), PassagePicks.Spec(root.toPath().resolve("missing.bin"), 0.12, 5)), tokenizer)
        }
    }

    private fun pieces(
        text: String,
        words: Map<String, Int>,
    ): IntArray = text.split(' ').mapNotNull(words::get).toIntArray()

    private fun spec(
        dir: Path,
        table: PassagePicks.Spec?,
    ) = OpenModelSpec(
        dir = dir,
        id = MODEL,
        onnx = dir.resolve("model.int8.onnx"),
        tokenizer = dir.resolve("tokenizer.json"),
        dimension = 2,
        output = "sentence_embedding",
        queryPrefix = "",
        queryMaxTokens = 128,
        cleaner = OpenModelCleaner.ID,
        attribution = "",
        passageTable = table,
    )

    private companion object {
        const val MODEL = "tuned@test/pardes-clean-1"
    }
}

/** Tokenizers for tests, without a tokenizer.json on disk. */
internal object HfTokenizerFixtures {
    /** A WordPiece tokenizer that splits at spaces and knows [words] alone, their ids from 1 in order. */
    fun words(vararg words: String): HfTokenizer {
        val vocab = JSONObject().put("[UNK]", 0)
        words.forEachIndexed { i, word -> vocab.put(word, i + 1) }
        val model = JSONObject().put("type", "WordPiece").put("unk_token", "[UNK]").put("vocab", vocab)
        return HfTokenizer.fromJson(JSONObject().put("model", model).put("pre_tokenizer", JSONObject().put("type", "WhitespaceSplit")))
    }
}
