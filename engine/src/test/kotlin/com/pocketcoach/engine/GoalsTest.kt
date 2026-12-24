package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.GoalKind
import com.pocketcoach.engine.season.Goals
import com.pocketcoach.engine.season.JobLevel
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.SeasonRecord
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GoalsTest {
    private val pack = DataPackLoader.load()

    private fun career(id: String, role: Role = Role.HC, difficulty: Difficulty = Difficulty.NORMAL) =
        SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, id, role, difficulty, 42)

    private fun target(c: Career, kind: GoalKind) = c.goals.first { it.kind == kind }.target

    @Test
    fun winGoalFollowsTheRosterNotJustTheName() {
        for (id in listOf("buf", "bal", "sea", "pit", "lv", "ind", "car", "hou")) {
            val c = career(id)
            val p = Goals.project(c)
            val lvl = Goals.level(c)
            val wins = target(c, GoalKind.WINS)
            assertTrue(wins.toDouble() in (p.wins - 1.0)..(p.wins + 1.6), "$id ($lvl): goal $wins vs projection ${p.wins}")
            // Big jobs ask for more than the projection, rebuilding jobs for less.
            if (lvl == JobLevel.POWERHOUSE) assertTrue(wins >= p.wins.toInt(), "$id asks at least the projection")
            if (lvl == JobLevel.BUILDING) assertTrue(wins <= p.wins + 0.5, "$id is patient")
            assertTrue(c.goals.all { it.note.isNotEmpty() }, "$id: every goal explains itself")
        }
    }

    @Test
    fun highLevelJobsCarryHighExpectations() {
        val georgia = career("buf")
        assertEquals(JobLevel.POWERHOUSE, Goals.level(georgia))
        assertTrue(georgia.goals.any { it.kind == GoalKind.MAKE_PLAYOFF }, "contender: playoff or bust")
        val car = career("car")
        assertEquals(JobLevel.SOLID, Goals.level(car))
        assertFalse(car.goals.any { it.kind == GoalKind.MAKE_PLAYOFF })
        // Philadelphia's GM wants Dallas beaten.
        val phi = career("phi")
        assertEquals("dal", phi.goals.first { it.kind == GoalKind.BEAT_RIVAL }.opponentId)
    }

    @Test
    fun coordinatorsAreJudgedOnTheirUnitAgainstTheProjection() {
        for (id in listOf("det", "car")) {
            val oc = career(id, Role.OC)
            val p = Goals.project(oc)
            val ppg = target(oc, GoalKind.POINTS_FOR_PER_GAME)
            assertTrue(ppg.toDouble() in (p.pointsFor - 1)..(p.pointsFor + 2.6), "$id OC: $ppg vs ${p.pointsFor}")
            assertFalse(oc.goals.any { it.kind == GoalKind.BEAT_RIVAL }, "the rival goal is the head coach's")
            val dc = career(id, Role.DC)
            val pa = target(dc, GoalKind.POINTS_AGAINST_PER_GAME)
            assertTrue(pa.toDouble() in (p.pointsAgainst - 2.6)..(p.pointsAgainst + 1), "$id DC: $pa vs ${p.pointsAgainst}")
        }
    }

    @Test
    fun hotSeatReactsToSurprisesAndJobSize() {
        val georgia = career("buf")
        val car = career("car")
        val upsetLoss = Goals.hotSeatAfterGame(georgia, false, 17, 20, 0.9, 30.0, 18.0)
        val expectedLoss = Goals.hotSeatAfterGame(georgia, false, 17, 20, 0.2, 18.0, 30.0)
        assertTrue(upsetLoss > expectedLoss, "losing as a big favorite hurts more: $upsetLoss vs $expectedLoss")
        assertTrue(expectedLoss >= 1, "a loss is never good news")
        assertTrue(Goals.hotSeatAfterGame(georgia, true, 30, 3, 0.95, 30.0, 18.0) <= -1, "a win is never bad news")
        assertTrue(Goals.hotSeatAfterGame(car, true, 21, 17, 0.2, 18.0, 30.0) < -3, "an upset win helps")
        assertTrue(Goals.hotSeatAfterGame(georgia, false, 17, 20, 0.9, 17.0, 20.0) > Goals.hotSeatAfterGame(car, false, 17, 20, 0.9, 17.0, 20.0), "big jobs react harder")
    }

    @Test
    fun firstSeasonIsAHoneymoonExceptOnRuthless() {
        val c = career("pit")
        c.missedGoalSeasons = 2
        assertFalse(Goals.firedAtSeasonEnd(c), "no firing after one season on Normal")
        c.history += SeasonRecord(c.season - 1, c.userTeamId, c.role, 4, 13, "Missed the playoffs", 0, 3)
        assertTrue(Goals.firedAtSeasonEnd(c), "two missed years in the job")
        // A rebuilding job gives a third year on Normal.
        val car = career("ten").apply { missedGoalSeasons = 2; history += SeasonRecord(season - 1, userTeamId, role, 2, 15, "", 0, 3) }
        assertFalse(Goals.firedAtSeasonEnd(car))
        // Ruthless contender: one bad first year is enough.
        val buf = career("buf", difficulty = Difficulty.RUTHLESS).apply { missedGoalSeasons = 1 }
        assertTrue(Goals.firedAtSeasonEnd(buf))
        assertFalse(Goals.firedAtSeasonEnd(career("buf", difficulty = Difficulty.NO_FIRING).apply { missedGoalSeasons = 5; hotSeat = 100 }))
    }

    @Test
    fun aPlayedSeasonGradesEveryGoalAndSaves() {
        val c = career("pit")
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 40) {
            if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); continue }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        SeasonEngine.reviewSeason(c)
        assertTrue(c.goals.all { it.met != null })
        assertFalse(c.fired, "never fired after a first season on Normal")
        val back = SaveCodec.decode(SaveCodec.encode(c))
        assertEquals(c.goals.map { it.note to it.opponentId }, back.goals.map { it.note to it.opponentId })
        assertEquals(c.expectedWins, back.expectedWins)
        assertNotNull(back.goals.firstOrNull { it.kind == GoalKind.WINS })
    }
}
