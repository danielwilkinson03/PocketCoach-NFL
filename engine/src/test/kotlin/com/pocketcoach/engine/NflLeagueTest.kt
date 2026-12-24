package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import com.pocketcoach.engine.sim.GameRules
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The league follows NFL rules: rulebook, seeding, salary cap, trades and the draft. */
class NflLeagueTest {
    private val pack = DataPackLoader.load()
    private fun career(id: String = "det", seed: Long = 8) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, id, Role.HC, Difficulty.NORMAL, seed)

    private fun offseasonAt(c: Career, step: OffseasonStep) {
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != step) SeasonEngine.advanceOffseason(c)
    }

    @Test
    fun theRulebookIsTheNfls() {
        val r = GameRules()
        assertEquals(35, r.kickoffTouchback)
        assertEquals(33, r.patDistance)
        assertEquals(98, r.twoPointBallOn)
        assertEquals(10, r.otMinutes)
        assertTrue(r.dpiSpotFoul && r.tushPush)
    }

    @Test
    fun sevenSeedsPerConferenceWithDivisionWinnersFirst() {
        val c = career()
        LeagueMeasure.playSeason(c)
        for ((i, conf) in Postseason.CONFERENCES.withIndex()) {
            val seeds = c.playoffSeeds.drop(i * 7).take(7)
            assertTrue(seeds.all { c.info(it).conference == conf }, "$conf seeds $seeds")
            assertEquals(4, seeds.take(4).map { c.info(it).division }.toSet().size, "the top four seeds are the division winners")
            val pct = seeds.map { c.ts(it)!!.pct }
            assertTrue(pct.take(4).zipWithNext().all { (a, b) -> a >= b } && pct.drop(4).zipWithNext().all { (a, b) -> a >= b }, "$conf $pct")
            val wild = c.schedule.filter { it.label == Postseason.WILD_CARD && it.homeId in seeds }
            assertEquals(3, wild.size)
            assertTrue(wild.none { it.involves(seeds.first()) }, "the top seed rests")
            assertTrue(wild.all { Postseason.seed(c, it.homeId) < Postseason.seed(c, it.awayId) }, "the better seed hosts")
        }
        assertEquals(1, c.schedule.count { Postseason.isSuperBowl(it) })
        assertTrue(c.schedule.first { Postseason.isSuperBowl(it) }.neutral)
    }

    @Test
    fun everyClubStartsUnderTheCapWithFiftyThree() {
        val c = career()
        for (t in c.teams) {
            assertEquals(53, FrontOffice.rosterOf(c, t.id).count { !it.reserve }, t.id)
            assertTrue(FrontOffice.spaceK(c, t.id) >= 0, "${t.id} cap space ${FrontOffice.spaceK(c, t.id)}")
        }
    }

    @Test
    fun cuttingAPlayerLeavesHisGuaranteeOnTheCap() {
        val c = career()
        val p = c.roster.filter { it.guaranteedK > 0 && it.guaranteedK < it.salaryK }.maxBy { it.guaranteedK }
        val before = FrontOffice.spaceK(c, c.userTeamId)
        FrontOffice.release(c, p.id)
        assertFalse(c.roster.any { it.id == p.id })
        assertTrue(FrontOffice.spaceK(c, c.userTeamId) - before <= FrontOffice.cutSavingsK(p), "dead money stays")
    }

    @Test
    fun fairTradesGoThroughAndRobberyDoesNot() {
        val c = career()
        val star = FrontOffice.rosterOf(c, "ari").maxBy { FrontOffice.playerValue(c, it) }
        val scrub = c.roster.minBy { FrontOffice.playerValue(c, it) }
        assertFalse(FrontOffice.trade(c, TradeOffer("ari", listOf(scrub.id), listOf(star.id))).accepted)
        val cheap = FrontOffice.rosterOf(c, "ari").filter { it.salaryK < 3_000 && FrontOffice.playerValue(c, it) in 1.0..60.0 }.maxBy { it.overall }
        val first = Draft.yourPicks(c).first { it.round == 1 }
        val cut = c.roster.minBy { it.overall }
        // This is about the other club's answer, so the GM stays out of it.
        GmSay.state(c).points = 100
        val t = FrontOffice.trade(c, TradeOffer("ari", listOf(cut.id), listOf(cheap.id), listOf(first.key)))
        assertTrue(t.accepted, "a first-round pick for a backup: ${t.message}")
        assertTrue(c.roster.any { it.name == cheap.name })
    }

    @Test
    fun theDraftIsSevenRoundsAndYouPickInYourSlots() {
        val c = career()
        LeagueMeasure.playSeason(c)
        offseasonAt(c, OffseasonStep.DRAFT)
        val last = Draft.order(c).first()
        assertFalse(last in c.playoffSeeds, "the worst club picks first")
        Draft.runToYou(c)
        assertTrue(Draft.yourTurn(c))
        val pick = Draft.available(c).first()
        assertEquals(null, Draft.pick(c, pick.id))
        assertTrue(c.draft.selections.any { it.teamId == c.userTeamId })
        Draft.finishAll(c)
        assertEquals(224, c.draft.selections.size)
        SeasonEngine.advanceOffseason(c)
        assertTrue(c.roster.any { it.name == pick.name }, "your pick is on the roster")
    }

    /** The first public save format. When the format changes, keep this file and add a migration. */
    @Test
    fun aVersionOneSaveStillLoadsAndPlays() {
        val f = File("src/test/resources/saves/nfl-v1.json.gz")
        if (System.getenv("WRITE_SAVE_FIXTURE") != null) {
            val c = career("gb", 77)
            repeat(5) { LeagueMeasure.playWeek(c) }
            java.util.zip.GZIPOutputStream(f.outputStream()).use { it.write(SaveCodec.encode(c).toByteArray()) }
        }
        val c = SaveCodec.decode(java.util.zip.GZIPInputStream(f.inputStream()).use { it.readBytes().decodeToString() })
        assertEquals("gb", c.userTeamId)
        assertNotNull(c.schedule.firstOrNull { it.played })
        val week = c.week
        LeagueMeasure.playWeek(c)
        assertTrue(c.week > week)
    }
}
