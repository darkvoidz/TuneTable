package com.darkvoidz.tunetable.playback.smart

import kotlin.math.abs
import kotlin.math.min

/**
 * DJ set order: which of the songs AutoPlay has already queued should play
 * next, so each Automix transition gets a partner it can mix well into.
 *
 * Only ever reorders what is already there. AutoPlay's radio picked these
 * songs for the one playing, so the set keeps its language, genre and mood;
 * this decides only which of them comes first.
 *
 * Conservative by design: with no evidence, or no clear gain, the radio's own
 * order stands.
 */
object SetOrder {

    /** How many queued AutoPlay songs, counting the next one, are weighed against each other. */
    const val LOOKAHEAD = 3

    /** A later song must beat the next one by this much to jump ahead of it. */
    const val MIN_GAIN = 1.0

    /** Seconds either side of the join whose energy is compared. */
    private const val ENERGY_WINDOW_SECONDS = 20.0

    /**
     * How well [incoming] follows [outgoing]: higher is better, null when
     * either lacks a usable analysis.
     *
     * Tempo weighs most, because it decides whether the pair can be
     * beatmatched at all; then key, which decides whether the overlap clashes;
     * then energy, so a quiet outro is not slammed into a loud intro.
     */
    fun partnerScore(outgoing: TrackAnalysis, incoming: TrackAnalysis): Double? {
        if (!outgoing.isUsable || !incoming.isUsable) return null
        if (outgoing.beatConfidence < MIN_DJ_CONFIDENCE || incoming.beatConfidence < MIN_DJ_CONFIDENCE) return null
        var score = 0.0

        val rate = incomingRateBetween(outgoing.bpm, incoming.bpm)
        score += if (stretchReachable(outgoing.bpm, incoming.bpm)) {
            // Up to 3 for an exact match, falling with the stretch needed.
            3.0 - 12.0 * abs(rate - 1.0).coerceAtMost(0.25)
        } else {
            -2.0
        }

        val outKey = trustedKey(outgoing)
        val inKey = trustedKey(incoming)
        if (outKey.isNotEmpty() && inKey.isNotEmpty()) {
            score += if (harmonicallyCompatible(outKey, inKey)) 1.5 else -1.5
        }

        energyGap(outgoing, incoming)?.let { score -= 1.5 * min(it, 1.0) }
        return score
    }

    /**
     * The index in [candidates] that should play after [outgoing]: 0 keeps
     * the queue as it is.
     *
     * A null entry is a song not analysed yet. The next song itself must be
     * analysed before anything can be judged better than it; a later one
     * without analysis simply cannot be chosen.
     */
    fun pick(outgoing: TrackAnalysis, candidates: List<TrackAnalysis?>): Int {
        if (candidates.size < 2) return 0
        val first = candidates[0] ?: return 0
        val keep = partnerScore(outgoing, first) ?: return 0
        var best = 0
        var bestScore = keep
        for (index in 1 until candidates.size) {
            val score = candidates[index]?.let { partnerScore(outgoing, it) } ?: continue
            if (score > bestScore) {
                best = index
                bestScore = score
            }
        }
        return if (best != 0 && bestScore - keep >= MIN_GAIN) best else 0
    }

    /**
     * How far apart the outgoing song's ending and the incoming song's start
     * sit in energy, each measured against its own song's average so a loud
     * master and a quiet one compare fairly. Null without the curves.
     */
    private fun energyGap(outgoing: TrackAnalysis, incoming: TrackAnalysis): Double? {
        val outMean = meanEnergy(outgoing.energyCurve).takeIf { it > 0 } ?: return null
        val inMean = meanEnergy(incoming.energyCurve).takeIf { it > 0 } ?: return null
        val exit = outgoing.mixOutTime.takeIf { it > 0 } ?: outgoing.duration
        val entry = incoming.mixInTime.coerceAtLeast(0.0)
        val out = averageEnergy(outgoing.energyCurve, exit - ENERGY_WINDOW_SECONDS, exit) ?: return null
        val into = averageEnergy(incoming.energyCurve, entry, entry + ENERGY_WINDOW_SECONDS) ?: return null
        return abs(out / outMean - into / inMean)
    }
}
