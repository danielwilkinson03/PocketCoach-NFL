package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.CampGame
import com.pocketcoach.engine.season.WeekPlanner
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.Pending
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpringGameTest {
    private val pack = DataPackLoader.load()

    private fun simSeason(c: Career) {
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 40) {
            if (c.userGameThisWeek() == null) {
                if (c.phase == SeasonPhase.POSTSEASON && c.champion != null) { SeasonEngine.reviewSeason(c); break }
                SeasonEngine.endWeek(c); continue
            }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        if (c.phase != SeasonPhase.REVIEW) SeasonEngine.reviewSeason(c)
    }

    /** A career sitting at training camp, without playing a season first. */
    private fun atSpring(team: String, role: Role, seed: Long): Career {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, seed)
        c.phase = SeasonPhase.OFFSEASON
        c.offseasonStep = OffseasonStep.CAMP
        return c
    }

    @Test
    fun colorNames() {
        assertEquals("Crimson", CampGame.colorName("#9E1B32"))
        assertEquals("White", CampGame.colorName("#FFFFFF"))
        assertEquals("Orange", CampGame.colorName("#FF8200"))
        assertEquals("Navy", CampGame.colorName("#00274C"))
        assertEquals("Black", CampGame.colorName("#000000"))
    }

    @Test
    fun aSpringGameInProgressResumesAndSettlesBattles() {
        val c = atSpring("bal", Role.OC, 11)
        val s = CampGame.state(c)
        val sim = CampGame.start(c, PlayMode.FULL, true, false)
        // Play a few user snaps, save, and load.
        var n = 0
        while (!sim.isOver && n < 20) {
            when (sim.pending()) {
                is Pending.OffenseCall -> { sim.submitOffense(if (n % 2 == 0) "inside_zone" else "mesh", false, com.pocketcoach.engine.sim.Tempo.NORMAL, 8); n++ }
                is Pending.DefenseCall -> { sim.submitDefense("c3_sky", 8); n++ }
                is Pending.FourthDown -> sim.decideFourth(com.pocketcoach.engine.sim.FourthDownChoice.PUNT)
                is Pending.Pat -> sim.decidePat(com.pocketcoach.engine.sim.PatChoice.KICK)
                is Pending.Kickoff -> sim.decideKickoff(com.pocketcoach.engine.sim.KickoffChoice.DEEP)
                is Pending.PuntReturn -> sim.decideReturn(com.pocketcoach.engine.sim.ReturnCall.RETURN_MIDDLE)
                is Pending.KickReturn -> sim.decideReturn(com.pocketcoach.engine.sim.ReturnCall.RETURN_MIDDLE)
                is Pending.IceKicker -> sim.decideIce(false)
                Pending.Auto -> sim.simNext(false)
                Pending.Over -> {}
            }
        }
        CampGame.record(c, sim)
        val loaded = SaveCodec.decode(SaveCodec.encode(c))
        val resumed = CampGame.resume(loaded)
        assertNotNull(resumed, "the preseason scrimmage resumes")
        assertEquals(sim.homeScore, resumed.homeScore)
        assertEquals(sim.plays.size, resumed.plays.size, "same snap")
        sim.simToEnd()
        CampGame.finish(c, sim)
        assertTrue(s.played)
        assertNull(s.live)
        assertTrue(s.battles.all { it.winnerId != null }, "every battle has a winner")
        assertTrue(c.news.any { it.startsWith("Preseason scrimmage:") })
    }

    @Test
    fun battleWinnersStartNextSeason() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "buf", Role.HC, Difficulty.NO_FIRING, 21)
        simSeason(c)
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != OffseasonStep.CAMP) SeasonEngine.advanceOffseason(c)
        val s = CampGame.state(c)
        assertTrue(s.battles.isNotEmpty(), "a big roster has a close battle somewhere")
        SeasonEngine.advanceOffseason(c) // the staff run the preseason scrimmage
        assertTrue(s.played && s.staffRan)
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        assertEquals(SeasonPhase.REGULAR, c.phase)
        WeekPlanner.bestLineup(c)
        val byId = c.roster.associateBy { it.id }
        for (b in s.battles) {
            val w = byId[b.winnerId] ?: continue
            val l = byId[if (w.id == b.incumbentId) b.challengerId else b.incumbentId] ?: continue
            if (w.injured || l.injured || w.overall < l.overall - 3) continue
            val order = c.depth[b.position]!!
            assertTrue(order.indexOf(w.id) < order.indexOf(l.id), "${b.position} winner ${w.name} is ahead of ${l.name}")
        }
    }

}
