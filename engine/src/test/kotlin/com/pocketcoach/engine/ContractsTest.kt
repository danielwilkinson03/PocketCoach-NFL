package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Ask
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Contracts
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.JobOffer
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContractsTest {
    private val pack = DataPackLoader.load()

    private fun career(team: String, role: Role, seed: Long = 5, difficulty: Difficulty = Difficulty.NORMAL) =
        SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, difficulty, seed)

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

    @Test
    fun salariesFollowTheRealMarket() {
        val bigHc = Contracts.contract(career("buf", Role.HC))
        assertTrue(bigHc.salaryK in 9_000..20_000, "Buffalo head coach ${bigHc.salaryK}")
        assertTrue(bigHc.years >= 5, "big head coaching deals are long")
        val midHc = Contracts.contract(career("ten", Role.HC))
        assertTrue(midHc.salaryK in 4_000..9_000, "Tennessee head coach ${midHc.salaryK}")
        val g5Hc = Contracts.contract(career("ari", Role.HC))
        assertTrue(g5Hc.salaryK in 4_000..9_000, "Arizona head coach ${g5Hc.salaryK}")
        val g5Dc = Contracts.contract(SeasonEngine.newCareer(pack, CareerMode.CAREER, "nyj", Role.DC, Difficulty.NORMAL, 5))
        assertTrue(g5Dc.salaryK in 800..3_500, "Jets coordinator ${g5Dc.salaryK}")
        assertTrue(g5Dc.years in 2..3, "coordinator deals are short")
        val bigOc = Contracts.contract(career("buf", Role.OC))
        assertTrue(bigOc.salaryK in 1_500..6_000 && bigOc.salaryK < bigHc.salaryK, "Buffalo OC ${bigOc.salaryK}")
    }

    @Test
    fun aSeasonPaysTheSalaryAndTakesAYearOff() {
        val c = career("ten", Role.HC)
        val k = Contracts.contract(c)
        val years = k.yearsLeft
        val salary = k.salaryK
        playSeason(c)
        assertTrue(c.contracts.earningsK >= salary, "paid for the season")
        val after = Contracts.contract(c)
        assertEquals(years - 1, after.yearsLeft)
    }

    @Test
    fun firedCoachCollectsTheGuaranteedMoney() {
        val c = career("ten", Role.HC)
        val k = Contracts.contract(c)
        c.fired = true
        val expected = (k.salaryK * (k.yearsLeft - 1) * k.guarantee).toInt()
        Contracts.closeSeason(c, 20)
        assertTrue(c.contracts.lastPayoutK >= expected - 1, "payout ${c.contracts.lastPayoutK} vs $expected")
        assertEquals(k.salaryK + c.contracts.lastPayoutK, c.contracts.earningsK)
    }

    @Test
    fun expiredDealWithAHotSeatIsNotRenewed() {
        val c = career("ten", Role.HC)
        Contracts.contract(c).yearsLeft = 1
        c.hotSeat = 80
        Contracts.closeSeason(c, 30)
        assertTrue(c.fired)
        assertTrue(c.contracts.notRenewed)
        assertEquals(0, c.contracts.lastPayoutK, "no buyout when a deal simply ends")
    }

    @Test
    fun strongSeasonBringsARaiseAndStayingSignsIt() {
        val c = career("ten", Role.HC)
        val k = Contracts.contract(c)
        val before = k.salaryK
        c.hotSeat = 10
        Contracts.closeSeason(c, 85)
        c.offers.clear()
        Contracts.offerExtension(c, 85)
        val ext = assertNotNull(c.contracts.extension)
        assertTrue(ext.salaryK > before, "a raise: ${ext.salaryK} vs $before")
        Contracts.stay(c, signExtension = true)
        assertEquals(ext.salaryK, k.salaryK)
        assertEquals(ext.years, k.yearsLeft)
        assertEquals(1, k.extensions)
        assertNull(c.contracts.extension)
    }

    @Test
    fun yourClubCountersABiggerOffer() {
        val c = career("ten", Role.HC)
        c.hotSeat = 10
        Contracts.closeSeason(c, 60)
        val offer = JobOffer("buf", Role.HC, "test")
        c.offers = mutableListOf(offer)
        val theirs = Contracts.terms(c, offer)
        Contracts.offerExtension(c, 60)
        val ext = assertNotNull(c.contracts.extension)
        assertTrue(c.contracts.extensionNote.contains("Buffalo"), c.contracts.extensionNote)
        assertTrue(ext.salaryK >= theirs.salaryK * 0.9, "counter ${ext.salaryK} vs offer ${theirs.salaryK}")
    }

    @Test
    fun negotiatingIsOneTryAndNeverMakesTheOfferWorse() {
        for (seed in 1L..12L) {
            val c = career("ari", Role.HC, seed)
            c.reputation = 70
            val offer = JobOffer("ten", Role.HC, "test")
            c.offers = mutableListOf(offer)
            val start = Contracts.terms(c, offer)
            val result = Contracts.negotiate(c, offer, Ask.MONEY)
            assertTrue(result.isNotEmpty())
            val now = offer.terms!!
            assertTrue(now.salaryK >= start.salaryK && now.years >= start.years)
            assertEquals(result, Contracts.negotiate(c, offer, Ask.BOTH), "one try per offer")
            assertEquals(now.salaryK, offer.terms!!.salaryK)
        }
    }

    @Test
    fun steppingUpTheNewClubPaysYourBuyout() {
        val c = career("ten", Role.HC)
        val before = c.contracts.earningsK
        val offer = JobOffer("buf", Role.HC, "test")
        assertTrue(Contracts.newClubPaysBuyout(c, offer))
        Contracts.takeJob(c, offer)
        assertEquals(before, c.contracts.earningsK, "Buffalo paid it")
        assertEquals("buf", Contracts.contract(c).teamId)
        // Taking a smaller job means paying your own way out.
        val d = career("buf", Role.HC)
        d.contracts.earningsK = 50_000
        val down = JobOffer("nyj", Role.HC, "test")
        val owed = Contracts.leaveBuyoutK(Contracts.contract(d))
        Contracts.takeJob(d, down)
        assertEquals(50_000 - owed, d.contracts.earningsK)
    }

    @Test
    fun fullOffseasonMovesTheContractToTheNewJob() {
        val c = career("ten", Role.HC)
        playSeason(c)
        // Only a real offer (not an interview you haven't won) can be taken.
        val offer = c.offers.firstOrNull { it.status == com.pocketcoach.engine.season.OfferStatus.OFFERED } ?: JobOffer("buf", Role.HC, "test").also { c.offers.add(it) }
        val terms = Contracts.terms(c, offer)
        SeasonEngine.runOffseason(c, offer)
        val k = Contracts.contract(c)
        assertEquals(c.userTeamId, k.teamId)
        assertEquals(terms.salaryK, k.salaryK)
        assertEquals(terms.years, k.yearsLeft)
    }

}
