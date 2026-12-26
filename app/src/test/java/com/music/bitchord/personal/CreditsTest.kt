package com.music.bitchord.personal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditsTest {
    @Test
    fun theRecordingOnMostReleasesLeads() {
        val found = Credits.parse(
            """{"recordings":[
            {"id":"a","score":100,"length":266000,"releases":[]},
            {"id":"b","score":100,"length":312413,"releases":[{"id":"1"},{"id":"2"}]},
            {"id":"c","score":100,"length":312000,"releases":[{"id":"1"}]},
            {"id":"d","score":100,"length":100000,"releases":[{"id":"1"},{"id":"2"},{"id":"3"}]},
            {"id":"e","score":40,"releases":[]}]}""",
        )
        assertEquals(listOf("b", "c", "d", "a"), Credits.candidates(found, 312_000))
        assertEquals("d", Credits.candidates(found, 0).first())
    }

    @Test
    fun sortsWhoDidWhat() {
        val credits = Credits.read(
            Credits.parse(
                """{"title":"Stronger","relations":[
                {"type":"mix","target-type":"artist","direction":"backward","attributes":[],"artist":{"name":"Manny Marroquin"}},
                {"type":"producer","target-type":"artist","direction":"backward","attributes":[],"artist":{"name":"Ye"}},
                {"type":"instrument","target-type":"artist","direction":"backward","attributes":["additional","keyboard"],"artist":{"name":"Mike Dean"}},
                {"type":"video director","target-type":"artist","direction":"backward","attributes":[],"artist":{"name":"Hype Williams"}},
                {"type":"samples material","target-type":"recording","direction":"forward","attributes":[],
                 "recording":{"title":"Harder, Better, Faster, Stronger","artist-credit":[{"name":"Daft Punk","joinphrase":""}]}},
                {"type":"samples material","target-type":"recording","direction":"backward","attributes":[],
                 "recording":{"title":"Later","artist-credit":[{"name":"A","joinphrase":" & "},{"name":"B"}]}},
                {"type":"performance","target-type":"work","direction":"forward","attributes":["cover"],
                 "work":{"title":"Stronger","relations":[
                   {"type":"writer","artist":{"name":"Thomas Bangalter"}},{"type":"writer","artist":{"name":"Edwin Birdsong"}},
                   {"type":"based on","work":{"title":"x"}}]}}
                ]}""",
            ),
        )
        assertEquals(listOf("writer", "producer", "mix", "keyboard"), credits.people.map { it.first })
        assertEquals(listOf("Thomas Bangalter", "Edwin Birdsong"), credits.people.first().second)
        assertEquals(listOf(RelatedSong("Harder, Better, Faster, Stronger", "Daft Punk")), credits.samples)
        assertEquals(listOf(RelatedSong("Later", "A & B")), credits.sampledBy)
        assertTrue(credits.isCover)
        assertTrue(Credits.read(Credits.parse("{}")).isEmpty)
    }
}
