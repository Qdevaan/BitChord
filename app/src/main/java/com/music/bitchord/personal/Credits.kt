package com.music.bitchord.personal

import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.stats.ListeningStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

/** Another recording this one has to do with. */
data class RelatedSong(val title: String, val artist: String)

/** Who made a song and what it is made of, as the MusicBrainz community has written it down. */
data class SongCredits(
    /** Names by what they did, in the order they should be read. */
    val people: List<Pair<String, List<String>>>,
    val samples: List<RelatedSong> = emptyList(),
    val sampledBy: List<RelatedSong> = emptyList(),
    /** Whether it is somebody else's song, sung again. */
    val isCover: Boolean = false,
) {
    val isEmpty: Boolean get() = people.isEmpty() && samples.isEmpty() && sampledBy.isEmpty()
}

object Credits {
    private val json = Json { ignoreUnknownKeys = true }

    /** Looks [song] up. Sends its title and lead artist, and nothing about who asks. */
    suspend fun of(song: Song): Result<SongCredits?> = withContext(Dispatchers.IO) {
        runCatching {
            val artist = ListeningStats.primaryArtist(song.artist) ?: song.artist
            val query = "recording:\"${song.title.plain()}\" AND artist:\"${artist.quoted()}\""
            val found = get("recording?fmt=json&limit=15&query=" + URLEncoder.encode(query, "UTF-8"))
            val ids = candidates(found, song.durationMillis())
            var best: SongCredits? = null
            for (id in ids.take(2)) {
                // MusicBrainz asks for no more than one question a second.
                delay(1_100)
                val credits = read(get("recording/$id?fmt=json&inc=artist-credits+artist-rels+recording-rels+work-rels+work-level-rels"))
                if (!credits.isEmpty) {
                    best = credits
                    break
                }
            }
            best
        }
    }

    private suspend fun get(path: String): JsonObject {
        repeat(4) { attempt ->
            val text = Http.client.newCall(
                Request.Builder().url("https://musicbrainz.org/ws/2/$path").header("User-Agent", "MusicPlayer/1.0 (Android)").build(),
            ).execute().use { response ->
                // 503 is how it says "a moment, please".
                if (response.code == 503) null else if (response.isSuccessful) response.body?.string() else throw IOException("HTTP ${response.code}")
            }
            if (text != null) return parse(text)
            delay(1_500L * (attempt + 1))
        }
        throw IOException("MusicBrainz is busy")
    }

    internal fun parse(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    /** The recordings found, the one on most releases first: the one people know. */
    internal fun candidates(found: JsonObject, lengthMs: Long): List<String> = found.list("recordings")
        .filter { (it.long("score") ?: 0) >= 85 }
        .sortedWith(
            compareBy<JsonObject> { entry ->
                val length = entry.long("length")
                // Twelve seconds out is another version, not another master.
                if (lengthMs > 0 && length != null && abs(length - lengthMs) > 12_000) 1 else 0
            }.thenByDescending { it.list("releases").size },
        )
        .mapNotNull { it.text("id") }

    internal fun read(recording: JsonObject): SongCredits {
        val people = LinkedHashMap<String, LinkedHashSet<String>>()
        fun credit(role: String, name: String?) {
            if (name != null) people.getOrPut(role) { LinkedHashSet() }.add(name)
        }
        val samples = ArrayList<RelatedSong>()
        val sampledBy = ArrayList<RelatedSong>()
        var cover = false
        recording.list("relations").forEach { relation ->
            val type = relation.text("type").orEmpty()
            val attributes = (relation["attributes"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            when (relation.text("target-type")) {
                "artist" -> {
                    val name = (relation["artist"] as? JsonObject)?.text("name")
                    if (type in PLAYED) {
                        credit(attributes.firstOrNull { it != "additional" && it != "guest" && it != "solo" } ?: type, name)
                    } else if (type !in LEFT_OUT) {
                        credit(type, name)
                    }
                }
                "work" -> {
                    if ("cover" in attributes) cover = true
                    (relation["work"] as? JsonObject)?.list("relations").orEmpty().forEach { made ->
                        if (made.text("type") in WROTE) credit(made.text("type")!!, (made["artist"] as? JsonObject)?.text("name"))
                    }
                }
                "recording" -> if (type == "samples material") {
                    val other = relation["recording"] as? JsonObject ?: return@forEach
                    val song = RelatedSong(
                        other.text("title") ?: return@forEach,
                        other.list("artist-credit").joinToString("") { it.text("name").orEmpty() + it.text("joinphrase").orEmpty() },
                    )
                    if (relation.text("direction") == "backward") sampledBy += song else samples += song
                }
            }
        }
        val order = WROTE + "producer"
        return SongCredits(
            people = people.entries
                .sortedBy { (role, _) -> order.indexOf(role).let { if (it < 0) order.size else it } }
                .map { (role, names) -> role to names.toList() },
            samples = samples.distinct(),
            sampledBy = sampledBy.distinct().take(20),
            isCover = cover,
        )
    }

    /** Without the parts in brackets that only one shop adds. */
    private fun String.plain() = replace(Regex("""\s*[(\[][^)\]]*(?:feat|ft\.|remaster|official|video|audio|lyric)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "").trim().quoted()

    private fun String.quoted() = replace("\\", "\\\\").replace("\"", "\\\"")

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.list(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

    /** "mix" as "Mix"; MusicBrainz writes its roles small. */
    fun heading(role: String): String = role.replaceFirstChar { it.titlecase(Locale.ROOT) }

    private val WROTE = listOf("writer", "composer", "lyricist", "librettist", "arranger")
    private val PLAYED = setOf("instrument", "vocal", "performer", "performing orchestra")
    private val LEFT_OUT = setOf("video appearance", "video director", "phonographic copyright", "copyright", "legal representation", "booking", "misc")
}
