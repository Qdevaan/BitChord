package com.music.bitchord.personal

import org.junit.Assert.assertEquals
import org.junit.Test

class HeadphoneListTest {
    private val list = HeadphoneList(
        """
        # Index
        This is a list.

        - [1MORE Aero (ANC Off)](./HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20Off)) by HypetheSonics on GRAS RA0045
        - [Samsung Galaxy Buds](./crinacle/711%20in-ear/Samsung%20Galaxy%20Buds) by crinacle on 711
        - [Samsung Galaxy Buds](./oratory1990/in-ear/Samsung%20Galaxy%20Buds) by oratory1990
        - [Samsung Galaxy Buds2 Pro](./Rtings/in-ear/Samsung%20Galaxy%20Buds2%20Pro) by Rtings
        """.trimIndent(),
    )

    @Test
    fun findsTheClosestFirst() {
        assertEquals(4, list.all.size)
        assertEquals(listOf("oratory1990", "crinacle on 711", "Rtings"), list.find("galaxy buds").map { it.by })
        assertEquals(1, list.find("buds2 PRO").size)
        assertEquals(0, list.find("  ").size)
    }

    @Test
    fun namesTheFile() {
        assertEquals(
            "HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20Off)/1MORE%20Aero%20(ANC%20Off)%20ParametricEQ.txt",
            HeadphoneList.curvePath(list.all[0]),
        )
    }
}
