package io.github.kdroidfilter.seforimapp.features.search.semantic

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * One index for two models: the joint query vector as pardes-semantic/joint_vectors.py joins the corpus's, the part of
 * Hebrew alone left out of a query without a Hebrew letter, the passages left to the first part, and the manifest of
 * format 2 read with its parts, a model of Hebrew alone told from the others.
 */
class JointEmbeddingProviderTest {
    private val dir: Path = createTempDirectory("joint-model")

    @AfterTest
    fun cleanUp() {
        dir.toFile().deleteRecursively()
    }

    /** A model that gives every query the same vector, and counts the queries it embedded. */
    private class FixedProvider(
        private val vector: FloatArray,
    ) : EmbeddingProvider {
        var queries = 0
        var passages = 0
        override val dimension = vector.size

        override fun embed(text: String) = OnnxEmbeddingProvider.quantizeInt8(vector)

        override fun embedQuery(text: String): FloatArray {
            queries++
            return vector
        }

        override fun embedPassages(
            texts: List<String>,
            keepGoing: () -> Boolean,
        ): List<FloatArray> {
            passages++
            return texts.map { vector }
        }

        override fun close() = Unit
    }

    // Two parts of 2 and 3 dimensions, projected to 2: the first row takes the first part's first value, the second
    // row the second part's first two
    private val projection = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 0f)

    @Test
    fun `the parts are normalised, weighed, joined, projected and normalised`() {
        val a = FixedProvider(floatArrayOf(3f, 4f))
        val b = FixedProvider(floatArrayOf(0f, 2f, 0f))
        val joint = JointEmbeddingProvider(listOf(a, b), listOf(0.5, 0.5), listOf(false, true), projection, 2)

        val v = joint.embedJoint("שבת")
        // a: (0.6, 0.8) * sqrt(0.5), b: (0, 1, 0) * sqrt(0.5); the rows take a's 0.6 and b's 1 + 0
        val s = sqrt(0.5f)
        val raw = floatArrayOf(0.6f * s, 1f * s)
        val n = sqrt(raw[0] * raw[0] + raw[1] * raw[1])
        assertClose(floatArrayOf(raw[0] / n, raw[1] / n), v)
        assertEquals(1, b.queries)
        assertContentEquals(OnnxEmbeddingProvider.quantizeInt8(v), joint.embed("שבת"))
    }

    @Test
    fun `a query without a Hebrew letter leaves out the part of Hebrew alone`() {
        val a = FixedProvider(floatArrayOf(3f, 4f))
        val b = FixedProvider(floatArrayOf(0f, 2f, 0f))
        val joint = JointEmbeddingProvider(listOf(a, b), listOf(0.5, 0.5), listOf(false, true), projection, 2)

        assertClose(floatArrayOf(1f, 0f), joint.embedJoint("Shabbat 31a"))
        assertEquals(0, b.queries)
        // One Hebrew letter is enough for both
        joint.embedJoint("Rashi רש\"י")
        assertEquals(1, b.queries)
    }

    @Test
    fun `the passages are the first part's alone`() {
        val a = FixedProvider(floatArrayOf(3f, 4f))
        val b = FixedProvider(floatArrayOf(0f, 2f, 0f))
        val joint = JointEmbeddingProvider(listOf(a, b), listOf(0.5, 0.5), listOf(false, true), projection, 2)

        assertContentEquals(floatArrayOf(3f, 4f), joint.embedQuery("שבת"))
        assertEquals(2, assertNotNull(joint.embedPassages(listOf("א", "ב"))).size)
        assertEquals(1, a.passages)
        assertEquals(0, b.queries + b.passages)
    }

    @Test
    fun `a projection of another size is refused`() {
        val parts = listOf(FixedProvider(floatArrayOf(1f, 0f)), FixedProvider(floatArrayOf(1f, 0f, 0f)))
        assertFailsWith<IllegalArgumentException> {
            JointEmbeddingProvider(parts, listOf(0.5, 0.5), listOf(false, true), FloatArray(9), 2)
        }
    }

    @Test
    fun `a manifest of format 2 is read with its parts`() {
        part("a", 2)
        part("b", 3)
        writeProjection(projection)
        manifest(dimension = 2, shape = listOf(2, 5))

        val spec = assertNotNull(OpenModelSpec.read(dir))
        val joint = assertNotNull(spec.joint)
        assertEquals("joint(a+b)@0123abcd", spec.id)
        assertEquals(2, spec.dimension)
        assertEquals(3.0, spec.hybridDenseWeight)
        assertEquals(listOf("a@1/${OpenModelCleaner.ID}", "b@1/${OpenModelCleaner.ID}"), joint.parts.map { it.id })
        assertEquals(listOf(false, true), joint.hebrewOnly)
        assertEquals(2 to 5, joint.rows to joint.columns)
        // Where one model is asked for, the first part stands for it: its files, prefixes and limits
        assertEquals(joint.parts.first().onnx, spec.onnx)
        assertEquals("query: ", spec.queryPrefix)
        assertNull(joint.parts.first().joint)
    }

    @Test
    fun `a model of Hebrew alone says so, and a joint one when every part is`() {
        part("a", 2)
        part("b", 3, hebrewOnly = true)
        writeProjection(projection)
        manifest(dimension = 2, shape = listOf(2, 5))
        assertFalse(assertNotNull(OpenModelSpec.read(dir.resolve("a"))).hebrewOnly)
        assertTrue(assertNotNull(OpenModelSpec.read(dir.resolve("b"))).hebrewOnly)
        // Its part "a" answers a query without a Hebrew letter
        assertFalse(assertNotNull(OpenModelSpec.read(dir)).hebrewOnly)
        manifest(dimension = 2, shape = listOf(2, 5), hebrewOnly = listOf(true, true))
        assertTrue(assertNotNull(OpenModelSpec.read(dir)).hebrewOnly)
    }

    @Test
    fun `a manifest whose projection does not fit its parts is refused`() {
        part("a", 2)
        part("b", 3)
        writeProjection(projection)
        manifest(dimension = 2, shape = listOf(2, 4))
        assertFailsWith<IllegalArgumentException> { OpenModelSpec.read(dir) }
    }

    private fun part(
        name: String,
        dimension: Int,
        hebrewOnly: Boolean = false,
    ) {
        val partDir = Files.createDirectories(dir.resolve(name))
        Files.write(partDir.resolve("model.int8.onnx"), byteArrayOf(0))
        Files.write(partDir.resolve("tokenizer.json"), "{}".toByteArray())
        val json =
            JSONObject()
                .put("format", 1)
                .put("id", "$name@1/${OpenModelCleaner.ID}")
                .put("onnx", "model.int8.onnx")
                .put("tokenizer", "tokenizer.json")
                .put("dimension", dimension)
                .put("cleaner", OpenModelCleaner.ID)
                .put("queryPrefix", "query: ")
        // As export_onnx.py writes it: only for a model of Hebrew alone
        if (hebrewOnly) json.put("hebrewOnly", true)
        Files.write(partDir.resolve(OpenModelSpec.FILE_NAME), json.toString().toByteArray())
    }

    private fun writeProjection(values: FloatArray) {
        val buffer = ByteBuffer.allocate(values.size * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asFloatBuffer().put(values)
        Files.write(dir.resolve("projection.f32"), buffer.array())
    }

    private fun manifest(
        dimension: Int,
        shape: List<Int>,
        hebrewOnly: List<Boolean> = listOf(false, true),
    ) {
        val json =
            JSONObject()
                .put("format", 2)
                .put("id", "joint(a+b)@0123abcd")
                .put("parts", JSONArray(listOf("a", "b")))
                .put("weights", JSONArray(listOf(0.5, 0.5)))
                .put("hebrewOnly", JSONArray(hebrewOnly))
                .put("projection", "projection.f32")
                .put("projectionShape", JSONArray(shape))
                .put("dimension", dimension)
                .put("cleaner", OpenModelCleaner.ID)
                .put("hybridDenseWeight", 3.0)
        Files.write(dir.resolve(OpenModelSpec.FILE_NAME), json.toString().toByteArray())
    }

    private fun assertClose(
        expected: FloatArray,
        actual: FloatArray,
    ) {
        assertEquals(expected.size, actual.size)
        assertTrue(expected.indices.all { abs(expected[it] - actual[it]) < 1e-5f }, "${expected.toList()} != ${actual.toList()}")
    }
}
