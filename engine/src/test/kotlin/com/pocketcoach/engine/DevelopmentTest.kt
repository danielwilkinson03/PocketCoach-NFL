package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.PositionGroup
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Development
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Focus
import com.pocketcoach.engine.season.Intensity
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DevelopmentTest {
    private val pack = DataPackLoader.load()

    /** Plays a regular season. [practice] sets the user's week before each game (null = staff default). */
    private fun playSeason(c: Career, practice: ((Career) -> Unit)?) {
        var guard = 0
        while (c.phase == SeasonPhase.REGULAR && guard++ < 40) {
            if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); continue }
            practice?.invoke(c)
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
    }

    /** Average overall gain of players present at both points who had room to grow. */
    private fun avgGain(before: List<Player>, after: List<Player>): Double {
        val now = after.associateBy { it.id }
        return before.filter { it.potential - it.overall >= 4 }.mapNotNull { b -> now[b.id]?.let { it.overall - b.overall } }.average()
    }

    private fun hardFocusWeek(c: Career) {
        PositionGroup.entries.forEach { c.prep.practice[it] = MutableList(4) { Intensity.HARD } }
        c.prep.focus = Focus.PASSING
        c.prep.rested.clear()
        c.prep.practiceSet = true
    }

    @Test
    fun maxPracticeIsAnEdgeNotARunaway() {
        // Three careers: one roster has only about 14 players with room to grow, too few to judge a ratio by.
        val gains = (7L..9L).map { seed ->
            val a = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "kc", Role.HC, Difficulty.NORMAL, seed)
            val b = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "kc", Role.HC, Difficulty.NORMAL, seed)
            val before = a.roster.toList()
            playSeason(a, null)
            playSeason(b, ::hardFocusWeek)
            avgGain(before, a.roster) to avgGain(before, b.roster)
        }
        val staff = gains.map { it.first }.average()
        val hard = gains.map { it.second }.average()
        println("In-season gain: staff %.2f, hard + focus every week %.2f".format(staff, hard))
        assertTrue(hard > staff, "practice choices matter: $hard vs $staff")
        assertTrue(hard < staff * 1.6 && hard < 3.5, "no runaway: $hard vs $staff")
    }

}
