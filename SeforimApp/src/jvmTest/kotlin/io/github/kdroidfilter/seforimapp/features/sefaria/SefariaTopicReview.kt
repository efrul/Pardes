package io.github.kdroidfilter.seforimapp.features.sefaria

import java.io.File

/**
 * Which of Sefaria's topics Pardes's pack keeps, the user's decision of 2026-12-04 (docs/DESKTOP_STAGE3_PLAN.md ›
 * 103–110): the ones [kept] names, each under the name shown there, and never one [leftOut] names. A topic neither
 * names, one that a new export of Sefaria's brings, stays out until a reviewer puts it in one of them ([unreviewed]).
 * A topic left out takes with it its lines, its place among the roots and its relations to the others.
 */
internal class SefariaTopicReview(
    val kept: Map<String, String>,
    val leftOut: Set<String>,
) {
    /** The names of the topics in topics.tsv.gz's [rows] that neither list has. */
    fun unreviewed(rows: Sequence<String>): List<String> =
        rows
            .map { it.split('\t') }
            .filter { it[0] == "T" && it[2] !in kept && it[2] !in leftOut }
            .map { it[2] }
            .distinct()
            .toList()

    /** topics.tsv.gz's [rows] with the topics kept alone, each under its name shown. */
    fun keep(rows: Sequence<String>): Sequence<String> {
        val all = rows.map { it.split('\t') }.toList()
        val out = all.filter { it[0] == "T" && (it[2] !in kept || it[2] in leftOut) }.map { it[1] }.toSet()
        return all.asSequence().mapNotNull { f ->
            when (f[0]) {
                "T" -> if (f[1] in out) null else shown(f)
                "O", "A" -> f.takeUnless { f[1] in out }
                "R" -> f.takeUnless { f[1] in out || f[3] in out }
                else -> f
            }?.joinToString("\t")
        }
    }

    // A topic's row under its name shown, Sefaria's name then one of its others, which the search finds
    private fun shown(f: List<String>): List<String> {
        val name = kept.getValue(f[2])
        if (name == f[2]) return f
        val others = (listOf(f[2]) + f.getOrElse(3) { "" }.split('|')).filter { it.isNotEmpty() && it != name }
        return listOf(f[0], f[1], name, others.joinToString("|")) + f.drop(4)
    }

    companion object {
        const val KEPT_FILE = "topics-kept.txt"
        const val LEFT_OUT_FILE = "topics-left-out.txt"

        /** The review in [dir], null when it has none: every topic kept, as with the tests' own rows. */
        fun read(dir: File): SefariaTopicReview? {
            val kept = File(dir, KEPT_FILE).takeIf { it.isFile } ?: return null
            val leftOut = File(dir, LEFT_OUT_FILE).takeIf { it.isFile } ?: return null
            return SefariaTopicReview(
                kept = names(kept).associate { it.substringBefore(" = ") to it.substringAfter(" = ") },
                leftOut = names(leftOut).toSet(),
            )
        }

        // A list's names: its lines but the blank ones and the comments ("# "; a topic's name may start with #)
        private fun names(file: File): List<String> =
            file.readLines().map(String::trim).filter { it.isNotEmpty() && it != "#" && !it.startsWith("# ") }
    }
}
