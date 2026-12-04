package com.darkvoidz.tunetable.desktop

import com.darkvoidz.tunetable.connect.ConnectSong
import com.darkvoidz.tunetable.connect.NowPlaying
import kotlin.test.Test
import kotlin.test.assertEquals

/** The PC's bar while the music is on the phone: the phone's report, carried forward. */
class RemotePlayheadTest {

    private fun playhead(playing: Boolean, positionMs: Long, durationMs: Long = 100_000) = RemotePlayhead().apply {
        state = NowPlaying(ConnectSong("id", "Song", "Artist", durationMs = durationMs), isPlaying = playing, positionMs = positionMs)
        receivedAtMs = 1_000_000
        nowMs = receivedAtMs
    }

    @Test
    fun runsOnFromTheReportWhilePlaying() {
        val p = playhead(playing = true, positionMs = 20_000)
        p.nowMs += 5_000
        assertEquals(0.25f, p.fraction(), 0.0001f)
    }

    @Test
    fun standsStillWhilePaused() {
        val p = playhead(playing = false, positionMs = 20_000)
        p.nowMs += 5_000
        assertEquals(0.20f, p.fraction(), 0.0001f)
    }

    @Test
    fun neverRunsPastTheEnd() {
        val p = playhead(playing = true, positionMs = 99_000)
        p.nowMs += 10_000
        assertEquals(1f, p.fraction())
    }

    @Test
    fun aSongWithNoLengthStaysAtTheStart() {
        assertEquals(0f, playhead(playing = true, positionMs = 5_000, durationMs = 0).fraction())
    }

    @Test
    fun nothingPlayingThereIsZero() {
        assertEquals(0f, RemotePlayhead().fraction())
    }
}
