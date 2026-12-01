package io.github.kdroidfilter.seforimapp.features.search.semantic

/**
 * Interface decoupling the embedding model from search execution.
 * Allows seamless replacement of proprietary/closed models with open-source Hebrew embedding models.
 */
interface EmbeddingProvider : AutoCloseable {
    val dimension: Int

    fun embed(text: String): ByteArray

    /** [text] as a query, as the model's (normalised) float vector; null when the provider can't. */
    fun embedQuery(text: String): FloatArray? = null

    /**
     * [texts] (passages of found lines, plain) as the model embeds documents, (normalised) float vectors in order;
     * null when the provider can't, or when [keepGoing], asked before each run of the model, says to stop.
     */
    fun embedPassages(
        texts: List<String>,
        keepGoing: () -> Boolean = { true },
    ): List<FloatArray>? = null

    /** Whether [narrowPassages] answers: the model came with a passage table ([PassagePicks]). */
    val narrowsPassages: Boolean get() = false

    /**
     * For each of [lines] (a found line's passages, plain), the passages the model has to weigh against [query] (a
     * vector of [embedQuery]) to pick the closest, as indices of the line's, the closest by the model's passage table
     * first: no run of the model, and one index alone is the pick. Null without a passage table.
     */
    fun narrowPassages(
        query: FloatArray,
        lines: List<List<String>>,
    ): List<List<Int>>? = null
}
