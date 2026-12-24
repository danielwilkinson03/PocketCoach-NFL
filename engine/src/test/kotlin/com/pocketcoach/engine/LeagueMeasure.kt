package com.pocketcoach.engine

import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode

/** Plays whole seasons quickly, for tests that need a career further along. */
object LeagueMeasure {
    fun playSeason(c: Career, review: Boolean = true) {
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 60) playWeek(c)
        if (review) SeasonEngine.reviewSeason(c)
    }

    fun playWeek(c: Career) {
        if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); return }
        SeasonEngine.prepareForGame(c)
        val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, true))
        sim.simToEnd()
        SeasonEngine.finishUserGame(c, sim)
    }
}
