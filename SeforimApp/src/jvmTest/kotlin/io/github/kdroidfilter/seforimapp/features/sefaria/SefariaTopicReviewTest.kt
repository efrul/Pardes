package io.github.kdroidfilter.seforimapp.features.sefaria

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SefariaTopicReviewTest {
    private fun rows(vararg rows: List<String>) = rows.asSequence().map { it.joinToString("\t") }

    private val rows =
        rows(
            listOf("T", "1", "תפילה", "תפלה", ""),
            listOf("T", "2", "פמיניזם", "", "תיאור"),
            listOf("T", "3", "נושא חדש", "", ""),
            listOf("T", "4", "אלוהים", "אלקים|הקב\"ה", ""),
            listOf("O", "1", "0"),
            listOf("O", "2", "1"),
            listOf("R", "1", "related", "2"),
            listOf("R", "3", "under", "1"),
            listOf("R", "4", "related", "1"),
            listOf("A", "1", "ברכות ב., א", "1", "1"),
            listOf("A", "2", "ברכות ב., א", "2", "1"),
            listOf("A", "3", "ברכות ב., ב", "1", "1"),
        )

    private val review =
        SefariaTopicReview(
            kept = mapOf("תפילה" to "תפילה", "פמיניזם" to "פמיניזם", "אלוהים" to "אלקים"),
            leftOut = setOf("פמיניזם"),
        )

    @Test
    fun `a topic left out or not reviewed goes with its lines, its root and its relations`() {
        assertEquals(
            listOf(
                "T\t1\tתפילה\tתפלה\t",
                "T\t4\tאלקים\tאלוהים|הקב\"ה\t",
                "O\t1\t0",
                "R\t4\trelated\t1",
                "A\t1\tברכות ב., א\t1\t1",
            ),
            review.keep(rows).toList(),
        )
        // A name in both lists is left out, and one in neither waits for a reviewer
        assertEquals(listOf("נושא חדש"), review.unreviewed(rows))
    }

    @Test
    fun `the lists are read without their comments, a name that starts with a hash kept`() {
        val dir = createTempDirectory("topic-review").toFile()
        File(dir, SefariaTopicReview.KEPT_FILE).writeText("# הערה\n#\nתפילה\nאלוהים = אלקים\n\n")
        File(dir, SefariaTopicReview.LEFT_OUT_FILE).writeText("# קבוצה\n#גםאני\n")
        val read = assertNotNull(SefariaTopicReview.read(dir))
        assertEquals(mapOf("תפילה" to "תפילה", "אלוהים" to "אלקים"), read.kept)
        assertEquals(setOf("#גםאני"), read.leftOut)
        dir.deleteRecursively()
    }

    @Test
    fun `the repository's review names every topic of its data once, and no other`() {
        val review = assertNotNull(SefariaTopicReview.read(SefariaPackBuilder.repositoryData))
        val topics = SefariaPackBuilder.read(File(SefariaPackBuilder.repositoryData, "topics.tsv.gz"))
        val unreviewed = review.unreviewed(topics)
        assertTrue(
            unreviewed.isEmpty(),
            "Topics of Sefaria's in neither ${SefariaTopicReview.KEPT_FILE} nor ${SefariaTopicReview.LEFT_OUT_FILE}: $unreviewed",
        )
        assertEquals(emptySet(), review.kept.keys intersect review.leftOut)
        val names =
            topics
                .map { it.split('\t') }
                .filter { it[0] == "T" }
                .map { it[2] }
                .toSet()
        assertEquals(emptySet(), (review.kept.keys + review.leftOut) - names)
    }
}
