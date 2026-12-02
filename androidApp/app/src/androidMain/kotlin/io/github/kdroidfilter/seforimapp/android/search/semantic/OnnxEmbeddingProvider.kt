// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/semantic/OnnxEmbeddingProvider.kt,
// same package and class, on ONNX Runtime's Android package (onnxruntime-android: the same Java API). A diff against
// it stays small; each change is marked "Android:":
//  - no legacy(): the legacy model (WordPieceTokenizer, HebrewNormalizer) is desktop's, for a comparison it runs only
//    when SEFORIM_MODEL_DIR names it, and is not Pardes's to ship;
//  - Optional.orElseThrow() without an argument is Java 10 (API 33): the output is taken with a supplier;
//  - android.util.Log instead of desktop's logger (warnln).
package io.github.kdroidfilter.seforimapp.features.search.semantic

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Embeds a query with an ONNX model into the int8 vector the index is searched with. [encode] turns the query into
 * token ids (cleaning, prefix and tokenizer of the model); [outputName] is the model's sentence-embedding output,
 * [batch, dimension], or the first output when null. [encodePassage] does the same for a passage of a found line, as the
 * model embeds documents (for the passage closest in meaning, [embedPassages]); [padId] pads a batch. [picks], the
 * model's passage table when it came with one, tells which passages are worth a run of the model ([narrowPassages]).
 */
class OnnxEmbeddingProvider(
    modelPath: Path,
    private val encode: (String) -> LongArray,
    override val dimension: Int,
    private val outputName: String? = null,
    private val encodePassage: ((String) -> LongArray)? = null,
    private val padId: Long = 0,
    private val picks: PassagePicks? = null,
) : EmbeddingProvider {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val sessionOptions =
            OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
        session = env.createSession(modelPath.toString(), sessionOptions)
    }

    override fun embed(text: String): ByteArray = quantizeInt8(embedFloat(text))

    // The last query and its vector: a search embeds its query for the index, then again to weigh its lines' passages
    @Volatile
    private var lastQuery: Pair<String, FloatArray>? = null

    /** The model's (normalised) float vector, before the int8 quantization of [embed]. */
    fun embedFloat(text: String): FloatArray {
        lastQuery?.let { (query, vector) -> if (query == text) return vector }
        return run(listOf(encode(text))).single().also { lastQuery = text to it }
    }

    override fun embedQuery(text: String): FloatArray = embedFloat(text)

    override fun embedPassages(
        texts: List<String>,
        keepGoing: () -> Boolean,
    ): List<FloatArray>? {
        val encodeOne = encodePassage ?: return null
        val tokens = texts.map(encodeOne)
        val out = arrayOfNulls<FloatArray>(texts.size)
        // Similar lengths together, at most PASSAGE_BATCH_TOKENS padded tokens a run
        val order = tokens.indices.sortedBy { tokens[it].size }
        var i = 0
        while (i < order.size) {
            if (!keepGoing()) return null
            var j = i + 1
            while (j < order.size && (j - i + 1) * tokens[order[j]].size <= PASSAGE_BATCH_TOKENS) j++
            val batch = order.subList(i, j)
            run(batch.map { tokens[it] }).forEachIndexed { k, vector -> out[batch[k]] = vector }
            i = j
        }
        return out.map { checkNotNull(it) }
    }

    override val narrowsPassages: Boolean get() = picks != null

    override fun narrowPassages(
        query: FloatArray,
        lines: List<List<String>>,
    ): List<List<Int>>? = picks?.narrow(query, lines)

    // [sequences] in one run of the model, the shorter ones padded and masked out
    private fun run(sequences: List<LongArray>): List<FloatArray> {
        val length = sequences.maxOf { it.size }
        val ids = Array(sequences.size) { b -> LongArray(length) { p -> sequences[b].getOrElse(p) { padId } } }
        val mask = Array(sequences.size) { b -> LongArray(length) { p -> if (p < sequences[b].size) 1L else 0L } }
        val tensorIds = OnnxTensor.createTensor(env, ids)
        val tensorMask = OnnxTensor.createTensor(env, mask)
        try {
            session.run(mapOf("input_ids" to tensorIds, "attention_mask" to tensorMask)).use { result ->
                // Android: orElseThrow with a supplier (the no-argument one is API 33)
                val value = outputName?.let { name -> result.get(name).orElseThrow { NoSuchElementException("No output $name") } } ?: result[0]

                @Suppress("UNCHECKED_CAST")
                val output = (value.value as Array<FloatArray>).toList()
                check(output.first().size == dimension) { "The model returns ${output.first().size} dimensions, expected $dimension" }
                return output
            }
        } finally {
            tensorIds.close()
            tensorMask.close()
        }
    }

    override fun close() {
        session.close()
    }

    companion object {
        /** A passage's tokens at most: a sentence or a clause ([Passages]), never a whole long line. */
        private const val PASSAGE_MAX_TOKENS = 128

        /** Padded tokens a run of [embedPassages] holds at most. */
        private const val PASSAGE_BATCH_TOKENS = 4096

        /**
         * The open model of [spec]: [OpenModelCleaner], the query prefix, then its tokenizer.json; passages with the
         * document prefix, as the corpus was embedded. Its passage table too, when it came with one: a table that can't
         * be used (another model's, a damaged file) is left out, and every passage is weighed by the model.
         */
        fun open(spec: OpenModelSpec): OnnxEmbeddingProvider {
            val tokenizer = HfTokenizer.fromFile(spec.tokenizer)
            // Android: Log, not desktop's logger
            val picks =
                try {
                    PassagePicks.open(spec, tokenizer)?.also { Log.i("PardesSemantic", "Passage table of ${spec.id}: $it") }
                } catch (e: Exception) {
                    Log.w("PardesSemantic", "Unusable passage table, the model weighs every passage: ${e.message}", e)
                    null
                }
            return OnnxEmbeddingProvider(
                spec.onnx,
                { tokenizer.encode(spec.queryPrefix + OpenModelCleaner.clean(it), spec.queryMaxTokens) },
                spec.dimension,
                spec.output,
                { tokenizer.encode(spec.documentPrefix + OpenModelCleaner.clean(it), PASSAGE_MAX_TOKENS) },
                tokenizer.padId.toLong(),
                picks,
            )
        }

        /**
         * Scales the vector so its largest component maps to 127, as the index's vectors were
         * (SeforimLibrary's LuceneTextIndexWriter, [VectorIndexBuilder]): COSINE ignores the scale.
         */
        fun quantizeInt8(floats: FloatArray): ByteArray {
            var maxVal = 0.0f
            for (v in floats) {
                val a = abs(v)
                if (a > maxVal) {
                    maxVal = a
                }
            }
            val out = ByteArray(floats.size)
            if (maxVal == 0.0f) {
                return out
            }
            for (i in floats.indices) {
                val q = (floats[i] * 127f / maxVal).roundToInt()
                out[i] = q.coerceIn(-128, 127).toByte()
            }
            return out
        }
    }
}
