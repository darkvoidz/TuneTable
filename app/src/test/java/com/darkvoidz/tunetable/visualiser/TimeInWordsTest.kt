package com.darkvoidz.tunetable.visualiser

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeInWordsTest {
    @Test
    fun roundsToFiveMinutes() {
        assertEquals("twenty-five to eight", timeInWords(19, 33))
        assertEquals("quarter past three", timeInWords(15, 14))
        assertEquals("half past twelve", timeInWords(0, 30))
        assertEquals("nine o'clock", timeInWords(21, 1))
        assertEquals("ten o'clock", timeInWords(9, 58))
        assertEquals("five past eleven", timeInWords(23, 5))
        assertEquals("quarter to twelve", timeInWords(11, 45))
    }

    @Test
    fun unknownStyleFollowsLayout() {
        assertEquals(LockClockStyle.BIG, LockClockStyle.of("", minimal = true))
        assertEquals(LockClockStyle.CLASSIC, LockClockStyle.of("", minimal = false))
        assertEquals(LockClockStyle.WORDS, LockClockStyle.of("words", minimal = false))
    }
}
