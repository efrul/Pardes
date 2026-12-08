package io.github.kdroidfilter.seforimapp.framework.search

import io.github.kdroidfilter.seforimlibrary.search.HebrewTextUtils
import io.github.kdroidfilter.seforimlibrary.search.MagicDictionaryIndex
import org.apache.lucene.analysis.standard.StandardAnalyzer
import org.apache.lucene.document.Document
import org.apache.lucene.document.Field
import org.apache.lucene.document.TextField
import org.apache.lucene.index.IndexWriter
import org.apache.lucene.index.IndexWriterConfig
import org.apache.lucene.store.FSDirectory
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PardesLexiconTest {
    private val dir: Path = Files.createTempDirectory("pardes-lexicon")
    private val lexical: Path = dir.resolve("lexical.db")
    private val index: Path = dir.resolve("seforim.db.lucene")

    /** The tables and index of lexical.db that MagicDictionaryIndex reads. */
    private val schema =
        listOf(
            "CREATE TABLE base (id INTEGER PRIMARY KEY, value TEXT NOT NULL UNIQUE)",
            "CREATE TABLE surface (id INTEGER PRIMARY KEY, value TEXT NOT NULL UNIQUE, base_id INTEGER NOT NULL, notes TEXT)",
            "CREATE TABLE variant (id INTEGER PRIMARY KEY, value TEXT NOT NULL UNIQUE)",
            "CREATE TABLE surface_variant (surface_id INTEGER NOT NULL, variant_id INTEGER NOT NULL, PRIMARY KEY (surface_id, variant_id))",
            "CREATE TABLE surface_extra_base (surface_id INTEGER NOT NULL, base_id INTEGER NOT NULL, PRIMARY KEY (surface_id, base_id))",
            "CREATE INDEX surface_base_id_index ON surface(base_id)",
        )

    /** ברכה with three forms, and ברכות also as a base without forms, as lexical.db has it. */
    private fun library() {
        DriverManager.getConnection("jdbc:sqlite:$lexical").use { c ->
            c.createStatement().use { st ->
                (
                    schema +
                        listOf(
                            "INSERT INTO base VALUES (1, 'ברכה'), (2, 'ברכות')",
                            "INSERT INTO surface VALUES (1, 'ברכות', 1, NULL), (2, 'בברכה', 1, NULL), (3, 'ברכה', 1, NULL)",
                            "INSERT INTO variant VALUES (1, 'וברכות')",
                            "INSERT INTO surface_variant VALUES (1, 1)",
                        )
                ).forEach { st.execute(it) }
            }
        }
        // ברכה in three lines, בברכה in two, ברכות in one
        IndexWriter(FSDirectory.open(index), IndexWriterConfig(StandardAnalyzer())).use { w ->
            listOf("ברכה", "ברכה", "ברכה בברכה", "בברכה", "ברכות").forEach { text ->
                w.addDocument(Document().apply { add(TextField("text", text, Field.Store.NO)) })
            }
        }
    }

    private fun forms(
        dictionary: Path,
        word: String,
    ): List<String> = MagicDictionaryIndex.load(HebrewTextUtils::normalizeHebrew, dictionary)!!.expansionFor(word)!!.surface

    @Test
    fun emptyBaseDroppedAndCommonestFormsFirst() {
        library()
        // lexical.db: the empty base ברכות wins, and the word has no other form
        assertEquals(listOf("ברכות"), forms(lexical, "ברכות"))

        val fixed = PardesLexicon.dictionaryFor(lexical, index)
        PardesLexicon.awaitBuild(60_000)
        assertEquals(dir.resolve(PardesLexicon.FILE), fixed)
        assertEquals(listOf("ברכה", "בברכה", "ברכות", "וברכות"), forms(fixed, "ברכות"))
        // Up to date: kept
        assertEquals(fixed, PardesLexicon.dictionaryFor(lexical, index))
    }

    @Test
    fun rebuiltWhenTheLibraryChanges() {
        library()
        PardesLexicon.dictionaryFor(lexical, index)
        PardesLexicon.awaitBuild(60_000)
        val before = PardesLexicon.storedFingerprint(dir.resolve(PardesLexicon.FILE))
        DriverManager.getConnection("jdbc:sqlite:$lexical").use { c ->
            c.createStatement().use { it.execute("INSERT INTO surface VALUES (4, 'לברכה', 1, NULL)") }
        }
        Files.setLastModifiedTime(
            lexical,
            java.nio.file.attribute.FileTime
                .fromMillis(System.currentTimeMillis() + 5_000),
        )
        PardesLexicon.dictionaryFor(lexical, index)
        PardesLexicon.awaitBuild(60_000)
        assertNotEquals(before, PardesLexicon.storedFingerprint(dir.resolve(PardesLexicon.FILE)))
        assertEquals("ברכה", forms(dir.resolve(PardesLexicon.FILE), "לברכה").first())
    }

    @Test
    fun defectiveFormsLeaveOutAnInnerVavOrYod() {
        // Each inner ו or י, and both: the index keeps those some line holds
        assertEquals(listOf("עשרנים", "עשרונם", "עשרנם"), PardesLexicon.defectiveForms("עשרונים"))
        assertEquals(listOf("גדר"), PardesLexicon.defectiveForms("גודר"))
        // One letter of a run, never the first letter of the word
        assertEquals(listOf("וחיב"), PardesLexicon.defectiveForms("וחייב"))
        assertEquals(listOf("והמחלות", "והמחולת", "והמחלת"), PardesLexicon.defectiveForms("והמחולות"))
        // Not right before a final ה, and three letters stay
        assertEquals(emptyList(), PardesLexicon.defectiveForms("מצוה"))
        assertEquals(emptyList(), PardesLexicon.defectiveForms("קול"))
    }

    /**
     * עשרון (two forms) and גודר, and גדר as a base of its own; the lines hold the defective spellings, in the index's
     * letters (final letters as their base form, as the library's index).
     */
    private fun spellingLibrary() {
        DriverManager.getConnection("jdbc:sqlite:$lexical").use { c ->
            c.createStatement().use { st ->
                (
                    schema +
                        listOf(
                            "INSERT INTO base VALUES (1, 'עשרון'), (2, 'גודר'), (3, 'גדר')",
                            "INSERT INTO surface VALUES (1, 'עשרון', 1, NULL), (2, 'עשרונים', 1, NULL), (3, 'גודר', 2, NULL), " +
                                "(4, 'גודרים', 2, NULL), (5, 'גדר', 3, NULL)",
                        )
                ).forEach { st.execute(it) }
            }
        }
        IndexWriter(FSDirectory.open(index), IndexWriterConfig(StandardAnalyzer())).use { w ->
            listOf("שני עשרנים", "עשרנים", "עשרון אחד", "גדר", "גודר גדר").forEach { text ->
                w.addDocument(Document().apply { add(TextField("text", HebrewTextUtils.normalizeHebrew(text), Field.Store.NO)) })
            }
        }
    }

    @Test
    fun defectiveSpellingsTheLinesHoldAreFormsOfTheBase() {
        spellingLibrary()
        val fixed = PardesLexicon.dictionaryFor(lexical, index)
        PardesLexicon.awaitBuild(60_000)
        // A new form, numbered with the others by its lines; עשרונים, which no line holds, after them (the forms come in
        // the index's letters)
        assertEquals(listOf("עשרנימ", "עשרונ", "עשרונימ"), forms(fixed, "עשרונים"))
        // and the word typed as the lines write it gets its base's forms
        assertEquals(listOf("עשרנימ", "עשרונ", "עשרונימ"), forms(fixed, "עשרנים"))
        // A spelling the dictionary has stays with its own base: גדר isn't a form of גודר, nor the reverse
        assertEquals(listOf("גודר", "גודרימ"), forms(fixed, "גודר"))
        assertEquals(listOf("גדר"), forms(fixed, "גדר"))
    }

    @Test
    fun theNamesOfGodTakePrefixesThatMakeNoOtherWord() {
        val forms = PardesLexicon.divineNameForms()
        // The censored spellings with their prefixes and suffixes, and a plain one with prefixes lexical.db lacks
        assertEquals(PardesLexicon.DivineName("אלהים", censored = true), forms["והאלקים"])
        assertEquals(PardesLexicon.DivineName("אלהים", censored = true), forms["לאלוקינו"])
        assertEquals(PardesLexicon.DivineName("יהוה", censored = true), forms["ליקו\"ק"])
        assertEquals(PardesLexicon.DivineName("אלהים", censored = false), forms["שהאלהים"])
        assertEquals(PardesLexicon.DivineName("יהוה", censored = false), forms["שיי"])
        // Not robbery, nor כי האי, nor two letters before יי, nor the article before the Name
        listOf("שידוד", "בשידוד", "כיי", "שמיי", "בליי", "היי", "הבידוד", "היהוה").forEach { assertEquals(null, forms[it], it) }
    }

    /**
     * The Name with a form of its own that loses its י (מיהוה), Elohim, the name אליקים, ידוד as lexical.db files it
     * (under נדד), אלדים as a base of its own, and כליי, a form of כלי; the lines hold the censored spellings, and אלדם,
     * which reads as אלדים without its י.
     */
    private fun namesLibrary() {
        DriverManager.getConnection("jdbc:sqlite:$lexical").use { c ->
            c.createStatement().use { st ->
                (
                    schema +
                        listOf(
                            "INSERT INTO base VALUES (1, 'יהוה'), (2, 'אלהים'), (3, 'אליקים'), (4, 'נדד'), (5, 'אלדים'), (6, 'כלי')",
                            "INSERT INTO surface VALUES (1, 'יהוה', 1, NULL), (2, 'מיהוה', 1, NULL), (3, 'אלהים', 2, NULL), " +
                                "(4, 'האלהים', 2, NULL), (5, 'אליקים', 3, NULL), (6, 'נדד', 4, NULL), (7, 'ידוד', 4, NULL), " +
                                "(8, 'אלדים', 5, NULL), (9, 'כלי', 6, NULL), (10, 'כליי', 6, NULL)",
                        )
                ).forEach { st.execute(it) }
            }
        }
        IndexWriter(FSDirectory.open(index), IndexWriterConfig(StandardAnalyzer())).use { w ->
            listOf(
                "ויאמר אלקים",
                "אלקים אלהים",
                "האלקים",
                "אליקים",
                "ידוד",
                "יקוק",
                "יקו\"ק",
                "מהוה",
                "אלדים",
                "אלדם",
                "כליי",
                "שידוד",
                "וירא א-להים",
            ).forEach { text ->
                w.addDocument(Document().apply { add(TextField("text", HebrewTextUtils.normalizeHebrew(text), Field.Store.NO)) })
            }
        }
    }

    @Test
    fun theNamesOfGodAreFormsOfTheirBasesWhateverTheirSpelling() {
        namesLibrary()
        val fixed = PardesLexicon.dictionaryFor(lexical, index)
        PardesLexicon.awaitBuild(60_000)
        // Elohim reaches its censored spellings, and what א-להים leaves after the hyphen; אלקים is no longer אליקים
        val elohim = forms(fixed, "אלהים")
        assertTrue(elohim.containsAll(listOf("אלקימ", "האלקימ", "אלדימ", "להימ")), elohim.toString())
        assertEquals(elohim, forms(fixed, "אלקים"))
        assertEquals(elohim, forms(fixed, "אלדים"))
        // A name's forms get no defective spellings, which would keep אלדים a base of its own
        assertFalse("אלדמ" in elohim, elohim.toString())
        assertFalse("אלקימ" in forms(fixed, "אליקים"))
        // The Name reaches ידוד (no longer נדד's) and יקוק, and no longer הוה's forms
        val name = forms(fixed, "יהוה")
        assertTrue(name.containsAll(listOf("ידוד", "יקוק", "יקו\"ק")), name.toString())
        assertFalse("מהוה" in name || "שידוד" in name || "כליי" in name, name.toString())
        assertEquals(name, forms(fixed, "ידוד"))
        assertFalse("ידוד" in forms(fixed, "נדד"))
        // A plain spelling lexical.db files under another word stays there
        assertEquals(listOf("כלי", "כליי"), forms(fixed, "כליי").sorted())
    }

    /**
     * The Name, with forms in more lines than ידוד: לה', מה׳, which the index reads as the word מה, and ה׳, which it reads
     * as ה; ידוד under נדד.
     */
    private fun orderLibrary() {
        DriverManager.getConnection("jdbc:sqlite:$lexical").use { c ->
            c.createStatement().use { st ->
                (
                    schema +
                        listOf(
                            "INSERT INTO base VALUES (1, 'יהוה'), (2, 'נדד')",
                            "INSERT INTO surface VALUES (1, 'יהוה', 1, NULL), (2, 'לה''', 1, NULL), (3, 'מה׳', 1, NULL), " +
                                "(4, 'ה׳', 1, NULL), (5, 'נדד', 2, NULL), (6, 'ידוד', 2, NULL)",
                        )
                ).forEach { st.execute(it) }
            }
        }
        IndexWriter(FSDirectory.open(index), IndexWriterConfig(StandardAnalyzer())).use { w ->
            listOf("לה'", "לה'", "לה'", "מה זה", "מה זה", "מה זה", "מה זה", "ה׳ אחד", "ה׳ אחד", "ידוד", "יהוה", "יהוה").forEach { text ->
                w.addDocument(Document().apply { add(TextField("text", HebrewTextUtils.normalizeHebrew(text), Field.Store.NO)) })
            }
        }
    }

    @Test
    fun theNamesOwnSpellingsComeFirstAndTheirFormsWithAGereshLast() {
        orderLibrary()
        val fixed = PardesLexicon.dictionaryFor(lexical, index)
        PardesLexicon.awaitBuild(60_000)
        // The own spellings first, by their lines (יהוה in two, ידוד in one), the other forms after them by theirs (ה׳ is
        // ה in two), and מה׳, which the index reads as מה (in four lines), last: the search keeps a word's first 32
        assertEquals(listOf("יהוה", "ידוד", "לה'", "ה", "מה"), forms(fixed, "יהוה"))
    }
}
