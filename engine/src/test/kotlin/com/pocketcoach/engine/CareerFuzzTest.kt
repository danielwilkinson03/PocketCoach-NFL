package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plays careers the way a restless person would: random jobs, trades, signings, cuts and picks, checking the league stays legal. */
class CareerFuzzTest {
    private val log = StringBuilder()

    private fun check(c: Career, where: String) {
        val at = "$where, ${c.season} week ${c.week} ${c.offseasonStep}, ${c.userTeamId} ${c.role}"
        val all = c.league.clubs.filterKeys { it != c.userTeamId }.values.flatMap { it.players }.map { it.id } + c.league.freeAgents.map { it.id }
        assertEquals(all.size, all.toSet().size, "one player, one club: $at")
        assertEquals(c.roster.size, c.roster.map { it.id }.toSet().size, "roster ids: $at")
        val ids = c.roster.map { it.id }.toSet()
        assertTrue(c.depth.values.flatten().all { it in ids }, "depth chart lists only your players: $at")
        // Seven rounds, plus up to one round's worth of compensatory picks, plus three extra for each of two new clubs.
        val picks = c.office.picks.count { it.season == FrontOffice.nextDraft(c) } + (if (c.draft.season == FrontOffice.nextDraft(c)) c.draft.selections.size else 0)
        assertTrue(picks in 7 * c.teams.size..8 * c.teams.size + 3 * c.growth.clubs.size, "seven rounds of picks, not $picks: $at")
        assertEquals(c.office.picks.size, c.office.picks.map { it.key }.toSet().size, "every pick has its own key: $at")
        for (t in c.teams) if (t.id != c.userTeamId) {
            if (c.phase != SeasonPhase.OFFSEASON) assertEquals(53, FrontOffice.rosterOf(c, t.id).size, "${t.id} has 53 players: $at")
            assertTrue(FrontOffice.rosterOf(c, t.id).size <= FrontOffice.CAMP_LIMIT, "${t.id} camp roster: $at")
        }
    }

    private fun meddle(c: Career, rng: Random) {
        repeat(3) {
            when (rng.nextInt(9)) {
                0 -> c.roster.randomOrNull(rng)?.let { log.append(FrontOffice.release(c, it.id)) }
                1 -> FrontOffice.freeAgents(c).randomOrNull(rng)?.let { log.append(FrontOffice.signStreet(c, it.id)) }
                2 -> repeat(4) { Draft.prospects(c).randomOrNull(rng)?.let { p -> Draft.scout(c, p.id); Draft.toggleBoard(c, p.id); Draft.report(c, p.id) } }
                3 -> {
                    val club = c.teams.filter { it.id != c.userTeamId }.random(rng).id
                    val mine = c.roster.shuffled(rng).take(rng.nextInt(1, 3)).map { it.id }
                    val theirs = FrontOffice.rosterOf(c, club).sortedByDescending { it.overall }.drop(rng.nextInt(40)).take(1).map { it.id }
                    val picks = Draft.yourPicks(c).shuffled(rng).take(rng.nextInt(3)).map { it.key }
                    val t = FrontOffice.trade(c, TradeOffer(club, mine, theirs, picks))
                    log.append(t.message); if (t.accepted) trades++
                }
                4 -> c.office.incoming?.let { FrontOffice.answerCall(c, rng.nextBoolean()) }
                5 -> FrontOffice.expiring(c).randomOrNull(rng)?.let { if (c.offseasonStep == OffseasonStep.RESIGN) { if (rng.nextBoolean()) FrontOffice.offerReSign(c, it.id, FrontOffice.ask(c, it, c.userTeamId, true)) else FrontOffice.tag(c, it.id) } }
                6 -> if (c.offseasonStep == OffseasonStep.FREE_AGENCY) repeat(5) { FrontOffice.freeAgents(c).take(40).randomOrNull(rng)?.let { p -> FrontOffice.offerFreeAgent(c, p.id, FrontOffice.ask(c, p, c.userTeamId, false)) } }
                7 -> c.roster.randomOrNull(rng)?.let { FrontOffice.toReserve(c, it.id) }
                8 -> FrontOffice.squad(c).randomOrNull(rng)?.let { FrontOffice.promote(c, it.id) }
            }
        }
    }
    private var trades = 0

    fun career(seed: Long, seasons: Int, role: Role, team: String, pace: GrowthPace = GrowthPace.NORMAL) {
        val rng = Random(seed)
        var c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, team, role, Difficulty.entries[rng.nextInt(Difficulty.entries.size)], seed)
        c.growth.pace = pace
        check(c, "new")
        repeat(seasons) {
            var guard = 0
            while (c.phase != SeasonPhase.REVIEW && guard++ < 60) { meddle(c, rng); check(c, "week"); LeagueMeasure.playWeek(c); if (guard == 8) c = SaveCodec.decode(SaveCodec.encode(c)) }
            SeasonEngine.reviewSeason(c)
            assertEquals(c.teams.count { !Expansion.isNew(c, it.id) } * 17 / 2, c.schedule.count { it.week <= 18 && it.played })
            assertTrue(c.teams.all { it.games == 17 || Expansion.isNew(c, it.id) })
            c.offers.filter { it.status != OfferStatus.OFFERED }.forEach { it.status = OfferStatus.OFFERED }
            SeasonEngine.beginOffseason(c, if (c.fired || rng.nextInt(3) == 0) c.offers.randomOrNull(rng) else null)
            check(c, "offseason")
            guard = 0
            while (c.offseasonStep != OffseasonStep.NONE && guard++ < 40) {
                meddle(c, rng); check(c, "offseason")
                if (c.offseasonStep == OffseasonStep.FREE_AGENCY && c.office.wave > 0 && rng.nextBoolean()) { SeasonEngine.nextWave(c); continue }
                if (c.offseasonStep == OffseasonStep.DRAFT) {
                    Draft.runToYou(c)
                    if (Draft.yourTurn(c)) Draft.pick(c, Draft.available(c).take(20).random(rng).id)
                    if (rng.nextInt(3) > 0) continue
                }
                SeasonEngine.advanceOffseason(c)
            }
            assertEquals(53, FrontOffice.active(c).size, "53 for the season: ${c.userTeamId} ${c.season}")
            assertTrue(FrontOffice.spaceK(c, c.userTeamId) >= 0, "under the cap: ${c.userTeamId} ${c.season} ${FrontOffice.spaceK(c, c.userTeamId)}")
            c = SaveCodec.decode(SaveCodec.encode(c))
        }
        println("seed $seed done: ${c.userTeamId} ${c.role}, trades $trades")
    }

    @Test fun headCoach() = career(3L, 2, Role.HC, "nyj")
    /** The league grows to 34 clubs along the way. */
    @Test fun growingLeague() = career(6L, 4, Role.HC, "ten", GrowthPace.SOON)
    @Test fun offensiveCoordinator() = career(4L, 2, Role.OC, "dal")
    @Test fun defensiveCoordinator() = career(5L, 2, Role.DC, "lv")
    @Test fun more() { val n = System.getenv("FUZZ")?.toInt() ?: return; repeat(n) { career(100L + it, 2, Role.entries.filter { r -> r != Role.HC || true }.let { l -> l[it % l.size] }, DataPackLoader.load().teams[(it * 7) % 32].id) } }
}
