import io.github.kdroidfilter.seforimapp.features.search.semantic.HybridSearchEngine
import io.github.kdroidfilter.seforimapp.features.search.semantic.IndependentSemanticSearch
import io.github.kdroidfilter.seforimapp.framework.search.LongQuerySearchEngine
import io.github.kdroidfilter.seforimapp.framework.search.PardesLexicon
import io.github.kdroidfilter.seforimlibrary.search.LineHit
import io.github.kdroidfilter.seforimlibrary.search.LuceneSearchEngine
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Path
import java.sql.DriverManager
import java.util.Properties

// The Lucene trial (docs/lucene-10.6/README.md): the same searches through the app's own engines, built once with each
// Lucene (build.sh), every stage timed. The whole list runs -Dab.rounds times (2 by default): the lists are the last
// round's, the timings every round's. compare.py then sets two runs side by side.
//
// args: seforim.db, searches.tsv (id, query, kind, scopeId, ext: make_searches.py), out.jsonl
// kind: auto (base books when the words find any there, else all books, as the app), all, book or cat (scopeId).
// Each line of out.jsonl: the hybrid search's first two pages of 25, the words' first 150 and the meaning's first 150,
// each a list of [lineId, score]; the words' total; the errors, by stage; and the timings, in ms.
fun main(args: Array<String>): Unit =
    runBlocking {
        co.touchlab.kermit.Logger.setMinSeverity(co.touchlab.kermit.Severity.Warn)
        val rounds = System.getProperty("ab.rounds", "2").toInt()
        System.err.println("lucene ${org.apache.lucene.util.Version.LATEST}, java ${Runtime.version()}, rounds $rounds")
        val db = Path.of(args[0])
        val indexPath = Path.of("$db.lucene")
        val tOpen = System.nanoTime()
        val dictionary = PardesLexicon.dictionaryFor(indexPath.resolveSibling("lexical.db"), indexPath)
        PardesLexicon.awaitBuild(30 * 60_000L)
        val lexical = LongQuerySearchEngine(LuceneSearchEngine(indexPath, null, dictionaryPath = dictionary))
        val con = DriverManager.getConnection("jdbc:sqlite:$db", Properties().apply { put("open_mode", "1") })
        val st = con.prepareStatement("SELECT l.bookId, l.lineIndex, l.content, b.title FROM line l JOIN book b ON b.id = l.bookId WHERE l.id = ?")

        fun hit(lineId: Long): LineHit? =
            synchronized(st) {
                st.setLong(1, lineId)
                st.executeQuery().use { rs ->
                    if (!rs.next()) return null
                    LineHit(rs.getLong(1), rs.getString(4), lineId, rs.getInt(2), "", 0f, rs.getString(3))
                }
            }

        fun booksUnder(categoryId: Long): List<Long> =
            con.prepareStatement(
                "WITH RECURSIVE sub(id) AS (SELECT ? UNION ALL SELECT c.id FROM category c JOIN sub ON c.parentId = sub.id) " +
                    "SELECT b.id FROM book b WHERE b.categoryId IN (SELECT id FROM sub) ORDER BY b.id",
            ).use { ps ->
                ps.setLong(1, categoryId)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getLong(1)) } }
            }

        val hybrid: SearchEngine = HybridSearchEngine(lexical, indexPath) { lineId, _ -> hit(lineId) }
        val dense = IndependentSemanticSearch.open(indexPath) ?: error("no model or vector index next to $indexPath")
        hybrid.warmUp()
        System.err.println("opened in ${(System.nanoTime() - tOpen) / 1_000_000} ms")

        fun ids(hits: List<LineHit>) = JSONArray(hits.map { JSONArray().put(it.lineId).put(it.score.toDouble()) })
        fun ms(t0: Long) = (System.nanoTime() - t0) / 1_000_000.0

        val searches = File(args[1]).readLines().drop(1).filter { it.isNotBlank() }.map { it.split('\t') }
        val timings = HashMap<String, JSONArray>()
        val last = HashMap<String, JSONObject>()
        for (round in 1..rounds) {
            val tRound = System.nanoTime()
            for ((id, query, kind, scopeIdText, _) in searches) {
                val scopeId = scopeIdText.toLongOrNull()
                val errors = JSONObject()
                val bookIds: List<Long>? =
                    when (kind) {
                        "book" -> listOf(scopeId!!)
                        "cat" -> booksUnder(scopeId!!)
                        else -> null
                    }
                var t = System.nanoTime()
                val baseTotal =
                    if (kind == "auto") {
                        runCatching { lexical.computeFacets(query, 5, baseBookOnly = true)?.totalHits ?: 0L }
                            .getOrElse { errors.put("facets", it.javaClass.simpleName); 0L }
                    } else {
                        null
                    }
                val baseFacetsMs = ms(t)
                val scope =
                    when (kind) {
                        "book" -> "book"
                        "cat" -> "cat"
                        "all" -> "all"
                        else -> if (baseTotal!! > 0) "base" else "fallback"
                    }
                val baseOnly = scope == "base"
                t = System.nanoTime()
                val hyb =
                    runCatching {
                        hybrid.openSession(query, 5, bookIds = bookIds, baseBookOnly = baseOnly)?.use { s ->
                            (s.nextPage(25, snippets = false)?.hits.orEmpty()) + (s.nextPage(25, snippets = false)?.hits.orEmpty())
                        }.orEmpty()
                    }.getOrElse { errors.put("hybrid", it.javaClass.simpleName); emptyList() }
                val hybMs = ms(t)
                t = System.nanoTime()
                val lexCand =
                    runCatching {
                        lexical.openSession(query, 5, bookIds = bookIds, baseBookOnly = baseOnly)?.use { it.nextPage(150, snippets = false)?.hits }.orEmpty()
                    }.getOrElse { errors.put("lexical", it.javaClass.simpleName); emptyList() }
                val lexMs = ms(t)
                t = System.nanoTime()
                val lexTotal =
                    runCatching { lexical.computeFacets(query, 5, bookIds = bookIds, baseBookOnly = baseOnly)?.totalHits ?: 0L }
                        .getOrElse { errors.put("facets2", it.javaClass.simpleName); 0L }
                val facetsMs = ms(t)
                t = System.nanoTime()
                val denseCand =
                    runCatching { dense.search(query, 150, baseOnly, bookIds) }
                        .getOrElse { errors.put("dense", it.javaClass.simpleName); emptyList() }
                val denseMs = ms(t)
                timings.getOrPut(id) { JSONArray() }.put(
                    JSONObject().put("round", round).put("baseFacetsMs", baseFacetsMs).put("hybMs", hybMs)
                        .put("lexMs", lexMs).put("facetsMs", facetsMs).put("denseMs", denseMs),
                )
                last[id] =
                    JSONObject()
                        .put("id", id)
                        .put("query", query)
                        .put("kind", kind)
                        .put("scopeId", scopeId ?: JSONObject.NULL)
                        .put("scope", scope)
                        .put("baseTotal", baseTotal ?: JSONObject.NULL)
                        .put("lexTotal", lexTotal)
                        .put("errors", errors)
                        .put("hybrid", ids(hyb))
                        .put("lexCand", ids(lexCand))
                        .put("denseCand", JSONArray(denseCand.map { JSONArray().put(it.lineId).put(it.score.toDouble()) }))
            }
            System.err.println("round $round: ${searches.size} searches in ${(System.nanoTime() - tRound) / 1_000_000} ms")
        }
        File(args[2]).bufferedWriter().use { out ->
            for ((id, _, _, _, _) in searches) {
                out.write(last.getValue(id).put("timings", timings.getValue(id)).toString())
                out.newLine()
            }
        }
        hybrid.close()
        dense.close()
    }
