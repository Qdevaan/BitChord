package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistFileTest {
    private val songs = listOf(
        Song(videoId = "dQw4w9WgXcQ", title = "Never, Gonna \"Give\" You Up", artist = "Rick Astley", thumbnailUrl = null, durationText = "3:33"),
        Song(videoId = "content://media/1", title = "Tape", artist = "Me", thumbnailUrl = null, localUri = "content://media/1"),
    )

    @Test
    fun comesBackAsItWentOut() {
        val m3u = PlaylistFile.read(PlaylistFile.m3u("Mine", songs))
        assertEquals(listOf(FileSong("Never, Gonna \"Give\" You Up", "Rick Astley", "dQw4w9WgXcQ", 213), FileSong("Tape", "Me")), m3u)
        val csv = PlaylistFile.read(PlaylistFile.csv(songs))
        assertEquals(m3u, csv)
    }

    @Test
    fun readsWhatOtherAppsWrite() {
        val spotify = "\uFEFF\"Track URI\",\"Track Name\",\"Album Name\",\"Artist Name(s)\",\"Duration (ms)\"\r\n" +
            "\"spotify:track:1\",\"One, Two\",\"LP\",\"A;B\",\"200500\"\r\n"
        assertEquals(listOf(FileSong("One, Two", "A;B", null, 200, "LP")), PlaylistFile.read(spotify))
        assertEquals(listOf(FileSong("Lied", "Wer")), PlaylistFile.read("Titel;x\n".replace("Titel", "Title").replace("x", "Artist") + "Lied;Wer\n"))
    }

    @Test
    fun readsPlainLists() {
        val text = "1. Queen – Bohemian Rhapsody\n\nJust A Title\nhttps://youtu.be/dQw4w9WgXcQ?si=x\n"
        assertEquals(
            listOf(FileSong("Bohemian Rhapsody", "Queen"), FileSong("Just A Title"), FileSong("", videoId = "dQw4w9WgXcQ")),
            PlaylistFile.read(text),
        )
    }

    @Test
    fun readsAPlayersM3u() {
        val text = "#EXTM3U\n#EXTINF:123,ABBA - SOS\n/storage/Music/abba_sos.mp3\nC:\\Music\\Blur - Song 2.flac\n"
        assertEquals(listOf(FileSong("SOS", "ABBA", null, 123), FileSong("Song 2", "Blur")), PlaylistFile.read(text))
    }
}
