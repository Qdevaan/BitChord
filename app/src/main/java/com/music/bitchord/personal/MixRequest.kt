package com.music.bitchord.personal

import java.util.Locale

/** What a mix is to be, however it was asked for. */
data class MixRequest(
    val minutes: Int = DEFAULT_MINUTES,
    /** Artists to build it around, as they are written in the history. */
    val artists: List<String> = emptyList(),
    /** Artists named with "no" or "without". */
    val without: List<String> = emptyList(),
    /** 1980 for "80s". */
    val decade: Int? = null,
    /** 0 for all new to the listener, 1 for all known. */
    val familiar: Float = 0.5f,
    val clean: Boolean = false,
    /** What is left once the rest has been understood: moods, genres, occasions. */
    val words: String = "",
) {
    /** What to search for, or null when the artists say it all. */
    val query: String?
        get() = listOfNotNull(words.takeIf { it.isNotBlank() }, decade?.let { "${it % 100}s".padStart(3, '0') })
            .joinToString(" ").takeIf { it.isNotBlank() }

    companion object {
        const val DEFAULT_MINUTES = 60

        /**
         * Reads a sentence like "45 minutes of calm piano, no Einaudi". Nothing
         * leaves the phone for this: it is a list of rules, and [known] artists.
         */
        fun parse(text: String, known: Collection<String>): MixRequest {
            var rest = " " + text.lowercase(Locale.ROOT).replace(PUNCTUATION, " ").replace(SPACES, " ").trim() + " "
            fun take(pattern: Regex): MatchResult? =
                pattern.find(rest)?.also { rest = rest.replaceRange(it.range, " ") }

            var minutes = 0
            take(HALF_HOUR)?.let { minutes += 30 }
            take(HOURS)?.let { found ->
                val count = found.groupValues[1]
                minutes += when (count) {
                    "an", "a", "one" -> 60
                    "two" -> 120
                    "three" -> 180
                    else -> ((count.toFloatOrNull() ?: 1f) * 60).toInt()
                }
            }
            take(MINUTES)?.let { minutes += it.groupValues[1].toInt() }
            if (minutes == 0) take(SONGS)?.let { minutes = (it.groupValues[1].toInt() * 3.5f).toInt() }

            val clean = take(CLEAN) != null
            val decade = take(DECADE)?.groupValues?.get(1)?.toInt()?.let { digits ->
                if (digits >= 100) digits else if (digits < 30) 2000 + digits else 1900 + digits
            }

            val artists = ArrayList<String>()
            val without = ArrayList<String>()
            known.filter { it.length > 1 }.sortedByDescending { it.length }.forEach { name ->
                val bare = name.lowercase(Locale.ROOT).replace(PUNCTUATION, " ").replace(SPACES, " ").trim()
                if (bare.isEmpty()) return@forEach
                val at = rest.indexOf(" $bare ")
                if (at < 0) return@forEach
                val banned = NOT_BEFORE.containsMatchIn(rest.substring(0, at + 1))
                // A one-word name that is also an everyday word has to be introduced.
                if (!banned && bare in EVERYDAY && !NAMED_BEFORE.containsMatchIn(rest.substring(0, at + 1))) return@forEach
                if (banned) without += name else artists += name
                rest = rest.replaceFirst(" $bare ", " ")
                if (banned) rest = rest.replace(LONE_NOT, " ")
            }

            val familiar = when {
                take(NEW_TO_ME) != null -> 0.1f
                take(KNOWN_TO_ME) != null -> 0.9f
                else -> 0.5f
            }
            val words = rest.trim().split(' ').filter { it.isNotEmpty() && it !in FILLER }.joinToString(" ")
            return MixRequest(
                minutes = if (minutes == 0) DEFAULT_MINUTES else minutes.coerceIn(10, 600),
                artists = artists,
                without = without,
                decade = decade,
                familiar = familiar,
                clean = clean,
                words = words,
            )
        }

        private val PUNCTUATION = Regex("""[^\p{L}\p{N}.\-+/ ]+|(?<!\d)\.|\.(?!\d)""")
        private val SPACES = Regex("""\s+""")
        private val HALF_HOUR = Regex(""" (?:and )?(?:a )?half (?:an )?hour """)
        private val HOURS = Regex(""" (an|a|one|two|three|\d+(?:\.\d+)?)[ -]?(?:hours?|hrs?|h) """)
        private val MINUTES = Regex(""" (\d{1,3})[ -]?(?:minutes?|mins?|m) """)
        private val SONGS = Regex(""" (\d{1,3}) (?:songs?|tracks?|tunes?) """)
        private val DECADE = Regex(""" (?:the )?((?:19|20)?\d0) ?s(?: music)? """)
        private val CLEAN = Regex(""" (?:no explicit(?: songs| lyrics)?|no swearing|clean|kid friendly|without swearing) """)
        private val NEW_TO_ME = Regex(""" (?:(?:something |songs |music )?new(?: to me)?|i(?: ha)?ve never heard|i don t know|discover(?:y)?) """)
        private val KNOWN_TO_ME = Regex(""" (?:my favou?rites?|favou?rites?|i know|i love|i like|familiar) """)
        private val NOT_BEFORE = Regex(""" (?:no|without|not|except|but no) $""")
        private val NAMED_BEFORE = Regex(""" (?:by|like|from|and|with|of) $""")
        private val LONE_NOT = Regex(""" (?:no|without|not|except|but no) (?= *$)""")

        /** Names that are also ordinary words, so "sleep music" isn't taken for the band. */
        private val EVERYDAY = setOf(
            "sleep", "love", "air", "focus", "rain", "yes", "future", "happy", "party", "gym", "dance", "piano",
            "rock", "pop", "jazz", "live", "music", "songs", "morning", "summer", "winter", "energy", "drive", "home",
            "garbage", "heart", "eve", "kiss", "queen", "boston", "chicago", "train", "bread", "free", "pink", "usher",
        )
        private val FILLER = setOf(
            "a", "an", "the", "of", "for", "to", "me", "my", "i", "some", "with", "and", "in", "on", "by", "like", "from",
            "music", "songs", "song", "tracks", "playlist", "mix", "make", "play", "give", "please", "want", "that", "is",
            "are", "it", "no", "but", "something", "while", "when", "at", "stuff", "s", "m", "need", "let", "lets", "us",
            "minutes", "hour", "hours", "long", "without",
        )
    }
}
