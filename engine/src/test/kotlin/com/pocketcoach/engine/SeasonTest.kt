package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SeasonTest {
    private val pack = DataPackLoader.load()

    /** Plays one season the way the app does, quick-simming the user's games. Returns games the user played. */
    private fun playSeason(c: Career): Int {
        var games = 0
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 40) {
            val g = c.userGameThisWeek()
            if (g == null) {
                SeasonEngine.endWeek(c)
                continue
            }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
            games++
        }
        SeasonEngine.reviewSeason(c)
        return games
    }

    @Test
    fun dataPackHasAll32ClubsInOneFile() {
        assertEquals(32, pack.teams.size)
        assertEquals(pack.teams.size, pack.teams.map { it.id }.toSet().size, "unique ids")
        pack.teams.forEach { assertTrue(it.primaryColor.matches(Regex("#[0-9A-Fa-f]{6}")), it.club) }
    }

    @Test
    fun realScheduleGivesEveryTeamAFullSeasonWithByes() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "kc", Role.HC, Difficulty.NORMAL, 42)
        assertEquals(18, c.regularWeeks)
        for (t in c.teams) {
            val games = c.schedule.filter { it.involves(t.id) }
            assertEquals(17, games.size, "${t.id} games")
            assertEquals(6, games.count { it.division }, "${t.id} division games")
            assertEquals(games.size, games.map { it.week }.toSet().size, "${t.id} plays once per week")
        }
        assertTrue((5..14).all { w -> c.schedule.count { it.week == w } in 13..16 }, "byes are spread out")
        // The next season follows the NFL formula: six division games, home and away.
        c.season++
        val next = com.pocketcoach.engine.season.Schedule.forSeason(c, kotlin.random.Random(1))
        for (t in c.teams) {
            val g = next.filter { it.involves(t.id) }
            assertEquals(17, g.size, "${t.id} next season")
            assertEquals(6, g.count { it.division }, "${t.id} division games next season")
            assertEquals(17, g.map { it.week }.toSet().size, "${t.id} plays once a week next season")
        }
        assertEquals(setOf("phi", "dal"), next.filter { it.involves("phi") && it.involves("dal") }.map { it.homeId }.toSet())
    }

    @Test
    fun fullSeasonRunsThroughPostseasonAndIntoNextSeason() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "buf", Role.OC, Difficulty.NORMAL, 7)
        val games = playSeason(c)
        assertTrue(games >= 12, "user played $games games")
        assertEquals(272, c.schedule.count { it.week <= c.regularWeeks }, "a full NFL regular season")
        assertEquals(SeasonPhase.REVIEW, c.phase)
        assertNotNull(c.champion, "a champion was crowned")
        assertEquals(14, c.playoffSeeds.size)
        assertEquals(listOf(6, 4, 2, 1), c.schedule.filter { it.week > c.regularWeeks }.groupBy { it.week }.toSortedMap().values.map { it.size }, "wild card, divisional, conference title games, Super Bowl")
        assertEquals(1, c.history.size)
        val totalWins = c.teams.sumOf { it.wins }
        val totalLosses = c.teams.sumOf { it.losses }
        assertTrue(totalWins > 0 && totalLosses > 0)
        println("Season 1: ${c.userSeason.record}, ${c.history.last().finish}. Champion ${c.champion}. Offers ${c.offers.size}")

        val rosterBefore = c.roster.size
        SeasonEngine.runOffseason(c, null)
        assertEquals(2027, c.season)
        assertEquals(SeasonPhase.REGULAR, c.phase)
        // Players on injured reserve don't count against the 53.
        assertTrue(c.roster.count { !it.reserve } in 46..53, "roster refilled ($rosterBefore before, ${c.roster.size} after)")
        playSeason(c)
        assertEquals(2, c.history.size)
        assertEquals(14, c.playoffSeeds.size)
        assertNotNull(c.champion)
        println("Season 2: champion ${c.champion}")
    }

    @Test
    fun saveRoundTripKeepsEverything() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "jax", Role.DC, Difficulty.RUTHLESS, 99)
        repeat(3) {
            while (c.userGameThisWeek() == null) SeasonEngine.endWeek(c) // bye week
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, false, true))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        val text = SaveCodec.encode(c)
        val back = SaveCodec.decode(text)
        assertEquals(text, SaveCodec.encode(back))
        assertEquals(c.week, back.week)
        assertEquals(c.roster.map { it.name }, back.roster.map { it.name })
        if (System.getenv("WRITE_SAVE_FIXTURE") != null) File("src/test/resources/saves/v${Career.CURRENT_SAVE_VERSION}.json").writeText(text)
    }

}
