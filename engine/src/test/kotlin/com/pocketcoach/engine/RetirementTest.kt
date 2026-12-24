package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.Retirement
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RetirementTest {
    private val pack = DataPackLoader.load()

    private fun career(team: String = "buf", role: Role = Role.HC, difficulty: Difficulty = Difficulty.NORMAL) =
        SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, difficulty, 11)

    private fun playSeason(c: Career) {
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 60) {
            if (c.userGameThisWeek() == null) {
                if (c.phase == SeasonPhase.POSTSEASON && c.champion != null) break
                SeasonEngine.endWeek(c); continue
            }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, true))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        SeasonEngine.reviewSeason(c)
    }

    private fun throughOffseason(c: Career) {
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
    }

    @Test
    fun retiringIsOnlyBetweenSeasons() {
        val c = career()
        assertNotNull(Retirement.retireProblem(c), "can't walk out mid-season")
        assertNull(Retirement.retire(c))
        playSeason(c)
        assertNull(Retirement.retireProblem(c))
        val yb = Retirement.retire(c, now = 123)!!
        assertTrue(Retirement.isRetired(c))
        assertEquals(1, yb.seasons.size)
        assertEquals(c.season, yb.lastSeason)
        assertEquals(c.userSeason.wins, yb.totals.wins)
        assertFalse(yb.farewell)
        assertTrue(yb.story.isNotEmpty())
        assertNotNull(Retirement.retireProblem(c), "can't retire twice")
    }

    @Test
    fun firedCoachCanRetireButNotAnnounce() {
        val c = career()
        playSeason(c)
        c.fired = true
        assertNotNull(Retirement.announceProblem(c))
        assertNull(Retirement.retireProblem(c))
    }

    @Test
    fun yearbookSurvivesSavingAndExport() {
        val c = career()
        playSeason(c)
        val yb = Retirement.retire(c)!!
        val back = SaveCodec.decode(SaveCodec.encode(c))
        assertNotNull(back.retired)
        assertEquals(yb.totals.record, back.retired!!.totals.record)
        assertEquals(yb.id, Retirement.decode(Retirement.encode(yb)).id)
        val html = Retirement.html(yb)
        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(c.userTeam.club.replace("&", "&amp;") in html)
        assertFalse("<script" in html)
    }

}
