package com.darkvoidz.tunetable

import com.darkvoidz.tunetable.data.importer.BackupSource
import com.darkvoidz.tunetable.data.importer.ForeignLibrary
import com.darkvoidz.tunetable.data.importer.ForeignPlay
import com.darkvoidz.tunetable.data.importer.ForeignSong
import com.darkvoidz.tunetable.data.importer.LibraryImport
import com.darkvoidz.tunetable.data.importer.ReplayMonth
import com.darkvoidz.tunetable.data.importer.ReplayTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LibraryImportTest {

    private val song = ForeignSong(id = "dQw4w9WgXcQ", title = "Song", durationSeconds = 200)

    private fun library(plays: List<ForeignPlay> = emptyList(), months: List<ReplayMonth> = emptyList()) =
        ForeignLibrary(BackupSource.VIMUSIC, listOf(song), emptyList(), plays, replayMonths = months)

    @Test
    fun skipsShortPlaysAndKeepsKeysStable() {
        val lib = library(
            listOf(
                ForeignPlay(song.id, 1_700_000_000_000, 120_000),
                ForeignPlay(song.id, 1_700_000_500_000, 5_000),
                ForeignPlay(song.id, 1_700_001_000_000, 0, playTimeKnown = false),
                ForeignPlay("unknown-id", 1_700_002_000_000, 120_000),
            ),
        )
        val plays = LibraryImport.importedPlays(lib)
        assertEquals("a five-second play is a skip; an unknown song is no play", 2, plays.size)
        assertEquals(120_000L, plays[0].playedMs)
        assertEquals("unknown length is the song's own", 200_000L, plays[1].playedMs)
        assertEquals(plays.map { it.key }, LibraryImport.importedPlays(lib).map { it.key })
        assertNotEquals(plays[0].key, plays[1].key)
    }

    @Test
    fun spreadsAMonthsTimeOverItsPlays() {
        val month = ReplayMonth(
            "2025-03",
            listOf(ReplayTrack("dQw4w9WgXcQ", "T", "A", null, null, null, null, ms = 600_000, plays = 3, last = 0)),
        )
        val plays = LibraryImport.importedPlays(library(months = listOf(month)))
        assertEquals(3, plays.size)
        assertEquals(200_000L, plays.first().playedMs)
        assertEquals(3, plays.map { it.key }.toSet().size)
    }
}
