package io.github.kdroidfilter.seforimapp.features.search.semantic

import java.io.EOFException
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.math.sqrt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** [PassageTable]: a passage weighed against a query by the sum of its pieces' rows, and the files it refuses. */
class PassageTableTest {
    private val root = createTempDirectory().toFile()

    private var tables = 0

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    // A file of its own each time: a table opened stays mapped, and Windows rewrites no mapped file
    private fun table(model: String = MODEL): Path =
        PassageTableFixtures.write(File(root, "passage-table-${tables++}.bin").toPath(), model, 3, VOCABULARY, ROWS)

    @Test
    fun `a passage is weighed by the sum of its pieces' rows`() {
        val table = PassageTable.open(table(), MODEL, 3)
        val query = floatArrayOf(1f, 0f, 0f)
        val scores = table.scores(query, listOf(intArrayOf(2), intArrayOf(5), intArrayOf(2, 5), intArrayOf(2, 2, 5)))
        assertEquals(1f, scores[0], TOLERANCE)
        assertEquals(0f, scores[1], TOLERANCE)
        // (100, 100, 0) and (200, 100, 0)
        assertEquals(1f / sqrt(2f), scores[2], TOLERANCE)
        assertEquals(2f / sqrt(5f), scores[3], TOLERANCE)
    }

    @Test
    fun `a piece without a row adds nothing, and a passage of none is close to nothing`() {
        val table = PassageTable.open(table(), MODEL, 3)
        val query = floatArrayOf(0.6f, 0.8f, 0f)
        val scores =
            table.scores(
                query,
                // 3 has no row, 99 and -1 are no pieces of the vocabulary, 7 is 2's opposite
                listOf(intArrayOf(2, 3, 99, -1), intArrayOf(3), intArrayOf(), intArrayOf(2, 7)),
            )
        assertEquals(0.6f, scores[0], TOLERANCE)
        assertEquals(listOf(0f, 0f, 0f), scores.drop(1))
    }

    @Test
    fun `the rows are read where the file holds them, whatever the length of the model's id`() {
        for (model in listOf("m", "mo", "mod", "tuned@41d86a7/pardes-clean-1")) {
            val table = PassageTable.open(table(model = model), model, 3)
            assertEquals(1f, table.scores(floatArrayOf(0f, 1f, 0f), listOf(intArrayOf(5))).single(), TOLERANCE)
        }
    }

    @Test
    fun `where no file can be mapped the rows are read, and weigh the same`() {
        val file = table()
        val query = floatArrayOf(0.6f, 0.8f, 0f)
        val passages = listOf(intArrayOf(2), intArrayOf(5, 5, 7), intArrayOf(3))
        val mapped = PassageTable.open(file, MODEL, 3)
        val read = PassageTable.open(file, MODEL, 3, mapped = false)
        assertEquals("3 rows of 3, mapped", mapped.toString())
        assertEquals("3 rows of 3, on the heap", read.toString())
        assertEquals(mapped.scores(query, passages).toList(), read.scores(query, passages).toList())
    }

    @Test
    fun `a table of another model or of another dimension is refused`() {
        val file = table()
        val other = assertFailsWith<IllegalArgumentException> { PassageTable.open(file, "another@model/pardes-clean-1", 3) }
        assertTrue(MODEL in other.message.orEmpty())
        assertFailsWith<IllegalArgumentException> { PassageTable.open(file, MODEL, 384) }
    }

    @Test
    fun `a file that is not a whole table is refused`() {
        val file = table()
        val bytes = Files.readAllBytes(file)
        Files.write(file, bytes.copyOf(bytes.size - 1))
        assertFailsWith<IllegalArgumentException> { PassageTable.open(file, MODEL, 3) }
        Files.write(file, bytes + 0.toByte())
        assertFailsWith<IllegalArgumentException> { PassageTable.open(file, MODEL, 3) }
        Files.write(file, bytes.copyOf(10))
        assertFailsWith<EOFException> { PassageTable.open(file, MODEL, 3) }
        Files.write(file, "not a table, though long enough to hold a header".toByteArray())
        assertFailsWith<IllegalArgumentException> { PassageTable.open(file, MODEL, 3) }
    }

    @Test
    fun `a table that names a row it does not have is refused`() {
        val file = table()
        val bytes = Files.readAllBytes(file)
        // The row of piece 2, the first of the rows' index after the header and the padded id
        val at = 24 + (MODEL.toByteArray().size + 3) / 4 * 4 + 4 * 2
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(at, ROWS.size)
        Files.write(file, bytes)
        assertFailsWith<IllegalArgumentException> { PassageTable.open(file, MODEL, 3) }
    }

    private companion object {
        const val MODEL = "tuned@test/pardes-clean-1"
        const val VOCABULARY = 8
        const val TOLERANCE = 1e-6f

        val ROWS =
            mapOf(
                2 to byteArrayOf(100, 0, 0),
                5 to byteArrayOf(0, 100, 0),
                7 to byteArrayOf(-100, 0, 0),
            )
    }
}

/** Passage tables for tests, as pardes-semantic/pardes_semantic/passage_table.py writes them. */
internal object PassageTableFixtures {
    /** A table of [rows] (a piece's id to its row, of [dimension] values) for a [vocabulary] of pieces, in [file]. */
    fun write(
        file: Path,
        model: String,
        dimension: Int,
        vocabulary: Int,
        rows: Map<Int, ByteArray>,
    ): Path {
        val id = model.toByteArray()
        val padded = (id.size + 3) / 4 * 4
        val buffer = ByteBuffer.allocate(24 + padded + 4 * vocabulary + rows.size * dimension).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("PPT1".toByteArray())
        for (count in listOf(dimension, rows.size, vocabulary)) buffer.putInt(count)
        buffer.putFloat(1f)
        buffer.putInt(id.size)
        buffer.put(id)
        buffer.put(ByteArray(padded - id.size))
        val pieces = rows.keys.toList()
        for (piece in 0 until vocabulary) buffer.putInt(pieces.indexOf(piece))
        for (piece in pieces) buffer.put(rows.getValue(piece))
        Files.write(file, buffer.array())
        return file
    }
}
