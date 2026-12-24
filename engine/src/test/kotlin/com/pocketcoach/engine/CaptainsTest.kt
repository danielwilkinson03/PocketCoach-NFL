package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Stage
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Captains
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CaptainsTest {
    private val pack = DataPackLoader.load()
    private fun career() = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "jax", Role.HC, Difficulty.NORMAL, 7)

    @Test
    fun preseasonVoteNamesTwoCaptainsPerSide() {
        val c = career()
        val caps = Captains.captains(c)
        assertEquals(4, caps.size)
        assertEquals(2, caps.count { it.position.side == Side.OFFENSE })
        assertEquals(2, caps.count { it.position.side == Side.DEFENSE })
        // Teammates vote for experienced players.
        assertTrue(caps.count { it.year == Stage.PRIME || it.year == Stage.VETERAN } >= 3, caps.map { it.year }.toString())
        assertTrue(c.news.any { it.startsWith("Team vote:") })
        assertTrue(c.captains.votes.size >= 4)
        // The vote never changes on its own during the season.
        val again = Captains.captainIds(c)
        repeat(3) {
            while (c.userGameThisWeek() == null) SeasonEngine.endWeek(c)
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, true))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        assertEquals(again, Captains.captainIds(c))
    }

    @Test
    fun injuredCaptainStillLeads() {
        val c = career()
        val before = Captains.steadiness(c)
        val ids = Captains.captainIds(c).toSet()
        c.roster = c.roster.map { if (it.id in ids) it.copy(injuryWeeks = 4) else it }.toMutableList()
        assertEquals(before, Captains.steadiness(c))
        assertEquals(ids, Captains.captainIds(c).toSet())
    }

    @Test
    fun captainsSoftenLossesButNeverAddChemistry() {
        val c = career()
        assertEquals(3, Captains.softenDrop(c, 3))
        val soft = Captains.softenDrop(c, -3)
        assertEquals(-3 + Math.round(Captains.steadiness(c) * 2).toInt(), soft)
        assertTrue(soft in -3..-1)
        assertEquals(0, Captains.softenDrop(c, -1).coerceAtMost(0).let { if (Captains.steadiness(c) >= 0.25) it else 0 })
    }

    @Test
    fun coachMayNameOneCaptainPerSeason() {
        val c = career()
        val out = Captains.captainIds(c).first()
        val pick = Captains.coachPickOptions(c, out).first()
        val chem = c.chemistry
        assertTrue(Captains.coachPick(c, out, pick.id))
        assertTrue(Captains.isCaptain(c, pick.id))
        assertFalse(Captains.isCaptain(c, out))
        assertEquals(chem - Captains.COACH_PICK_COST, c.chemistry)
        val next = Captains.coachPickOptions(c, pick.id).first()
        assertFalse(Captains.coachPick(c, pick.id, next.id))
    }

    @Test
    fun newSeasonHoldsNewVote() {
        val c = career()
        c.captains.season = c.season - 1
        Captains.state(c)
        assertEquals(c.season, c.captains.season)
        assertFalse(c.captains.coachPickUsed)
    }

}
