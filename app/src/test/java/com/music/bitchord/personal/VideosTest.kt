package com.music.bitchord.personal

import com.music.bitchord.personal.ui.PersonalPage
import com.music.bitchord.personal.ui.personalRouteOf
import com.music.bitchord.ui.isServerAnswer
import com.music.bitchord.ui.navigation.AppRoute
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideosTest {
    private val now = 1_000L * 86_400_000L

    private fun page(json: String) = VideoReader.page(Json.parseToJsonElement(json).jsonObject, now)

    private fun row(id: String, more: String = "") = """
        {"videoRenderer": {"videoId": "$id", "title": {"runs": [{"text": "Video "}, {"text": "$id"}]},
          "ownerText": {"runs": [{"text": "A channel", "navigationEndpoint": {"browseEndpoint": {"browseId": "UCa"}}}]},
          "thumbnail": {"thumbnails": [{"url": "//i/small", "width": 10}, {"url": "//i/large", "width": 20}]},
          "lengthText": {"simpleText": "1:02:03"}, "shortViewCountText": {"simpleText": "5K views"},
          "publishedTimeText": {"simpleText": "3 days ago"},
          "menu": {"videoRenderer": {"videoId": "menu", "title": {"simpleText": "not a row"}}} $more}}"""

    private fun search(vararg rows: String) = page(
        """{"contents": {"sectionListRenderer": {"contents": [
            {"itemSectionRenderer": {"contents": [${rows.joinToString()}]}},
            {"continuationItemRenderer": {"continuationEndpoint": {"continuationCommand": {"token": "next"}}}}]}}}""",
    )

    @Test
    fun readsAVideo() {
        val found = search(row("a"))
        assertEquals("next", found.next)
        val video = found.videos.single()
        assertEquals("Video a", video.title)
        assertEquals("A channel", video.channel)
        assertEquals("UCa", video.channelId)
        assertEquals("https://i/large", video.art)
        assertEquals("1:02:03", video.length)
        assertEquals("5K views", video.views)
        assertEquals(now - 3 * 86_400_000L, video.posted)
        assertFalse(video.live)
        assertFalse(video.isMusic)
    }

    @Test
    fun leavesOutWhatCantBePlayedAndWhatIsThereTwice() {
        val shorts = """{"reelShelfRenderer": {"items": [${row("short")}]}}"""
        val found = search(row("a"), shorts, row("a"), row("soon", """, "upcomingEventData": {"startTime": "1"}"""), row("b"))
        assertEquals(listOf("a", "b"), found.videos.map { it.id })
    }

    @Test
    fun knowsLiveAndArtists() {
        val live = row("l", """, "badges": [{"metadataBadgeRenderer": {"style": "BADGE_STYLE_TYPE_LIVE_NOW"}}]""")
        val artist = row("m", """, "ownerBadges": [{"metadataBadgeRenderer": {"style": "BADGE_STYLE_TYPE_VERIFIED_ARTIST"}}]""")
        val (first, second) = search(live, artist).videos
        assertTrue(first.live)
        assertFalse(first.isMusic)
        assertTrue(second.isMusic)
    }

    @Test
    fun readsChannelsAndTheNewerRows() {
        fun lockup(id: String, type: String, badge: String) = """
            {"lockupViewModel": {"contentId": "$id", "contentType": "LOCKUP_CONTENT_TYPE_$type",
              "contentImage": {"thumbnailViewModel": {"image": {"sources": [{"url": "https://i/$id", "width": 5}]},
                "overlays": [{"thumbnailBadgeViewModel": {"text": "$badge"}}]}},
              "metadata": {"lockupMetadataViewModel": {"title": {"content": "Row $id"}, "metadata": {"contentMetadataViewModel": {
                "metadataRows": [{"metadataParts": [{"text": {"content": "7 views"}}, {"text": {"content": "2 weeks ago"}}]}]}}}}}}"""
        val channel = """{"channelRenderer": {"channelId": "UCb", "title": {"simpleText": "Bee"},
            "videoCountText": {"simpleText": "12 subscribers"}, "subscriberCountText": {"simpleText": "@bee"}}}"""
        val rows = search(channel, lockup("v", "VIDEO", "4:05"), lockup("p", "PLAYLIST", "9 videos")).rows
        assertEquals("12 subscribers", (rows[0] as Found.Channel).about)
        val video = (rows[1] as Found.Clip).video
        assertEquals("4:05", video.length)
        assertEquals("7 views", video.views)
        assertEquals(now - 14 * 86_400_000L, video.posted)
        assertEquals("9 videos", (rows[2] as Found.Playlist).count)
    }

    @Test
    fun aChannelsOwnPageNamesItsVideos() {
        val found = page(
            """{"metadata": {"channelMetadataRenderer": {"title": "Bee", "externalId": "UCb"}},
                "contents": [{"videoRenderer": {"videoId": "a", "title": {"simpleText": "One"}}}]}""",
        )
        assertEquals("Bee", found.heading?.name)
        assertEquals("Bee" to "UCb", found.videos.single().let { it.channel to it.channelId })
        assertNull(found.next)
    }

    @Test
    fun theUploadersOwnChaptersComeFirst() {
        fun map(key: String, name: String) = """{"key": "$key", "value": {"chapters": [
            {"chapterRenderer": {"title": {"simpleText": "$name"}, "timeRangeStartMillis": 0}},
            {"chapterRenderer": {"title": {"simpleText": "$name 2"}, "timeRangeStartMillis": 61000}}]}}"""
        val answer = """{"playerOverlays": {"multiMarkersPlayerBarRenderer": {"markersMap":
            [${map("AUTO_CHAPTERS", "Made up")}, ${map("DESCRIPTION_CHAPTERS", "Real")}]}}}"""
        val chapters = VideoReader.chapters(Json.parseToJsonElement(answer).jsonObject)
        assertEquals(listOf(0L to "Real", 61_000L to "Real 2"), chapters.map { it.ms to it.name })
        assertTrue(VideoReader.chapters(Json.parseToJsonElement("{}").jsonObject).isEmpty())
    }

    @Test
    fun tellsMusicFromTheRest() {
        fun music(title: String, channel: String = "Someone", length: String? = "4:00") = Video("x", title, channel, length = length).isMusic
        assertTrue(music("Adele - Hello (Official Music Video)"))
        assertTrue(music("A song [Lyrics]"))
        assertTrue(music("Hello", channel = "Adele - Topic"))
        assertFalse(music("How to read music"))
        assertFalse(music("The official history of audio equipment"))
        assertFalse(music("Everything wrong with it (Official Video)", length = "1:40:00"))
    }

    @Test
    fun morePagesEndWhenNothingIsNew() {
        val first = VideoRows().plus(search(row("a"), row("b")))
        val second = first.plus(search(row("b"), row("c")))
        assertEquals(listOf("a", "b", "c"), second.rows.map { it.key })
        assertEquals("next", second.next)
        assertNull(second.plus(search(row("c"))).next)
    }

    /** These once went on to YouTube, which has no such pages and said so at length. */
    @Test
    fun theLibrarysOwnRowsLeadToTheirPages() {
        assertEquals(AppRoute.Personal(PersonalPage.SONGS), personalRouteOf("app:songs"))
        assertEquals(AppRoute.Personal(PersonalPage.LISTS), personalRouteOf("app:lists"))
        assertEquals(AppRoute.Personal(PersonalPage.FOLDER, "f1"), personalRouteOf("app:folder:f1"))
        assertNull(personalRouteOf("VLPL123"))
    }

    @Test
    fun aServersAnswerIsNotForReading() {
        val answer = "Client request(POST https://music.youtube.com/youtubei/v1/browse) invalid: 400 . Text: \"{ \"error\": 400 }\""
        assertTrue(isServerAnswer(answer))
        assertFalse(isServerAnswer("No songs here"))
        assertFalse(isServerAnswer(null))
    }
}
