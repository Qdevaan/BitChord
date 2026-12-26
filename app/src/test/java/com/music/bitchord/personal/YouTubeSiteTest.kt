package com.music.bitchord.personal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeSiteTest {
    @Test
    fun goesOnWhereItWasLeft() {
        assertEquals("https://m.youtube.com/watch?v=aircAruvnKk", YouTubeSite.address("aircAruvnKk", 0L))
        assertEquals("https://m.youtube.com/watch?v=aircAruvnKk&t=83s", YouTubeSite.address("aircAruvnKk", 83_900L))
    }

    @Test
    fun readsWhatThePageSays() {
        val look = SiteLook.of("\"aircAruvnKk,12500,1120000,1,0,0,0,48,411.4,231.5\"")!!
        assertEquals("aircAruvnKk", look.videoId)
        assertEquals(12_500L, look.ms)
        assertEquals(1_120_000L, look.length)
        assertTrue(look.playing)
        assertFalse(look.ended)
        assertFalse(look.ad)
        assertEquals(48f, look.top, 0f)
        assertEquals(411.4f, look.width, 0.01f)
    }

    @Test
    fun aPageWithoutAVideoSaysNothing() {
        assertNull(SiteLook.of(null))
        assertNull(SiteLook.of("null"))
        assertNull(SiteLook.of("\"\""))
        assertNull(SiteLook.of("\"aircAruvnKk,x,0,1,0,0,0,0,0,0\""))
    }
}
