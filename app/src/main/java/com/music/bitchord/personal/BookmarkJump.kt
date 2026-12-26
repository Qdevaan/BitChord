package com.music.bitchord.personal

/** A place in a song asked for before the song is playing; taken once, when it is. */
object BookmarkJump {
    private var asked: Pair<String, Long>? = null

    fun request(id: String, ms: Long) {
        asked = id to ms
    }

    /** The place asked for in [id], if it was the song asked for. Any other song forgets it. */
    fun take(id: String?): Long? = asked?.also { asked = null }?.takeIf { it.first == id }?.second
}
