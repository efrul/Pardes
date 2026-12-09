package io.github.kdroidfilter.seforimapp.features.sefaria.sages

import io.github.kdroidfilter.seforimapp.features.biographies.Biographies
import io.github.kdroidfilter.seforimapp.features.biographies.BiographiesBundle
import io.github.kdroidfilter.seforimapp.features.biographies.Biography
import io.github.kdroidfilter.seforimapp.features.biographies.BiographyEra
import io.github.kdroidfilter.seforimapp.features.biographies.BiographyPerson
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaDb
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaPackBuilder
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaSages
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Made-up persons of Sefaria's and cards of abaye's, as one in the persons' tool (People.kt)
class PeopleTest {
    private val sageRows =
        listOf(
            listOf("P", "10", "רבי עקיבא", "", "", "T3", ""),
            listOf("P", "14", "רבי עקיבה", "", "", "T3", ""),
            listOf("P", "11", "רבי מאיר", "", "", "T4", ""),
            listOf("P", "12", "ר' יהושע", "רבי יהושע בן חנניה", "", "T2", ""),
            listOf("P", "13", "רבי טרפון", "", "", "T3", ""),
            listOf("P", "15", "רב", "", "", "A1", ""),
            listOf("W", "20", "רבן גמליאל", "11|12"),
            listOf("R", "12", "taught", "10"),
            listOf("R", "13", "taught", "14"),
            listOf("R", "10", "taught", "11"),
            listOf("M", "ברכות ב., א", "10", "רבי עקיבא"),
            listOf("M", "ברכות ג., ב", "10", "רבי עקיבא"),
            listOf("M", "ברכות ד., א", "14", "רבי עקיבה"),
            listOf("M", "ברכות ב., א", "11", "רבי מאיר"),
        ).asSequence().map { it.joinToString("\t") }

    // The review's matching: both spellings of רבי עקיבא are c1, רב a repeat abaye writes of Q305760, ר' יהושע a card the
    // bundle has not
    private val matched =
        mapOf(
            ("רבי עקיבא" to "T3") to "c1",
            ("רבי עקיבה" to "T3") to "c1",
            ("רב" to "A1") to "sh-304",
            ("ר' יהושע" to "T2") to "c9",
        )

    private fun sages(withCards: Boolean = true): SefariaSages {
        val file = File.createTempFile("sefaria", ".db").apply { deleteOnExit() }
        SefariaPackBuilder.build(file, sages = sageRows, cards = matched)
        if (!withCards) {
            DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
                connection.createStatement().use { it.execute("DROP TABLE sage_card") }
            }
        }
        return SefariaSages.read(assertNotNull(SefariaDb.open(file)))
    }

    private val biographies =
        Biographies(
            BiographiesBundle(
                format = Biographies.FORMAT,
                version = Biographies.VERSION,
                eras = listOf(BiographyEra("tannaim", "תנאים"), BiographyEra("amoraim", "אמוראים"), BiographyEra("rishonim", "ראשונים")),
                entries =
                    listOf(
                        Biography(
                            id = "c1",
                            era = "tannaim",
                            name = "רבי עקיבא (או: עקיבא בן יוסף)",
                            teachers = listOf(BiographyPerson("רבי יהושע בן חנניה"), BiographyPerson("נחום איש גם זו")),
                            students = listOf(BiographyPerson("רבי מאיר", ref = "c2")),
                        ),
                        Biography(id = "c2", era = "tannaim", name = "רבי מאיר"),
                        Biography(id = "Q305760", era = "amoraim", name = "רב"),
                        Biography(id = "sh-304", era = "amoraim", name = "רב (אבא אריכא)"),
                        Biography(id = "c3", era = "rishonim", name = "רש\"י"),
                    ),
            ),
        )

    private val people = People(sages(), biographies)

    @Test
    fun `a person is its card with each of Sefaria's persons the pack says are it, the others Sefaria's own`() {
        val akiva = assertNotNull(people.find("c:c1"))
        assertEquals(listOf(10, 14), akiva.sages.map { it.id }.sorted())
        assertEquals("רבי עקיבא", akiva.name)
        // Its places are those of both, the most mentioned first
        assertEquals(3, akiva.places)
        assertEquals(listOf("c:c1", "s:11"), people.persons.take(2).map { it.key })
        // A card the bundle has not leaves Sefaria's person its own
        assertNull(people.find("s:12")?.card)
        assertEquals("tannaim", people.find("s:12")?.era)
        // No person twice
        assertEquals(
            people.persons.size,
            people.persons
                .map { it.key }
                .distinct()
                .size,
        )
    }

    @Test
    fun `a card abaye writes twice is one person, with the persons of both`() {
        assertEquals("c:Q305760", people.find("c:sh-304")?.key)
        assertEquals("Q305760", people.of(15)?.card?.id)
        assertTrue(people.persons.none { it.card?.id == "sh-304" })
    }

    @Test
    fun `a key finds its person, and a person of Sefaria's with a card is its card's`() {
        assertEquals("c:c1", people.find(People.keyOf(10))?.key)
        assertEquals("c:c1", people.find(People.keyOf(14))?.key)
        assertEquals("c:c3", people.find(People.keyOfCard("c3"))?.key)
        assertNull(people.find("x"))
        // A name Sefaria could not tell between persons has a key of its own, which no person is
        assertEquals(20, People.sageOf(People.keyOf(20)))
        assertNull(people.find(People.keyOf(20)))
        assertNull(People.sageOf("c:c1"))
    }

    @Test
    fun `the persons around are the card's, named ones Sefaria's of their name, then Sefaria's others, none twice`() {
        val akiva = assertNotNull(people.find("c:c1"))
        // רבי יהושע בן חנניה, named without a card, is Sefaria's teacher of that other name (ר' יהושע); רבי טרפון taught its
        // other spelling
        val teachers = people.around(akiva, Around.TEACHERS)
        assertEquals(listOf("רבי יהושע בן חנניה", "נחום איש גם זו", "רבי טרפון"), teachers.map { it.name })
        assertEquals(listOf("s:12", null, "s:13"), teachers.map { it.person?.key })
        // רבי מאיר is the card's, and Sefaria's person of that name not listed again
        assertEquals(listOf("c:c2"), people.around(akiva, Around.STUDENTS).map { it.person?.key })
        assertTrue(people.around(akiva, Around.GROUPS).isEmpty())
    }

    @Test
    fun `a person is found by any of its names, abaye's or Sefaria's, and its other spellings shown`() {
        assertEquals("c:c1", people.search("רבי עקיבה", 5).firstOrNull()?.key)
        assertEquals("c:c1", people.search("עקיבא בן יוסף", 5).firstOrNull()?.key)
        assertEquals(listOf("רבי עקיבה"), people.alsoNamed(assertNotNull(people.find("c:c1"))))
    }

    @Test
    fun `the eras are abaye's, Sefaria's persons in them by their generations`() {
        assertEquals(listOf("tannaim", "amoraim", "rishonim"), people.eras.map { it.first.key })
        val tannaim =
            people.eras
                .first()
                .second
                .map { it.key }
        assertTrue(tannaim.containsAll(listOf("c:c1", "c:c2", "s:11", "s:12", "s:13")))
    }

    @Test
    fun `a pack before 3 shows Sefaria's persons alone until it is updated, and without it the cards alone`() {
        // A pack before 3 carries neither abaye's cards nor which of Sefaria's persons they are
        val waiting = People(sages(withCards = false), null)
        assertTrue(waiting.waitsForPack)
        assertNull(waiting.biographies)
        assertTrue(waiting.persons.all { it.card == null })
        assertTrue(waiting.eras.isEmpty())
        // Cards that no matching tells the persons of are not shown, rather than a person twice
        val unmatched = People(sages(withCards = false), biographies)
        assertTrue(unmatched.waitsForPack)
        assertNull(unmatched.biographies)
        val cardsAlone = People(null, biographies)
        assertFalse(cardsAlone.waitsForPack)
        assertEquals(listOf("c:c1", "c:c2", "c:Q305760", "c:c3"), cardsAlone.persons.map { it.key })
        assertTrue(cardsAlone.persons.all { it.places == 0 && it.sages.isEmpty() })
    }
}
