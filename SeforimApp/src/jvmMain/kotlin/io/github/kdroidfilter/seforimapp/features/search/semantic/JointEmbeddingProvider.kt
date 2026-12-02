package io.github.kdroidfilter.seforimapp.features.search.semantic

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.sqrt

/**
 * The query model of one index for two models ([OpenModelSpec.Joint], `pardes-model.json` format 2): each of [parts]
 * embeds the query with its own cleaner, prefix and tokenizer; their vectors, each normalised and times the square root
 * of its weight, go side by side, are projected by [projection] (row-major, [dimension] rows) and normalised again, as
 * pardes-semantic/joint_vectors.py made the index's vectors. A part in [hebrewOnly] (BEREL) is left out of a query
 * without a Hebrew letter: its vector of an English search drew the joint one away from the lines (of tune14's first
 * ten, 0.6 kept with it, 7.8 without it; pardes-semantic/eval-pool/results-joint.md).
 *
 * The passages closest in meaning ([embedQuery], [embedPassages], [narrowPassages]) are the first part's alone, the
 * query and the passages both in its own space: the second model would add its cost to every page's highlights.
 */
class JointEmbeddingProvider(
    private val parts: List<EmbeddingProvider>,
    weights: List<Double>,
    private val hebrewOnly: List<Boolean>,
    private val projection: FloatArray,
    override val dimension: Int,
) : EmbeddingProvider {
    private val scales = weights.map { sqrt(it).toFloat() }
    private val columns = parts.sumOf { it.dimension }

    init {
        require(weights.size == parts.size && hebrewOnly.size == parts.size) {
            "${parts.size} parts, ${weights.size} weights, ${hebrewOnly.size} hebrewOnly"
        }
        require(projection.size == dimension * columns) { "A projection of ${projection.size} values for $dimension x $columns" }
    }

    override fun embed(text: String): ByteArray = OnnxEmbeddingProvider.quantizeInt8(embedJoint(text))

    /** [text] as a query in the index's space, normalised. */
    fun embedJoint(text: String): FloatArray {
        val hebrew = text.any { it in 'א'..'ת' }
        val joined = FloatArray(columns)
        var offset = 0
        parts.forEachIndexed { i, part ->
            if (hebrew || !hebrewOnly[i]) {
                val vector = checkNotNull(part.embedQuery(text)) { "Part $i of the joint model embeds no query" }
                val scale = scales[i] / norm(vector)
                for (k in vector.indices) joined[offset + k] = vector[k] * scale
            }
            offset += part.dimension
        }
        val out = FloatArray(dimension)
        for (r in 0 until dimension) {
            var sum = 0f
            val row = r * columns
            for (c in 0 until columns) sum += projection[row + c] * joined[c]
            out[r] = sum
        }
        val n = norm(out)
        for (r in out.indices) out[r] /= n
        return out
    }

    override fun embedQuery(text: String): FloatArray? = parts.first().embedQuery(text)

    override fun embedPassages(
        texts: List<String>,
        keepGoing: () -> Boolean,
    ): List<FloatArray>? = parts.first().embedPassages(texts, keepGoing)

    override val narrowsPassages: Boolean get() = parts.first().narrowsPassages

    override fun narrowPassages(
        query: FloatArray,
        lines: List<List<String>>,
    ): List<List<Int>>? = parts.first().narrowPassages(query, lines)

    override fun close() {
        for (part in parts) part.close()
    }

    companion object {
        /** The joint model of [spec], each part's ONNX model open. */
        fun open(spec: OpenModelSpec): JointEmbeddingProvider {
            val joint = requireNotNull(spec.joint) { "${spec.id} is one model, not a joint one" }
            val bytes = Files.readAllBytes(joint.projection)
            require(bytes.size == joint.rows * joint.columns * Float.SIZE_BYTES) {
                "${joint.projection.fileName}: ${bytes.size} bytes for ${joint.rows} x ${joint.columns} floats"
            }
            val projection = FloatArray(joint.rows * joint.columns)
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            buffer.asFloatBuffer().get(projection)
            val parts = ArrayList<OnnxEmbeddingProvider>(joint.parts.size)
            try {
                for (part in joint.parts) parts.add(OnnxEmbeddingProvider.open(part))
            } catch (e: Exception) {
                for (part in parts) part.close()
                throw e
            }
            return JointEmbeddingProvider(parts, joint.weights, joint.hebrewOnly, projection, joint.rows)
        }

        private fun norm(vector: FloatArray): Float {
            var sum = 0f
            for (v in vector) sum += v * v
            return sqrt(sum).coerceAtLeast(1e-12f)
        }
    }
}
