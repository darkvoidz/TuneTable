package com.darkvoidz.tunetable.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class TabOrderTest {
    @Test
    fun emptyGivesTheDefaultOrder() {
        assertEquals(listOf(0, 1, 2, 3, 4), AppSettings.parseTabOrder(null))
        assertEquals(listOf(0, 1, 2, 3, 4), AppSettings.parseTabOrder(""))
    }

    @Test
    fun savedOrderKeptAndMissingTabsAppended() {
        assertEquals(listOf(3, 0, 4, 1, 2), AppSettings.parseTabOrder("3,0,4"))
    }

    @Test
    fun junkAndRepeatsDropped() {
        assertEquals(listOf(4, 1, 0, 2, 3), AppSettings.parseTabOrder("4,x,1,4,9,-1,0"))
    }
}
