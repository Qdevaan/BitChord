package com.music.bitchord.personal

import java.net.URLDecoder

/** One measured pair of headphones on AutoEq's list. */
data class Headphones(val name: String, val by: String, val path: String)

/**
 * Reads and searches the list of headphones the AutoEq project has corrections
 * for (github.com/jaakkopasanen/AutoEq, MIT licence).
 */
class HeadphoneList(index: String) {
    val all: List<Headphones> = index.lineSequence().mapNotNull { line ->
        ENTRY.matchEntire(line.trim())?.let { (name, path, by) -> Headphones(name, by, path) }
    }.toList()

    /** Those with every word of [query] in their name, the closest first. */
    fun find(query: String, most: Int = 40): List<Headphones> {
        val words = query.lowercase().split(SEPARATORS).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return all.filter { entry -> entry.name.lowercase().let { name -> words.all { it in name } } }
            // The shortest name that fits is the plainest answer; between several of one pair, the measurers known best lead.
            .sortedWith(compareBy({ it.name.length }, { it.name }, { rank(it.by) }))
            .take(most)
    }

    private fun rank(by: String): Int = KNOWN.indexOfFirst { by.startsWith(it, ignoreCase = true) }.let { if (it < 0) KNOWN.size else it }

    private operator fun MatchResult.component1() = groupValues[1]
    private operator fun MatchResult.component2() = groupValues[2]
    private operator fun MatchResult.component3() = groupValues[3]

    companion object {
        private val ENTRY = Regex("""- \[(.+)]\(\./(.+)\) by (.+)""")
        private val SEPARATORS = Regex("""[\s,/]+""")
        private val KNOWN = listOf("oratory1990", "crinacle", "Rtings", "Innerfidelity")

        /** The address of an entry's filters, under the list's own folder. */
        fun curvePath(entry: Headphones): String {
            // The file is called after its folder, whose name may differ from the one billed.
            val folder = URLDecoder.decode(entry.path.substringAfterLast('/').replace("+", "%2B"), "UTF-8")
            val file = "$folder ParametricEQ.txt"
            return entry.path + "/" + file.map { char ->
                if (char.isLetterOrDigit() && char.code < 128 || char in "-_.~()'!*") char.toString() else percent(char)
            }.joinToString("")
        }

        private fun percent(char: Char): String =
            char.toString().toByteArray().joinToString("") { "%" + "%02X".format(it.toInt() and 0xFF) }
    }
}
