package com.pocketcoach.engine.sim

import kotlin.random.Random

/**
 * Game-day form: every team plays a little above or below its ratings on a given Sunday (travel, a sick
 * quarterback, a sloppy week of practice, a hot hand). Rolled once per game from the game's seed, before kickoff,
 * and the same for the whole game: it never looks at the score, so it cannot stage a comeback or a collapse.
 *
 * Without it, the gap between ratings decided games more tightly than the real NFL, where any team can win on a
 * given Sunday. [SPREAD] is set so final margins average about 11 points, as they really do.
 */
object DayForm {
    /** Standard deviation of a team's form, in play-edge units (a halftime "fire them up" speech is worth up to 0.3). */
    const val SPREAD = 0.28
    /** Most a team can be off its normal level either way. */
    const val CAP = 0.5

    /** Home and away form for a game with this [seed]: its own dice, so the game's play-by-play dice are untouched. */
    fun roll(seed: Long): Pair<Double, Double> {
        val r = Random(seed * 0x9E3779B97F4A7C15uL.toLong() + 0x5EED)
        fun one() = (gauss(r) * SPREAD).coerceIn(-CAP, CAP)
        return one() to one()
    }

    private fun gauss(r: Random): Double {
        val u = r.nextDouble().coerceAtLeast(1e-12)
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * r.nextDouble())
    }
}
