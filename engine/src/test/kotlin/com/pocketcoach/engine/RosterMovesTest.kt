package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The waiver wire, holdouts and the coach's say with the GM. */
class RosterMovesTest {
    private val pack = DataPackLoader.load()
    private fun career(role: Role = Role.HC, team: String = "det", seed: Long = 8) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, seed)
    private fun reload(c: Career) = SaveCodec.decode(SaveCodec.encode(c))

    private fun offseasonAt(step: OffseasonStep, c: Career = career()): Career {
        LeagueMeasure.playSeason(c)
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != step) SeasonEngine.advanceOffseason(c)
        return c
    }

    private fun young(c: Career) = c.roster.first { p -> p.exp in 0..2 && p.contractEnd >= c.season && c.roster.count { it.position == p.position } > 5 }

    // ---------- waivers ----------

    @Test
    fun aYoungPlayerGoesThroughWaiversAndAVeteranDoesNot() {
        val c = career()
        val kid = young(c)
        assertNull(FrontOffice.release(c, kid.id))
        val free = c.league.freeAgents.last()
        assertEquals(kid.name, free.name)
        assertTrue(Waivers.onWaivers(c, free.id))
        assertTrue(FrontOffice.signStreet(c, free.id)!!.contains("waivers"))
        assertEquals("You just let him go", Waivers.claim(c, free.id))
        val vet = c.roster.first { p -> p.exp >= 5 && c.roster.count { it.position == p.position } > 4 }
        assertNull(FrontOffice.release(c, vet.id))
        assertFalse(Waivers.onWaivers(c, c.league.freeAgents.last().id))
        val back = reload(c)
        assertTrue(Waivers.onWaivers(back, free.id), "the wire is saved")
        Waivers.settle(back)
        assertFalse(Waivers.onWaivers(back, free.id))
        assertTrue(Waivers.settled(back))
        // After the deadline everyone goes through waivers.
        back.week = FrontOffice.TRADE_DEADLINE + 1
        assertTrue(Waivers.subject(back, vet))
    }

    @Test
    fun theWorstClubChoosesFirstAndTheContractMoves() {
        val c = career()
        val p = c.league.clubs.getValue("ari").players.first { it.exp <= 2 && it.position == Position.WR }
        val star = p.copy(id = c.league.nextId++, ratings = c.league.clubs.values.flatMap { it.players }.filter { it.position == Position.WR }.maxBy { it.overall }.ratings)
        fun wire(first: String) {
            c.league.freeAgents = c.league.freeAgents.filter { it.id != star.id } + FrontOffice.unsigned(star, "ari")
            c.moves.waivers = WaiverState(mutableListOf(WaiverEntry(star.id, "ari", 1_100, c.season + 1, 300, 0)), order = listOf(first) + c.teams.map { it.id }.filter { it != first })
        }
        wire("det")
        assertEquals(1, Waivers.yourPlace(c))
        assertTrue(Waivers.claim(c, star.id)!!.contains("full"))
        val drop = Waivers.dropOptions(c, star.id).first()
        assertNull(Waivers.claim(c, star.id, drop.id))
        assertTrue(Waivers.settle(c).first().startsWith("You got"))
        val mine = c.roster.first { it.name == star.name && it.position == Position.WR }
        assertEquals(1_100, mine.salaryK); assertEquals(c.season + 1, mine.contractEnd)
        assertEquals(53, FrontOffice.active(c).size)
        assertTrue(c.roster.none { it.id == drop.id })
        assertTrue(c.league.freeAgents.none { it.id == star.id })
        assertTrue(Waivers.settle(c).isEmpty(), "once a week")
    }

    @Test
    fun aClaimedPlayerTakesHisGuaranteeWithHim() {
        val c = career()
        val kid = young(c).copy(guaranteedK = 2_000, salaryK = 1_500)
        c.roster.replaceAll { if (it.id == kid.id) kid.copy(ratings = c.league.clubs.values.flatMap { f -> f.players }.filter { p -> p.position == kid.position }.maxBy { p -> p.overall }.ratings) else it }
        val dead = c.office.deadK[c.userTeamId] ?: 0
        FrontOffice.release(c, kid.id)
        assertEquals(dead + 2_000, c.office.deadK[c.userTeamId])
        // Every other club passes on a player only by chance, so a star is always gone.
        val lines = Waivers.settle(c)
        assertTrue(lines.any { "claimed" in it }, "$lines")
        assertEquals(dead, c.office.deadK[c.userTeamId])
        assertTrue(c.league.clubs.values.all { it.players.size == 53 || it.players.isEmpty() })
    }

    /** A real season has a few claims a week, and about 25 to 40 right after the final cuts. */
    @Test
    fun theWireIsBusyAboutAsOftenAsTheRealOne() {
        val c = offseasonAt(OffseasonStep.CUTS)
        SeasonEngine.advanceOffseason(c)
        val first = Waivers.wire(c)
        println("week 1 wire: " + first.take(10).joinToString { "${it.first.position} ${it.first.overall}/${it.first.potential}" })
        assertTrue(first.size in 20..60, "${first.size}")
        assertTrue(first.none { it.second.from.isEmpty() })
        var before = c.office.wire.toList()
        val ids = first.map { it.first.id }
        SeasonEngine.prepareForGame(c)
        val claimed = ids.count { id -> c.league.freeAgents.none { it.id == id } }
        println("claimed after cutdown: $claimed of ${ids.size}")
        assertTrue(claimed in 8..38, "$claimed")
        val weekly = mutableListOf<Int>(); val size = mutableListOf<Int>()
        repeat(8) {
            LeagueMeasure.playWeek(c)
            val w = Waivers.wire(c).map { it.first.id }
            size += w.size
            Waivers.settle(c)
            weekly += w.count { id -> c.league.freeAgents.none { it.id == id } }
            assertTrue(c.league.clubs.filterKeys { it != c.userTeamId }.values.all { it.players.size == 53 })
        }
        println("weekly wire $size claimed $weekly")
        assertTrue(size.average() in 2.0..10.0)
    }

    // ---------- holdouts ----------

    private fun star(c: Career) = c.roster.filter { it.position == Position.WR }.maxBy { it.overall }.let { p ->
        val s = p.copy(salaryK = 2_000, guaranteedK = 0, contractEnd = c.season + 2, exp = 3, age = 24)
        c.roster.replaceAll { if (it.id == p.id) s else it }
        s
    }

    @Test
    fun aHoldoutMissesCampAndGamesThenGivesIn() {
        val c = offseasonAt(OffseasonStep.SUMMER)
        c.moves.holdouts = HoldoutState()
        val p = star(c)
        Holdouts.begin(c, p, 70)
        SeasonEngine.advanceOffseason(c)
        fun him(cc: Career = c) = cc.roster.first { it.id == p.id }
        val camp = him().overall
        assertTrue(him().holdingOut); assertEquals("Holding out", him().outReason)
        SeasonEngine.advanceOffseason(c)
        assertTrue(him().overall <= camp, "no camp, no growth"); assertEquals(p.age + 1, him().age)
        assertNotNull(FrontOffice.fromReserve(c, p.id))
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        assertEquals(53, FrontOffice.active(c).size)
        assertTrue(him().holdingOut)
        val back = reload(c)
        assertTrue(him(back).holdingOut, "saved")
        var games = 0
        while (Holdouts.of(back, p.id) != null) { LeagueMeasure.playWeek(back); assertTrue(++games < 11) }
        println("gave in after $games weeks")
        assertTrue(games in 2..6)
        // Upset when he walks in; a captain may calm him down the same week.
        assertTrue(him(back).morale != Morale.HAPPY)
        assertTrue(back.news.any { "gives in" in it })
        LeagueMeasure.playWeek(back)
        assertFalse(him(back).reserve, "the staff find him a roster spot")
        assertTrue(FrontOffice.active(back).size <= 53)
    }

    @Test
    fun payingRaisingOrTradingEndsIt() {
        val c = offseasonAt(OffseasonStep.CAMP)
        c.office.deadK.clear(); c.office.carryK[c.userTeamId] = 90_000
        c.moves.holdouts = HoldoutState()
        val p = star(c)
        val h = Holdouts.begin(c, p, 80)
        Holdouts.campOpens(c)
        assertTrue(Holdouts.raise(c, p.id).contains("He says no"))
        Holdouts.pay(c, p.id, ContractOffer(1, 3_000, 0))
        assertNotNull(Holdouts.of(c, p.id))
        assertTrue(Holdouts.pay(c, p.id, h.ask).startsWith("Deal"))
        val him = c.roster.first { it.id == p.id }
        assertFalse(him.reserve); assertEquals(h.ask.salaryK, him.salaryK); assertTrue(p.id in c.depth.getValue(Position.WR))

        val q = star(c); c.moves.holdouts = HoldoutState()
        Holdouts.begin(c, q, 30); Holdouts.campOpens(c)
        assertTrue(Holdouts.raise(c, q.id).startsWith("He takes it"))
        assertTrue(c.roster.first { it.id == q.id }.salaryK > q.salaryK)

        val r = star(c); c.moves.holdouts = HoldoutState()
        Holdouts.begin(c, r, 80); Holdouts.campOpens(c)
        val pick = c.office.picks.first { it.owner == "ari" && it.round == 7 }
        assertNull(FrontOffice.tradeProblem(c, TradeOffer("ari", listOf(r.id), getPicks = listOf(pick.key)))?.takeIf { "physical" in it })
        assertNull(FrontOffice.release(c, r.id))
        assertTrue(Holdouts.open(c).isEmpty())
        assertFalse(c.league.freeAgents.last().holdingOut)
    }

    @Test
    fun aTradedHoldoutGetsHisContractFromTheNewClub() {
        val c = offseasonAt(OffseasonStep.CAMP)
        c.moves.holdouts = HoldoutState()
        c.office.carryK["ari"] = 150_000
        val p = star(c)
        val h = Holdouts.begin(c, p, 80); Holdouts.campOpens(c)
        FrontOffice.carryOut(c, TradeOffer("ari", sendPlayers = listOf(p.id)))
        val him = c.league.clubs.getValue("ari").players.first { it.name == p.name && it.position == p.position }
        assertEquals(h.ask.salaryK, him.salaryK, "he plays for the deal he held out for")
        assertFalse(him.holdingOut)
    }

    @Test
    fun aClaimStandsWhenTheManYouNamedIsAlreadyGone() {
        val c = career()
        val p = c.league.clubs.getValue("ari").players.first { it.exp <= 2 && it.position == Position.WR }.copy(id = c.league.nextId++)
        c.league.freeAgents = c.league.freeAgents + FrontOffice.unsigned(p, "ari")
        c.moves.waivers = WaiverState(mutableListOf(WaiverEntry(p.id, "ari", 1_100, c.season + 1, 300, 0)), order = listOf("det") + c.teams.map { it.id }.filter { it != "det" })
        val drop = Waivers.dropOptions(c, p.id).first()
        assertNull(Waivers.claim(c, p.id, drop.id))
        assertNull(FrontOffice.release(c, drop.id))
        assertTrue(Waivers.settle(c).first().startsWith("You got"))
        assertEquals(53, FrontOffice.active(c).size)
    }

    @Test
    fun restructuredBonusMoneyStaysOnTheCap() {
        val c = offseasonAt(OffseasonStep.CAMP)
        c.office.deadK.clear(); c.office.carryK[c.userTeamId] = 90_000
        c.moves.holdouts = HoldoutState()
        val p = star(c)
        c.roster.replaceAll { if (it.id == p.id) it.copy(prorateK = 500, bonusLeftK = 1_500) else it }
        val h = Holdouts.begin(c, c.roster.first { it.id == p.id }, 80)
        assertEquals("He's holding out for a new contract", CapMoves.restructureProblem(c, c.roster.first { it.id == p.id }))
        assertTrue(Holdouts.pay(c, p.id, ContractOffer(1, h.ask.salaryK, h.ask.guaranteedK)).contains("shorter"))
        assertTrue(Holdouts.pay(c, p.id, h.ask).startsWith("Deal"))
        val him = c.roster.first { it.id == p.id }
        assertEquals(h.ask.salaryK + 500, him.capHitK); assertEquals(1_500, him.bonusLeftK)

        // A claimed player's guarantee moves to his new club; the bonus he was already paid does not.
        val d = career()
        val kid = young(d).copy(guaranteedK = 700, prorateK = 300, bonusLeftK = 900)
        d.roster.replaceAll { if (it.id == kid.id) kid else it }
        val dead = d.office.deadK[d.userTeamId] ?: 0
        assertNull(FrontOffice.release(d, kid.id))
        assertEquals(dead + 1_600, d.office.deadK[d.userTeamId])
        assertEquals(700, d.moves.waivers.entries.last().chargedK)
        assertEquals(0, d.league.freeAgents.last().bonusLeftK)
    }

    @Test
    fun holdoutsHappenSomeYearsNotEveryYear() {
        var cases = 0; var n = 0
        for (t in pack.teams) for (s in 1L..4L) {
            val c = career(team = t.id, seed = s * 31)
            c.phase = SeasonPhase.OFFSEASON; c.offseasonStep = OffseasonStep.SUMMER
            Holdouts.summer(c); n++
            if (Holdouts.open(c).isNotEmpty()) cases++
        }
        println("holdouts: $cases of $n summers")
        assertTrue(cases * 100 / n in 15..50, "$cases of $n")
    }

    // ---------- the GM ----------

    private fun badTrade(c: Career): TradeOffer {
        val cheap = FrontOffice.rosterOf(c, "ari").filter { it.salaryK < 3_000 && FrontOffice.playerValue(c, it) in 1.0..60.0 }.maxBy { it.overall }
        return TradeOffer("ari", listOf(c.roster.minBy { it.overall }.id), listOf(cheap.id), listOf(Draft.yourPicks(c).first { it.round == 1 }.key))
    }

    @Test
    fun theGmOverrulesABadTradeUntilYouInsistOrHaveControl() {
        val c = career()
        GmSay.state(c).points = 20
        val t = badTrade(c)
        assertTrue(GmSay.trade(c, t).blocked)
        val a = FrontOffice.trade(c, t)
        assertFalse(a.accepted); assertTrue(a.vetoed)
        val trust = GeneralManagers.state(c).confidence
        assertTrue(FrontOffice.trade(c, t, insist = true).accepted)
        assertEquals(trust - GmSay.FOOT_DOWN_COST, GeneralManagers.state(c).confidence)
        assertNotNull(GmSay.footDownProblem(c), "once a year")
        assertNotNull(GmSay.footDownProblem(reload(c)))
        val d = career()
        GmSay.state(d).points = 100
        assertTrue(FrontOffice.trade(d, badTrade(d)).accepted)
    }

    @Test
    fun theGmStopsAWildReachInTheDraft() {
        val c = offseasonAt(OffseasonStep.DRAFT)
        GmSay.state(c).points = 20
        Draft.runToYou(c)
        assertTrue(Draft.yourTurn(c))
        val wild = Draft.available(c).last()
        assertTrue(Draft.pick(c, wild.id)!!.contains("overruled"))
        assertTrue(Draft.yourTurn(c), "still your pick")
        assertNull(Draft.pick(c, wild.id, insist = true))
        // Late in the draft it's your call.
        while (Draft.onClock(c)!!.round < 4 || !Draft.yourTurn(c)) { if (Draft.yourTurn(c)) Draft.autoPick(c) else Draft.runToYou(c) }
        assertNull(Draft.pick(c, Draft.available(c).last().id))
    }

    @Test
    fun goodSeasonsEarnControlAndANewGmTakesSomeBack() {
        val c = career()
        val start = GmSay.state(c).points
        println("start: $start")
        assertTrue(start in 10..79)
        var years = 0
        while (GmSay.level(c) != SayLevel.FULL) { GmSay.closeSeason(c, 78); assertTrue(++years < 9) }
        println("full control after $years good seasons")
        assertTrue(years in 2..7)
        GeneralManagers.state(c).generation++
        assertTrue(GmSay.state(c).points < 100)
        assertEquals(SayLevel.GM_DECIDES, GmSay.level(career(Role.OC)))
    }

    /** How often the GM steps in on trades another club would accept: often enough to notice, not on fair deals. */
    @Test
    fun fairTradesAreFine() {
        val c = career()
        GmSay.state(c).points = 20
        val year = c.season
        var fair = 0; var stopped = 0
        for (t in c.teams.filter { it.id != c.userTeamId }) for (p in c.roster.filter { it.contractEnd >= year && FrontOffice.playerValue(c, it) > 60 }) {
            val v = FrontOffice.playerValue(c, p)
            val q = FrontOffice.rosterOf(c, t.id).filter { it.contractEnd >= year && FrontOffice.playerValue(c, it) in v * 0.8..v * 0.95 }.maxByOrNull { it.overall } ?: continue
            fair++
            if (GmSay.trade(c, TradeOffer(t.id, listOf(p.id), listOf(q.id))).blocked) stopped++
        }
        println("fair trades stopped: $stopped of $fair")
        assertTrue(fair > 100 && stopped * 100 / fair < 25)
    }

    @Test
    fun oldSavesGetEmptyWaiversAndHoldouts() {
        val c = SaveCodec.decode(java.util.zip.GZIPInputStream(File("src/test/resources/saves/nfl-v1.json.gz").inputStream()).use { it.readBytes().decodeToString() })
        assertTrue(Waivers.wire(c).isEmpty()); assertTrue(Holdouts.open(c).isEmpty()); assertNull(c.moves.say)
        repeat(2) { LeagueMeasure.playWeek(c) }
        assertTrue(Waivers.wire(c).isNotEmpty())
        assertNotNull(GmSay.state(c))
    }
}
