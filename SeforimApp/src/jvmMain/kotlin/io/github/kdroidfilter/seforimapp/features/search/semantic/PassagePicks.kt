package io.github.kdroidfilter.seforimapp.features.search.semantic

import org.json.JSONObject
import java.nio.file.Path

/**
 * Which passages of a found line the model has to read to pick the one closest in meaning to a query, as its
 * [PassageTable] weighs them: those within [gap] of the table's closest, [top] of them at most. One alone is the pick,
 * and the model is not run. So every line of a page is highlighted at once, by the table, and the model then reads a
 * third of the page's passages, where the table is not sure.
 *
 * Measured on the lines of 229 real searches (pardes-semantic/eval-pool/results-static-highlights.md), with a gap of
 * 0.15 and a top of 5: the table alone picks in 30% of the lines of more than one passage, the model reads 32% of the
 * passages, and 96% of the lines end with the passage the model picks when it reads them all (72% by the table alone).
 */
class PassagePicks(
    private val table: PassageTable,
    // A passage's pieces: the model's cleaner, then its tokenizer, nothing around them
    private val pieces: (String) -> IntArray,
    private val gap: Double,
    private val top: Int,
) {
    /** A model's table and its rule, as its pardes-model.json gives them (`passageTable`). */
    data class Spec(
        val file: Path,
        val gap: Double,
        val top: Int,
    ) {
        companion object {
            /** The table [json] describes (its `file` in [dir], its `gap` and `top`). */
            fun read(
                dir: Path,
                json: JSONObject,
            ): Spec = Spec(dir.resolve(json.getString("file")), json.optDouble("gap", GAP), json.optInt("top", TOP))
        }
    }

    // The pieces of the last passages weighed: a page's passages are weighed as the page is made and again when the
    // model's turn comes, and cutting one into pieces costs far more than weighing it (the tokenizer's rules, 0.1 ms)
    private val kept =
        object : LinkedHashMap<String, IntArray>(KEPT, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, IntArray>?) = size > KEPT
        }

    private fun piecesOf(passage: String): IntArray =
        synchronized(kept) { kept[passage] } ?: pieces(passage).also { cut -> synchronized(kept) { kept[passage] = cut } }

    /** Its table and its rule, for the log. */
    override fun toString(): String = "$table, the model reads the passages within $gap of the closest, $top at most"

    /**
     * For each of [lines] (a line's passages, plain), the passages to weigh against [query] (the model's vector of a
     * query), as indices of the line's, the table's closest first.
     */
    fun narrow(
        query: FloatArray,
        lines: List<List<String>>,
    ): List<List<Int>> =
        lines.map { passages ->
            if (passages.size <= 1) passages.indices.toList() else closest(table.scores(query, passages.map(::piecesOf)), gap, top)
        }

    companion object {
        /** The rule of a table whose model gives none: the one measured. */
        private const val GAP = 0.15
        private const val TOP = 5

        /** Passages whose pieces are kept: some 20 pages of results, under 1 MB. */
        private const val KEPT = 2048

        /**
         * The picks of the model [spec] by its passage table, a passage cut into pieces by [tokenizer]; null when the
         * model came without one. Throws when the table can't be used (another model's, a damaged file): the caller then
         * goes on without it, every passage weighed by the model.
         */
        fun open(
            spec: OpenModelSpec,
            tokenizer: HfTokenizer,
        ): PassagePicks? {
            val described = spec.passageTable ?: return null
            val table = PassageTable.open(described.file, spec.id, spec.dimension)
            return PassagePicks(table, { tokenizer.pieces(OpenModelCleaner.clean(it)) }, described.gap, described.top)
        }

        /**
         * Of a line's passages (their [scores] by the table), those within [gap] of the closest, [top] of them at most,
         * the closest first and an earlier passage before a later one as close.
         */
        internal fun closest(
            scores: FloatArray,
            gap: Double,
            top: Int,
        ): List<Int> {
            // Stable: passages as close as each other stay in the line's order
            val order = scores.indices.sortedByDescending { scores[it] }
            val first = order.firstOrNull() ?: return emptyList()
            return order.take(top).filter { scores[first].toDouble() - scores[it] < gap }.ifEmpty { listOf(first) }
        }
    }
}
