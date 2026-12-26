package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import java.util.Locale

/** One line of a playlist file: as much of a song as it names. */
data class FileSong(val title: String, val artist: String = "", val videoId: String? = null, val seconds: Int? = null, val album: String? = null)

/** Playlists as files: written so other apps can read them, and read from most of what other apps write. */
object PlaylistFile {
    fun m3u(title: String, songs: List<Song>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${title.oneLine()}")
        songs.forEach { song ->
            val seconds = (song.durationMillis() / 1000).takeIf { it > 0 } ?: -1
            appendLine("#EXTINF:$seconds,${song.artist.oneLine()} - ${song.title.oneLine()}")
            appendLine(linkOf(song) ?: song.localUri ?: song.videoId)
        }
    }

    fun csv(songs: List<Song>): String = buildString {
        appendLine("Track name,Artist name,Album,Duration (ms),URL")
        songs.forEach { song ->
            appendLine(
                listOf(song.title, song.artist, song.albumName.orEmpty(), song.durationMillis().takeIf { it > 0 }?.toString().orEmpty(), linkOf(song).orEmpty())
                    .joinToString(",") { cell -> if (cell.any { it in ",\"\n\r" }) "\"" + cell.replace("\"", "\"\"") + "\"" else cell },
            )
        }
    }

    private fun linkOf(song: Song): String? =
        song.videoId.takeIf { VIDEO.matches(it) }?.let { "https://music.youtube.com/watch?v=$it" }

    private fun String.oneLine() = replace(Regex("""\s+"""), " ").trim()

    /** The songs of an M3U, a CSV or a plain list of "Artist - Title" lines, whichever [text] is. */
    fun read(text: String): List<FileSong> {
        val clean = text.removePrefix("\uFEFF")
        val lines = clean.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val songs = when {
            lines.any { it.startsWith("#EXTINF", ignoreCase = true) } || lines.firstOrNull()?.startsWith("#EXTM3U") == true -> readM3u(lines)
            else -> readCsv(clean) ?: lines.mapNotNull(::readLine)
        }
        return songs.take(MOST)
    }

    private fun readM3u(lines: List<String>): List<FileSong> {
        val songs = ArrayList<FileSong>()
        var named: FileSong? = null
        lines.forEach { line ->
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val seconds = Regex("""^#EXTINF:\s*(-?\d+)""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)?.toIntOrNull()
                named = readLine(line.substringAfter(',', ""))?.copy(seconds = seconds?.takeIf { it > 0 })
            } else if (!line.startsWith("#")) {
                val id = idIn(line)
                val file = line.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
                (named ?: if (id != null) FileSong("", videoId = id) else readLine(file))?.let { songs += it.copy(videoId = id) }
                named = null
            }
        }
        return songs
    }

    /** Null when the first line has no column that names a title. */
    private fun readCsv(text: String): List<FileSong>? {
        val separator = text.lineSequence().firstOrNull()?.let { head -> listOf(',', ';', '\t').maxBy { sign -> head.count { it == sign } } } ?: return null
        val rows = cells(text, separator)
        val head = rows.firstOrNull()?.map { it.trim().lowercase(Locale.ROOT) } ?: return null
        fun column(vararg names: String) = names.firstNotNullOfOrNull { name -> head.indexOf(name).takeIf { it >= 0 } }
            ?: names.firstNotNullOfOrNull { name -> head.indexOfFirst { it.startsWith(name) }.takeIf { it >= 0 } }
        val title = column("track name", "title", "song", "track", "name") ?: return null
        val artist = column("artist name(s)", "artist name", "artists", "artist", "performer")
        val album = column("album name", "album")
        val link = column("url", "link", "video id", "videoid", "uri")
        val length = column("duration (ms)", "track duration (ms)", "duration_ms")
        if (head.size < 2 && artist == null && link == null) return null
        return rows.drop(1).mapNotNull { row ->
            fun cell(at: Int?) = at?.let(row::getOrNull)?.trim().orEmpty()
            val id = idIn(cell(link))
            if (cell(title).isEmpty() && id == null) return@mapNotNull null
            FileSong(
                title = cell(title),
                artist = cell(artist),
                videoId = id,
                seconds = cell(length).toLongOrNull()?.let { (it / 1000).toInt() }?.takeIf { it > 0 },
                album = cell(album).ifEmpty { null },
            )
        }
    }

    private fun cells(text: String, separator: Char): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var at = 0
        fun endCell() {
            row.add(cell.toString())
            cell.clear()
        }
        fun endRow() {
            endCell()
            if (row.any { it.isNotBlank() }) rows += row
            row = ArrayList()
        }
        while (at < text.length) {
            val c = text[at]
            when {
                quoted && c == '"' && text.getOrNull(at + 1) == '"' -> {
                    cell.append('"')
                    at++
                }
                c == '"' && (quoted || cell.isBlank()) -> quoted = !quoted
                !quoted && c == separator -> endCell()
                !quoted && c == '\n' -> endRow()
                c == '\r' && !quoted -> Unit
                else -> cell.append(c)
            }
            at++
        }
        endRow()
        return rows
    }

    /** "Artist - Title", with or without a number before it, or a link alone. */
    private fun readLine(line: String): FileSong? {
        idIn(line)?.let { return FileSong("", videoId = it) }
        val text = line.replace(NUMBERED, "").trim()
        if (text.isEmpty()) return null
        val parts = text.split(DASH, limit = 2)
        return if (parts.size == 2) FileSong(parts[1].trim(), parts[0].trim()) else FileSong(text)
    }

    private fun idIn(text: String): String? = LINK.find(text)?.groupValues?.get(1) ?: text.trim().takeIf { VIDEO.matches(it) && it.any(Char::isDigit) && it.any(Char::isUpperCase) }

    private const val MOST = 2000
    private val VIDEO = Regex("""[A-Za-z0-9_-]{11}""")
    private val LINK = Regex("""(?:youtu\.be/|youtube\.com/(?:watch\?(?:[^\s#]*&)?v=|shorts/|embed/))([A-Za-z0-9_-]{11})""")
    private val DASH = Regex("""\s+[-–—]\s+""")
    private val NUMBERED = Regex("""^\d{1,4}\s*[.)]\s+""")
}
