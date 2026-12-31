package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.PositionGroup
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import com.pocketcoach.engine.sim.PlayMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Short weeks and travel, flexed games, and resting starters in the last week. */
class GameWeekTest {
    private fun career(id: String = "det", seed: Long = 8, role: Role = Role.HC) =
        SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, id, role, Difficulty.NORMAL, seed)

    private fun day(g: ScheduledGame) = LocalDate.parse(g.date)

    private fun gaps(c: Career, id: String) = c.gamesFor(id).filter { it.week <= c.regularWeeks }.map(::day)
        .zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }

    /** Skip to [week] with quick made-up results, running the weekly hook as the season does. */
    private fun skipTo(c: Career, week: Int) {
        val rng = Random(c.worldSeed)
        while (c.week < week) {
            for (g in c.schedule.filter { it.week == c.week && !it.played }) { SeasonEngine.simOther(c, g, rng); SeasonEngine.applyResult(c, g) }
            SeasonEngine.updateRankings(c)
            c.week++
            GameWeek.weekStart(c)
        }
    }

    private fun lockedCareer(role: Role = Role.HC): Career {
        val c = career(role = role)
        skipTo(c, 18)
        c.gameWeek.locked[c.userTeamId] = 1
        c.gameWeek.sitting.clear()
        c.gameWeek.resting.clear()
        return c
    }

    @Test
    fun laterSeasonsHaveOverseasGamesAndFairRest() {
        val c = career()
        for (season in 2027..2032) {
            c.season = season
            val games = Schedule.forSeason(c, Random(season.toLong()))
            c.schedule = games.toMutableList()
            assertEquals(272, games.size)
            val abroad = games.filter { it.neutral }
            assertTrue(abroad.size in 6..8, "$season: ${abroad.size} overseas games")
            assertEquals(abroad.size * 2, abroad.flatMap { listOf(it.homeId, it.awayId) }.toSet().size, "nobody goes twice")
            for (t in c.teams) {
                val g = gaps(c, t.id)
                assertTrue(g.min() >= 4, "$season ${t.id} rest $g")
                assertTrue(g.count { it <= 5 } <= 2, "$season ${t.id} short weeks $g")
                assertTrue(games.count { it.homeId == t.id && !it.neutral } >= 8, "$season ${t.id} home games")
            }
        }
    }

    @Test
    fun shortWeeksByesAndTravelMoveEnergy() {
        val c = career("det")
        val thursday = c.schedule.first { g -> g.week > 1 && day(g).dayOfWeek == DayOfWeek.THURSDAY && TravelRest.daysRest(c, g.homeId, g) == 4 }
        assertTrue(TravelRest.report(c, thursday.homeId, thursday).energy <= TravelRest.SHORT_WEEK)
        val bye = c.schedule.first { g -> !g.neutral && g.homeId != "det" && (TravelRest.daysRest(c, g.homeId, g) ?: 0) >= 13 }
        assertEquals(TravelRest.BYE, TravelRest.report(c, bye.homeId, bye).energy)
        val london = c.schedule.first { it.city == "London" }
        val trip = assertNotNull(TravelRest.trip(c, london.homeId, london))
        assertTrue(trip.overseas && trip.hours in 4..8, "London is ${trip.hours} hours ahead")
        assertTrue(TravelRest.report(c, london.homeId, london).energy <= -5)
        // A normal home game on a normal week changes nothing.
        val plain = c.schedule.first { g -> !g.neutral && TravelRest.daysRest(c, g.homeId, g) == 7 && !c.schedule.any { it.week == g.week - 1 && it.neutral && it.involves(g.homeId) } }
        assertEquals(0, TravelRest.report(c, plain.homeId, plain).energy)
        // Two clubs in the same stadium don't travel to each other.
        assertNull(TravelRest.trip(c, "nyg", ScheduledGame(5, "nyj", "nyg", false, venue = "MetLife Stadium", date = "2026-10-11", time = "13:00")))
    }

    @Test
    fun yourEnergyAndTheirsBothFollowTheSchedule() {
        val c = career("det")
        val g = c.schedule.first { it.involves("det") && it.neutral }
        c.week = g.week
        val before = WeekPlanner.projectedEnergy(c, PositionGroup.OL)
        assertTrue(TravelRest.canFlyEarly(c))
        assertEquals(3, TravelRest.planKeys(c))
        WeekPlanner.planOptions(Role.HC).take(3).forEach { c.prep.gamePlan += it }
        TravelRest.setFlyEarly(c, true)
        assertTrue(WeekPlanner.projectedEnergy(c, PositionGroup.OL) > before, "flying early helps")
        assertEquals(2, c.prep.gamePlan.size, "and costs a game plan key")
        val opp = g.opponentOf("det")
        val theirs = SeasonEngine.opponentGameTeam(c, opp).players.maxOf { it.energy }
        assertEquals((SeasonEngine.STANDARD_WEEK_ENERGY + TravelRest.clubEnergy(c, opp)), theirs)
    }

    @Test
    fun gamesAreFlexedInsideTheLeaguesWindows() {
        var total = 0
        for (seed in 1L..4L) {
            val c = career("chi", seed)
            if (seed % 2 == 0L) { c.season = 2028; c.schedule = Schedule.forSeason(c, Random(seed)).toMutableList() }
            skipTo(c, 18)
            val moves = c.gameWeek.moves
            total += moves.size / 2
            if (System.getenv("SHOW") != null) moves.forEach { println("seed $seed wk${it.week} (told wk${it.announced}) ${it.awayId}@${it.homeId} ${FlexSchedule.whenText(it.fromDate, it.fromTime)} -> ${FlexSchedule.whenText(it.toDate, it.toTime)}") }
            for (m in moves) {
                val to = ScheduledGame(m.week, m.homeId, m.awayId, false, date = m.toDate, time = m.toTime)
                when (FlexSchedule.slotOf(to)) {
                    FlexSchedule.Slot.SUNDAY -> assertTrue(m.week in 5..17 && m.week - m.announced == if (m.week <= 13) 1 else 0)
                    FlexSchedule.Slot.MONDAY -> assertTrue(m.week in 12..17 && m.week - m.announced == 1)
                    FlexSchedule.Slot.THURSDAY -> assertTrue(m.week in 13..17 && m.week - m.announced == 3)
                    null -> assertEquals(DayOfWeek.SUNDAY, LocalDate.parse(m.toDate).dayOfWeek)
                }
            }
            assertTrue(moves.count { it.week in 5..10 && it.toTime == "20:20" } <= 2)
            for (t in c.teams) assertTrue(gaps(c, t.id).min() >= 4, "${t.id} ${gaps(c, t.id)}")
            val last = c.schedule.filter { it.week == 18 }
            assertEquals(2, last.count { day(it).dayOfWeek == DayOfWeek.SATURDAY })
            assertEquals(1, last.count { it.time == "20:20" })
            assertTrue(last.all { day(it).dayOfWeek == DayOfWeek.SATURDAY || day(it).dayOfWeek == DayOfWeek.SUNDAY })
            // One Sunday night and at least one Monday night game are still there every week.
            for (w in 2..17) assertEquals(1, c.schedule.count { it.week == w && FlexSchedule.slotOf(it) == FlexSchedule.Slot.SUNDAY }, "week $w")
        }
        assertTrue(total in 6..40, "$total flexed games in four seasons")
    }

    @Test
    fun aLockedSeedNeverChanges() {
        var locks = 0
        for (seed in 1L..5L) {
            val c = career("chi", seed)
            skipTo(c, 18)
            if (seed == 1L) {
                c.gameWeek.locksReady = false
                val t = System.nanoTime()
                SeedLocks.ensure(c)
                println("seed locks took ${(System.nanoTime() - t) / 1_000_000} ms; ${c.gameWeek.locked} locked, ${c.gameWeek.out.size} out")
            }
            val locked = c.gameWeek.locked.toMap()
            val out = c.gameWeek.out.toSet()
            locks += locked.size
            assertTrue(out.size in 4..18, "${out.size} clubs are out")
            repeat(12) { k ->
                val rng = Random(seed * 100 + k)
                for (g in c.schedule.filter { it.week == 18 }) { g.homeScore = null; SeasonEngine.simOther(c, g, rng) }
                for (conf in Postseason.CONFERENCES) {
                    if (c.schedule.any { it.week == 18 && it.tied }) continue
                    val order = Postseason.picture(c, conf).map { it.id }
                    for ((id, s) in locked) if (c.info(id).conference == conf) assertEquals(id, order[s - 1], "seed $seed")
                    assertTrue(order.take(7).none { it in out })
                }
            }
        }
        assertTrue(locks > 0, "someone is locked in over five seasons")
    }

    @Test
    fun restingStartersKeepsThemFreshAndCostsYou() {
        val c = lockedCareer()
        assertEquals(1, RestStarters.offered(c))
        assertTrue(WeekTodo.items(c).any { it.target == TodoTarget.REST_STARTERS && it.needsYou })
        val chance = Analysis.winChance(c, c.userGameThisWeek()!!)
        RestStarters.choose(c, RestStarters.Plan.EVERYONE)
        val sat = RestStarters.sitting(c)
        assertTrue(sat.size in 9..16, "${sat.size} sit")
        assertTrue(Analysis.winChance(c, c.userGameThisWeek()!!) < chance - 0.1, "the backups are underdogs")
        SeasonEngine.prepareForGame(c)
        val sim = SeasonEngine.startLiveGame(c, PlayMode.QUICK_SIM, true, true)
        val me = sim.team(sim.userSide)
        assertTrue(me.players.none { it.id in sat })
        for (pos in Position.entries) assertTrue(me.starters(pos, com.pocketcoach.engine.data.RosterGen.startersAt(pos)).toSet().size == com.pocketcoach.engine.data.RosterGen.startersAt(pos), "$pos is full")
        assertEquals(1, sim.team(if (sim.userSide == com.pocketcoach.engine.sim.TeamSide.HOME) com.pocketcoach.engine.sim.TeamSide.AWAY else com.pocketcoach.engine.sim.TeamSide.HOME).chemistry, "they take it as an insult")
        // Nobody can be put back once the game has started.
        RestStarters.toggle(c, sat.first())
        assertEquals(sat, RestStarters.sitting(c))
        sim.simToEnd()
        val before = c.roster.associateBy { it.id }
        SeasonEngine.finishUserGame(c, sim)
        for (id in sat) {
            val p = c.roster.firstOrNull { it.id == id } ?: continue
            assertTrue(p.energy >= before.getValue(id).energy, "${p.name} is fresher")
            assertEquals(0, p.injuryWeeks, "${p.name} is unhurt")
        }
        assertEquals(sat, c.gameWeek.rusty.toSet())
    }

    @Test
    fun rustWearsOffAfterOneGame() {
        val c = career()
        val qb = SeasonEngine.userGameTeam(c, emptySet()).qb
        GameWeek.state(c).rusty += qb.id
        assertTrue(SeasonEngine.userGameTeam(c, emptySet()).players.first { it.id == qb.id }.ratings.throwPower < qb.ratings.throwPower)
        LeagueMeasure.playWeek(c)
        assertTrue(c.gameWeek.rusty.isEmpty())
    }

    @Test
    fun coordinatorsOnlyRestTheirOwnSide() {
        val c = lockedCareer(Role.OC)
        RestStarters.choose(c, RestStarters.Plan.EVERYONE)
        val sat = RestStarters.sitting(c)
        assertTrue(sat.isNotEmpty() && c.roster.filter { it.id in sat }.all { it.position.side == Side.OFFENSE })
    }

    @Test
    fun aLockedOpponentPlaysItsBackups() {
        val c = career()
        skipTo(c, 18)
        val opp = c.userGameThisWeek()!!.opponentOf("det")
        c.gameWeek.resting.clear()
        val best = SeasonEngine.opponentGameTeam(c, opp).qb.name
        val chance = Analysis.winChance(c, c.userGameThisWeek()!!)
        c.gameWeek.resting += opp
        assertTrue(RestStarters.opponentRests(c))
        assertFalse(SeasonEngine.opponentGameTeam(c, opp).qb.name == best)
        assertTrue(Analysis.winChance(c, c.userGameThisWeek()!!) > chance)
    }

    @Test
    fun aGameInProgressWithRestedStartersSurvivesASave() {
        val c = lockedCareer()
        RestStarters.choose(c, RestStarters.Plan.STARS)
        SeasonEngine.prepareForGame(c)
        val sim = SeasonEngine.startLiveGame(c, PlayMode.QUICK_SIM, true, true)
        SeasonEngine.recordLiveGame(c, sim)
        val back = SaveCodec.decode(SaveCodec.encode(c))
        assertEquals(RestStarters.sitting(c), RestStarters.sitting(back))
        assertEquals(c.gameWeek.moves.size, back.gameWeek.moves.size)
        val again = assertNotNull(SeasonEngine.resumeLiveGame(back))
        assertEquals(sim.team(sim.userSide).players.map { it.id to it.energy }, again.team(again.userSide).players.map { it.id to it.energy })
    }
}
