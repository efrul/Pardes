// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/semantic/OpenModelSpec.kt, same
// package and class. One change, marked "Android:": the manifest is read with Files.readAllBytes, since
// Files.readString (Java 11) is not in Android 8's java.nio.
package io.github.kdroidfilter.seforimapp.features.search.semantic

import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * The open model as pardes-semantic/export_onnx.py describes it in `pardes-model.json`, next to the ONNX file.
 *
 * [id] names the weights and the cleaner, the two things a query must share with the corpus: the vector index
 * records the id it was embedded with ([VectorIndexBuilder]) and is only searched with a model of the same id.
 * The quantization of the query model is not part of it (the corpus is embedded by the unquantized model).
 *
 * The query model of one index for two models (format 2, pardes-semantic/joint_model.py) has its [joint] parts; its
 * own files, prefixes and limits are its first part's, the model its passages are weighed by.
 */
data class OpenModelSpec(
    val dir: Path,
    val id: String,
    val onnx: Path,
    val tokenizer: Path,
    val dimension: Int,
    val output: String,
    val queryPrefix: String,
    val queryMaxTokens: Int,
    val cleaner: String,
    val attribution: String,
    /** The dense side's weight in the hybrid's RRF: measured per model (pardes-semantic/BENCHMARK.md), 1 when unset. */
    val hybridDenseWeight: Double = 1.0,
    /** What precedes a document's text when the model embeds it (the corpus, a found line's passages). */
    val documentPrefix: String = "",
    /** The models whose query vectors are joined into this one's, or null for one model ([JointEmbeddingProvider]). */
    val joint: Joint? = null,
    /** The model's passage table and its rule, when it came with one ([PassagePicks]); of a joint model, its first part's. */
    val passageTable: PassagePicks.Spec? = null,
    /**
     * A model of Hebrew alone (BEREL): it has nothing for a query without a Hebrew letter, which [HybridSearchEngine]
     * searches by its words. A joint model is one when every part is: its other parts answer such a query otherwise
     * ([Joint.hebrewOnly]).
     */
    val hebrewOnly: Boolean = false,
) {
    /**
     * The parts of a joint model, joined as pardes-semantic/joint_vectors.py joined the corpus's vectors: each part's
     * vector normalised and times the square root of its [weights] share, side by side, projected by [projection]
     * ([rows] by [columns], the parts' dimensions together, float32 little-endian) and normalised. A part in
     * [hebrewOnly] is left out of a query without a Hebrew letter.
     */
    data class Joint(
        val parts: List<OpenModelSpec>,
        val weights: List<Double>,
        val hebrewOnly: List<Boolean>,
        val projection: Path,
        val rows: Int,
        val columns: Int,
    )

    companion object {
        const val FILE_NAME = "pardes-model.json"
        private const val FORMAT = 1
        private const val FORMAT_JOINT = 2

        /** The newest format [read] takes: a pack whose model is of a later one is not for this app (SemanticPack). */
        const val NEWEST_FORMAT = FORMAT_JOINT

        /** The spec in [dir], or null when [dir] has none; throws when the manifest is unusable. */
        fun read(dir: Path): OpenModelSpec? {
            val file = dir.resolve(FILE_NAME)
            if (!Files.isRegularFile(file)) return null
            // Android: readAllBytes, not readString (API 33 and later only)
            val json = JSONObject(String(Files.readAllBytes(file), StandardCharsets.UTF_8))
            val format = json.optInt("format", -1)
            require(format == FORMAT || format == FORMAT_JOINT) { "$file: format $format, this app reads $FORMAT and $FORMAT_JOINT" }
            val cleaner = json.getString("cleaner")
            require(cleaner == OpenModelCleaner.ID) { "$file: cleaner $cleaner, this app has ${OpenModelCleaner.ID}" }
            if (format == FORMAT_JOINT) return readJoint(dir, file, json)
            val spec =
                OpenModelSpec(
                    dir = dir,
                    id = json.getString("id"),
                    onnx = dir.resolve(json.getString("onnx")),
                    tokenizer = dir.resolve(json.getString("tokenizer")),
                    dimension = json.getInt("dimension"),
                    output = json.optString("output", "sentence_embedding"),
                    queryPrefix = json.optString("queryPrefix", ""),
                    queryMaxTokens = json.optInt("queryMaxTokens", 128),
                    cleaner = cleaner,
                    attribution = json.optString("attribution", ""),
                    hybridDenseWeight = json.optDouble("hybridDenseWeight", 1.0),
                    documentPrefix = json.optString("documentPrefix", ""),
                    passageTable = json.optJSONObject("passageTable")?.let { PassagePicks.Spec.read(dir, it) },
                    hebrewOnly = json.optBoolean("hebrewOnly", false),
                )
            require(Files.isRegularFile(spec.onnx)) { "$file: missing ${spec.onnx.fileName}" }
            require(Files.isRegularFile(spec.tokenizer)) { "$file: missing ${spec.tokenizer.fileName}" }
            return spec
        }

        // A joint model: its parts, each a model of its own in its folder, the first standing for it where one model
        // is asked for
        private fun readJoint(
            dir: Path,
            file: Path,
            json: JSONObject,
        ): OpenModelSpec {
            val names = json.getJSONArray("parts")
            val parts =
                (0 until names.length()).map { i ->
                    val part = requireNotNull(read(dir.resolve(names.getString(i)))) { "$file: missing part ${names.getString(i)}" }
                    require(part.joint == null) { "$file: part ${names.getString(i)} is joint itself" }
                    part
                }
            val weights = json.getJSONArray("weights").let { a -> (0 until a.length()).map(a::getDouble) }
            val hebrewOnly = json.optJSONArray("hebrewOnly")?.let { a -> (0 until a.length()).map(a::getBoolean) } ?: parts.map { false }
            val shape = json.getJSONArray("projectionShape")
            val rows = shape.getInt(0)
            val columns = shape.getInt(1)
            require(parts.size >= 2 && weights.size == parts.size && hebrewOnly.size == parts.size) {
                "$file: ${parts.size} parts, ${weights.size} weights, ${hebrewOnly.size} hebrewOnly"
            }
            require(rows == json.getInt("dimension") && columns == parts.sumOf { it.dimension }) {
                "$file: a projection of $rows x $columns for ${json.getInt("dimension")} dimensions of ${parts.sumOf { it.dimension }}"
            }
            val projection = dir.resolve(json.getString("projection"))
            require(Files.isRegularFile(projection)) { "$file: missing ${projection.fileName}" }
            return parts.first().copy(
                dir = dir,
                id = json.getString("id"),
                dimension = rows,
                attribution = json.optString("attribution", ""),
                hybridDenseWeight = json.optDouble("hybridDenseWeight", 1.0),
                joint = Joint(parts, weights, hebrewOnly, projection, rows, columns),
                hebrewOnly = hebrewOnly.all { it },
            )
        }
    }
}
