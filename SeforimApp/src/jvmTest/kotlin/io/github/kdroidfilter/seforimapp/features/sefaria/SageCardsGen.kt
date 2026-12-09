package io.github.kdroidfilter.seforimapp.features.sefaria

import io.github.kdroidfilter.seforimapp.features.biographies.Biographies
import java.io.File
import java.util.Locale
import kotlin.test.Test

/**
 * sefaria-data/sage-cards.tsv (SageCards) written again, from sages.tsv.gz, the review's decisions and abaye's bundle
 * that BIOGRAPHIES_FILE names (biographies-app.json.gz of his release), when it names one; nothing otherwise. Run after a
 * new export of Sefaria's, a new release of abaye's or a change of the decisions, and review the file's changes.
 */
class SageCardsGen {
    @Test
    fun `the persons' cards written again`() {
        val bundle = System.getenv("BIOGRAPHIES_FILE")?.let(::File) ?: return
        val biographies = checkNotNull(Biographies.parse(bundle.readBytes())) { "$bundle is not abaye's bundle" }
        val dir = SefariaPackBuilder.repositoryData
        val sages = SefariaPackBuilder.read(File(dir, "sages.tsv.gz")).toList()
        val persons = SageCards.persons(sages.asSequence())
        val rows =
            SageCards.match(
                persons,
                SageCards.around(sages.asSequence()),
                biographies.bundle.entries,
                SageCards.decisions(File(dir, SageCards.DECISIONS_FILE)),
            )
        // How many of the persons have a card, and how many of the mentions are theirs
        val mentions =
            sages
                .map { it.split('\t') }
                .filter { it[0] == "M" }
                .groupingBy { it[2].toInt() }
                .eachCount()
        val withCard = rows.filter { it.card != null }.map { it.name to it.generation }.toSet()
        val linked = persons.filter { (it.name to it.generation) in withCard }
        val share = String.format(Locale.ROOT, "%.1f", 100.0 * linked.sumOf { mentions[it.id] ?: 0 } / mentions.values.sum())
        val release = biographies.bundle.release ?: biographies.bundle.built
        File(dir, SageCards.FILE).writeText(SageCards.write(rows, header(release, "${linked.size}", "${persons.size}", share)))
        rows.groupingBy { it.how }.eachCount().forEach { (how, count) -> println("$how: $count") }
        println("${linked.size} of ${persons.size} persons have a card, $share% of the mentions")
    }

    // The file's comment: what it is, how it is written, its counts and abaye's credit
    private fun header(
        release: String,
        linked: String,
        persons: String,
        share: String,
    ): String =
        """
        |# Which of abaye's biographies (Toldot Gedolei Yisrael, his release $release) each person of Sefaria's
        |# (sages.tsv.gz) is: the Sefaria pack's sage_card table, by which the app shows a person and its card as one.
        |# Written by SageCardsGen (SageCards.kt) from sages.tsv.gz, abaye's bundle and the review's decisions
        |# (sage-cards-decisions.tsv): change those and write it again, not this file. A row: a person's name and generation
        |# as sages.tsv.gz has them, the card's id ("-" for none) and name, and the rule that found it. $linked of Sefaria's
        |# $persons persons have a card, $share% of the mentions.
        |#
        |# איזה כרטיס של abaye (תולדות גדולי ישראל, גרסה $release) הוא כל אחד מהאישים של ספריא (sages.tsv.gz): הטבלה
        |# sage_card בחבילת ספריא, שלפיה התוכנה מראה אדם וכרטיס שלו כאחד. SageCardsGen כותב את הקובץ מתוך sages.tsv.gz,
        |# החבילה של abaye והחלטות הבודק (sage-cards-decisions.tsv): משנים אותם וכותבים אותו מחדש, לא את הקובץ הזה. בכל
        |# שורה: שם ודור כפי שהם ב-sages.tsv.gz, המזהה של הכרטיס ("-" כשאין) ושמו, והכלל שמצא אותו. ל-$linked מתוך $persons
        |# האישים של ספריא יש כרטיס, $share% מהאזכורים. הביוגרפיות נערכו ע״י abaye.
        |#
        |# The columns: name, generation, card, card's name, how.
        |
        """.trimMargin()
}
