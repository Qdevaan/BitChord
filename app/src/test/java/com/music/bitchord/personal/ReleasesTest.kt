package com.music.bitchord.personal

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ReleasesTest {
    private fun item(id: String, subtitle: String) =
        ShelfItem(title = "T $id", subtitle = subtitle, thumbnailUrl = null, videoId = null, browseId = id)

    private val page = listOf(
        HomeShelf("Albums", listOf(item("MPREb_1", "Album • 2026"), item("MPREb_2", "2019"))),
        HomeShelf("Playlists", listOf(item("VLPL", "2026"))),
        HomeShelf("Singles", listOf(item("MPREb_1", "2026"), item("MPREb_3", "Single"))),
    )

    @Test
    fun readsAlbumsAndTheirYears() {
        val found = releasesOn(page, "A")
        assertEquals(listOf("MPREb_1", "MPREb_2", "MPREb_3"), found.map { it.browseId })
        assertEquals(listOf(2026, 2019, 0), found.map { it.year })
    }

    @Test
    fun onlyWhatTurnsUpLaterIsNew() {
        val first = ReleaseShelf().merged("UC", releasesOn(page, "A"), now = 1_000)
        assertEquals(true, first.artists.values.flatten().all { it.seen == 0L })
        val later = releasesOn(page + HomeShelf("Singles", listOf(item("MPREb_4", "2025"))), "A")
        val second = first.merged("UC", later, now = 90L * 86_400_000L)
        // The late one leads, though it carries last year's date; this year's follows.
        assertEquals(listOf("MPREb_4", "MPREb_1"), second.fresh(2026, now = 91L * 86_400_000L).map { it.browseId })
        assertEquals(listOf("MPREb_1"), second.fresh(2026, now = 200L * 86_400_000L).map { it.browseId })
        val third = second.merged("UC", later, now = 120L * 86_400_000L)
        assertEquals(90L * 86_400_000L, third.artists["UC"]?.first { it.browseId == "MPREb_4" }?.seen)
    }
}
