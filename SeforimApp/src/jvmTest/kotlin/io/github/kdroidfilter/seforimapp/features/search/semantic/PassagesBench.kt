package io.github.kdroidfilter.seforimapp.features.search.semantic

import io.github.kdroidfilter.seforimlibrary.search.SnippetSources
import org.apache.lucene.index.IndexWriter
import org.apache.lucene.index.IndexWriterConfig
import org.apache.lucene.store.FSDirectory
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.sql.DriverManager
import kotlin.io.path.createTempDirectory

// The lines of one search that hold more than one passage, as a results page shows them
private class Search(
    val query: String,
    val lines: List<String>,
)

// A provider that counts the passages its model reads, and hides its passage table when [table] is off
private class Counting(
    private val provider: EmbeddingProvider,
    private val table: Boolean,
) : EmbeddingProvider by provider {
    var read = 0

    override fun embedPassages(
        texts: List<String>,
        keepGoing: () -> Boolean,
    ): List<FloatArray>? {
        read += texts.size
        return provider.embedPassages(texts, keepGoing)
    }

    override val narrowsPassages: Boolean get() = table && provider.narrowsPassages

    override fun narrowPassages(
        query: FloatArray,
        lines: List<List<String>>,
    ): List<List<Int>>? = if (table) provider.narrowPassages(query, lines) else null

    // The model stays open for the next engine
    override fun close() = Unit
}

/**
 * Meaning highlights with the model's passage table and without it, on the lines of real searches, by the app's own
 * code ([IndependentSemanticSearch.quickPassages] and [IndependentSemanticSearch.bestPassages]): how many lines get
 * their passage at once, how often a line ends with the passage the model picks when it reads them all, how much of the
 * model's work is left, what a search's lines cost at each stage, and what the table holds in memory.
 *
 * `SEFORIMAPP_DATABASE_PATH` names seforim.db, with a pack's `pardes-model/` beside it, its model with a passage table.
 * The first argument is the cases of pardes-semantic's `highlight_table.py cases`: searches and the ids of their lines,
 * which are read here from the library and cleaned as a results snippet is. Prints numbers only.
 */
fun main(args: Array<String>) {
    val dbPath = System.getenv("SEFORIMAPP_DATABASE_PATH") ?: error("SEFORIMAPP_DATABASE_PATH")
    val searches = searches(File(args.firstOrNull() ?: error("the cases' file")), dbPath)
    val spec = IndependentSemanticSearch.findOpenModel(Paths.get("$dbPath.lucene")) ?: error("no pardes-model beside the library")
    // The model the passages are weighed by: a joint model's first part
    val part = spec.joint?.parts?.first() ?: spec
    val described = part.passageTable ?: error("${part.id} came without a passage table")
    val provider = OnnxEmbeddingProvider.open(part)
    check(provider.narrowsPassages) { "The passage table of ${part.id} was not opened" }
    val index = emptyIndex()

    // The compiler warmed on the first searches, by engines of their own: the measured ones start with nothing kept
    run(searches.take(WARM_UP), provider, index)
    val measured = run(searches, provider, index)
    val lines = searches.sumOf { it.lines.size }
    val passages = searches.sumOf { search -> search.lines.sumOf { minOf(Passages.split(it).size, MAX_PASSAGES) } }
    println("${searches.size} searches, $lines lines of more than one passage, $passages passages")
    println(
        "at once, where the table decides alone: ${measured.atOnce} lines (${percent(measured.atOnce, lines)}), " +
            "the model's passage in ${measured.atOnceAgree} of them (${percent(measured.atOnceAgree, measured.atOnce)})",
    )
    println(
        "then the model, where it has to pick: the model's passage in ${measured.bestAgree} lines " +
            "(${percent(measured.bestAgree, lines)}); a passage shown at once moved in ${measured.moved}",
    )
    println(
        "the model read ${measured.readWithTable} passages with the table (${percent(measured.readWithTable, measured.readWithout)} " +
            "of the ${measured.readWithout} it reads without)",
    )
    println("a search's lines (${"%.1f".format(lines.toDouble() / searches.size)} on average), ms: median, 90th percentile, all together")
    println("  at once, the query's vector with it (a search's first page): ${stats(measured.first)}")
    println("  at once, the query's vector kept (its next pages):           ${stats(measured.quick)}")
    println("  then the model, where it has to pick:                        ${stats(measured.best)}")
    println("  the model alone, without the table (as before):              ${stats(measured.without)}")
    // What the system holds of the file for the searches' table, before a second table maps it again below
    val file = described.file.toFile()
    val resident = residentKb(file.name)
    val tokenizer = HfTokenizer.fromFile(part.tokenizer)
    val all = searches.flatMap { search -> search.lines.flatMap { line -> Passages.split(line).take(MAX_PASSAGES).map(line::substring) } }
    val query = checkNotNull(provider.embedQuery(searches.first().query))
    val piecesStarted = System.nanoTime()
    val pieces = all.map { tokenizer.pieces(OpenModelCleaner.clean(it)) }
    val piecesMillis = millis(piecesStarted)
    val heapBefore = heap()
    val table = PassageTable.open(described.file, part.id, part.dimension)
    val heapOfTable = heap() - heapBefore
    val scoresStarted = System.nanoTime()
    table.scores(query, pieces)
    println(
        "all ${all.size} passages: their pieces ${"%.0f".format(piecesMillis)} ms (${pieces.sumOf { it.size }} pieces), " +
            "weighed by the table ${"%.1f".format(millis(scoresStarted))} ms",
    )
    println(
        "memory: ${heapOfTable / 1024} KB of the heap; of the file's ${file.length() / 1024} KB, " +
            "${resident?.let { "$it KB" } ?: "an unknown part"} mapped in after all the searches",
    )
    provider.close()
    index.toFile().deleteRecursively()
}

private const val WARM_UP = 30
private const val MAX_PASSAGES = 32
private const val NANOS_PER_MILLI = 1e6

private class Measured {
    var atOnce = 0
    var atOnceAgree = 0
    var bestAgree = 0
    var moved = 0
    var readWithTable = 0
    var readWithout = 0
    val first = ArrayList<Double>()
    val quick = ArrayList<Double>()
    val best = ArrayList<Double>()
    val without = ArrayList<Double>()
}

// [searches] through two engines of their own on [provider]'s model, one with its passage table and one without
private fun run(
    searches: List<Search>,
    provider: EmbeddingProvider,
    index: Path,
): Measured {
    val measured = Measured()
    val tabled = Counting(provider, table = true)
    val bare = Counting(provider, table = false)
    IndependentSemanticSearch(index, tabled).use { withTable ->
        IndependentSemanticSearch(index, bare).use { without ->
            for (search in searches) measured.add(search, withTable, without)
        }
    }
    measured.readWithTable = tabled.read
    measured.readWithout = bare.read
    return measured
}

// One search's lines through both engines: at once, then the model, and the model alone
private fun Measured.add(
    search: Search,
    withTable: IndependentSemanticSearch,
    without: IndependentSemanticSearch,
) {
    val firstStarted = System.nanoTime()
    val quick = checkNotNull(withTable.quickPassages(search.query, search.lines))
    first += millis(firstStarted)
    val quickStarted = System.nanoTime()
    withTable.quickPassages(search.query, search.lines)
    this.quick += millis(quickStarted)
    val bestStarted = System.nanoTime()
    val best = checkNotNull(withTable.bestPassages(search.query, search.lines))
    this.best += millis(bestStarted)
    val withoutStarted = System.nanoTime()
    val model = checkNotNull(without.bestPassages(search.query, search.lines))
    this.without += millis(withoutStarted)
    for (i in search.lines.indices) {
        // Every line here is of more than one passage: a passage at once is the table's own
        val shown = quick[i]
        if (shown != null) atOnce++
        if (shown != null && shown == model[i]) atOnceAgree++
        if (best[i] == model[i]) bestAgree++
        if (shown != null && shown != best[i]) moved++
    }
}

// The cases' searches, each with its lines read from the library and cleaned as a results snippet's text is
private fun searches(
    cases: File,
    dbPath: String,
): List<Search> {
    val json = JSONObject(cases.readText())
    val queries = json.getJSONArray("queries")
    val lines = json.getJSONArray("cases")
    val byQuery = LinkedHashMap<Int, ArrayList<Long>>()
    for (i in 0 until lines.length()) {
        val case = lines.getJSONObject(i)
        byQuery.getOrPut(case.getInt("q")) { ArrayList() } += case.getLong("line")
    }
    DriverManager.getConnection("jdbc:sqlite:$dbPath").use { db ->
        db.prepareStatement("SELECT content FROM line WHERE id = ?").use { read ->
            return byQuery.map { (q, ids) ->
                val texts =
                    ids.mapNotNull { id ->
                        read.setLong(1, id)
                        read.executeQuery().use { row -> if (row.next()) SnippetSources.clean(row.getString(1)) else null }
                    }
                Search(queries.getString(q), texts.filter { Passages.split(it).size > 1 })
            }
        }
    }
}

private fun emptyIndex(): Path =
    createTempDirectory("passages-bench").also { dir ->
        FSDirectory.open(dir).use { IndexWriter(it, IndexWriterConfig()).use(IndexWriter::commit) }
    }

private fun heap(): Long {
    repeat(3) { System.gc() }
    return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
}

// How much of the mapped file [name] is in memory, as Linux tells; null elsewhere
private fun residentKb(name: String): Long? {
    val maps = Paths.get("/proc/self/smaps")
    if (!Files.isReadable(maps)) return null
    var inFile = false
    var total = 0L
    var found = false
    for (line in Files.readAllLines(maps)) {
        if (line.firstOrNull()?.isDigit() == true || line.firstOrNull() in 'a'..'f') {
            inFile = line.endsWith("/$name")
            found = found || inFile
        } else if (inFile && line.startsWith("Rss:")) {
            total += line.split(Regex("\\s+"))[1].toLong()
        }
    }
    return total.takeIf { found }
}

private fun millis(start: Long): Double = (System.nanoTime() - start) / NANOS_PER_MILLI

private fun percent(
    part: Int,
    whole: Int,
): String = "%.1f%%".format(100.0 * part / whole.coerceAtLeast(1))

private fun stats(values: List<Double>): String {
    val sorted = values.sorted()
    return "%.1f, %.1f, %.0f".format(sorted[sorted.size / 2], sorted[sorted.size * 9 / 10], sorted.sum())
}
