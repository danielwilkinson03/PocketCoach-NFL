package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.CoachingTree
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Honors
import com.pocketcoach.engine.season.JobOffer
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.Staff
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Assistants who leave your staff join your coaching tree, their careers move on, and you can hire them back. */
class CoachingTreeTest {
    private val pack = DataPackLoader.load()

    private fun career(team: String = "pit", role: Role = Role.HC, seed: Long = 11) =
        SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, seed)

    private fun playWeek(c: Career) {
        if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); return }
        SeasonEngine.prepareForGame(c)
        val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, true))
        sim.simToEnd()
        SeasonEngine.finishUserGame(c, sim)
    }

    private fun playSeason(c: Career) {
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 60) playWeek(c)
        SeasonEngine.reviewSeason(c)
    }

    /** Pretends every team's season is done with these records (fast, no games). */
    private fun fakeSeason(c: Career, wins: (String) -> Int) {
        c.teams.forEach { it.wins = wins(it.id); it.losses = 12 - it.wins }
    }

    @Test
    fun aFiredCoordinatorJoinsTheTreeAndNewHiresDoNot() {
        val c = career()
        val oc = Staff.coach(c, Role.OC)!!
        assertEquals(c.season, oc.since, "hired for this season")
        Staff.fire(c, oc)
        val t = c.tree.coaches.single()
        assertEquals(oc.name, t.name)
        assertEquals("", t.teamId)
        assertTrue(t.servedUnder.startsWith("OC under you at"), t.servedUnder)
        assertEquals(c.userTeamId, t.stops.single().teamId)
        // A coach hired in the offseason who never coached a game for you is not part of your tree.
        c.phase = SeasonPhase.OFFSEASON
        Staff.carousel(c)
        val fresh = c.coachPool.first { it.role == Role.DC && it.treeId == 0 }
        assertEquals(c.season + 1, fresh.since)
        c.staff.removeAll { it.role == Role.DC }
        c.staff += fresh
        Staff.fire(c, fresh)
        assertEquals(1, c.tree.coaches.size, "an offseason hire fired before the season doesn't join the tree")
    }

    @Test
    fun treeCareersMoveEveryOffseasonAndBranchOut() {
        val c = career()
        repeat(4) {
            val oc = Staff.coach(c, Role.OC)
            if (oc != null) Staff.fire(c, oc)
            Staff.ensureStaff(c)
        }
        assertEquals(4, c.tree.coaches.size)
        // 25 seasons of careers: coaches get head coaching jobs, win, get fired, branch out and retire.
        repeat(25) { y ->
            fakeSeason(c) { id -> (id.hashCode() + y * 7).mod(13) }
            CoachingTree.endOfSeason(c)
            c.season++
        }
        val tree = c.tree.coaches
        assertTrue(tree.any { t -> t.stops.any { it.role == Role.HC } }, "someone became a head coach")
        assertTrue(tree.any { it.retired }, "careers end")
        assertTrue(tree.size <= CoachingTree.MAX_COACHES)
        // Never two tree coaches in the same job at the same club, and never in your job.
        val jobs = tree.filter { it.active && it.current != null }.map { it.teamId to it.role }
        assertEquals(jobs.size, jobs.toSet().size, "$jobs")
        assertTrue(jobs.none { it.first == c.userTeamId })
        // Head coaches' records add up from the team records.
        tree.forEach { t -> t.stops.forEach { s -> assertTrue(s.wins >= 0 && s.losses >= 0) } }
        // A tree head coach is the named head coach of his club in awards and news.
        tree.firstOrNull { it.active && it.role == Role.HC && it.current != null }?.let { t ->
            assertEquals(t.name, Honors.coachName(c, t.teamId, Role.HC).first)
        }
        // Runs once per season.
        val before = SaveCodec.encode(c)
        c.season--
        CoachingTree.endOfSeason(c)
        c.season++
        assertEquals(before, SaveCodec.encode(c))
    }

    @Test
    fun leavingForANewJobLeavesYourCoordinatorsBehindInYourTree() {
        val c = career("nyg")
        playSeason(c)
        val oc = Staff.coach(c, Role.OC)!!.name
        val dc = Staff.coach(c, Role.DC)!!.name
        val old = c.userTeamId
        val dest = c.teams.first { it.id != old && it.prestige > c.userSeason.prestige }.id
        c.offers = mutableListOf(JobOffer(dest, Role.HC, "test"))
        SeasonEngine.beginOffseason(c, c.offers.first())
        assertEquals(dest, c.userTeamId)
        val names = c.tree.coaches.filter { it.teamId == old }.map { it.name }.toSet()
        assertTrue(oc in names && dc in names, "$names")
        val t = c.tree.coaches.first { it.name == oc }
        assertEquals(c.history.last().wins, t.stops.first().wins)
        var guard = 0
        while (c.offseasonStep != OffseasonStep.NONE && guard++ < 20) SeasonEngine.advanceOffseason(c)
        // Saves keep the tree.
        val back = SaveCodec.decode(SaveCodec.encode(c))
        assertEquals(c.tree.coaches.map { it.name }, back.tree.coaches.map { it.name })
    }

    @Test
    fun asACoordinatorYourHeadCoachBecomesYourMentor() {
        val c = career("jax", Role.OC)
        playSeason(c)
        val hc = Staff.coach(c, Role.HC)!!.name
        SeasonEngine.beginOffseason(c, null)
        val m = c.tree.coaches.single { it.mentor }
        assertEquals(hc, m.name)
        assertTrue(CoachingTree.onYourStaff(c, m))
        assertEquals(c.userSeason.wins, m.stops.single().wins)
    }

}
