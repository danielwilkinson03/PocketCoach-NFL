package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Facilities
import com.pocketcoach.engine.season.FacilityArea
import com.pocketcoach.engine.season.ProjectKind
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FacilitiesTest {
    private val pack = DataPackLoader.load()

    private fun career(team: String, role: Role = Role.HC) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, 7)

    @Test
    fun startingFacilitiesMatchTheRealProgram() {
        for (id in listOf("phi", "cin", "dal")) {
            val c = career(id)
            val g = Facilities.grade(c)
            assertTrue(abs(g - c.userTeam.facilities) <= 14, "$id grade $g vs data pack ${c.userTeam.facilities}")
        }
        assertTrue(Facilities.grade(career("dal")) > Facilities.grade(career("cin")) + 25)
        // Big clubs raise far more money.
        assertTrue(Facilities.yearlyIncomeK(career("dal")) > Facilities.yearlyIncomeK(career("cin")))
    }

    @Test
    fun upgradeIsBuiltOverTheOffseasonAndHelpsRecruiting() {
        val c = career("car")
        val st = Facilities.state(c)
        st.fundK = 100_000
        val before = Facilities.level(c, FacilityArea.FOOTBALL_BUILDING).level
        val gradeBefore = Facilities.grade(c)
        val cost = Facilities.upgradeCostK(c, FacilityArea.FOOTBALL_BUILDING)
        assertNull(Facilities.canStart(c, FacilityArea.FOOTBALL_BUILDING, ProjectKind.UPGRADE))
        Facilities.start(c, FacilityArea.FOOTBALL_BUILDING, ProjectKind.UPGRADE)
        assertEquals(100_000 - cost, st.fundK)
        assertNotNull(Facilities.canStart(c, FacilityArea.FOOTBALL_BUILDING, ProjectKind.UPGRADE), "one project at a time")
        assertEquals(before, Facilities.level(c, FacilityArea.FOOTBALL_BUILDING).level, "not open yet")
        // Next season it opens.
        SeasonEngine.runOffseason(c.also { finishSeason(it) }, null)
        assertEquals(2027, c.season)
        assertEquals(before + 1, Facilities.level(c, FacilityArea.FOOTBALL_BUILDING).level)
        assertEquals(100, Facilities.level(c, FacilityArea.FOOTBALL_BUILDING).condition)
        assertTrue(Facilities.grade(c) > gradeBefore - 2, "grade ${Facilities.grade(c)} vs $gradeBefore")
        assertTrue(Facilities.state(c).projects.isEmpty())
    }

    @Test
    fun stadiumTakesTwoOffseasonsAndConditionWears() {
        val c = career("car")
        val st = Facilities.state(c)
        st.fundK = 500_000
        val lvl = Facilities.level(c, FacilityArea.STADIUM).level
        val cond = Facilities.level(c, FacilityArea.WEIGHT_ROOM).condition
        Facilities.start(c, FacilityArea.STADIUM, ProjectKind.UPGRADE)
        finishSeason(c); SeasonEngine.runOffseason(c, null)
        assertEquals(lvl, Facilities.level(c, FacilityArea.STADIUM).level, "still building after one offseason")
        assertTrue(Facilities.level(c, FacilityArea.WEIGHT_ROOM).condition < cond, "facilities wear down")
        finishSeason(c); SeasonEngine.runOffseason(c, null)
        assertEquals(lvl + 1, Facilities.level(c, FacilityArea.STADIUM).level)
    }

    @Test
    fun coordinatorsCantSpendButTheGeneralManagerDoes() {
        val c = career("cin", Role.OC)
        assertNotNull(Facilities.canStart(c, FacilityArea.WEIGHT_ROOM, ProjectKind.UPGRADE))
        assertNotNull(Facilities.canCampaign(c))
        Facilities.state(c).fundK = 200_000
        finishSeason(c); SeasonEngine.runOffseason(c, null)
        assertTrue(c.news.any { it.startsWith("The general manager approved") }, "GM spent the fund")
    }

    @Test
    fun donorCampaignOncePerYear() {
        val c = career("car")
        val fund = Facilities.state(c).fundK
        Facilities.campaign(c)
        assertTrue(Facilities.state(c).fundK > fund)
        assertNotNull(Facilities.canCampaign(c))
    }

    @Test
    fun newJobMeansNewFacilities() {
        val c = career("car")
        Facilities.state(c).fundK = 1
        c.userTeamId = "phi"
        assertEquals("phi", Facilities.state(c).teamId)
        assertTrue(Facilities.state(c).fundK > 1)
    }

    @Test
    fun facilitiesSurviveSaving() {
        val c = career("car")
        Facilities.state(c).fundK = 50_000
        Facilities.start(c, FacilityArea.WEIGHT_ROOM, ProjectKind.UPGRADE)
        val back = SaveCodec.decode(SaveCodec.encode(c))
        assertEquals(Facilities.state(c).fundK, Facilities.state(back).fundK)
        assertEquals(1, Facilities.state(back).projects.size)
    }

    private fun finishSeason(c: Career) {
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 40) {
            if (c.userGameThisWeek() == null) {
                if (c.phase == SeasonPhase.POSTSEASON && c.champion != null) break
                SeasonEngine.endWeek(c); continue
            }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        SeasonEngine.reviewSeason(c)
    }
}
