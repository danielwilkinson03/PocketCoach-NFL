package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** One player on the waiver wire. He sits among the free agents ([LeagueState.freeAgents]); this keeps the contract a claim would take over. */
@Serializable
class WaiverEntry(
    val playerId: Int,
    /** The club that let him go. */
    val from: String,
    val salaryK: Int,
    val contractEnd: Int,
    val guaranteedK: Int = 0,
    /** Dead money his old club gets back if somebody claims him. */
    val chargedK: Int = 0,
)

@Serializable
class WaiverState(
    val entries: MutableList<WaiverEntry> = mutableListOf(),
    /** Your claims: player id to the player you'd release for him (0 = you have an open spot). */
    val claims: MutableMap<Int, Int> = mutableMapOf(),
    /** The claim order for the first weeks: last season's finish, worst club first. */
    var order: List<String> = emptyList(),
    /** The week the claims were last settled (season * 100 + week). */
    var ran: Int = 0,
    /** What happened the last time, newest run only. */
    var results: List<String> = emptyList(),
)

/**
 * The waiver wire. A young player (under four seasons) who is let go in the season can be claimed by any club before he
 * is free to sign; after the trade deadline that goes for everyone. The worst records choose first (last season's
 * through week 3), and the winner takes over his contract. Claims are settled once a week.
 */
object Waivers {
    /** Players with this many seasons are free at once, until the trade deadline. */
    const val VETERAN = 4
    /** Last season's finish sets the claim order through this week. */
    const val OLD_ORDER_WEEKS = 3
    /** The best cuts from around the league that make the first wire of the season. */
    private const val CUTDOWN_WIRE = 40

    private fun st(c: Career) = c.moves.waivers
    private fun key(c: Career) = c.season * 100 + c.week

    /** After camp: this summer's cuts go through waivers too. */
    private fun cutdown(c: Career) = c.phase == SeasonPhase.OFFSEASON && c.offseasonStep.ordinal > OffseasonStep.CAMP.ordinal

    private fun active(c: Career) = c.phase == SeasonPhase.REGULAR || cutdown(c)

    /** Would [p] go on waivers if he were let go now? */
    fun subject(c: Career, p: Player): Boolean =
        active(c) && p.contractEnd >= FrontOffice.leagueYear(c) && (p.exp < VETERAN || c.phase == SeasonPhase.REGULAR && c.week > FrontOffice.TRADE_DEADLINE)

    /** Can't be signed yet: his claim period isn't over. */
    fun onWaivers(c: Career, playerId: Int): Boolean = active(c) && st(c).entries.any { it.playerId == playerId }

    fun entry(c: Career, playerId: Int): WaiverEntry? = st(c).entries.firstOrNull { it.playerId == playerId }

    /** Claims have been settled for this week. */
    fun settled(c: Career): Boolean = st(c).ran == key(c)

    /** A player was let go: [p] as he was on his old club, [freeId] his id among the free agents. */
    fun put(c: Career, p: Player, freeId: Int, from: String, chargedK: Int) {
        if (!subject(c, p)) return
        st(c).entries += WaiverEntry(freeId, from, p.salaryK, p.contractEnd, p.guaranteedK, chargedK)
    }

    /** Everyone on the wire, best first, with the contract that comes with him. */
    fun wire(c: Career): List<Pair<Player, WaiverEntry>> {
        if (!active(c)) return emptyList()
        val byId = c.league.freeAgents.associateBy { it.id }
        return st(c).entries.mapNotNull { e -> byId[e.playerId]?.let { it to e } }.sortedByDescending { League.keepValue(it.first) }
    }

    /** Clubs in claim order, first choice first. */
    fun order(c: Career): List<String> {
        val old = st(c).order
        return if (c.phase == SeasonPhase.REGULAR && c.week > OLD_ORDER_WEEKS) Draft.order(c) else old.ifEmpty { Draft.order(c) }
    }

    // ---------- your claims ----------

    /** Why you can't claim him (releasing [dropId] to make room, 0 = nobody), or null. */
    fun claimProblem(c: Career, id: Int, dropId: Int = 0): String? {
        val e = entry(c, id) ?: return "He's no longer on waivers"
        val p = c.league.freeAgents.firstOrNull { it.id == id } ?: return "He's no longer on waivers"
        if (c.phase != SeasonPhase.REGULAR) return "Claims open in week 1"
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (e.from == c.userTeamId) return "You just let him go"
        val drop = if (dropId == 0) null else c.roster.firstOrNull { it.id == dropId } ?: return "The player you'd release is gone"
        if (drop != null && !FrontOffice.ownsPosition(c.role, drop.position)) return "${drop.name} isn't on your side of the ball"
        val opens = if (drop != null && !drop.reserve) 1 else 0
        if (FrontOffice.active(c).size - opens >= FrontOffice.ROSTER_LIMIT) return "Your roster is full: pick someone to release for him"
        val room = FrontOffice.spaceK(c, c.userTeamId) + (drop?.let { FrontOffice.cutSavingsK(it) } ?: 0)
        if (e.salaryK > room) return "His contract (${FrontOffice.money(e.salaryK)}) doesn't fit under your cap"
        return null
    }

    /** Put in a claim. Returns a problem, or null when it's in. */
    fun claim(c: Career, id: Int, dropId: Int = 0): String? {
        if (settled(c)) return "Claims for this week are settled. The next ones open after your game"
        claimProblem(c, id, dropId)?.let { return it }
        if (dropId != 0 && st(c).claims.any { it.value == dropId && it.key != id }) return "You already plan to release him for another claim"
        st(c).claims[id] = dropId
        return null
    }

    fun cancel(c: Career, id: Int) { st(c).claims.remove(id) }

    /** Who you could release to make room: the players you'd miss least, at positions with bodies to spare. */
    fun dropOptions(c: Career, forId: Int, limit: Int = 5): List<Player> {
        val pos = c.league.freeAgents.firstOrNull { it.id == forId }?.position
        return FrontOffice.active(c).filter { p ->
            FrontOffice.ownsPosition(c.role, p.position) && p.id !in st(c).claims.values &&
                (p.position == pos || c.roster.count { it.position == p.position && it.available } > (RosterGen.rosterShape[p.position] ?: 1))
        }.sortedBy { League.keepValue(it) + (if (it.position == pos) -3 else 0) }.take(limit)
    }

    /** Your place in line (1 = first choice). */
    fun yourPlace(c: Career, order: List<String> = order(c)): Int = order.indexOf(c.userTeamId) + 1

    /** Clubs choosing before you that are short at his position. */
    fun rivalsAhead(c: Career, p: Player, order: List<String> = order(c)): Int =
        order.takeWhile { it != c.userTeamId }.count { FrontOffice.need(FrontOffice.rosterOf(c, it), p.position) >= 4 }

    // ---------- settling the claims ----------

    /** How much a club wants him: 0 = no claim, else the chance it puts one in. */
    private fun interest(c: Career, id: String, players: List<Player>, p: Player, e: WaiverEntry): Double {
        if (id == e.from) return 0.0
        val at = players.filter { it.position == p.position }.sortedByDescending { League.keepValue(it) }
        val last = at.getOrNull((RosterGen.rosterTarget[p.position] ?: 1) - 1) ?: at.lastOrNull() ?: return 0.0
        val gain = League.keepValue(p) - League.keepValue(last)
        if (gain < if (p.position == Position.K || p.position == Position.P) 5.0 else 2.0) return 0.0
        if (e.salaryK > FrontOffice.marketK(p, FrontOffice.leagueYear(c)) * 1.4 + 400) return 0.0
        if (e.salaryK > FrontOffice.spaceK(c, id) + FrontOffice.cutSavingsK(last).coerceAtLeast(0)) return 0.0
        return ((0.03 + gain * 0.013) * (if (FrontOffice.need(players, p.position) >= 5) 1.6 else 1.0)).coerceAtMost(0.3)
    }

    /** Give him to a computer club, which lets its last man at the position go when it has no spot. */
    private fun award(c: Career, id: String, p: Player, e: WaiverEntry) {
        val file = c.league.clubs[id] ?: return
        val claimed = p.copy(salaryK = e.salaryK, contractEnd = e.contractEnd, guaranteedK = e.guaranteedK, formerClub = e.from)
        c.league.freeAgents = c.league.freeAgents.filter { it.id != p.id }
        val full = file.players.size >= if (c.phase == SeasonPhase.REGULAR) FrontOffice.ROSTER_LIMIT else FrontOffice.CAMP_LIMIT
        if (full) {
            val out = file.players.filter { it.position == p.position }.minByOrNull { League.keepValue(it) } ?: file.players.minBy { League.keepValue(it) }
            // He takes the other man's place in the list, so nobody else's week changes (see [Injuries.computerReport]).
            file.players = file.players.map { if (it.id == out.id) claimed else it }
            c.office.deadK[id] = (c.office.deadK[id] ?: 0) + out.deadMoneyK
            c.league.freeAgents = c.league.freeAgents + FrontOffice.unsigned(out, id)
        } else file.players = file.players + claimed
        refund(c, e)
    }

    /** The claiming club takes over the guarantee, so it comes off the old club's cap. Restructured bonus money stays. */
    private fun refund(c: Career, e: WaiverEntry) {
        if (e.chargedK > 0) c.office.deadK[e.from] = ((c.office.deadK[e.from] ?: 0) - e.chargedK).coerceAtLeast(0)
    }

    private fun name(p: Player) = "${p.spotLabel} ${p.name}"

    /**
     * Settle this week's claims, worst record first. Safe to call again: it happens once a week, and never while
     * your game is in progress. Returns lines about your claims and the players you let go.
     */
    fun settle(c: Career): List<String> {
        val s = st(c)
        if (c.phase != SeasonPhase.REGULAR || settled(c) || c.liveGame != null) return emptyList()
        s.ran = key(c)
        // A man released for a claim just now waits for next week's wire.
        val batch = s.entries.toList()
        val rng = Random(RosterGen.mix(c.worldSeed + 0x3A1L, key(c).toLong()))
        val lines = mutableListOf<String>()
        val order = order(c)
        val taken = mutableMapOf<String, Int>()
        val max = if (c.week == 1) 4 else 2
        for ((p, e) in wire(c)) {
            var winner: String? = null
            for (id in order) {
                if (id == c.userTeamId) {
                    val drop = s.claims[p.id] ?: continue
                    val problem = claimProblem(c, p.id, drop)
                    if (problem != null) { lines += "Your claim for ${name(p)} failed. $problem."; continue }
                    val out = c.roster.firstOrNull { it.id == drop }
                    val stuck = out?.let { FrontOffice.release(c, it.id) }
                    if (stuck != null) { lines += "Your claim for ${name(p)} failed: ${out.name} couldn't be released. $stuck."; continue }
                    if (out != null) lines += "${name(out)} was released to make room."
                    FrontOffice.addClaimed(c, p.copy(salaryK = e.salaryK, contractEnd = e.contractEnd, guaranteedK = e.guaranteedK, formerClub = e.from))
                    refund(c, e)
                    lines.add(0, "You got ${name(p)} (${p.overall}) from ${c.info(e.from).club}.")
                    winner = id
                } else {
                    if ((taken[id] ?: 0) >= max) continue
                    val want = interest(c, id, FrontOffice.rosterOf(c, id), p, e)
                    if (want <= 0 || rng.nextDouble() >= want) continue
                    award(c, id, p, e)
                    taken[id] = (taken[id] ?: 0) + 1
                    winner = id
                    if (p.id in s.claims) lines += "You missed out on ${name(p)}: ${c.info(id).club} claimed him and picks before you."
                    if (e.from == c.userTeamId) lines += "${c.info(id).club} claimed ${name(p)}, who you let go." + if (e.chargedK > 0) " His ${FrontOffice.money(e.chargedK)} guarantee comes off your cap." else ""
                }
                break
            }
            if (winner != null && (p.overall >= 68 || winner == c.userTeamId)) FrontOffice.wire(c, "${c.info(winner).club} claimed ${name(p)} off waivers from ${c.info(e.from).club}.")
        }
        // Whoever is left has cleared waivers and can sign anywhere.
        s.entries.removeAll(batch)
        s.claims.clear()
        s.results = lines
        lines.asReversed().forEach { c.news.add(0, it) }
        return lines
    }

    // ---------- where the players come from ----------

    /** A new week: a few computer clubs shuffle the bottom of the roster, and now and then a talented backup gets loose. */
    fun weekStart(c: Career) {
        if (c.phase != SeasonPhase.REGULAR) return
        val s = st(c)
        val pool = c.league.freeAgents.map { it.id }.toSet()
        s.entries.removeAll { it.playerId !in pool }
        val rng = Random(RosterGen.mix(c.worldSeed + 0x51CL, key(c).toLong()))
        val clubs = c.teams.map { it.id }.filter { it != c.userTeamId }.shuffled(rng).take(rng.nextInt(4, 8))
        for (id in clubs) churn(c, id, rng)
    }

    private fun churn(c: Career, id: String, rng: Random) {
        val file = c.league.clubs[id] ?: return
        val spare = Position.entries.filter { it != Position.K && it != Position.P && it != Position.QB }.flatMap { pos ->
            file.players.filter { it.position == pos }.sortedByDescending { it.overall }.drop(RosterGen.startersAt(pos) + 1)
        }.filter { subject(c, it) && it.injuryWeeks == 0 && it.suspendedGames == 0 }
        // Usually the last man on the roster; sometimes a good young player stuck behind better ones.
        val out = (if (rng.nextInt(100) < 30) spare.sortedByDescending { it.overall }.take(3) else spare.sortedBy { League.keepValue(it) }.take(4)).randomOrNull(rng) ?: return
        val next = c.league.freeAgents.filter { it.position == out.position && it.available && !onWaivers(c, it.id) }.maxByOrNull { it.overall } ?: return
        val price = FrontOffice.minimumK(next, c.season)
        if (next.overall < out.overall - 12 || price > FrontOffice.spaceK(c, id) + FrontOffice.cutSavingsK(out)) return
        file.players = file.players.map { if (it.id == out.id) next.copy(salaryK = price, contractEnd = c.season, guaranteedK = 0) else it }
        c.office.deadK[id] = (c.office.deadK[id] ?: 0) + out.deadMoneyK
        c.league.freeAgents = c.league.freeAgents.filter { it.id != next.id } + FrontOffice.unsigned(out, id)
        put(c, out, out.id, id, out.guaranteedK)
    }

    /** Final cuts, your side: the other clubs look over your young cuts before you can bring them back to the practice squad. */
    fun clearYourCuts(c: Career): List<String> {
        val s = st(c)
        // The order is last season's finish, for this and for the first weeks of the season.
        s.order = Draft.order(c)
        val rng = Random(RosterGen.mix(c.worldSeed + 0x7D3L, c.season.toLong()))
        val lines = mutableListOf<String>()
        val taken = mutableMapOf<String, Int>()
        for ((p, e) in wire(c)) for (id in s.order) {
            if (id == c.userTeamId || (taken[id] ?: 0) >= 2) continue
            val want = interest(c, id, FrontOffice.rosterOf(c, id), p, e)
            if (want <= 0 || rng.nextDouble() >= want) continue
            award(c, id, p, e)
            taken[id] = (taken[id] ?: 0) + 1
            lines += "${c.info(id).club} claimed ${name(p)} off waivers after you cut him."
            break
        }
        s.entries.clear()
        s.claims.clear()
        return lines
    }

    /** Final cuts around the league: the best young players let go ([cuts], each with the club that cut him as his former club) wait on the wire for week 1. */
    fun cutdownWire(c: Career, cuts: List<Player>) {
        val free = c.league.freeAgents.map { it.id }.toSet()
        cuts.filter { subject(c, it) && it.id in free && it.formerClub.isNotEmpty() && it.position != Position.K && it.position != Position.P }
            .sortedByDescending { League.keepValue(it) }.take(CUTDOWN_WIRE)
            .forEach { put(c, it.copy(guaranteedK = 0), it.id, it.formerClub, 0) }
    }
}
