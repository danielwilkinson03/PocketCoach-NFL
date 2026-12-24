package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.CompactPlayers
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Restructured contracts, fifth-year options and compensatory picks. */
class CapMovesTest {
    private val pack = DataPackLoader.load()
    private fun career(role: Role = Role.HC, team: String = "det") = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, 8)
    private fun Career.p(id: Int) = roster.first { it.id == id }
    private fun reload(c: Career) = SaveCodec.decode(SaveCodec.encode(c))

    private fun toOffseason(c: Career) {
        LeagueMeasure.playSeason(c)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
    }

    /** A big contract with at least three years to go. */
    private fun bigDeal(c: Career) = c.roster.filter { it.contractEnd >= c.season + 2 && CapMoves.restructureProblem(c, it) == null }.maxBy { it.salaryK }

    @Test
    fun aRestructureMovesMoneyButNeverMakesAnyDisappear() {
        val c = career()
        val p = bigDeal(c)
        val room = FrontOffice.spaceK(c, "det")
        val plan = CapMoves.plan(c, p, 100)
        assertNull(CapMoves.restructure(c, p.id, 100))
        val q = c.p(p.id)
        assertEquals(room + plan.savesK, FrontOffice.spaceK(c, "det"), "this year's room")
        assertEquals(p.salaryK - plan.savesK, q.capHitK)
        // Everything saved now is charged over the years that follow.
        assertEquals(plan.savesK, plan.laterK * (plan.years - 1))
        assertNotNull(CapMoves.restructure(c, p.id, 100), "once a year")
        // Next year he costs more, and cutting him leaves the bonus behind.
        val next = CapMoves.rolled(q, c.season + 1)
        assertEquals(p.salaryK + plan.laterK, next.capHitK)
        assertEquals(plan.laterK * (plan.years - 1), next.bonusLeftK)
        var r = q
        for (y in c.season + 1..c.season + plan.years) r = CapMoves.rolled(r, y)
        assertEquals(0, r.bonusLeftK)
        assertEquals(p.salaryK, r.salaryK)
        // A cut right after the restructure doesn't win anything back.
        assertTrue(FrontOffice.cutSavingsK(q) <= FrontOffice.cutSavingsK(p) , "the bonus stays on the cap")
    }

    @Test
    fun aCutOrATradeLeavesTheBonusOnYourCap() {
        val c = career()
        val p = bigDeal(c)
        CapMoves.restructure(c, p.id, 100)
        val q = c.p(p.id)
        val room = FrontOffice.spaceK(c, "det")
        val back = reload(c)
        assertEquals(q.capHitK, back.p(p.id).capHitK, "saved with the career")
        FrontOffice.releaseForConduct(c, p.id)
        assertEquals(q.bonusLeftK, c.office.deadK["det"], "his guarantee is void, the bonus was already paid")
        assertEquals(room + q.capHitK - q.bonusLeftK, FrontOffice.spaceK(c, "det"))
        assertTrue(c.league.freeAgents.last().let { it.prorateK == 0 && it.bonusLeftK == 0 && it.reliefK == 0 })
    }

    @Test
    fun lessCanBeMovedAsTheSeasonGoesOn() {
        val c = career()
        val p = bigDeal(c)
        val start = CapMoves.maxBonusK(c, p)
        c.week = 10
        assertTrue(CapMoves.maxBonusK(c, p) in start * 4 / 10..start * 6 / 10)
        c.phase = SeasonPhase.POSTSEASON
        assertNotNull(CapMoves.restructureProblem(c, p))
        val last = c.roster.first { it.contractEnd == c.season }
        c.phase = SeasonPhase.REGULAR
        assertNotNull(CapMoves.restructureProblem(c, last))
        val oc = career(Role.OC)
        assertNotNull(CapMoves.restructure(oc, oc.roster.first { it.position.side == com.pocketcoach.engine.model.Side.DEFENSE }.id, 100))
    }

    @Test
    fun compactPlayersKeepRestructuresAndOptions() {
        val p = career().roster.first().copy(prorateK = 1200, bonusLeftK = 3600, reliefK = 4800, optionK = 21_500)
        val back = CompactPlayers.decode(CompactPlayers.encode(p))!!
        assertEquals(listOf(1200, 3600, 4800, 21_500, 0), listOf(back.prorateK, back.bonusLeftK, back.reliefK, back.optionK, back.injuryWeeks))
        val plain = p.copy(prorateK = 0, bonusLeftK = 0, reliefK = 0, optionK = 0)
        assertEquals(19, CompactPlayers.encode(plain).split('|').size, "nothing extra is saved for a normal deal")
    }

    @Test
    fun fifthYearOptionsAddAYearAtTheOptionPrice() {
        val c = career(team = "chi")
        toOffseason(c)
        val yours = CapMoves.yourOptions(c)
        assertTrue(yours.size >= 2, "Chicago's two 2024 first-rounders: ${yours.map { it.name }}")
        val (a, b) = yours
        val price = CapMoves.optionPriceK(c, a)
        assertNull(CapMoves.answerOption(c, a.id, true))
        assertNull(CapMoves.answerOption(c, b.id, false))
        assertNotNull(CapMoves.answerOption(c, b.id, true), "no means no")
        assertEquals(a.contractEnd + 1, c.p(a.id).contractEnd)
        assertEquals(a.salaryK, c.p(a.id).capHitK, "this year costs the same")
        val back = reload(c)
        while (back.phase == SeasonPhase.OFFSEASON) SeasonEngine.advanceOffseason(back)
        // Computer clubs answered theirs too.
        assertTrue(back.league.clubs.values.flatMap { it.players }.any { it.optionK > 0 })
        val kept = back.roster.firstOrNull { it.name == a.name } ?: return
        val year = CapMoves.rolled(kept, kept.contractEnd)
        assertEquals(price, year.salaryK)
        assertEquals(price, year.guaranteedK, "the option year is guaranteed")
    }

    @Test
    fun aSecondRoundPickStaysOneWhenTheLeagueGrows() {
        val c = career(team = "chi")
        toOffseason(c)
        val p = c.roster.first { it.exp == 2 && it.contractEnd == c.season + 1 }
        fun drafted(n: Int) { c.roster.replaceAll { if (it.id == p.id) it.copy(draftPick = n, optionK = 0) else it } }
        val joined = c.season
        c.growth.clubs += listOf(NewClub("ari", joined, "x_stl"), NewClub("atl", joined, "x_san"))
        val first = c.teams.size - 2
        drafted(first + 1)
        assertTrue(CapMoves.yourOptions(c).none { it.id == p.id }, "there were $first first-round picks in his draft")
        drafted(first)
        assertTrue(CapMoves.yourOptions(c).any { it.id == p.id })
    }

    @Test
    fun lostFreeAgentsBecomePicksTheNextSpring() {
        val c = career()
        toOffseason(c)
        val year = c.season + 1
        val cap = FrontOffice.capK(year)
        fun move(n: String, from: String, to: String, share: Double) = FreeAgentMove(n, "WR", from, to, (cap * share).toInt(), year)
        c.office.moves += listOf(
            move("Star", "det", "chi", 0.08), move("Solid", "det", "gb", 0.05), move("Cheap", "det", "min", 0.004),
            // Signing one of the same class cancels the matching loss.
            move("Arrival", "ari", "det", 0.045),
        )
        val mine = CapMoves.compPicks(c).filter { it.teamId == "det" }
        assertEquals(listOf(3), mine.map { it.round })
        assertTrue(CapMoves.compPicks(c).none { it.teamId == "chi" }, "clubs that signed more than they lost get nothing")
        // Four at most, whoever leaves.
        repeat(8) { c.office.moves += move("Extra $it", "det", "ne", 0.02) }
        assertEquals(CapMoves.MAX_COMP, CapMoves.compPicks(c).count { it.teamId == "det" })
        // Play on: the picks arrive in the next draft, at the end of their round, and the whole draft still runs.
        while (c.phase == SeasonPhase.OFFSEASON) SeasonEngine.advanceOffseason(c)
        toOffseason(c)
        val comps = c.office.picks.filter { it.comp > 0 }
        assertEquals(CapMoves.MAX_COMP, comps.count { it.from == "det" })
        assertTrue(comps.size in 8..32, "${comps.size} league-wide")
        assertTrue(c.office.moves.isEmpty())
        val order = Draft.remaining(c)
        assertEquals(order.indices.map { it + 1 }, order.map { Draft.slotOf(c, it) }, "slots match the real order")
        for (r in 3..7) order.filter { it.round == r }.let { l -> assertEquals(l.sortedBy { it.comp > 0 }, l) }
        while (c.offseasonStep != OffseasonStep.DRAFT) SeasonEngine.advanceOffseason(c)
        Draft.runToYou(c, 40)
        val left = Draft.remaining(c)
        assertEquals(left.indices.map { c.draft.selections.size + it + 1 }, left.map { Draft.slotOf(c, it) })
        val total = left.size + c.draft.selections.size
        Draft.finishAll(c)
        assertEquals(total, c.draft.selections.size)
        assertEquals(total, c.draft.selections.map { it.overall }.toSet().size)
    }

    /** Several seasons: money stays sane, and the market produces a believable number of picks. */
    @Test
    fun yearsOfLeagueBusinessStayInBalance() {
        val c = career()
        repeat(4) {
            toOffseason(c)
            while (c.phase == SeasonPhase.OFFSEASON) {
                c.roster.filter { CapMoves.restructureProblem(c, it) == null }.take(2).forEach { CapMoves.restructure(c, it.id, 50) }
                SeasonEngine.advanceOffseason(c)
            }
            val moved = CapMoves.compPicks(c)
            println("season ${c.season}: ${c.office.moves.size} moves, comp rounds ${moved.groupingBy { it.round }.eachCount().toSortedMap()}, " +
                "restructured ${c.league.clubs.values.flatMap { it.players }.count { it.bonusLeftK > 0 }}, options ${c.league.clubs.values.flatMap { it.players }.count { it.optionK > 0 }}, min space ${c.teams.minOf { FrontOffice.spaceK(c, it.id) }}")
            assertTrue(moved.size in 8..32)
            for (t in c.teams) for (p in FrontOffice.rosterOf(c, t.id)) assertTrue(p.capHitK > 0 && p.bonusLeftK >= 0 && p.prorateK <= p.bonusLeftK, "${p.name} ${p.capHitK} ${p.prorateK} ${p.bonusLeftK}")
            assertTrue(FrontOffice.spaceK(c, "det") >= -1_000)
        }
    }
}
