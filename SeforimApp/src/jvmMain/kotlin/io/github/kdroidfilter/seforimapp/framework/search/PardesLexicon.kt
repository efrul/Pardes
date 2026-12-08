package io.github.kdroidfilter.seforimapp.framework.search

import io.github.kdroidfilter.seforimapp.features.search.semantic.indexDirectory
import io.github.kdroidfilter.seforimapp.logger.infoln
import io.github.kdroidfilter.seforimapp.logger.warnln
import io.github.kdroidfilter.seforimlibrary.search.HebrewTextUtils
import org.apache.lucene.index.DirectoryReader
import org.apache.lucene.index.Term
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/**
 * Pardes's copy of the library's word dictionary (lexical.db), which the regular search reads in its place
 * ([LuceneSearchEngine]'s `dictionaryPath`). It holds the same words and forms, with two fixes and one addition:
 *
 * 1. **No base without forms.** lexical.db (release 20261012193827) has 4,711 bases that no surface points to, and
 *    2,479 of them are spelled like a form of another base (ברכות, הלכות, לאכול, דברים, תפלין). MagicDictionaryIndex
 *    prefers the base spelled like the query word, so such a word got that empty base: no other form at all.
 * 2. **The commonest forms first.** The search keeps a word's first 32 forms, in the order of the surface ids. Here each
 *    base's surfaces are numbered by how many lines of the library's index hold them, so the 32 are the common ones
 *    (שלוש keeps שלש and שלשה, docs/SEARCH_ORDER_ISSUES.md #4). The variants still come after the surfaces.
 * 3. **The defective spellings (כתיב חסר).** A form written with a ו or a י that the library's older texts leave out
 *    (והמחולות for והמחלות) didn't reach them, and a word typed as they write it had no forms at all. Each form's
 *    defective spellings ([defectiveForms]) that some line holds and that the dictionary doesn't have are forms of its
 *    base too, numbered with the others. A spelling the dictionary has, it keeps under its own base: a defective
 *    spelling is often another word (בשורי, my ox, is בשרי, of meat), and joined to another base (an extra base, listed by
 *    its own number) it took over that base's first forms or the word's whole paradigm.
 * 4. **The names of God (שמות ה').** The library writes them censored too, and lexical.db filed the censored spellings
 *    under other words or nowhere: אלקים (in 34,200 lines) became a defective spelling of the name אליקים, ידוד a form
 *    of נדד, and יקוק, אלוקים and אלדים nothing. Here every spelling of the Name and of Elohim ([NAME_GROUPS],
 *    [divineNameForms]) that some line holds is a form of יהוה or אלהים: a censored one wherever lexical.db filed it, a
 *    plain one unless lexical.db filed it under another word (כליי is כלי's). The names' forms get no defective
 *    spellings, as all their spellings are listed: יהוה without its י is הוה (מהוה, כהוה and ובהוה were forms of the
 *    Name), and a censored spelling that had a base of its own left its defective one there (אלדם for אלדים). Their own
 *    spellings ([OWN_SPELLINGS]) come first among their forms, which the search cuts at 32 (ידוד was the Name's 34th),
 *    and their forms with a prefix and a geresh last: the index drops it and reads מה׳ as the word מה, which 2. had made
 *    the Name's first form. ה׳ alone, which it reads as ה, stays: the search reads ה׳ in a query as ה too.
 *
 * Measured on eval-100 and eval-real (lexical side, docs/LEXICON.md): source in the first ten 13 → 16, a good line in the
 * first three 42 → 47 of 153, about 10 ms more per search (real paradigms instead of nothing). The defective spellings,
 * with the hybrid search (docs/fusion-compare/SPELLING.md): 157 source searches, source first / in 3 / in 10
 * 114/145/154 → 115/146/155; eval-real 4 searches better, none worse; the feedback's graded searches, one query worse.
 * The names of God: eval-100 and eval-real as before, and a line that writes אלקים or ידוד found by אלהים or יהוה
 * (docs/KLEI_KODESH_LESSONS.md).
 *
 * Built from lexical.db and the text index when they change (a library install or update), in the background, into
 * [FILE] next to lexical.db; until it is there the search reads lexical.db itself. Written through [LexiconConnection],
 * JDBC's here, so that Pardes for Android, which reads SQLite its own way, compiles this file as it is.
 */
object PardesLexicon {
    const val FILE = "pardes-lexical.db"

    /** Bump when the derivation changes: older files are rebuilt. */
    private const val VERSION = 3
    private const val META = "pardes_meta"

    @Volatile
    private var building: Thread? = null

    /**
     * The dictionary the search should read: [FILE] when it is up to date with [lexical] and [indexDir], else
     * [lexical], with [FILE] then rebuilt in the background. A stale [FILE] is deleted first, so the search never
     * reads one of another library. The search opens its dictionary on its first query and keeps it: a rebuild that
     * ends after that serves from the next start. Asked again while it is built, it gives [FILE] and starts no other.
     */
    @Synchronized
    fun dictionaryFor(
        lexical: Path,
        indexDir: Path,
    ): Path {
        val target = lexical.resolveSibling(FILE)
        if (!Files.isRegularFile(lexical)) return lexical
        val fingerprint = runCatching { fingerprint(lexical, indexDir) }.getOrElse { return lexical }
        if (storedFingerprint(target) == fingerprint || building?.isAlive == true) return target
        runCatching { Files.deleteIfExists(target) }
        building =
            Thread({
                runCatching { build(lexical, indexDir, target, fingerprint) }
                    .onFailure { warnln(it) { "[PardesLexicon] could not build $target; the search keeps lexical.db" } }
            }, "pardes-lexicon").apply {
                isDaemon = true
                // Below the app's own work, which a phone's few cores need (Pardes for Android)
                priority = Thread.MIN_PRIORITY
                start()
            }
        return target
    }

    /**
     * Waits (up to [timeoutMs]) for a rebuild [dictionaryFor] started: the search warm-up calls it before its first
     * query, which opens the dictionary for the whole run.
     */
    fun awaitBuild(timeoutMs: Long) {
        building?.join(timeoutMs)
    }

    /** lexical.db's size and time, and the index's commit: what the file is built from. */
    internal fun fingerprint(
        lexical: Path,
        indexDir: Path,
    ): String {
        // Not Stream.toList, which Android has from 14 only (Pardes for Android)
        val segments = indexDir.listDirectoryEntries("segments_*").map { it.name }.sorted()
        check(segments.isNotEmpty()) { "No index at $indexDir" }
        return "v$VERSION|${Files.size(lexical)}|${Files.getLastModifiedTime(lexical).toMillis()}|${segments.joinToString(",")}"
    }

    internal fun storedFingerprint(target: Path): String? {
        if (!Files.isRegularFile(target)) return null
        return runCatching {
            LexiconConnection.open(target, readOnly = true).use { c ->
                c.rows("SELECT value FROM $META WHERE key = 'fingerprint'") { it.getString(1) }.firstOrNull()
            }
        }.getOrNull()
    }

    /** Writes the fixed copy of [lexical] to [target] (through a temporary file, moved in place when complete). */
    internal fun build(
        lexical: Path,
        indexDir: Path,
        target: Path,
        fingerprint: String,
    ) {
        val started = System.nanoTime()
        val tmp = target.resolveSibling("$FILE.tmp")
        Files.deleteIfExists(tmp)
        try {
            LexiconConnection.open(tmp).use { c ->
                // Attached before the transaction, which SQLite asks
                c.exec("ATTACH DATABASE '${lexical.toAbsolutePath().toString().replace("'", "''")}' AS src")
                val hasExtra = c.hasTable("src", "surface_extra_base")
                c.begin()
                c.exec(SCHEMA)
                // Surface ids, each base's surfaces by their lines in the index, the defective spellings it lacks among them
                val surfaces =
                    DirectoryReader
                        .open(indexDirectory(indexDir))
                        .use { reader -> c.surfaces(reader) }
                        .sortedWith(compareBy<Surface> { it.base }.thenBy { it.place }.thenByDescending { it.lines }.thenBy { it.id })
                // Each surface's new id and its base, which a name of God may have changed (4. above)
                c.exec("CREATE TEMP TABLE smap (old INTEGER PRIMARY KEY, new INTEGER NOT NULL, base INTEGER NOT NULL)")
                c.insert("INSERT INTO smap VALUES (?, ?, ?)", surfaces.asSequence().mapIndexed { i, s -> arrayOf(s.id, i + 1L, s.base) })
                c.exec("CREATE INDEX smap_base ON smap(base)")
                val extraBases = if (hasExtra) " OR EXISTS (SELECT 1 FROM src.surface_extra_base e WHERE e.base_id = b.id)" else ""
                c.exec(
                    "INSERT INTO base SELECT b.id, b.value FROM src.base b " +
                        "WHERE EXISTS (SELECT 1 FROM smap m WHERE m.base = b.id)$extraBases",
                )
                c.exec(
                    "INSERT INTO surface SELECT m.new, s.value, m.base, NULL FROM src.surface s JOIN smap m ON m.old = s.id ORDER BY m.new",
                )
                c.insertSpellings(surfaces)
                c.exec("INSERT INTO variant SELECT id, value FROM src.variant")
                c.exec(
                    "INSERT INTO surface_variant SELECT m.new, sv.variant_id FROM src.surface_variant sv " +
                        "JOIN smap m ON m.old = sv.surface_id ORDER BY m.new, sv.variant_id",
                )
                if (hasExtra) {
                    c.exec(
                        "INSERT INTO surface_extra_base SELECT m.new, e.base_id FROM src.surface_extra_base e " +
                            "JOIN smap m ON m.old = e.surface_id ORDER BY m.new, e.base_id",
                    )
                }
                c.exec(INDEXES)
                c.insert("INSERT INTO $META VALUES ('fingerprint', ?)", sequenceOf(arrayOf(fingerprint)))
                c.commit()
                c.exec("DETACH DATABASE src")
                c.exec("ANALYZE")
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            infoln { "[PardesLexicon] built $target in ${(System.nanoTime() - started) / 1_000_000} ms" }
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    /**
     * A surface of the copy: its id in lexical.db (past them for an added spelling), its base, its lines in the index and
     * its place among its base's forms.
     */
    private class Surface(
        val id: Long,
        val base: Long,
        val lines: Int,
        val spelling: String? = null,
        val place: Place = Place.COMMON,
    )

    /**
     * Where a form stands among its base's, before their lines: a name's own spellings first, its forms with a prefix and
     * a geresh last (4. above).
     */
    private enum class Place { OWN, COMMON, LAST }

    /**
     * lexical.db's surfaces with their lines in the index, the spellings of the names of God (4. above) as surfaces of
     * their bases, and the defective spellings ([defectiveForms]) of each other surface that some line holds and the
     * dictionary doesn't have, as surfaces of its base.
     */
    private fun LexiconConnection.surfaces(reader: DirectoryReader): List<Surface> {
        val rows = rows("SELECT id, base_id, value FROM src.surface") { Triple(it.getLong(1), it.getLong(2), it.getString(3) ?: "") }
        val terms = rows.map { HebrewTextUtils.normalizeHebrew(it.third) }
        // The terms the dictionary has, and those already looked for
        val seen = terms.toHashSet()
        val names = rows("SELECT value, id FROM src.base WHERE value IN (?, ?)", NAME, ELOHIM) { it.getString(1) to it.getLong(2) }.toMap()
        val out =
            rows.mapIndexedTo(ArrayList(rows.size)) { i, (id, base, value) ->
                val place =
                    when {
                        base !in names.values -> Place.COMMON
                        terms[i] in OWN_TERMS -> Place.OWN
                        GERESH in value && terms[i].length > 1 -> Place.LAST
                        else -> Place.COMMON
                    }
                Surface(id, base, reader.lines(value), place = place)
            }
        var next = (rows.maxOfOrNull { it.first } ?: 0L) + 1
        // The names first, so that no other word takes one of their spellings for its own defective one
        val at = terms.indices.groupBy { terms[it] }
        for ((form, name) in divineNameForms()) {
            val base = names[name.base] ?: continue
            val term = HebrewTextUtils.normalizeHebrew(form)
            val place = if (term in OWN_TERMS) Place.OWN else Place.COMMON
            val known = at[term]
            if (known == null) {
                if (!seen.add(term)) continue
                val lines = reader.lines(form)
                if (lines > 0) out += Surface(next++, base, lines, form, place)
            } else if (name.censored) {
                // A censored spelling is a name's wherever lexical.db filed it; a plain one stays with another word
                for (i in known) out[i] = Surface(out[i].id, base, out[i].lines, place = place)
            }
        }
        // Each form's base as the names left it
        for (i in rows.indices) {
            val base = out[i].base
            if (base in names.values) continue
            for (form in defectiveForms(rows[i].third)) {
                if (!seen.add(HebrewTextUtils.normalizeHebrew(form))) continue
                val lines = reader.lines(form)
                if (lines > 0) out += Surface(next++, base, lines, form)
            }
        }
        return out
    }

    /** How many lines of the index hold [value], in the index's letters; none for a value of several words. */
    private fun DirectoryReader.lines(value: String): Int {
        val term = HebrewTextUtils.normalizeHebrew(value)
        return if (term.isEmpty() || term.contains(' ')) 0 else docFreq(Term("text", term))
    }

    /** The added spellings among [surfaces], numbered by their place in it, as forms of their bases. */
    private fun LexiconConnection.insertSpellings(surfaces: List<Surface>) {
        val spellings =
            surfaces.asSequence().withIndex().mapNotNull { (i, surface) ->
                surface.spelling?.let { arrayOf<Any>(i + 1L, it, surface.base) }
            }
        insert("INSERT INTO surface VALUES (?, ?, ?, NULL)", spellings)
    }

    /** At most this many ו and as many י left out of one word ([defectiveForms]). */
    private const val MAX_LEFT_OUT = 3

    /** The ו and י a word may lose are looked for in its first this many runs of them ([defectiveForms]). */
    private const val MAX_RUNS = 10

    /**
     * The defective spellings of [word]: an inner ו or י left out, one from each run of them, never the first letter nor
     * the last nor one right before a final ה (מצוה keeps its ו), up to [MAX_LEFT_OUT] ו and as many י at once, and at
     * least three letters left. The deletions of Otzaria's generate_spelling_variations (otzaria_search_engine, MIT).
     */
    internal fun defectiveForms(word: String): List<String> {
        val at = omissible(word)
        val letters = word.count { it in 'א'..'ת' }
        return (1 until (1 shl at.size))
            .mapNotNull { mask ->
                val left = at.filterIndexed { p, _ -> mask and (1 shl p) != 0 }
                val tooMany = left.count { word[it] == 'ו' } > MAX_LEFT_OUT || left.count { word[it] == 'י' } > MAX_LEFT_OUT
                if (tooMany || letters - left.size < 3) null else word.filterIndexed { idx, _ -> idx !in left }
            }.distinct()
    }

    /**
     * The places of the ו and י [word] may lose ([defectiveForms]): in each run of one of them, its first letter that is
     * neither the word's first nor its last, unless it stands right before a final ה.
     */
    private fun omissible(word: String): List<Int> {
        val at = ArrayList<Int>()
        var i = 0
        while (i < word.length && at.size < MAX_RUNS) {
            var j = i + 1
            if (word[i] == 'ו' || word[i] == 'י') {
                while (j < word.length && word[j] == word[i]) j++
                (i until j)
                    .firstOrNull { it > 0 && it + 1 < word.length }
                    ?.takeUnless { it + 2 == word.length && word.last() == 'ה' }
                    ?.let { at += it }
            }
            i = j
        }
        return at
    }

    /** The bases the names of God are forms of (4. above), as lexical.db names them. */
    private const val NAME = "יהוה"
    private const val ELOHIM = "אלהים"

    /** A spelling of a name of God ([divineNameForms]): its base, and whether it is a censored one. */
    internal data class DivineName(
        val base: String,
        val censored: Boolean,
    )

    /** Spellings of a name of God that take the same prefixes: one letter of [prefixes] or two ([twoPrefixes]). */
    private class NameGroup(
        val words: List<String>,
        val base: String,
        val censored: Boolean,
        val prefixes: String,
        val twoPrefixes: Boolean = true,
    )

    /**
     * The names' own spellings, first among their forms (4. above): the search keeps a word's first 32, and the Name's
     * forms with a prefix (לה', מה', וה') and Elohim's with a suffix (אלהיך, אלהינו) had left ידוד and אלוקים out of them.
     */
    private val OWN_SPELLINGS =
        listOf("יהוה", "ה'", "יי", "ידוד", "יקוק", "ידו\"ד", "יקו\"ק", "אלהים", "אלקים", "אלוהים", "אלוקים", "אלדים", "להים")
    private val OWN_TERMS = OWN_SPELLINGS.mapTo(HashSet()) { HebrewTextUtils.normalizeHebrew(it) }

    /** The geresh, which the index drops: a name's form with a prefix written with it is another word there (מה׳ is מה). */
    private const val GERESH = '\u05F3'

    private val ELOHIM_SUFFIXES = listOf("", "ם", "ך", "נו", "כם", "הם", "ו", "ה", "הן", "כן")

    private fun elohim(vararg stems: String): List<String> = stems.flatMap { stem -> ELOHIM_SUFFIXES.map { stem + it } }

    /**
     * The names of God: the rule of Otzaria and Klei Kodesh (Otzaria's smart_query.rs, MIT), narrowed where the
     * library showed it reaching other words. The Name takes no ה (an article), and יי takes one letter, not כ: two
     * make other words (שמיי, בליי, הויי), and כיי is כי האי. Elohim's stems take its suffixes and up to two letters.
     */
    private val NAME_GROUPS =
        listOf(
            NameGroup(listOf("יהוה"), NAME, censored = false, prefixes = "ובכלמש"),
            NameGroup(listOf("יי"), NAME, censored = false, prefixes = "ובלמש", twoPrefixes = false),
            NameGroup(listOf("יקוק", "ידוד", "יקו\"ק", "ידו\"ד"), NAME, censored = true, prefixes = "ובכלמש"),
            NameGroup(elohim("אלהי", "אלוהי"), ELOHIM, censored = false, prefixes = "ובכלמשה"),
            NameGroup(elohim("אלקי", "אלוקי") + "אלדים", ELOHIM, censored = true, prefixes = "ובכלמשה"),
            // What א-להים and א-להינו leave after the hyphen, which splits them into two words
            NameGroup(listOf("להים", "להינו"), ELOHIM, censored = true, prefixes = ""),
        )

    /**
     * Every spelling of the names of God ([NAME_GROUPS]) with its base, but those that end in שידוד (robbery): ש is a
     * prefix of the Name, and שידוד another word.
     */
    internal fun divineNameForms(): Map<String, DivineName> {
        val forms = LinkedHashMap<String, DivineName>()
        for (group in NAME_GROUPS) {
            val one = group.prefixes.map { it.toString() }
            val prefixes = listOf("") + one + if (group.twoPrefixes) one.flatMap { a -> one.map { a + it } } else emptyList()
            for (word in group.words) {
                for (prefix in prefixes) {
                    val form = prefix + word
                    if (!form.endsWith("שידוד")) forms.putIfAbsent(form, DivineName(group.base, group.censored))
                }
            }
        }
        return forms
    }

    private fun LexiconConnection.hasTable(
        schema: String,
        name: String,
    ): Boolean = rows("SELECT 1 FROM $schema.sqlite_master WHERE type = 'table' AND name = ?", name) { true }.isNotEmpty()

    // The tables and indexes MagicDictionaryIndex reads, as lexical.db declares them
    private const val SCHEMA = """
        CREATE TABLE base (id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, value TEXT NOT NULL UNIQUE);
        CREATE TABLE surface (id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, value TEXT NOT NULL UNIQUE,
            base_id INTEGER NOT NULL REFERENCES base(id), notes TEXT);
        CREATE TABLE variant (id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, value TEXT NOT NULL UNIQUE);
        CREATE TABLE surface_variant (surface_id INTEGER NOT NULL, variant_id INTEGER NOT NULL,
            PRIMARY KEY (surface_id, variant_id));
        CREATE TABLE surface_extra_base (surface_id INTEGER NOT NULL, base_id INTEGER NOT NULL,
            PRIMARY KEY (surface_id, base_id));
        CREATE TABLE $META (key TEXT PRIMARY KEY, value TEXT NOT NULL)
    """

    private const val INDEXES = """
        CREATE INDEX surface_base_id_index ON surface(base_id);
        CREATE INDEX surface_variant_variant_id_index ON surface_variant(variant_id);
        CREATE INDEX surface_extra_base_base_id_index ON surface_extra_base(base_id)
    """
}
