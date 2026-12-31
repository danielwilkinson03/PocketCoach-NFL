package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Stage
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Focus
import com.pocketcoach.engine.season.MoveFit
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.PositionChanges
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.WeekPlanner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PositionChangesTest {
    private val pack = DataPackLoader.load()

    private fun movable(c: Career, pos: Position) =
        c.roster.filter { it.position == pos && PositionChanges.blocker(c, it) == null }.maxBy { it.overall }

    private fun offseason(team: String = "phi", role: Role = Role.HC, seed: Long = 5): Career {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NORMAL, seed)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
        assertEquals(OffseasonStep.RESIGN, c.offseasonStep)
        return c
    }

    @Test
    fun movesOnlyHappenInTheOffseason() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "phi", Role.HC, Difficulty.NORMAL, 5)
        val s = c.roster.first { it.position == Position.S && it.year != Stage.VETERAN }
        assertNotNull(PositionChanges.blocker(c, s))
        assertTrue(PositionChanges.move(c, s.id, Position.LB).isFailure)
        assertEquals(Position.S, c.roster.first { it.id == s.id }.position)
    }

    @Test
    fun safetyToLinebackerHasALearningCurveAndCanBeUndone() {
        val c = offseason()
        val s = movable(c, Position.S)
        val pv = PositionChanges.preview(c, s, Position.LB)!!
        assertEquals(MoveFit.GOOD, pv.fit)
        assertTrue(pv.nowOverall < pv.learnedOverall, "he starts below what he'll be once he learns it")
        assertTrue(pv.learnedOverall in (s.overall - 15)..(s.overall + 4), "a good-fit move keeps most of his talent: ${s.overall} -> ${pv.learnedOverall}")
        assertTrue(PositionChanges.move(c, s.id, Position.LB).isSuccess)
        val m = c.roster.first { it.id == s.id }
        assertEquals(Position.LB, m.position)
        assertEquals(Position.S, m.movedFrom)
        assertEquals(MoveFit.GOOD.learn, m.learning)
        assertEquals(pv.nowOverall, m.overall)
        assertEquals(pv.learnedOverall, PositionChanges.learnedOverall(m))
        assertTrue(m.potential >= pv.learnedOverall)
        assertTrue(s.id in c.depth[Position.LB]!!, "on the linebacker depth chart")
        assertTrue(s.id !in (c.depth[Position.S] ?: mutableListOf()), "off the safety depth chart")
        assertTrue(s.id in WeekPlanner.ordered(c, Position.LB).map { it.id })
        // A second move in the same offseason has to wait for an undo.
        assertNotNull(PositionChanges.blocker(c, m))
        assertTrue(PositionChanges.undo(c, s.id))
        assertEquals(s, c.roster.first { it.id == s.id }, "undo puts him back exactly as he was")
        assertTrue(s.id in c.depth[Position.S]!!)
        assertTrue(s.id !in c.depth[Position.LB]!!)
        assertTrue(c.positionMoves.isEmpty())
    }

    @Test
    fun coordinatorsOnlyMoveTheirOwnSide() {
        val oc = offseason(role = Role.OC)
        val wr = movable(oc, Position.WR)
        assertTrue(PositionChanges.options(oc, wr).none { it.first.side != Position.WR.side })
        assertTrue(PositionChanges.move(oc, wr.id, Position.CB).isFailure)
        assertTrue(PositionChanges.move(oc, wr.id, Position.TE).isSuccess)
        assertTrue(PositionChanges.options(oc, movable(oc, Position.S)).isEmpty())
        val dc = offseason(role = Role.DC)
        assertTrue(PositionChanges.options(dc, movable(dc, Position.S)).map { it.first }.toSet() == setOf(Position.CB, Position.LB))
        assertNotNull(PositionChanges.twoWayBlocker(dc, movable(dc, Position.CB), Position.WR))
    }

    @Test
    fun twoWayPlayersAreRare() {
        var players = 0
        var eligible = 0
        val teamsWithOne = mutableSetOf<String>()
        for (t in pack.teams.filter { it.prestige >= 60 }.take(20)) {
            val c = offseason(t.id)
            for (p in c.roster.filter { PositionChanges.blocker(c, it) == null }) {
                players++
                val ok = PositionChanges.twoWayOptions(p).filter { PositionChanges.twoWayBlocker(c, p, it) == null }
                if (ok.isNotEmpty()) { eligible++; teamsWithOne += t.id; println("  ${p.position}->${ok} ovr ${p.overall} spd ${p.ratings.speed} agi ${p.ratings.agility} str ${p.ratings.strength} sta ${p.ratings.stamina} 2nd ${ok.map { PositionChanges.twoWayOverall(p, it) }}") }
            }
        }
        println("two-way eligible: $eligible of $players players, ${teamsWithOne.size} of 20 strong teams")
        assertTrue(eligible * 100 < players * 2, "under 2 in 100 players can go both ways ($eligible of $players)")
        val hunter = pack.teams.first { it.id == "jax" }.let { offseason("jax").roster.first { p -> p.name == "Travis Hunter" } }
        assertEquals(Position.CB, hunter.twoWay, "the one real two-way star plays both ways")
        assertTrue(teamsWithOne.size <= 8, "most strong teams have nobody who can")
    }

}
