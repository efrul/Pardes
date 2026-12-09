package io.github.kdroidfilter.seforimapp.features.sefaria

import io.github.kdroidfilter.seforimapp.features.biographies.Biography
import io.github.kdroidfilter.seforimapp.features.biographies.BiographyPerson
import io.github.kdroidfilter.seforimapp.features.biographies.BiographySource
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SageCardsTest {
    private fun card(
        id: String,
        era: String,
        name: String,
        generation: String? = null,
        wiki: String? = null,
        students: List<BiographyPerson> = emptyList(),
    ) = Biography(
        id = id,
        era = era,
        name = name,
        generation = generation,
        students = students,
        sources = listOfNotNull(wiki?.let { BiographySource(credit = "wikipedia", url = WIKIPEDIA + it) }),
    )

    private fun person(
        id: Int,
        name: String,
        generation: String = "",
        others: List<String> = emptyList(),
        wiki: String = "",
    ) = SageCards.Person(id, name, others, generation, if (wiki.isEmpty()) "" else WIKIPEDIA + wiki)

    // Made-up cards and persons, each rule's
    private val cards =
        listOf(
            card("c1", "tannaim", "רבי עקיבא", "תנא בדור השלישי", "רבי_עקיבא", listOf(BiographyPerson("רבי אלעזר", ref = "c9"))),
            card("c4", "tannaim", "רבי טרפון", "תנא בדור השלישי"),
            card("c5", "amoraim", "רב הונא", "אמורא בבל בדור השני"),
            card("c6", "amoraim", "רב הונא", "אמורא בבל בדור השלישי", "רב_הונא_(אמורא)"),
            card("c7", "amoraim", "רב שמואל בר יצחק", "אמורא בבל בדור השלישי"),
            card("c8", "mikra", "יוסף בן יעקב"),
            card("c9", "tannaim", "רבי אלעזר בן שמוע", "תנא בדור הרביעי"),
            card("c10", "tannaim", "רבי יוסי", "תנא בדור הרביעי"),
            card("c11", "rishonim", "רבי עקיבא איגר"),
        )

    private val persons =
        listOf(
            person(1, "ר' עקיבא בן יוסף", "T3", wiki = "רבי_עקיבא"),
            person(2, "רבי טרפון", "T3", wiki = "רבי_טרפון_(תנא)"),
            person(3, "רב הונא", "A2"),
            person(4, "רב שמואל בר רב יצחק", "A3"),
            person(5, "יוסף", wiki = "יוסף"),
            person(6, "רבי אלעזר", "T3"),
            person(7, "רב הונא", "T2"),
            person(8, "רבי יוסי בן חלפתא", "T4", others = listOf("רבי יוסי")),
        )

    private val around = mapOf(1 to listOf(6), 6 to listOf(1))

    private fun matched(decisions: Map<Pair<String, String>, String> = emptyMap()) =
        SageCards.match(persons, around, cards, decisions).associate { it.name to (it.card?.id to it.how) }

    @Test
    fun `names are compared as both sides write them`() {
        assertEquals("רבי יהושע בר לוי", SageCards.norm("ר' יְהוֹשֻׁעַ בֶּן לֵוִי"))
        assertEquals("רבי אבא בר רבי חייא", SageCards.norm("רבי אבא בריה דרבי חייא"))
        assertEquals("רבי שמעון בר זומא", SageCards.norm("רבי שמעון בן־זומא‎"))
        assertEquals("רבי מאיר", SageCards.norm("רבי מאיר (או: רבי מיאשה)"))
        assertEquals("רב שמואל בר יצחק", SageCards.spelled("רב שמואל בר רב יצחק"))
        assertEquals("רבי חיה", SageCards.spelled("רבי חייה"))
        assertEquals("חזקיה בר אחז", SageCards.spelled("חזקיהו בן אחז"))
    }

    @Test
    fun `a card's generations are read after the word for generation alone`() {
        assertEquals(setOf(2, 3), SageCards.generations(card("a", "amoraim", "א", "אמורא בבל בדור השני והשלישי")))
        assertEquals(setOf(4, 5), SageCards.generations(card("b", "tannaim", "ב", "תנא, מהדור הרביעי או החמישי")))
        assertEquals(emptySet(), SageCards.generations(card("c", "zugot", "ג", "בימי הבית השני")))
    }

    @Test
    fun `each rule finds its person's card, of the person's era and generation`() {
        // The Tanna רב הונא gets no Amora's card, nor רבי יוסי בן חלפתא the card of his shorter other name
        assertEquals(
            mapOf(
                "ר' עקיבא בן יוסף" to ("c1" to "wiki"),
                "רבי טרפון" to ("c4" to "page"),
                "רב הונא" to ("c5" to "name, generation"),
                "רב שמואל בר רב יצחק" to ("c7" to "spelling"),
                "יוסף" to ("c8" to "mikra"),
                "רבי אלעזר" to ("c9" to "relation"),
            ),
            matched(),
        )
    }

    @Test
    fun `the review's decisions go over the rules`() {
        val decided = matched(mapOf(("רבי אלעזר" to "T3") to SageCards.NONE, ("רבי יוסי בן חלפתא" to "T4") to "c10"))
        assertEquals(null to "decided", decided["רבי אלעזר"])
        assertEquals("c10" to "decided", decided["רבי יוסי בן חלפתא"])
        // A card of another era is no card of theirs
        assertFailsWith<IllegalStateException> { matched(mapOf(("רבי טרפון" to "T3") to "c11")) }
    }

    @Test
    fun `persons of one name and generation are one row, which a decision gives a card when the rules give two`() {
        val twice = persons + person(9, "רבי טרפון", "T3")
        assertEquals(listOf("c4"), SageCards.match(twice, around, cards, emptyMap()).filter { it.name == "רבי טרפון" }.map { it.card?.id })
        val other = persons + person(9, "רב הונא", "A2", wiki = "רב_הונא_(אמורא)")
        assertFailsWith<IllegalStateException> { SageCards.match(other, around, cards, emptyMap()) }
        val decided = SageCards.match(other, around, cards, mapOf(("רב הונא" to "A2") to "c6"))
        assertEquals(listOf("c6"), decided.filter { it.name == "רב הונא" }.map { it.card?.id })
    }

    @Test
    fun `the file is read back, its persons without a card left out`() {
        val dir = createTempDirectory("sage-cards").toFile()
        val file = File(dir, SageCards.FILE)
        val rows = SageCards.match(persons, around, cards, mapOf(("רבי אלעזר" to "T3") to SageCards.NONE))
        file.writeText(SageCards.write(rows, "# הערה\n#\n"))
        val read = SageCards.read(file)
        assertEquals("c1", read["ר' עקיבא בן יוסף" to "T3"])
        assertEquals(setOf("c1", "c4", "c5", "c7", "c8"), read.values.toSet())
        assertEquals(SageCards.NONE, SageCards.decisions(file)["רבי אלעזר" to "T3"])
        dir.deleteRecursively()
    }

    @Test
    fun `the repository's file names persons of its data once each, as its review decides`() {
        val dir = SefariaPackBuilder.repositoryData
        val persons = SageCards.persons(SefariaPackBuilder.read(File(dir, "sages.tsv.gz"))).map { it.name to it.generation }.toSet()
        // Its rows, those of no card too, by name and generation
        val rows = SageCards.decisions(File(dir, SageCards.FILE))
        assertEquals(File(dir, SageCards.FILE).readLines().count { it.isNotBlank() && !it.startsWith("#") }, rows.size)
        val missing = rows.keys - persons
        assertTrue(missing.isEmpty(), "Persons Sefaria's data has not, write ${SageCards.FILE} again (SageCardsGen): $missing")
        SageCards.decisions(File(dir, SageCards.DECISIONS_FILE)).forEach { (person, card) ->
            assertEquals(card, rows[person], "${SageCards.FILE} is not as ${SageCards.DECISIONS_FILE} decides for $person")
        }
    }

    private companion object {
        const val WIKIPEDIA = "https://he.wikipedia.org/wiki/"
    }
}
