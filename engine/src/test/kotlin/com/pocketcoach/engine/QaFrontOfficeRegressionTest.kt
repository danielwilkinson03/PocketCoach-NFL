package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import java.time.LocalDate
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bugs found in the first review of the front office (December 2026): each had a way to cheat or a player in a broken state. */
class QaFrontOfficeRegressionTest {
    private val pack = DataPackLoader.load()
    private fun career(role: Role = Role.HC) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "det", role, Difficulty.NORMAL, 8)

    private fun offseasonAt(step: OffseasonStep, role: Role = Role.HC): Career {
        val c = career(role)
        LeagueMeasure.playSeason(c)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != step) SeasonEngine.advanceOffseason(c)
        return c
    }

    private fun reload(c: Career) = SaveCodec.decode(SaveCodec.encode(c))

    @Test
    fun aPhoneOfferFailsWhenPartOfItIsGone() {
        val c = career()
        val p = c.roster.first { it.contractEnd >= c.season && it.guaranteedK == 0 }
        val pick = c.office.picks.first { it.owner == "ari" && it.season == c.season + 1 && it.round == 3 }
        c.office.incoming = TradeOffer("ari", listOf(p.id), getPicks = listOf(pick.key))
        c.office.picks.remove(pick)
        assertNotEquals("It's a deal.", FrontOffice.answerCall(c, true), "the pick has been used")
        assertTrue(c.roster.any { it.id == p.id })
        assertNotNull(c.office.incoming, "the card stays up so it can say why")

        c.office.picks += pick
        c.roster.removeAll { it.id == p.id }
        assertNotEquals("It's a deal.", FrontOffice.answerCall(c, true), "the player has left")
        assertEquals("ari", pick.owner)
        FrontOffice.answerCall(c, false)
        assertNull(c.office.incoming)
    }

    @Test
    fun hurtPlayersCannotBeTraded() {
        val c = career()
        val i = c.roster.indexOfFirst { it.contractEnd >= c.season }
        c.roster[i] = c.roster[i].copy(injuryWeeks = 16)
        val pick = c.office.picks.first { it.owner == "ari" && it.round == 7 }
        assertTrue(FrontOffice.tradeProblem(c, TradeOffer("ari", listOf(c.roster[i].id), getPicks = listOf(pick.key)))!!.contains("physical"))
    }

    @Test
    fun everyoneHasOneBirthdayAnOffseason() {
        val c = offseasonAt(OffseasonStep.CUTS)
        val cut = c.roster.first { it.age <= 26 && it.overall >= 62 && it.exp >= 1 }
        assertNull(FrontOffice.release(c, cut.id))
        val late = c.league.freeAgents.filter { it.id !in c.office.aged }.maxBy { it.overall }
        c.roster.filter { it.id != cut.id }.sortedBy { it.overall }.take(3).forEach { FrontOffice.release(c, it.id) }
        assertNull(FrontOffice.signStreet(c, late.id))
        assertEquals(late.age + 1, c.roster.last().age, "a man signed after camp still turns a year older")
        val back = reload(c)
        SeasonEngine.advanceOffseason(back)
        val everyone = back.league.freeAgents + back.league.clubs.values.flatMap { it.players } + back.office.practiceSquad + back.roster
        val found = everyone.filter { it.name == cut.name && it.position == cut.position && it.college == cut.college }
        assertTrue(found.isNotEmpty())
        assertTrue(found.any { it.age == cut.age && it.exp == cut.exp }, "he already had his birthday in camp")
        assertTrue(back.office.aged.isEmpty())
        assertTrue(back.office.practiceSquad.none { it.exp < 0 }, "practice squad rookies are in their first season")
    }

    @Test
    fun thePracticeSquadTurnsOverEveryYear() {
        val c = career()
        val names = c.office.practiceSquad.map { it.name to it.college }
        assertTrue(names.size > 8)
        LeagueMeasure.playSeason(c)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
        assertTrue(c.office.practiceSquad.isEmpty(), "their deals are over")
        assertTrue(c.roster.size <= FrontOffice.CAMP_LIMIT)
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        assertEquals(FrontOffice.PRACTICE_SQUAD, c.office.practiceSquad.size)
        assertTrue(c.office.practiceSquad.count { (it.name to it.college) in names } < names.size)
    }

    @Test
    fun anOfferYouCanNoLongerAffordFallsThrough() {
        val c = offseasonAt(OffseasonStep.FREE_AGENCY)
        val p = c.league.freeAgents.maxBy { it.overall }
        c.office.offers[p.id] = ContractOffer(3, FrontOffice.spaceK(c, c.userTeamId) + 5_000, 0)
        FrontOffice.runWave(c)
        assertFalse(p.id in c.office.offers)
        assertTrue(FrontOffice.spaceK(c, c.userTeamId) >= 0 || c.roster.none { it.name == p.name && it.position == p.position })
    }

    @Test
    fun aHurtPlayerStaysHurtOnTheMarket() {
        val c = career()
        val i = c.roster.indexOfFirst { p -> p.overall >= 65 && c.roster.count { it.position == p.position } > 4 }
        c.roster[i] = c.roster[i].copy(injuryWeeks = 12, suspendedGames = 2)
        val p = c.roster[i]
        assertNull(FrontOffice.release(c, p.id))
        val back = reload(c)
        val free = back.league.freeAgents.first { it.name == p.name && it.position == p.position && it.age == p.age }
        assertEquals(12, free.injuryWeeks)
        assertEquals(2, free.suspendedGames)
        FrontOffice.healFreeAgents(back)
        assertEquals(11, back.league.freeAgents.first { it.id == free.id }.injuryWeeks)
    }

    @Test
    fun aCoordinatorOnlyRunsHisSideOfThePracticeSquad() {
        val c = career(Role.OC)
        c.roster.filter { it.position.side == Side.OFFENSE }.sortedBy { it.overall }.take(2).forEach { FrontOffice.release(c, it.id) }
        val d = FrontOffice.squad(c).first { it.position.side == Side.DEFENSE }
        assertEquals("Not your side of the ball", FrontOffice.promote(c, d.id))
        assertEquals("Not your side of the ball", FrontOffice.dropFromSquad(c, d.id))
        val free = c.league.freeAgents.first { it.position.side == Side.DEFENSE && it.overall < 70 }
        assertEquals("Not your side of the ball", FrontOffice.toSquad(c, free.id))
    }

    @Test
    fun theSquadCountsAgainstTheCapInAndOutOfSeason() {
        val c = career()
        FrontOffice.squad(c).first().let { FrontOffice.dropFromSquad(c, it.id) }
        c.office.deadK[c.userTeamId] = (c.office.deadK[c.userTeamId] ?: 0) + FrontOffice.spaceK(c, c.userTeamId) - 100
        val free = c.league.freeAgents.first { it.overall < 65 }
        assertTrue(FrontOffice.toSquad(c, free.id)!!.contains("cap"))
        val space = FrontOffice.spaceK(c, c.userTeamId)
        FrontOffice.openOffseason(c)
        assertEquals(space, c.office.carryK[c.userTeamId], "only the room you could see carries over")
    }

    @Test
    fun aHurtBackupCanBeReleasedAtAThinPosition() {
        val c = career()
        val qbs = c.roster.filter { it.position == com.pocketcoach.engine.model.Position.QB }.sortedByDescending { it.overall }
        c.roster.removeAll { p -> qbs.drop(2).any { it.id == p.id } }
        c.roster.replaceAll { if (it.id == qbs[1].id) it.copy(injuryWeeks = 10) else it }
        assertNull(FrontOffice.release(c, qbs[1].id))
        assertNotNull(FrontOffice.release(c, qbs[0].id))
    }

    @Test
    fun clubsPickUpThePhoneAgainAndTheDraftIsQuick() {
        val c = offseasonAt(OffseasonStep.DRAFT)
        c.office.hungUp += "ari"
        val ms = measureTimeMillis { Draft.finishAll(c) }
        println("whole draft: $ms ms")
        assertTrue(ms < 3_000, "the draft took $ms ms")
        SeasonEngine.advanceOffseason(c)
        assertTrue(c.office.hungUp.isEmpty())
    }

    @Test
    fun theClubYouLeftDoesNotGrowTwice() {
        val c = career()
        val before = c.roster.toList()
        League.userLeft(c, "det", before)
        assertTrue(League.club(c, "det")!!.grownIn)
        assertTrue(reload(c).league.clubs.getValue("det").grownIn)
    }

    @Test
    fun thanksgivingIsTheFourthThursdayOfNovember() {
        for (season in 2027..2045) {
            val thursday = Schedule.openingSunday(season).plusWeeks(Schedule.thanksgivingWeek(season) - 1L).minusDays(3)
            assertEquals(11, thursday.monthValue)
            assertTrue(thursday.dayOfMonth in 22..28, "$season: $thursday")
        }
        assertEquals(LocalDate.of(2030, 11, 28), Schedule.openingSunday(2030).plusWeeks(Schedule.thanksgivingWeek(2030) - 1L).minusDays(3))
    }
}
