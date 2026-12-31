package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Aging
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.personality
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.save.CompactPlayers
import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** A draft pick: whose it was first, and who owns it now. */
@Serializable
class DraftPick(
    val season: Int, val round: Int, val from: String, var owner: String,
    /** A compensatory pick: its place among that year's (0 = a normal pick). They come at the end of a round. */
    val comp: Int = 0,
) {
    val key get() = "$season-$round-$from" + if (comp > 0) "-c$comp" else ""
}

/** A contract on the table: length, yearly cap cost and guaranteed money (thousands of dollars). */
@Serializable
class ContractOffer(val years: Int, val salaryK: Int, val guaranteedK: Int)

/** What happened with one of your expiring contracts. */
@Serializable
enum class ReSign { OPEN, SIGNED, TAGGED, REFUSED, LET_GO }

/** Your front office: cap, picks, practice squad and this offseason's business. */
@Serializable
class OfficeState(
    /** Cap charges for players who are gone, by club, for the current league year. */
    val deadK: MutableMap<String, Int> = mutableMapOf(),
    /** Unused cap room carried over from last season, by club. */
    val carryK: MutableMap<String, Int> = mutableMapOf(),
    val picks: MutableList<DraftPick> = mutableListOf(),
    @Serializable(with = CompactPlayers::class)
    var practiceSquad: List<Player> = emptyList(),
    /** Your expiring contracts this offseason: player id to where talks stand, and offers made so far. */
    val talks: MutableMap<Int, ReSign> = mutableMapOf(),
    val tries: MutableMap<Int, Int> = mutableMapOf(),
    var tagUsed: Boolean = false,
    /** Free agency: which wave comes next (1..3, 0 = closed) and your open offers by player id. */
    var wave: Int = 0,
    val offers: MutableMap<Int, ContractOffer> = mutableMapOf(),
    /** League transactions, newest first. */
    val wire: MutableList<String> = mutableListOf(),
    /** A trade another club has offered you. */
    var incoming: TradeOffer? = null,
    /** Clubs that turned down a trade this week won't pick up the phone again until the next one. */
    val hungUp: MutableSet<String> = mutableSetOf(),
    /** Players let go or traded after training camp: they are a year older already, so the new season doesn't age them again. */
    val aged: MutableSet<Int> = mutableSetOf(),
    /** Bonus money of players who retired, charged when the next league year opens. */
    val nextDeadK: MutableMap<String, Int> = mutableMapOf(),
    /** Free agents on the market because their contract ran out (not cut): losing one counts toward a compensatory pick. */
    val unrestricted: MutableSet<Int> = mutableSetOf(),
    /** This spring's signings that count in the compensatory pick formula. */
    val moves: MutableList<FreeAgentMove> = mutableListOf(),
    /** Your players whose fifth-year option you turned down this offseason. */
    val optionsDeclined: MutableSet<Int> = mutableSetOf(),
)

/** A trade: what you send and what you get. Picks are by [DraftPick.key]; players by id (theirs from [LeagueState]). */
@Serializable
class TradeOffer(
    val teamId: String,
    val sendPlayers: List<Int> = emptyList(),
    val getPlayers: List<Int> = emptyList(),
    val sendPicks: List<String> = emptyList(),
    val getPicks: List<String> = emptyList(),
    val pitch: String = "",
)

/** [vetoed] = the other club said yes, but your GM said no. */
class TradeAnswer(val accepted: Boolean, val message: String, val vetoed: Boolean = false)

/**
 * Building a roster under the salary cap: contracts, cuts and dead money, the franchise tag, free agency, trades,
 * the practice squad and injured reserve. Computer clubs live by the same cap and the same market.
 */
object FrontOffice {
    const val ROSTER_LIMIT = 53
    const val CAMP_LIMIT = 90
    const val PRACTICE_SQUAD = 16
    /** Practice squad pay for a season (thousands). */
    const val SQUAD_PAY_K = 240
    /** The real 2026 cap, and how fast it grows. */
    const val CAP_2026_K = 301_200
    private const val CAP_GROWTH = 1.07
    /** The trade deadline comes after this week. */
    const val TRADE_DEADLINE = 9
    /** Games a player must miss on injured reserve before he can come back. */
    const val RESERVE_GAMES = 4
    const val WAVES = 3

    // ---------- the league year and the cap ----------

    /** The season contracts and the cap count for: next season's once the offseason starts. */
    fun leagueYear(c: Career): Int = if (c.phase == SeasonPhase.OFFSEASON) c.season + 1 else c.season

    fun capK(season: Int): Int = (CAP_2026_K * CAP_GROWTH.pow((season - 2026).coerceAtLeast(0))).roundToInt() / 100 * 100

    private fun inflation(season: Int) = capK(season) / CAP_2026_K.toDouble()

    fun capLimitK(c: Career, teamId: String): Int = capK(leagueYear(c)) + (c.office.carryK[teamId] ?: 0)

    fun rosterOf(c: Career, teamId: String): List<Player> = if (teamId == c.userTeamId) c.roster else League.club(c, teamId)?.players.orEmpty()

    /** Cap charges in the current league year: the roster (only the 51 biggest deals in the offseason), the practice squad and dead money. */
    fun payrollK(c: Career, teamId: String): Int {
        val year = leagueYear(c)
        val deals = rosterOf(c, teamId).filter { it.contractEnd >= year }.map { it.capHitK }.sortedDescending()
        val counted = if (c.phase == SeasonPhase.OFFSEASON) deals.take(51) else deals
        val squad = if (teamId == c.userTeamId && c.phase != SeasonPhase.OFFSEASON) c.office.practiceSquad.size * SQUAD_PAY_K else 0
        return counted.sum() + squad + (c.office.deadK[teamId] ?: 0)
    }

    fun spaceK(c: Career, teamId: String): Int = capLimitK(c, teamId) - payrollK(c, teamId)

    fun money(k: Int): String = when {
        k < 0 -> "-" + money(-k)
        k == 0 -> "$0"
        k >= 1000 -> "$" + String.format(java.util.Locale.US, "%.1fM", k / 1000.0)
        else -> "$${k}K"
    }

    /** The league minimum by experience. */
    fun minimumK(p: Player, season: Int): Int {
        val base = when (p.exp.coerceAtLeast(0)) { 0 -> 885; 1 -> 1005; 2 -> 1075; 3 -> 1145; in 4..6 -> 1215; else -> 1300 }
        return (base * inflation(season)).roundToInt()
    }

    /** What the very best at each spot earns a year in 2026 (thousands). */
    private fun topOfMarket(p: Player): Int = when (p.position) {
        Position.QB -> 60_000
        Position.WR -> 41_000
        Position.DL -> if (p.spot == "DT" || p.spot.isEmpty()) 32_000 else 45_000
        Position.OL -> if (p.spot == "OT" || p.spot.isEmpty()) 28_000 else 23_000
        Position.CB -> 31_000
        Position.S -> 25_000
        Position.LB -> 21_000
        Position.RB -> 20_000
        Position.TE -> 19_000
        Position.K -> 6_500
        Position.P -> 4_200
    }

    /** What a player is worth on the open market per year (thousands), from how good he is, his position and his age. */
    fun marketK(p: Player, season: Int): Int {
        val q = ((p.overall + (if (p.age <= 25) (p.potential - p.overall).coerceAtLeast(0) * 0.25 else 0.0) - 62) / 36.0).coerceIn(0.0, 1.05)
        val curve = q.pow(if (p.position == Position.QB) 1.7 else 2.5)
        val past = p.age + 1 - Aging.declineAge(p.position)
        val age = if (past <= 0) 1.0 else (1.0 - past * 0.12).coerceAtLeast(0.35)
        return maxOf(minimumK(p, season), (topOfMarket(p) * curve * age * inflation(season)).roundToInt() / 50 * 50)
    }

    /** Years a player looks for: security when young, a short deal near the end. */
    fun wantedYears(p: Player): Int {
        val left = Aging.declineAge(p.position) + 1 - p.age
        return when { p.overall < 68 -> 1; left >= 5 -> 4; left >= 3 -> 3; left >= 1 -> 2; else -> 1 }
    }

    fun fairGuaranteeK(p: Player, salaryK: Int, years: Int): Int {
        val share = ((p.overall - 58) / 65.0).coerceIn(0.05, 0.6)
        return (salaryK * years * share).roundToInt() / 50 * 50
    }

    /** What he asks for from [teamId]: his market price, moved by how he feels about the club. */
    fun ask(c: Career, p: Player, teamId: String, own: Boolean): ContractOffer {
        val season = leagueYear(c)
        var f = 1.0
        if (own) f *= when (p.morale) { Morale.HAPPY -> 0.92; Morale.NEUTRAL -> 1.0; Morale.UPSET -> 1.15 } * (1.0 + p.personality.priceShift / 200.0)
        c.ts(teamId)?.let { f *= 1.0 - ((it.prestige - 50) / 1000.0).coerceIn(-0.05, 0.05) }
        // Your facilities, what you say at the podium and whether you're on your way out all move the price for you.
        if (teamId == c.userTeamId) f *= Facilities.askFactor(c) * Retirement.askFactor(c) * (1.0 - c.media.pull / 1500.0)
        val salary = maxOf(minimumK(p, season), (marketK(p, season) * f).roundToInt() / 50 * 50)
        val years = wantedYears(p)
        return ContractOffer(years, salary, fairGuaranteeK(p, salary, years))
    }

    /** How an offer compares with what he asked for (1.0 = just right): salary first, then guarantees and length. */
    fun appeal(p: Player, ask: ContractOffer, offer: ContractOffer): Double {
        val pay = offer.salaryK / ask.salaryK.toDouble()
        val gtd = if (ask.guaranteedK <= 0) 0.0 else (offer.guaranteedK / ask.guaranteedK.toDouble() - 1.0).coerceIn(-1.0, 1.0) * 0.10
        val length = -0.02 * kotlin.math.abs(offer.years - ask.years)
        return pay + gtd + length
    }

    // ---------- who decides ----------

    /** As head coach you have a say on the whole roster; a coordinator only on his side of the ball. */
    fun ownsPosition(role: Role, pos: Position) = when (role) {
        Role.HC -> true
        Role.OC -> pos.side == Side.OFFENSE
        Role.DC -> pos.side == Side.DEFENSE
    }

    internal fun wire(c: Career, line: String) {
        c.office.wire.add(0, line)
        while (c.office.wire.size > 80) c.office.wire.removeAt(c.office.wire.lastIndex)
    }

    fun unsigned(p: Player, from: String = p.formerClub) = p.copy(formerClub = from, salaryK = 0, contractEnd = 0, guaranteedK = 0, energy = 100, startStreak = 0, morale = Morale.NEUTRAL, reserve = false, reserveGames = 0,
        prorateK = 0, bonusLeftK = 0, reliefK = 0, optionK = 0)

    fun signed(c: Career, p: Player, o: ContractOffer) =
        p.copy(salaryK = o.salaryK, contractEnd = leagueYear(c) + o.years - 1, guaranteedK = o.guaranteedK, prorateK = 0, bonusLeftK = 0, reliefK = 0, optionK = 0)

    /** Training camp is over, so your own players have already had this offseason's birthday. */
    private fun campOver(c: Career) = c.phase == SeasonPhase.OFFSEASON && (c.offseasonStep == OffseasonStep.PRESEASON || c.offseasonStep == OffseasonStep.CUTS)

    /** A player arriving after camp has his birthday (and his offseason's growth or decline) as he walks in. */
    private fun caughtUp(c: Career, p: Player): Player =
        if (!campOver(c) || p.id in c.office.aged) p
        else League.grow(p, -0.3, Random(RosterGen.mix(c.worldSeed + c.season * 59L, p.id.toLong()))).copy(injuryWeeks = 0)

    /** Picks for the next three drafts, every club owning its own to begin with. */
    fun ensurePicks(c: Career) {
        val first = nextDraft(c)
        for (s in first until first + 3) {
            if (c.office.picks.any { it.season == s }) continue
            for (r in 1..Draft.ROUNDS) for (t in c.teams) c.office.picks += DraftPick(s, r, t.id, t.id)
        }
        c.office.picks.removeAll { it.season < first }
    }

    /** The next draft still to come (they are named for the year they happen in). */
    fun nextDraft(c: Career): Int = if (c.phase == SeasonPhase.OFFSEASON && Draft.isDone(c)) c.season + 2 else c.season + 1

    // ---------- your roster ----------

    /** Players who count against the 53. */
    fun active(c: Career): List<Player> = c.roster.filter { !it.reserve }

    fun rosterLimit(c: Career): Int = if (c.phase == SeasonPhase.OFFSEASON) CAMP_LIMIT else ROSTER_LIMIT

    /** Cap room gained by letting [p] go (his cap hit less the guaranteed and bonus money that stays on the books). */
    fun cutSavingsK(p: Player): Int = p.capHitK - p.deadMoneyK

    /** Is he worth cutting for cap room in [year]? What a cut saves after paying a minimum player to take his spot, which costs more every year. */
    private fun swapHelps(p: Player, year: Int): Boolean = cutSavingsK(p) - (1_300 * inflation(year)).roundToInt() > 300

    /** Release a player. Returns the reason you can't, or null when he's gone. */
    fun release(c: Career, id: Int): String? {
        val p = c.roster.firstOrNull { it.id == id } ?: return "Not on your roster"
        if (!ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (c.phase != SeasonPhase.OFFSEASON && p.available && c.roster.count { it.position == p.position && it.available } <= RosterGen.startersAt(p.position)) return "You need him: sign a ${p.position.label} first"
        letGo(c, p)
        return null
    }

    /** Released for his conduct: his guaranteed money is void, so only bonuses already paid stay on the cap. */
    fun releaseForConduct(c: Career, id: Int) {
        val p = c.roster.firstOrNull { it.id == id } ?: return
        letGo(c, p.copy(guaranteedK = 0))
    }

    private fun letGo(c: Career, p: Player) {
        c.roster.removeAll { it.id == p.id }
        c.depth.values.forEach { it.remove(p.id) }
        if (p.deadMoneyK > 0) c.office.deadK[c.userTeamId] = (c.office.deadK[c.userTeamId] ?: 0) + p.deadMoneyK
        val free = unsigned(p, c.userTeamId).copy(id = c.league.nextId++)
        c.league.freeAgents = c.league.freeAgents + free
        if (campOver(c)) c.office.aged += free.id
        Waivers.put(c, p, free.id, c.userTeamId, p.guaranteedK)
        wire(c, "${c.userTeam.club} released ${p.position.label} ${p.name}.")
    }

    /** Free agents worth showing, best first. */
    fun freeAgents(c: Career, pos: Position? = null, limit: Int = 60): List<Player> =
        League.ensure(c).freeAgents.filter { pos == null || it.position == pos }.sortedByDescending { it.overall }.take(limit)

    /** Sign a free agent for the league minimum during the season. Returns a problem, or null when he's yours. */
    fun signStreet(c: Career, id: Int): String? {
        val p = c.league.freeAgents.firstOrNull { it.id == id } ?: return "He just signed elsewhere"
        if (!ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (Waivers.onWaivers(c, id)) return "He's on waivers: put in a claim"
        if (active(c).size >= rosterLimit(c)) return "Your roster is full (${rosterLimit(c)}): release someone or use injured reserve"
        val price = streetPriceK(c, p)
        if (price > spaceK(c, c.userTeamId)) return "Not enough cap room (${money(price)})"
        addPlayer(c, signed(c, p, ContractOffer(1, price, 0)))
        c.league.freeAgents = c.league.freeAgents.filter { it.id != id }
        wire(c, "${c.userTeam.club} signed ${p.position.label} ${p.name}.")
        return null
    }

    /** What an unsigned player costs right now: close to the minimum for most, a slice of his value for a real starter. */
    fun streetPriceK(c: Career, p: Player): Int = maxOf(minimumK(p, leagueYear(c)), (marketK(p, leagueYear(c)) * 0.55).roundToInt() / 50 * 50)

    /** A player you won on waivers. */
    fun addClaimed(c: Career, p: Player) { c.league.freeAgents = c.league.freeAgents.filter { it.id != p.id }; addPlayer(c, p) }

    /** Put a player on your roster (he goes to the bottom of the depth chart until you move him). */
    private fun addPlayer(c: Career, p: Player): Player {
        val mine = caughtUp(c, p).copy(id = c.nextPlayerId++, energy = 100, morale = Morale.NEUTRAL)
        c.roster += mine
        c.depth.getOrPut(mine.position) { mutableListOf() }.add(mine.id)
        return mine
    }

    /** Move an injured player to injured reserve: he's off the 53 but must miss at least four games. */
    fun toReserve(c: Career, id: Int): String? {
        val p = c.roster.firstOrNull { it.id == id } ?: return "Not on your roster"
        if (p.reserve) return "Already on injured reserve"
        if (!p.injured) return "He isn't hurt"
        c.roster.replaceAll { if (it.id == id) it.copy(reserve = true, reserveGames = 0) else it }
        c.depth.values.forEach { it.remove(id) }
        return null
    }

    /** Bring a player back from injured reserve. */
    fun fromReserve(c: Career, id: Int): String? {
        val p = c.roster.firstOrNull { it.id == id && it.reserve } ?: return "Not on injured reserve"
        if (p.holdingOut) return "He's holding out for a new contract"
        if (p.injured) return "Not healthy yet (${p.injuryWeeks} wk)"
        if (c.phase != SeasonPhase.OFFSEASON && p.reserveGames < RESERVE_GAMES) return "He must miss ${RESERVE_GAMES - p.reserveGames} more game${if (RESERVE_GAMES - p.reserveGames == 1) "" else "s"}"
        if (active(c).size >= rosterLimit(c)) return "Your roster is full: release someone first"
        c.roster.replaceAll { if (it.id == id) it.copy(reserve = false, reserveGames = 0) else it }
        c.depth.getOrPut(p.position) { mutableListOf() }.add(id)
        return null
    }

    /** Sign one of your practice squad players to the 53. */
    fun promote(c: Career, id: Int): String? {
        val p = squad(c).firstOrNull { it.id == id } ?: return "Not on the practice squad"
        return if (ownsPosition(c.role, p.position)) callUp(c, id) else "Not your side of the ball"
    }

    private fun callUp(c: Career, id: Int): String? {
        val p = c.office.practiceSquad.withIndex().firstOrNull { squadId(it.index) == id }?.value ?: return "Not on the practice squad"
        if (active(c).size >= rosterLimit(c)) return "Your roster is full (${rosterLimit(c)}): release someone first"
        val price = minimumK(p, leagueYear(c))
        if (price - SQUAD_PAY_K > spaceK(c, c.userTeamId)) return "Not enough cap room"
        c.office.practiceSquad = c.office.practiceSquad.filterIndexed { i, _ -> squadId(i) != id }
        addPlayer(c, signed(c, p, ContractOffer(1, price, 0)))
        wire(c, "${c.userTeam.club} promoted ${p.position.label} ${p.name} from the practice squad.")
        return null
    }

    /** Practice squad players don't keep ids in the save; this is the one the screens use for the player in slot [i]. */
    fun squadId(i: Int) = 700_000 + i
    fun squad(c: Career): List<Player> = c.office.practiceSquad.mapIndexed { i, p -> p.copy(id = squadId(i)) }

    /** Add a young free agent to the practice squad. */
    fun toSquad(c: Career, freeAgentId: Int): String? {
        val p = c.league.freeAgents.firstOrNull { it.id == freeAgentId } ?: return "He just signed elsewhere"
        if (!ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (Waivers.onWaivers(c, freeAgentId)) return "He's on waivers: put in a claim"
        if (c.phase == SeasonPhase.OFFSEASON) return "Practice squads are filled after the final cuts"
        if (c.office.practiceSquad.size >= PRACTICE_SQUAD) return "The practice squad is full ($PRACTICE_SQUAD)"
        if (!squadEligible(p)) return "Too good for the practice squad: he wants a roster spot"
        if (SQUAD_PAY_K > spaceK(c, c.userTeamId)) return "Not enough cap room (${money(SQUAD_PAY_K)})"
        c.league.freeAgents = c.league.freeAgents.filter { it.id != freeAgentId }
        c.office.practiceSquad = c.office.practiceSquad + p
        return null
    }

    fun dropFromSquad(c: Career, id: Int): String? {
        val p = squad(c).firstOrNull { it.id == id } ?: return "Not on the practice squad"
        if (!ownsPosition(c.role, p.position)) return "Not your side of the ball"
        c.office.practiceSquad = c.office.practiceSquad.filterIndexed { i, _ -> squadId(i) != id }
        c.league.freeAgents = c.league.freeAgents + unsigned(p).copy(id = c.league.nextId++)
        return null
    }

    private fun squadEligible(p: Player) = p.overall < 72

    /**
     * The staff's housekeeping before every game: hurt players who'll miss a month go on injured reserve when the
     * roster is short, healthy ones come back, and a position without enough bodies gets help from the practice
     * squad or the street, so you can always field a team.
     */
    fun housekeeping(c: Career): List<String> {
        val news = mutableListOf<String>()
        if (c.phase == SeasonPhase.OFFSEASON) return news
        for ((pos, _) in RosterGen.rosterShape) {
            var guard = 0
            val need = RosterGen.startersAt(pos) + (if (pos == Position.OL || pos == Position.WR || pos == Position.DL) 1 else 0)
            while (c.roster.count { it.position == pos && it.available } < need && guard++ < 6) {
                val back = c.roster.firstOrNull { it.position == pos && it.reserve && !it.injured && it.reserveGames >= RESERVE_GAMES }
                if (active(c).size >= ROSTER_LIMIT) {
                    val out = c.roster.filter { it.injured && !it.reserve && it.injuryWeeks >= 3 }.maxByOrNull { it.injuryWeeks }
                    if (out != null) { toReserve(c, out.id); news += "${out.position.label} ${out.name} goes on injured reserve." }
                    else {
                        val cut = active(c).filter { p -> !p.injured && c.roster.count { it.position == p.position && it.available } > RosterGen.startersAt(p.position) + 1 }.minByOrNull { League.keepValue(it) } ?: break
                        letGo(c, cut); news += "The staff released ${cut.position.label} ${cut.name} to make room."
                    }
                }
                if (back != null) { fromReserve(c, back.id); news += "${pos.label} ${back.name} is back from injured reserve."; continue }
                val young = squad(c).filter { it.position == pos }.maxByOrNull { it.overall }
                if (young != null && callUp(c, young.id) == null) { news += "${pos.label} ${young.name} is up from the practice squad."; continue }
                val street = c.league.freeAgents.filter { it.position == pos && it.available && !Waivers.onWaivers(c, it.id) }.maxByOrNull { it.overall }
                    ?: RosterGen.player(c.league.nextId++, pos, 60, Random(c.worldSeed + c.week * 31L + pos.ordinal), 25, 2, "")
                addPlayer(c, signed(c, street, ContractOffer(1, minimumK(street, leagueYear(c)), 0)))
                c.league.freeAgents = c.league.freeAgents.filter { it.id != street.id }
                news += "The staff signed ${pos.label} ${street.name} (${street.overall}) off the street."
            }
        }
        return news
    }

    /** Every week: players without a club heal too. */
    fun healFreeAgents(c: Career) {
        if (c.league.freeAgents.any { it.injuryWeeks > 0 }) c.league.freeAgents = c.league.freeAgents.map { if (it.injuryWeeks > 0) it.copy(injuryWeeks = it.injuryWeeks - 1) else it }
    }

    /** After a week with a game: players on injured reserve have missed one more. */
    fun countReserve(c: Career) {
        c.roster.replaceAll { if (it.reserve) it.copy(reserveGames = it.reserveGames + 1) else it }
    }

    // ---------- the offseason: expiring contracts ----------

    /** Contracts that run out before next season. */
    fun expiring(c: Career): List<Player> = c.roster.filter { it.contractEnd < c.season + 1 }.sortedByDescending { it.overall }

    /** The league year opens: old dead money comes off, unused room carries over, guarantees already paid are gone. */
    fun openOffseason(c: Career) {
        val o = c.office
        val space = c.teams.associate { t -> t.id to (capK(c.season) + (o.carryK[t.id] ?: 0) - seasonPayrollK(c, t.id)).coerceIn(0, 25_000) }
        o.carryK.clear(); o.carryK.putAll(space)
        o.deadK.clear(); o.deadK.putAll(o.nextDeadK); o.nextDeadK.clear()
        fun paid(p: Player) = CapMoves.rolled(p, c.season + 1).copy(reserve = false, reserveGames = 0)
        c.roster.replaceAll(::paid)
        c.league.clubs.values.forEach { f -> f.players = f.players.map(::paid) }
        o.talks.clear(); o.tries.clear(); o.offers.clear(); o.hungUp.clear(); o.aged.clear()
        o.tagUsed = false; o.wave = 0; o.incoming = null
        c.moves.newLeagueYear()
        o.unrestricted.clear(); o.optionsDeclined.clear()
        expiring(c).forEach { o.talks[it.id] = ReSign.OPEN }
        // Practice squad deals are over: the young ones sign to come to camp, the rest are free.
        val (young, old) = o.practiceSquad.partition { it.exp <= 1 }
        o.practiceSquad = emptyList()
        for (p in young) addPlayer(c, p.copy(salaryK = minimumK(p, c.season + 1), contractEnd = c.season + 1, guaranteedK = 0))
        c.league.freeAgents = c.league.freeAgents + old.map { unsigned(it, c.userTeamId).copy(id = c.league.nextId++) }
        ensurePicks(c)
        CapMoves.awardCompPicks(c)
    }

    private fun seasonPayrollK(c: Career, id: String) = rosterOf(c, id).filter { it.contractEnd >= c.season }.sumOf { it.capHitK } + (c.office.deadK[id] ?: 0) +
        (if (id == c.userTeamId) c.office.practiceSquad.size * SQUAD_PAY_K else 0)

    /** The one-year price of the franchise tag at a position: the average of the five biggest deals. */
    fun tagPriceK(c: Career, p: Player): Int {
        val same = c.teams.flatMap { rosterOf(c, it.id) }.filter { it.position == p.position && (p.position != Position.DL || (it.spot == "DT") == (p.spot == "DT")) }
        val top = same.map { it.salaryK }.sortedDescending().take(5)
        return maxOf(if (top.isEmpty()) 0 else top.average().roundToInt() / 100 * 100, (p.salaryK * 1.2).roundToInt())
    }

    /** Offer one of your own free agents a new deal. Three tries, then he waits for the market. Returns his answer. */
    fun offerReSign(c: Career, id: Int, offer: ContractOffer): String {
        val p = c.roster.firstOrNull { it.id == id } ?: return "He's gone."
        if (!ownsPosition(c.role, p.position)) return "Not your side of the ball."
        if (c.office.talks[id] != ReSign.OPEN) return "Talks are over."
        if (offer.salaryK > spaceK(c, c.userTeamId)) return "That doesn't fit under the cap (${money(spaceK(c, c.userTeamId))} of room)."
        val a = appeal(p, ask(c, p, c.userTeamId, own = true), offer)
        val tries = (c.office.tries[id] ?: 0) + 1
        c.office.tries[id] = tries
        if (a >= 0.97) {
            c.roster.replaceAll { if (it.id == id) signed(c, it, offer).copy(morale = Morale.HAPPY) else it }
            c.office.talks[id] = ReSign.SIGNED
            wire(c, "${c.userTeam.club} re-signed ${p.position.label} ${p.name}: ${plural(offer.years, "year")}, ${money(offer.salaryK)} a year.")
            return "Deal! ${p.name} signs for ${plural(offer.years, "year")} at ${money(offer.salaryK)} a year."
        }
        if (tries >= 3) { c.office.talks[id] = ReSign.REFUSED; return "\"I'll see what's out there.\" He's going to test free agency." }
        return if (a >= 0.88) "\"We're close.\" He wants a little more." else if (a >= 0.7) "\"That's not what my agent had in mind.\"" else "He's insulted. That's nowhere near his market."
    }

    /** Use the franchise tag: one year at the top of the market, and he can't leave. One a year. */
    fun tag(c: Career, id: Int): String? {
        val p = c.roster.firstOrNull { it.id == id } ?: return "Not on your roster"
        if (!ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (c.office.tagUsed) return "You've used this year's tag"
        if (c.office.talks[id] !in setOf(ReSign.OPEN, ReSign.REFUSED)) return "He's already taken care of"
        val price = tagPriceK(c, p)
        if (price > spaceK(c, c.userTeamId)) return "The tag costs ${money(price)} and you have ${money(spaceK(c, c.userTeamId))}"
        c.roster.replaceAll { if (it.id == id) signed(c, it, ContractOffer(1, price, price)).copy(morale = Morale.NEUTRAL) else it }
        c.office.tagUsed = true
        c.office.talks[id] = ReSign.TAGGED
        wire(c, "${c.userTeam.club} put the franchise tag on ${p.position.label} ${p.name} (${money(price)}).")
        return null
    }

    fun letWalk(c: Career, id: Int) { if (c.office.talks[id] == ReSign.OPEN) c.office.talks[id] = ReSign.LET_GO }

    /** The staff settle the players you haven't decided on: keep the ones who start or are cheap, if the cap allows. */
    fun staffReSign(c: Career, all: Boolean = false) {
        for (p in expiring(c).filter { c.office.talks[it.id] == ReSign.OPEN && (all || true) }) {
            val at = League.at(c.roster, p.position)
            val starter = at.indexOfFirst { it.id == p.id } < RosterGen.startersAt(p.position)
            val a = ask(c, p, c.userTeamId, own = true)
            val worth = starter && p.overall >= 72 || a.salaryK <= 2_500 && p.overall >= 64
            // Leave room for the draft class.
            val fits = a.salaryK <= spaceK(c, c.userTeamId) - 9_000
            if (worth && fits) {
                c.roster.replaceAll { if (it.id == p.id) signed(c, it, a) else it }
                c.office.talks[p.id] = ReSign.SIGNED
                wire(c, "${c.userTeam.club} re-signed ${p.position.label} ${p.name}.")
            } else c.office.talks[p.id] = ReSign.LET_GO
        }
    }

    /** Talks close league-wide: whoever isn't signed is a free agent. Returns your players who left. */
    fun closeReSigning(c: Career): List<Player> {
        staffReSign(c)
        val leaving = expiring(c)
        c.roster.removeAll { p -> leaving.any { it.id == p.id } }
        c.depth.values.forEach { d -> d.removeAll { id -> leaving.any { it.id == id } } }
        val pool = leaving.map { unsigned(it, c.userTeamId).copy(id = c.league.nextId++) }.toMutableList()
        c.office.unrestricted.clear()
        pool.forEach { c.office.unrestricted += it.id }
        for ((id, file) in League.ensure(c).clubs) {
            if (id == c.userTeamId) continue
            val rng = Random(RosterGen.mix(c.worldSeed xor id.hashCode().toLong(), c.season * 97L))
            file.players = getUnderCap(c, id, file.players, pool)
            var tag = true
            for (p in file.players.filter { it.contractEnd < c.season + 1 }.sortedByDescending { marketK(it, c.season + 1) }) {
                val starter = League.at(file.players, p.position).indexOfFirst { it.id == p.id } < RosterGen.startersAt(p.position)
                val a = ask(c, p, id, own = true)
                val room = spaceK(c, id) - 9_000
                val keep = (if (starter) 0.7 else if (p.overall >= 66) 0.4 else 0.2) + League.smarts(c, id) * 0.09
                val deal = when {
                    a.salaryK <= room && rng.nextDouble() < keep -> a
                    starter && tag && p.overall >= 86 && tagPriceK(c, p) <= room && rng.nextDouble() < 0.5 -> { tag = false; tagPriceK(c, p).let { ContractOffer(1, it, it) } }
                    else -> null
                }
                if (deal != null) {
                    file.players = file.players.map { if (it.id == p.id) signed(c, it, deal) else it }
                    if (p.overall >= 84) wire(c, "${c.info(id).club} kept ${p.position.label} ${p.name}: ${plural(deal.years, "year")}, ${money(deal.salaryK)} a year.")
                } else {
                    file.players = file.players.filter { it.id != p.id }
                    pool += unsigned(p, id)
                    c.office.unrestricted += p.id
                }
            }
        }
        c.league.freeAgents = c.league.freeAgents + pool
        c.office.wave = 1
        return leaving
    }

    /** A computer club over the cap lets its worst contracts go until it fits. */
    private fun getUnderCap(c: Career, id: String, players: List<Player>, pool: MutableList<Player>): List<Player> {
        val file = c.league.clubs[id] ?: return players
        file.players = players
        val out = CapMoves.computerRestructures(c, players, 12_000 - spaceK(c, id)).toMutableList()
        var guard = 0
        while (guard++ < 15) {
            file.players = out
            if (spaceK(c, id) >= 12_000) break
            val worst = out.filter { it.contractEnd > c.season && it.position != Position.QB && cutSavingsK(it) > 1_500 }
                .maxByOrNull { it.salaryK - marketK(it, c.season + 1) + cutSavingsK(it) * 0.2 } ?: break
            if (worst.salaryK < marketK(worst, c.season + 1) * 0.9 && spaceK(c, id) >= 0) break
            out.remove(worst)
            c.office.deadK[id] = (c.office.deadK[id] ?: 0) + worst.deadMoneyK
            pool += unsigned(worst, id)
            if (worst.overall >= 82) wire(c, "${c.info(id).club} released ${worst.position.label} ${worst.name} to clear cap room.")
        }
        return out
    }

    // ---------- free agency ----------

    /** How badly a club needs help at a position, 0 (set) and up. */
    fun need(players: List<Player>, pos: Position): Double {
        val at = League.at(players, pos)
        val n = RosterGen.startersAt(pos)
        val short = (0 until n).sumOf { i -> ((80 - (at.getOrNull(i)?.overall ?: 55)).coerceAtLeast(0)).toDouble() / n }
        val bodies = ((RosterGen.rosterShape[pos] ?: 1) - at.size).coerceAtLeast(0)
        return short + bodies * 5
    }

    /** Put an offer in front of a free agent (it stays open until he decides). Returns a problem, or null. */
    fun offerFreeAgent(c: Career, id: Int, offer: ContractOffer): String? {
        val p = c.league.freeAgents.firstOrNull { it.id == id } ?: return "He has signed elsewhere"
        if (!ownsPosition(c.role, p.position)) return "Not your side of the ball"
        val committed = c.office.offers.filterKeys { it != id }.values.sumOf { it.salaryK }
        if (offer.salaryK > spaceK(c, c.userTeamId) - committed) return "Your open offers already use your cap room"
        if (c.roster.size + c.office.offers.size >= CAMP_LIMIT) return "No roster spots left ($CAMP_LIMIT)"
        c.office.offers[id] = offer
        return null
    }

    fun withdraw(c: Career, id: Int) { c.office.offers.remove(id) }

    /**
     * One wave of free agency. The best players go first; each weighs every offer (money first, then a winner and a
     * starting job). Most stars are gone after the first wave, and prices drop from there. Returns lines about your offers.
     */
    fun runWave(c: Career): List<String> {
        val o = c.office
        val wave = o.wave
        if (wave !in 1..WAVES) return emptyList()
        val rng = Random(c.worldSeed * 71 + c.season * 11L + wave)
        val mine = mutableListOf<String>()
        val stay = mutableListOf<Player>()
        val discount = when (wave) { 1 -> 1.0; 2 -> 0.85; else -> 0.65 }
        val year = leagueYear(c)
        for (p in c.league.freeAgents.sortedByDescending { marketK(it, year) }) {
            val price = marketK(p, year)
            var my = o.offers[p.id]
            // The money or the roster spot may have gone somewhere else since you made the offer.
            if (my != null && (my.salaryK > spaceK(c, c.userTeamId) || c.roster.size >= CAMP_LIMIT)) {
                mine += "Your offer to ${p.position.label} ${p.name} fell through: " + (if (c.roster.size >= CAMP_LIMIT) "no roster spot left." else "it no longer fits under your cap.")
                o.offers.remove(p.id)
                my = null
            }
            val floor = when (wave) { 1 -> 74; 2 -> 68; else -> 63 }
            if (my == null && p.overall < floor) { stay += p; continue }
            data class Bid(val team: String, val offer: ContractOffer, val score: Double)
            val ask = ask(c, p, "", own = false)
            fun extras(team: String, starts: Boolean) = ((c.ts(team)?.rating ?: 80) - 80) * 0.006 + (if (starts) 0.04 else -0.04)
            val bids = c.league.clubs.entries.filter { (id, f) -> id != c.userTeamId && f.players.size < CAMP_LIMIT - 12 }
                .map { (id, f) -> Triple(id, f, need(f.players, p.position)) }
                .filter { (id, f, n) ->
                    val better = p.overall > (League.at(f.players, p.position).getOrNull(RosterGen.startersAt(p.position) - 1)?.overall ?: 0)
                    n > 0 && (better || n >= 5) && spaceK(c, id) - 8_000 >= price * discount * 0.9
                }
                .map { it to it.third + rng.nextDouble() * 6 }.sortedByDescending { it.second }.take(4).map { it.first }
                .map { (id, f, _) ->
                    // Badly run clubs overpay, and it catches up with them.
                    val pay = maxOf(minimumK(p, year), (price * discount * (0.93 - League.smarts(c, id) * 0.09 + rng.nextDouble() * 0.24) * Expansion.payFactor(c, id)).roundToInt() / 50 * 50)
                    val offer = ContractOffer(ask.years, pay, fairGuaranteeK(p, pay, ask.years))
                    Bid(id, offer, appeal(p, ask, offer) + extras(id, p.overall > (League.at(f.players, p.position).getOrNull(RosterGen.startersAt(p.position) - 1)?.overall ?: 0)))
                }.toMutableList()
            if (my != null) {
                val starts = p.overall > (League.at(c.roster, p.position).getOrNull(RosterGen.startersAt(p.position) - 1)?.overall ?: 0)
                bids += Bid(c.userTeamId, my, appeal(p, ask(c, p, c.userTeamId, own = false), my) + extras(c.userTeamId, starts))
            }
            val best = bids.maxByOrNull { it.score }
            // Early on he can wait for something better.
            val takes = best != null && best.score >= when (wave) { 1 -> 0.88; 2 -> 0.72; else -> 0.5 }
            if (!takes) {
                stay += p
                if (my != null) mine += "${p.position.label} ${p.name} is still listening. He wants closer to ${money(ask.salaryK)} a year."
                continue
            }
            if (p.id in o.unrestricted && p.formerClub.isNotEmpty() && best!!.team != p.formerClub) o.moves += FreeAgentMove(p.name, p.position.label, p.formerClub, best.team, best.offer.salaryK, year)
            val line = "${p.position.label} ${p.name} (${p.overall}) signed with ${c.info(best!!.team).club}: ${plural(best.offer.years, "year")}, ${money(best.offer.salaryK)} a year."
            if (best.team == c.userTeamId) { addPlayer(c, signed(c, p, best.offer)); mine += "Signed! $line"; if (p.overall >= 80) Fans.bigAddition(c, p, "signed") }
            else {
                val f = c.league.clubs[best.team]!!
                f.players = f.players + signed(c, p, best.offer)
                if (my != null) mine += "You lost out: $line"
            }
            if (p.overall >= 78 || best.team == c.userTeamId) wire(c, line)
            if (p.overall >= 84) News.move(c, "${p.position.label} ${p.name} signs with ${c.info(best.team).club}",
                "${plural(best.offer.years, "year")} at ${money(best.offer.salaryK)} a year." + (if (p.formerClub.isNotEmpty() && p.formerClub != best.team) " He leaves ${c.info(p.formerClub).club} after ${plural(p.exp, "season")} in the league." else ""),
                listOf(best.team), big = p.overall >= 90)
            o.offers.remove(p.id)
        }
        c.league.freeAgents = stay
        o.wave = if (wave >= WAVES) 0 else wave + 1
        if (o.wave == 0) { o.offers.clear(); o.unrestricted.clear() }
        return mine
    }

    /** The staff make sensible offers where the roster is thin (a coordinator's other side of the ball, or if you hand it over). */
    fun staffOffers(c: Career, everywhere: Boolean = false) {
        for (pos in RosterGen.rosterTarget.keys) {
            if (!everywhere && ownsPosition(c.role, pos)) continue
            val at = League.at(c.roster, pos)
            if (need(c.roster, pos) < 3 && at.size >= (RosterGen.rosterShape[pos] ?: 0)) continue
            val bar = at.getOrNull(RosterGen.startersAt(pos) - 1)?.overall ?: 0
            val room = spaceK(c, c.userTeamId) - c.office.offers.values.sumOf { it.salaryK } - 10_000
            val p = c.league.freeAgents.filter { it.position == pos && it.overall > bar && it.id !in c.office.offers && ask(c, it, c.userTeamId, false).salaryK <= room }
                .maxByOrNull { it.overall - ask(c, it, c.userTeamId, false).salaryK / 2_500.0 } ?: continue
            if (c.roster.size + c.office.offers.size < CAMP_LIMIT - 12) c.office.offers[p.id] = ask(c, p, c.userTeamId, false)
        }
    }

    /** How much sense it makes to cut a player for cap room: overpaid players first, stars last. */
    private fun cutValue(p: Player, year: Int): Double =
        (p.salaryK - marketK(p, year)) / 1000.0 + cutSavingsK(p).coerceAtMost(8_000) / 2500.0 - (League.keepValue(p) - 84).coerceAtLeast(0.0) * 0.8

    /** A computer club signs bodies wherever it's below the minimum, then tops up to 53. */
    fun fillHoles(c: Career, id: String, file: ClubFile) {
        val pool = c.league.freeAgents.toMutableList()
        val out = file.players.toMutableList()
        val rng = Random(RosterGen.mix(c.worldSeed + c.season, id.hashCode().toLong()))
        fun sign(pos: Position) {
            val p = pool.filter { it.position == pos }.maxByOrNull { League.keepValue(it) }
                ?: RosterGen.player(c.league.nextId++, pos, rng.nextInt(56, 64), rng, 24, 1, RosterGen.college(rng))
            pool.remove(p)
            // Its league year is the one about to start.
            out += p.copy(salaryK = minimumK(p, c.season + 1), contractEnd = c.season + 1, guaranteedK = 0)
        }
        for ((pos, n) in RosterGen.rosterShape) while (out.count { it.position == pos } < n) sign(pos)
        while (out.size < ROSTER_LIMIT) sign(RosterGen.rosterTarget.maxBy { (pos, n) -> n - out.count { it.position == pos } }.key)
        // A specialist signed on top of a full roster pushes the last man off it.
        val kept = League.bestRoster(out).toMutableList()
        out.filter { p -> kept.none { it.id == p.id } }.forEach { pool += unsigned(it, id) }
        // All 53 deals count from here on: a club still over the cap swaps its worst values for minimum players.
        val year = c.season + 1
        fun charge() = kept.sumOf { it.capHitK } + (c.office.deadK[id] ?: 0)
        val limit = capK(year) + (c.office.carryK[id] ?: 0)
        CapMoves.computerRestructures(c, kept.toList(), charge() - limit).let { kept.clear(); kept += it }
        var guard = 0
        while (charge() > limit && guard++ < 25) {
            val cut = kept.filter { swapHelps(it, year) && it.position != Position.QB }.maxByOrNull { cutValue(it, year) } ?: break
            kept.remove(cut)
            c.office.deadK[id] = (c.office.deadK[id] ?: 0) + cut.deadMoneyK
            pool += unsigned(cut, id)
            if (cut.overall >= 82) wire(c, "${c.info(id).club} released ${cut.position.label} ${cut.name} to get under the cap.")
            val cheap = pool.filter { it.position == cut.position && it.id != cut.id }.maxByOrNull { League.keepValue(it) }
                ?: RosterGen.player(c.league.nextId++, cut.position, rng.nextInt(56, 64), rng, 24, 1, RosterGen.college(rng))
            pool.remove(cheap)
            kept += cheap.copy(salaryK = minimumK(cheap, year), contractEnd = year, guaranteedK = 0)
        }
        file.players = kept
        c.league.freeAgents = pool
    }

    // ---------- trades ----------

    /** Trades are open until the deadline (after Week 9) and again once the season is over. */
    fun tradesOpen(c: Career): Boolean = (c.phase == SeasonPhase.REGULAR && c.week <= TRADE_DEADLINE) || c.phase == SeasonPhase.OFFSEASON

    /** What an overall pick is worth, on a scale where the first pick is 1000. */
    fun pickValue(overall: Int): Double = 1000 * exp(-0.032 * (overall - 1)) + 6

    fun pickValue(c: Career, pick: DraftPick): Double {
        val order = Draft.slotOf(c, pick)
        val wait = pick.season - nextDraft(c)
        return pickValue(order) * 0.82.pow(wait.coerceAtLeast(0))
    }

    /** Trade value of a player on the same scale: talent, age and position, less what his contract costs beyond his worth. */
    fun playerValue(c: Career, p: Player): Double {
        val year = leagueYear(c)
        val left = Aging.declineAge(p.position) + 2 - p.age
        val future = if (p.age <= 25) (p.potential - p.overall).coerceAtLeast(0) * 0.35 else 0.0
        val q = ((p.overall + future - 66) / 30.0).coerceAtLeast(0.0)
        val weight = when (p.position) {
            Position.QB -> 2.2; Position.WR, Position.OL, Position.DL, Position.CB -> 1.1; Position.TE, Position.S, Position.LB -> 0.75
            Position.RB -> 0.6; else -> 0.12
        }
        val ageF = when { left >= 6 -> 1.15; left >= 4 -> 1.0; left >= 2 -> 0.65; left >= 0 -> 0.35; else -> 0.15 }
        val talent = 1500 * q.pow(3) * weight * ageF
        val years = (p.contractEnd - year + 1).coerceIn(0, 4)
        // A bargain contract adds value; an overpaid one takes it away.
        val surplus = (marketK(p, year) - p.salaryK) / 1000.0 * years * 3.0 / inflation(year)
        val rental = if (years <= 1) 0.6 else 1.0
        // Nobody gets a bargain from a man who's holding out: the buyer has to pay him.
        if (Holdouts.of(c, p.id) != null) return talent * rental * 0.85
        return (talent * rental + surplus.coerceIn(-200.0, 250.0)).coerceAtLeast(0.0)
    }

    /** Offer a trade. The other club says yes when it comes out ahead (and it fits its cap and its needs). */
    fun trade(c: Career, t: TradeOffer, insist: Boolean = false): TradeAnswer {
        if (!tradesOpen(c)) return TradeAnswer(false, "The trade deadline has passed.")
        if (t.teamId in c.office.hungUp) return TradeAnswer(false, "They're not picking up. Try again next week.")
        val problem = tradeProblem(c, t)
        if (problem != null) return TradeAnswer(false, problem)
        val give = valueOf(c, t.sendPlayers.mapNotNull { id -> c.roster.firstOrNull { it.id == id } }, t.sendPicks, t.teamId)
        val get = valueOf(c, theirs(c, t), t.getPicks, null)
        // They want to win the deal by a little.
        return when {
            give >= get * 1.05 + 4 -> { GmSay.stops(c, GmSay.trade(c, t), "a trade with ${c.info(t.teamId).club}", insist)?.let { return TradeAnswer(false, it, vetoed = true) }; carryOut(c, t); TradeAnswer(true, "It's a deal.") }
            give >= get * 0.85 -> TradeAnswer(false, "\"We're close. Sweeten it a little.\"")
            give >= get * 0.55 -> TradeAnswer(false, "\"That's not enough for us.\"")
            else -> { c.office.hungUp += t.teamId; TradeAnswer(false, "They laughed and hung up. Try them again next week.") }
        }
    }

    private fun theirs(c: Career, t: TradeOffer) = League.club(c, t.teamId)?.players.orEmpty().filter { it.id in t.getPlayers }

    /** The value of a package to [buyer] (null = to nobody in particular): players at a position it needs count for more. */
    private fun valueOf(c: Career, players: List<Player>, picks: List<String>, buyer: String?): Double {
        val roster = buyer?.let { rosterOf(c, it) }
        // Several small pieces don't add up to a star.
        val parts = players.map { p -> playerValue(c, p) * (if (roster == null) 1.0 else (0.8 + need(roster, p.position) * 0.03).coerceIn(0.8, 1.15)) } +
            picks.mapNotNull { k -> c.office.picks.firstOrNull { it.key == k }?.let { pickValue(c, it) } }
        return parts.sortedDescending().withIndex().sumOf { (i, v) -> v * when (i) { 0 -> 1.0; 1 -> 0.95; 2 -> 0.85; else -> 0.7 } }
    }

    /** Why a trade can't happen at all, or null. */
    fun tradeProblem(c: Career, t: TradeOffer): String? {
        val mine = t.sendPlayers.mapNotNull { id -> c.roster.firstOrNull { it.id == id } }
        val theirs = theirs(c, t)
        if (t.sendPlayers.size + t.getPlayers.size + t.sendPicks.size + t.getPicks.size == 0) return "Pick what to trade first."
        fun owns(team: String, keys: List<String>) = keys.all { k -> c.office.picks.any { it.key == k && it.owner == team } }
        if (mine.size != t.sendPlayers.size || theirs.size != t.getPlayers.size || !owns(c.userTeamId, t.sendPicks) || !owns(t.teamId, t.getPicks)) return "Part of that deal is gone: a player has moved or a pick has been used."
        (mine + theirs).firstOrNull { it.injured || it.reserve && !it.holdingOut }?.let { return "${it.name} wouldn't pass the physical. Hurt players can't be traded." }
        mine.firstOrNull { it.suspendedGames > 0 }?.let { return "${it.name} is suspended. Nobody will trade for him now." }
        if ((mine + theirs).any { !ownsPosition(c.role, it.position) }) return "You can only trade players on your side of the ball."
        if (c.role != Role.HC && (t.sendPicks + t.getPicks).isNotEmpty()) return "Only the head coach trades draft picks."
        if (mine.any { it.contractEnd < leagueYear(c) } || theirs.any { it.contractEnd < leagueYear(c) }) return "He isn't under contract."
        if (active(c).size - mine.count { !it.reserve } + theirs.size > rosterLimit(c)) return "You'd be over the roster limit (${rosterLimit(c)})."
        // The guaranteed and bonus money of a player you send stays on your cap.
        val change = theirs.sumOf { it.tradeHitK } - mine.sumOf { cutSavingsK(it) }
        if (change > 0 && change > spaceK(c, c.userTeamId)) return "It doesn't fit under your cap (${money(spaceK(c, c.userTeamId))} of room)."
        val theirChange = mine.sumOf { it.tradeHitK } - theirs.sumOf { cutSavingsK(it) }
        if (theirChange > 0 && theirChange > spaceK(c, t.teamId)) return "They can't fit those contracts under their cap."
        return null
    }

    internal fun carryOut(c: Career, t: TradeOffer) {
        val mine = t.sendPlayers.mapNotNull { id -> c.roster.firstOrNull { it.id == id } }
        val theirs = theirs(c, t)
        val file = c.league.clubs[t.teamId]!!
        // Worked out while he is still yours: a holdout gets his new contract from the club that trades for him.
        val room = spaceK(c, t.teamId) + theirs.sumOf { cutSavingsK(it) } - mine.sumOf { it.tradeHitK }
        val sent = mine.map { Holdouts.traded(c, it, room + it.tradeHitK) }
        c.roster.removeAll { p -> mine.any { it.id == p.id } }
        c.depth.values.forEach { d -> d.removeAll { id -> mine.any { it.id == id } } }
        c.office.deadK[c.userTeamId] = (c.office.deadK[c.userTeamId] ?: 0) + mine.sumOf { it.deadMoneyK }
        c.office.deadK[t.teamId] = (c.office.deadK[t.teamId] ?: 0) + theirs.sumOf { it.deadMoneyK }
        file.players = file.players.filter { p -> theirs.none { it.id == p.id } } +
            sent.map { it.copy(id = c.league.nextId++.also { id -> if (campOver(c)) c.office.aged += id }, formerClub = c.userTeamId, guaranteedK = 0, prorateK = 0, bonusLeftK = 0, morale = Morale.NEUTRAL, reserve = false, reserveGames = 0, startStreak = 0) }
        theirs.forEach { addPlayer(c, it.copy(guaranteedK = 0, prorateK = 0, bonusLeftK = 0, formerClub = t.teamId)) }
        c.office.picks.filter { it.key in t.sendPicks }.forEach { it.owner = t.teamId }
        c.office.picks.filter { it.key in t.getPicks }.forEach { it.owner = c.userTeamId }
        fun list(players: List<Player>, picks: List<String>) = (players.map { "${it.position.label} ${it.name}" } + picks.map { pickLabel(c, it) }).ifEmpty { listOf("nothing") }.joinToString(", ")
        val line = "Trade: ${c.userTeam.club} sends ${list(mine, t.sendPicks)} to ${c.info(t.teamId).club} for ${list(theirs, t.getPicks)}."
        wire(c, line)
        c.news.add(0, line)
        News.move(c, line.removePrefix("Trade: ").substringBefore(" for ").replaceFirstChar { it.uppercase() }, line, listOf(c.userTeamId, t.teamId), big = true)
        theirs.maxByOrNull { it.overall }?.takeIf { it.overall >= 80 }?.let { Fans.bigAddition(c, it, "traded for") }
        if (c.phase != SeasonPhase.OFFSEASON) backTo53(c, t.teamId, file)
    }

    /** In season a computer club always has 53: it signs where it's short, then lets the extras go. */
    private fun backTo53(c: Career, id: String, file: ClubFile) {
        val list = file.players.toMutableList()
        fun sign(pos: Position): Boolean {
            val p = c.league.freeAgents.filter { it.position == pos && it.available && !Waivers.onWaivers(c, it.id) }.maxByOrNull { it.overall } ?: return false
            c.league.freeAgents = c.league.freeAgents.filter { it.id != p.id }
            list += p.copy(salaryK = minimumK(p, c.season), contractEnd = c.season, guaranteedK = 0)
            return true
        }
        for ((pos, n) in RosterGen.rosterShape) while (list.count { it.position == pos } < n) if (!sign(pos)) break
        while (list.size < ROSTER_LIMIT) {
            val thin = RosterGen.rosterTarget.keys.sortedByDescending { pos -> (RosterGen.rosterTarget[pos] ?: 0) - list.count { it.position == pos } }
            if (thin.none { sign(it) }) break
        }
        val kept = League.bestRoster(list)
        val ids = kept.map { it.id }.toSet()
        c.league.freeAgents = c.league.freeAgents + list.filter { it.id !in ids }.map { unsigned(it, id) }
        file.players = kept
    }

    fun pickLabel(c: Career, key: String): String {
        val p = c.office.picks.firstOrNull { it.key == key } ?: return key
        val round = com.pocketcoach.engine.sim.GameRules.ordinal(p.round)
        if (p.comp == Expansion.EXTRA_PICK) return "${p.season} $round-round pick, extra for a new club" + if (p.from != p.owner || p.from != c.userTeamId) " (${c.info(p.from).abbr})" else ""
        if (p.comp > 0) return "${p.season} $round-round compensatory pick" + if (p.from != p.owner || p.from != c.userTeamId) " (${c.info(p.from).abbr})" else ""
        return "${p.season} $round-round pick" + if (p.from != p.owner || p.from != c.userTeamId) " (${c.info(p.from).abbr})" else ""
    }

    /** Now and then another club calls about one of your players. */
    fun maybeCall(c: Career) {
        val o = c.office
        o.incoming = null
        o.hungUp.clear()
        if (c.role != Role.HC || !tradesOpen(c)) return
        val rng = Random(c.worldSeed * 83 + c.season * 19L + c.week * 7L + c.offseasonStep.ordinal)
        if (rng.nextDouble() > 0.22) return
        val mine = c.roster.filter { it.contractEnd >= leagueYear(c) && it.overall >= 72 && !it.injured && it.position != Position.K && it.position != Position.P }.shuffled(rng)
        for (p in mine.take(8)) {
            val team = c.teams.filter { it.id != c.userTeamId }.shuffled(rng).firstOrNull { need(rosterOf(c, it.id), p.position) >= 5 && spaceK(c, it.id) >= p.salaryK } ?: continue
            val worth = playerValue(c, p)
            val pick = o.picks.filter { it.owner == team.id && it.season <= nextDraft(c) + 1 }
                .filter { pickValue(c, it) in worth * 0.8..worth * 1.3 }.randomOrNull(rng) ?: continue
            o.incoming = TradeOffer(team.id, sendPlayers = listOf(p.id), getPicks = listOf(pick.key),
                pitch = "${c.info(team.id).club} called about ${p.position.label} ${p.name}. They'd send you their ${pickLabel(c, pick.key)}.")
            return
        }
    }

    /** Take or turn down the trade another club offered. */
    fun answerCall(c: Career, accept: Boolean, insist: Boolean = false): String {
        val t = c.office.incoming ?: return ""
        if (!accept) { c.office.incoming = null; return "You passed." }
        // The offer stays on the table while you fix what's in the way.
        if (!tradesOpen(c)) return "The trade deadline has passed."
        tradeProblem(c, t)?.let { return it }
        GmSay.stops(c, GmSay.trade(c, t), "a trade with ${c.info(t.teamId).club}", insist)?.let { return it }
        c.office.incoming = null
        carryOut(c, t)
        return "It's a deal."
    }

    // ---------- cutdown ----------

    /** Cut to 53 (and under the cap): the staff's choices. The best young cuts go to the practice squad. Returns who left. */
    fun staffCuts(c: Career): List<Player> {
        val before = c.roster.toList()
        val year = c.season + 1
        // Everyone needs a contract for the new season (camp bodies get the minimum).
        c.roster.replaceAll { if (it.contractEnd < year) it.copy(contractEnd = year, salaryK = minimumK(it, year), guaranteedK = 0) else it }
        val keep = League.bestRoster(c.roster.filter { !it.reserve }).map { it.id }.toMutableSet()
        // Over the cap: the least useful savings go first.
        fun charge() = c.roster.filter { it.id in keep || it.reserve }.sumOf { it.capHitK } + c.roster.filter { it.id !in keep && !it.reserve }.sumOf { it.deadMoneyK } +
            (c.office.deadK[c.userTeamId] ?: 0) + PRACTICE_SQUAD * SQUAD_PAY_K +
            // Spots still open after the cuts are filled with minimum players ([fillUser]).
            (ROSTER_LIMIT - c.roster.count { it.id in keep && !it.reserve }).coerceAtLeast(0) * (1_300 * inflation(year)).roundToInt()
        var guard = 0
        while (charge() > capLimitK(c, c.userTeamId) && guard++ < 40) {
            val cut = c.roster.filter { it.id in keep && swapHelps(it, year) }.maxByOrNull { cutValue(it, year) } ?: break
            keep.remove(cut.id)
            val cheap = (c.league.freeAgents.filter { it.position == cut.position }.maxByOrNull { it.overall }) ?: continue
            c.league.freeAgents = c.league.freeAgents.filter { it.id != cheap.id }
            keep += addPlayer(c, cheap.copy(salaryK = minimumK(cheap, year), contractEnd = year)).id
        }
        // Nobody left worth cutting: push some of the biggest deals down the road, as other clubs do.
        val eased = CapMoves.computerRestructures(c, c.roster.filter { it.id in keep }, charge() - capLimitK(c, c.userTeamId)).associateBy { it.id }
        c.roster.filter { p -> eased[p.id]?.let { it.reliefK > p.reliefK } == true }
            .forEach { c.news.add(0, "Your staff restructured ${it.position.label} ${it.name}'s contract to get under the cap.") }
        c.roster.replaceAll { eased[it.id] ?: it }
        val cuts = c.roster.filter { it.id !in keep && !it.reserve }
        cuts.forEach { letGo(c, it) }
        fillUser(c, year)
        return before.filter { p -> c.roster.none { it.id == p.id } }
    }

    /** Short anywhere after the cuts: sign the best left on the market for the minimum. */
    private fun fillUser(c: Career, year: Int) {
        fun sign(pos: Position) {
            val p = c.league.freeAgents.filter { it.position == pos }.maxByOrNull { League.keepValue(it) }
                ?: RosterGen.player(c.league.nextId++, pos, 60, Random(c.worldSeed + pos.ordinal + c.roster.size), 24, 1, "")
            c.league.freeAgents = c.league.freeAgents.filter { it.id != p.id }
            addPlayer(c, p.copy(salaryK = minimumK(p, year), contractEnd = year, guaranteedK = 0))
        }
        for ((pos, n) in RosterGen.rosterShape) while (c.roster.count { it.position == pos } < n) sign(pos)
        while (active(c).size < ROSTER_LIMIT) sign(RosterGen.rosterTarget.maxBy { (pos, n) -> n - c.roster.count { it.position == pos } }.key)
        // A specialist signed on top of a full roster pushes the last man off it.
        if (active(c).size > ROSTER_LIMIT) {
            val keep = League.bestRoster(active(c)).map { it.id }.toSet()
            active(c).filter { it.id !in keep }.forEach { letGo(c, it) }
        }
    }

    /** Sixteen for the practice squad: your own young cuts first, then the best prospects without a club. */
    fun fillSquad(c: Career) {
        val room = PRACTICE_SQUAD - c.office.practiceSquad.size
        if (room <= 0) return
        val picks = c.league.freeAgents.filter { it.exp <= 2 && squadEligible(it) && it.position != Position.K && it.position != Position.P }
            .sortedByDescending { it.potential * 0.6 + it.overall * 0.4 }.take(room)
        val ids = picks.map { it.id }.toSet()
        c.league.freeAgents = c.league.freeAgents.filter { it.id !in ids }
        c.office.practiceSquad = c.office.practiceSquad + picks.map { caughtUp(c, it) }
    }
}
