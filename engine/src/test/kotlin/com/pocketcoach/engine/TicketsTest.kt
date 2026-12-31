package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Facilities
import com.pocketcoach.engine.season.GameDay
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.TicketPrice
import com.pocketcoach.engine.season.Tickets
import com.pocketcoach.engine.sim.CrowdSetup
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TicketsTest {
    private val pack = DataPackLoader.load()

    private fun career(team: String, role: Role = Role.HC, seed: Long = 7) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, seed)

    private fun playSeason(c: Career) {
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
    }

    @Test
    fun bigMarketsFillBigStadiums() {
        val phi = career("phi")
        val car = career("car")
        assertTrue(Tickets.capacityFor(phi, "phi") in 60_000..75_000, "Lincoln Financial Field ${Tickets.capacityFor(phi, "phi")}")
        assertTrue(Tickets.state(phi).seasonTickets > 40_000, "season tickets ${Tickets.state(phi).seasonTickets}")
        playSeason(phi)
        playSeason(car)
        val o = Tickets.state(phi).games
        val k = Tickets.state(car).games
        assertTrue(o.size >= 5 && k.size >= 4, "home games ${o.size} ${k.size}")
        println("PHI " + o.map { "${it.opponentName} ${it.attendance}/${it.capacity} ${it.revenueK}K" })
        println("CAR " + k.map { "${it.opponentName} ${it.attendance}/${it.capacity} ${it.revenueK}K" })
        // Over three seasons: sellouts follow winning, and today's Philadelphia roster loses more than it wins,
        // so a big market shows in seats filled every week rather than in a sellout every week.
        val seasons = listOf(o) + listOf(8L, 9L).map { seed -> career("phi", seed = seed).also(::playSeason).let { Tickets.state(it).games } }
        println("PHI sellouts ${seasons.map { s -> s.count { it.sellout } }} average fill ${seasons.flatten().map { it.fill }.average()}")
        assertTrue(seasons.flatten().map { it.fill }.average() > 0.93, "Philadelphia is close to full even in lean years")
        assertTrue(seasons.sumOf { s -> s.count { it.sellout } } * 4 >= seasons.sumOf { it.size }, "Philadelphia still sells out a good share of its games")
        assertTrue(o.all { it.fill > 0.85 })
        assertTrue(k.map { it.fill }.average() < o.map { it.fill }.average())
        // A real NFL club takes in roughly $80M to $130M a year at the gate.
        val phiRev = o.sumOf { it.revenueK }
        assertTrue(phiRev in 60_000..150_000, "gate $phiRev K")
        assertTrue(k.sumOf { it.revenueK } < phiRev)
        // Every game put money in the facilities fund.
        assertTrue(o.all { it.toFundK > 0 })
    }

    @Test
    fun priceTradesMoneyForFans() {
        val c = career("car")
        val game = c.schedule.first { it.homeId == c.userTeamId && !it.neutral }
        val wx = GameDay.conditions(c, game)
        Tickets.setPrice(c, TicketPrice.LOW)
        val low = Tickets.forecast(c, game, wx)
        val lowSeason = Tickets.state(c).seasonTickets
        Tickets.setPrice(c, TicketPrice.HIGH)
        val high = Tickets.forecast(c, game, wx)
        assertTrue(low.attendance >= high.attendance, "${low.attendance} vs ${high.attendance}")
        assertTrue(lowSeason > Tickets.state(c).seasonTickets)
        assertTrue(Tickets.ticketPrice(c, c.userTeamId, TicketPrice.HIGH) > Tickets.ticketPrice(c, c.userTeamId, TicketPrice.LOW))
        // Coordinators can't touch prices.
        val oc = career("car", Role.OC)
        assertNotNull(Tickets.setPrice(oc, TicketPrice.LOW))
        assertEquals(TicketPrice.NORMAL, Tickets.state(oc).price)
    }

    @Test
    fun emptySeatsQuietTheCrowd() {
        val setup = CrowdSetup(base = 50, capacity = 50_000, reasons = listOf("Night game"))
        val full = Tickets.applyToCrowd(setup, com.pocketcoach.engine.season.GateForecast(50_000, 50_000, emptyList()))
        val half = Tickets.applyToCrowd(setup, com.pocketcoach.engine.season.GateForecast(25_000, 50_000, emptyList()))
        assertTrue(full.base > setup.base)
        assertTrue(half.base < setup.base - 10)
        assertTrue(full.reasons.first().startsWith("Sellout"))
        assertTrue(half.reasons.any { it.startsWith("Empty seats") })
    }

    @Test
    fun ticketMoneyGrowsTheFacilitiesFund() {
        val c = career("phi")
        val before = Facilities.state(c).fundK
        playSeason(c)
        assertTrue(Tickets.seasonToFundK(c) > 0 && Facilities.state(c).fundK != before)
        // Next season the totals roll over.
        SeasonEngine.reviewSeason(c)
        SeasonEngine.runOffseason(c, null)
        val t = Tickets.state(c)
        assertEquals(c.season, t.season)
        assertTrue(t.games.isEmpty())
        assertTrue(t.lastSeasonRevenueK > 0 && t.lastSeasonAverage > 50_000)
    }

}
