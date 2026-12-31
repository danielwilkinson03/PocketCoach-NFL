package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Rivalries
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RivalryTest {
    private val pack = DataPackLoader.load()

    private fun playSeason(c: Career) {
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 40) {
            if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); continue }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        SeasonEngine.reviewSeason(c)
    }

    @Test
    fun aSeasonUpdatesSeriesTrophiesStreaksAndProgramTotals() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "min", Role.HC, Difficulty.NORMAL, 11)
        val st = Rivalries.state(c)
        val before = st.series.associate { "${it.a}|${it.b}" to it.meetingsTotal }
        val winsBefore = st.clubs.mapValues { it.value.wins + it.value.losses }
        playSeason(c)
        // Every game between two rivals added exactly one meeting, and the trophy went to the winner.
        for (s in st.series) {
            val games = c.schedule.filter { it.played && it.involves(s.a) && it.involves(s.b) }
            assertEquals(before["${s.a}|${s.b}"]!! + games.size, s.meetingsTotal, s.name)
            // A bowl or title-game rematch counts in the series but leaves the trophy where it is.
            val last = games.filter { it.label.isEmpty() }.maxByOrNull { it.week }
            if (last != null && s.trophy.isNotEmpty()) assertEquals(last.winnerId(), s.holder, s.trophy)
        }
        // Club records grew by the games played.
        for (t in c.teams) {
            assertEquals(winsBefore[t.id]!! + t.wins + t.losses, st.clubs[t.id]!!.wins + st.clubs[t.id]!!.losses, t.id)
        }
        c.champion?.let { assertTrue(c.season in st.clubs[it]!!.superBowls) }
        // Your coaching record matches your season.
        assertEquals(c.gamesFor(c.userTeamId).count { it.winnerId() == c.userTeamId }, st.coachVs.sumOf { it.wins })
        // Everything survives a save.
        val back = SaveCodec.decode(SaveCodec.encode(c))
        assertEquals(st.series.sumOf { it.meetingsTotal }, back.legacy.series.sumOf { it.meetingsTotal })
        assertEquals(st.trophyCase.size, back.legacy.trophyCase.size)
    }

}
