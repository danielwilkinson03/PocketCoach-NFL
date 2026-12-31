package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.PositionGroup
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.PositionCoach
import com.pocketcoach.engine.season.PositionCoaches
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PositionCoachesTest {
    private val pack = DataPackLoader.load()

    private fun career(team: String, role: Role, seed: Long) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NORMAL, seed)

    private fun setAll(c: Career, rating: Int) {
        c.positionCoaches = PositionGroup.entries.map { PositionCoach("Coach ${it.name}", it, rating, rating, 100, 45) }.toMutableList()
    }

    @Test
    fun effectsStayModest() {
        val c = career("kc", Role.HC, 3)
        setAll(c, 99)
        PositionGroup.entries.forEach { assertTrue(PositionCoaches.developmentFactor(c, it) <= 1.15) }
        assertTrue(PositionCoaches.scoutingFactor(c, Position.QB) <= 1.2)
        c.positionCoaches.clear()
        PositionGroup.entries.forEach { assertTrue(PositionCoaches.developmentFactor(c, it) >= 0.85) }
        // A coach at the usual level for the club is the even line.
        setAll(c, PositionCoaches.usualLevel(c))
        assertEquals(1.0, PositionCoaches.developmentFactor(c, PositionGroup.OL), 1e-9)
        assertEquals(1.0, PositionCoaches.scoutingFactor(c, Position.CB), 1e-9)
        assertEquals(0, PositionCoaches.offseasonBonus(c, PositionGroup.OL))
    }

    @Test
    fun coordinatorsRunTheirOwnSide() {
        val c = career("jax", Role.OC, 4)
        val qb = PositionCoaches.candidates(c, PositionGroup.QB).minByOrNull { it.salaryK }!!
        val dl = PositionCoaches.candidates(c, PositionGroup.DL).first()
        assertNotNull(PositionCoaches.hire(c, dl))
        assertNull(PositionCoaches.hire(c, qb))
        assertEquals(qb.name, PositionCoaches.coach(c, PositionGroup.QB)!!.name)
        assertTrue(qb !in c.positionPool)
        // Firing leaves the spot to a graduate assistant (vacant rating) until the next season.
        PositionCoaches.fire(c, PositionCoaches.coach(c, PositionGroup.QB)!!)
        assertNull(PositionCoaches.coach(c, PositionGroup.QB))
        PositionCoaches.fire(c, PositionCoaches.coach(c, PositionGroup.DL)!!)
        assertNotNull(PositionCoaches.coach(c, PositionGroup.DL), "an OC can't fire the DL coach")
    }

    private fun playSeason(c: Career) {
        var guard = 0
        while (c.phase == SeasonPhase.REGULAR && guard++ < 40) {
            if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); continue }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
    }

    private fun avgGain(before: List<Player>, after: List<Player>): Double {
        val now = after.associateBy { it.id }
        return before.filter { it.potential - it.overall >= 4 }.mapNotNull { b -> now[b.id]?.let { it.overall - b.overall } }.average()
    }

    @Test
    fun greatDevelopersHelpGrowthWithoutBreakingBalance() {
        // A veteran roster has only a handful of growing players, so average several clubs: four alone swing by a third.
        val clubs = listOf("kc" to 21L, "chi" to 21L, "ne" to 21L, "car" to 21L, "dal" to 23L, "nyj" to 23L, "sea" to 23L, "ten" to 23L)
        fun gain(rating: Int) = clubs.map { (id, seed) ->
            val c = career(id, Role.HC, seed).also { setAll(it, rating) }
            val before = c.roster.toList()
            playSeason(c)
            avgGain(before, c.roster)
        }.average()
        val w = gain(40)
        val g = gain(95)
        println("In-season gain: weak position coaches %.2f, great %.2f".format(w, g))
        assertTrue(g > w, "better coaches grow players faster")
        // About half again as much growth (1.2 to 1.55 points over 16 clubs); the gap moves with the roster's mix of young players.
        assertTrue(g < w * 1.5 && g - w < 0.95, "a modest edge: $g vs $w")
    }

    @Test
    fun seasonEndCarouselRefreshesThePool() {
        val c = career("kc", Role.HC, 5)
        c.positionPool.clear()
        val news = PositionCoaches.carousel(c)
        assertTrue(c.positionPool.isNotEmpty())
        assertTrue(c.positionCoaches.all { it.years == 1 } || news.isNotEmpty())
    }

}
