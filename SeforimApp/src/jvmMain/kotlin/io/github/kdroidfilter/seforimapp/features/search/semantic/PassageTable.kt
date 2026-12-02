package io.github.kdroidfilter.seforimapp.features.search.semantic

import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.math.sqrt

/**
 * A model's passage table (pardes-semantic/highlight_table.py): a vector for each piece of its tokenizer's vocabulary,
 * learnt from the model itself so that the sum of a passage's pieces points where the model's vector of the passage
 * does. It weighs a passage against a query without a run of the model, in microseconds where the model takes 3 ms
 * ([PassagePicks]).
 *
 * The file (pardes_semantic/passage_table.py has its layout) is mapped, not read: its rows, int8 under one scale, come
 * the most frequent pieces first, so a page of results touches a few hundred of its 4 KB pages, and the heap holds none
 * of its 25 MB. Where the runtime maps no file, the rows are read whole instead.
 */
class PassageTable private constructor(
    private val dimension: Int,
    // Each piece's row by its id, -1 for a piece without one
    private val rowOf: IntArray,
    private val rows: ByteBuffer,
) {
    /** Its size and where its rows are, for the log. */
    override fun toString(): String {
        val where = if (rows.isDirect) "mapped" else "on the heap"
        return "${rows.capacity() / dimension} rows of $dimension, $where"
    }

    /**
     * The cosine with [query] (the model's vector of a query) of each of [passages] (its pieces, [HfTokenizer.pieces]),
     * a passage's vector the sum of its pieces' rows; 0 for a passage none of whose pieces has a row.
     */
    fun scores(
        query: FloatArray,
        passages: List<IntArray>,
    ): FloatArray {
        require(query.size == dimension) { "A query of ${query.size} dimensions for a table of $dimension" }
        // A view of its own: searches score at once, each from its own place in the rows
        val rows = rows.duplicate()
        val row = ByteArray(dimension)
        val sum = IntArray(dimension)
        return FloatArray(passages.size) { p ->
            sum.fill(0)
            for (piece in passages[p]) {
                val at = rowOf.getOrElse(piece) { NO_ROW }
                if (at == NO_ROW) continue
                rows.position(at * dimension)
                rows.get(row)
                for (d in 0 until dimension) sum[d] += row[d]
            }
            cosine(query, sum)
        }
    }

    companion object {
        /** "PPT1" as the file's first four bytes, read as a little-endian int. */
        private const val MAGIC = 0x31545050

        /** The magic, the dimension, the rows, the vocabulary, the scale and the length of the model's id. */
        private const val HEADER_BYTES = 24

        /** A model's id is far shorter: a file that says more is no table. */
        private const val MAX_ID_BYTES = 1024

        private const val NO_ROW = -1

        /**
         * The table in [file], which must be that of the model [model] and of its [dimension]: a table learnt from
         * another model would pick other passages than the model does, without any error. Throws when it is not, or
         * when the file is not a whole table.
         */
        fun open(
            file: Path,
            model: String,
            dimension: Int,
        ): PassageTable = open(file, model, dimension, mapped = true)

        // With [mapped] off, the rows read as a runtime that maps no file reads them
        internal fun open(
            file: Path,
            model: String,
            dimension: Int,
            mapped: Boolean,
        ): PassageTable =
            FileChannel.open(file, StandardOpenOption.READ).use { channel ->
                val header = read(channel, 0, HEADER_BYTES)
                require(header.getInt() == MAGIC) { "$file is not a passage table" }
                val columns = header.getInt()
                val rows = header.getInt()
                val vocabulary = header.getInt()
                // The rows' scale: a cosine needs none
                header.getFloat()
                val idBytes = header.getInt()
                require(idBytes in 0..MAX_ID_BYTES && rows >= 0 && vocabulary >= 0) { "$file is not a passage table" }
                val id = StandardCharsets.UTF_8.decode(read(channel, HEADER_BYTES.toLong(), idBytes)).toString()
                require(id == model && columns == dimension) {
                    "$file is the passage table of $id ($columns dimensions), the model is $model ($dimension)"
                }
                // The id is padded to a multiple of 4
                val rowOfAt = HEADER_BYTES + (idBytes + Int.SIZE_BYTES - 1) / Int.SIZE_BYTES * Int.SIZE_BYTES.toLong()
                val rowsAt = rowOfAt + Int.SIZE_BYTES.toLong() * vocabulary
                val rowsBytes = rows.toLong() * dimension
                require(rowsBytes <= Int.MAX_VALUE && channel.size() == rowsAt + rowsBytes) {
                    "$file: ${channel.size()} bytes for $rows rows of $dimension and a vocabulary of $vocabulary"
                }
                val rowOf = IntArray(vocabulary)
                read(channel, rowOfAt, Int.SIZE_BYTES * vocabulary).asIntBuffer().get(rowOf)
                require(rowOf.all { it in NO_ROW until rows }) { "$file names a row it does not have" }
                // A runtime that cannot map a file (a native image may not) reads the rows instead: the same table,
                // on the heap
                val held =
                    runCatching<ByteBuffer> {
                        check(mapped) { "Asked not to map" }
                        channel.map(FileChannel.MapMode.READ_ONLY, rowsAt, rowsBytes)
                    }.getOrElse { read(channel, rowsAt, rowsBytes.toInt()) }
                PassageTable(dimension, rowOf, held)
            }

        // [size] bytes of [channel] from [at], little-endian
        private fun read(
            channel: FileChannel,
            at: Long,
            size: Int,
        ): ByteBuffer {
            val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            while (buffer.hasRemaining()) {
                if (channel.read(buffer, at + buffer.position()) < 0) throw EOFException("The passage table ends at ${channel.size()}")
            }
            buffer.flip()
            return buffer
        }

        // A sum of no rows, or of rows that cancel out, is close to nothing
        private fun cosine(
            query: FloatArray,
            sum: IntArray,
        ): Float {
            var dot = 0.0
            var norm = 0.0
            for (d in sum.indices) {
                val value = sum[d].toDouble()
                dot += query[d] * value
                norm += value * value
            }
            return if (norm > 0.0) (dot / sqrt(norm)).toFloat() else 0f
        }
    }
}
