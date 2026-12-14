package com.darkvoidz.tunetable.playback.smart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SetOrderTest {

    private fun song(
        bpm: Double,
        key: String = "",
        confidence: Double = 0.8,
        outroLevel: Double = 1.0,
        introLevel: Double = 1.0,
    ): TrackAnalysis {
        val duration = 200.0
        // Flat at 1.0 through the middle, with the first and last 20 s at the
        // levels asked for, so the song's average stays close to 1.
        val curve = (0..200).map { t ->
            val energy = when {
                t < 20 -> introLevel
                t >= 180 -> outroLevel
                else -> 1.0
            }
            EnergySample(t.toDouble(), energy)
        }
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = "t$bpm$key",
            duration = duration,
            bpm = bpm,
            beatConfidence = confidence,
            key = key,
            keyConfidence = if (key.isEmpty()) 0.0 else 0.8,
            mixInTime = 0.0,
            mixOutTime = duration,
            energyCurve = curve,
        )
    }

    @Test
    fun keepsTheQueueWithoutEvidence() {
        val playing = song(120.0)
        assertEquals(0, SetOrder.pick(playing, listOf(null, song(120.0))))
        assertEquals(0, SetOrder.pick(TrackAnalysis(), listOf(song(90.0), song(120.0))))
        assertEquals(0, SetOrder.pick(playing, listOf(song(120.0))))
    }

    @Test
    fun bringsForwardASongThatCanBeBeatmatched() {
        val playing = song(124.0)
        // 70 bpm folds to 140: a 12% slow-down, past the stretch window.
        assertEquals(1, SetOrder.pick(playing, listOf(song(70.0), song(125.0))))
    }

    @Test
    fun keepsTheNextSongWhenItIsAlreadyAGoodPartner() {
        val playing = song(124.0, key = "A minor")
        assertEquals(0, SetOrder.pick(playing, listOf(song(124.0, key = "A minor"), song(123.0, key = "A minor"))))
    }

    @Test
    fun prefersAMatchingKeyAtTheSameTempo() {
        val playing = song(120.0, key = "C major")
        val clash = song(120.0, key = "F♯ major")
        val match = song(120.0, key = "G major")
        assertEquals(1, SetOrder.pick(playing, listOf(clash, match)))
    }

    @Test
    fun ignoresSongsNotAnalysedYet() {
        val playing = song(124.0)
        assertEquals(2, SetOrder.pick(playing, listOf(song(70.0), null, song(124.0))))
    }

    @Test
    fun weakBeatGridsAreNotJudged() {
        assertNull(SetOrder.partnerScore(song(120.0), song(120.0, confidence = 0.1)))
    }

    @Test
    fun aQuietOutroScoresBetterIntoAQuietIntro() {
        val playing = song(120.0, outroLevel = 0.2)
        val quiet = SetOrder.partnerScore(playing, song(120.0, introLevel = 0.2))!!
        val loud = SetOrder.partnerScore(playing, song(120.0, introLevel = 1.6))!!
        assertTrue(quiet > loud)
    }
}
