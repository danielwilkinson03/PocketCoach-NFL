package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.sim.GameRules
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** A free agent whose contract had run out signing with a new club: it counts in the compensatory pick formula for both. */
@Serializable
class FreeAgentMove(val name: String, val position: String, val from: String, val to: String, val salaryK: Int, val season: Int)

/** A club's compensatory pick, awarded or on its way: the round, and the player whose loss earned it. */
class CompPick(val teamId: String, val round: Int, val lost: FreeAgentMove)

/** What a restructure does to the cap: room gained now, the extra yearly charge after that, and the years it lasts. */
class RestructurePlan(val bonusK: Int, val savesK: Int, val laterK: Int, val years: Int)

/**
 * The cap office's three tricks: restructuring a contract (salary becomes a bonus that is spread over the deal),
 * the fifth-year option on first-round picks, and compensatory picks for free agents who left.
 */
object CapMoves {

    // ---------- restructures ----------

    /** A bonus is spread over the years left on the deal, five at most (the league's rule). */
    const val MAX_SPREAD = 5

    /** Why [p]'s deal can't be restructured now, or null. */
    fun restructureProblem(c: Career, p: Player): String? {
        val year = FrontOffice.leagueYear(c)
        return when {
            !FrontOffice.ownsPosition(c.role, p.position) -> "Not your side of the ball"
            c.phase == SeasonPhase.POSTSEASON || c.phase == SeasonPhase.REVIEW -> "This year's salaries are paid. Wait for the offseason."
            p.contractEnd < year -> "His contract is up"
            Holdouts.of(c, p.id) != null -> "He's holding out for a new contract"
            p.reliefK > 0 -> "Already restructured this year"
            p.contractEnd == year -> "It's the last year of his deal, so there's nothing to spread it over"
            maxBonusK(c, p) < 500 -> "His salary is already close to the minimum"
            else -> null
        }
    }

    /** The most salary that can become a bonus: what's left of this year's, down to the league minimum. */
    fun maxBonusK(c: Career, p: Player): Int {
        val year = FrontOffice.leagueYear(c)
        val spare = (p.salaryK - FrontOffice.minimumK(p, year)).coerceAtLeast(0)
        // Weekly checks already cashed can't be moved.
        val left = if (c.phase == SeasonPhase.REGULAR) (c.regularWeeks + 1 - c.week).coerceIn(0, c.regularWeeks) / c.regularWeeks.toDouble() else 1.0
        return (spare * left).toInt() / 10 * 10
    }

    /** The deal with [share] percent of the convertible salary turned into a bonus. */
    fun plan(c: Career, p: Player, share: Int): RestructurePlan {
        val years = (p.contractEnd - FrontOffice.leagueYear(c) + 1).coerceIn(1, MAX_SPREAD)
        val later = maxBonusK(c, p) * share.coerceIn(0, 100) / 100 / years
        return RestructurePlan(later * years, later * (years - 1), later, years)
    }

    private fun restructured(p: Player, plan: RestructurePlan) = p.copy(
        prorateK = p.prorateK + plan.laterK,
        bonusLeftK = p.bonusLeftK + plan.bonusK,
        reliefK = p.reliefK + plan.bonusK,
        // The bonus is paid today, and it's the guaranteed part that's paid first.
        guaranteedK = (p.guaranteedK - plan.bonusK).coerceAtLeast(0),
    )

    /** Turn salary into a bonus. Returns why not, or null when it's done. */
    fun restructure(c: Career, id: Int, share: Int): String? {
        val p = c.roster.firstOrNull { it.id == id } ?: return "Not on your roster"
        restructureProblem(c, p)?.let { return it }
        val plan = plan(c, p, share)
        if (plan.bonusK <= 0) return "Nothing to move"
        c.roster.replaceAll { if (it.id == id) restructured(it, plan) else it }
        FrontOffice.wire(c, "${c.userTeam.club} restructured ${p.position.label} ${p.name}'s contract, clearing ${FrontOffice.money(plan.savesK)} of cap room.")
        return null
    }

    /** A computer club short of room pushes money down the road on a star or two before it cuts anyone. */
    fun computerRestructures(c: Career, players: List<Player>, needK: Int): List<Player> {
        var short = needK
        if (short <= 0) return players
        val year = FrontOffice.leagueYear(c)
        val picks = players.filter { it.overall >= 82 && it.age <= 31 && it.contractEnd > year && it.reliefK == 0 && it.bonusLeftK == 0 }
            .sortedByDescending { it.salaryK }.take(2)
        val out = players.toMutableList()
        for (p in picks) {
            if (short <= 0) break
            val plan = plan(c, p, 100)
            if (plan.savesK < 2_000) continue
            out.replaceAll { if (it.id == p.id) restructured(it, plan) else it }
            short -= plan.savesK
        }
        return out
    }

    // ---------- a new league year ----------

    /** A contract as the league year [year] opens: last year's money is paid, and an option year's salary kicks in. */
    fun rolled(p: Player, year: Int): Player {
        val live = p.contractEnd >= year
        val left = if (live) (p.bonusLeftK - p.prorateK).coerceAtLeast(0) else 0
        val option = live && p.optionK > 0 && p.contractEnd == year
        return p.copy(
            guaranteedK = if (option) p.optionK else (p.guaranteedK - (p.salaryK - p.reliefK)).coerceAtLeast(0),
            salaryK = if (option) p.optionK else p.salaryK,
            optionK = if (option || !live) 0 else p.optionK,
            bonusLeftK = left, prorateK = minOf(p.prorateK, left), reliefK = 0,
        )
    }

    /** He retired with bonus money still to be charged: what is left counts against his club next year. */
    fun retired(c: Career, teamId: String, p: Player) {
        val left = p.bonusLeftK - p.prorateK
        if (left > 0) c.office.nextDeadK[teamId] = (c.office.nextDeadK[teamId] ?: 0) + left
    }

    // ---------- fifth-year options ----------

    /** First-round picks who have played three seasons: their club can add a fifth year now, or never. */
    fun optionEligible(c: Career, p: Player): Boolean =
        optionWindow(c) && p.draftPick in 1..Expansion.clubsIn(c, c.season - p.exp) && p.exp == 2 && p.contractEnd == c.season + 1 && p.optionK == 0 && p.id !in c.office.optionsDeclined

    /** From the end of the season until draft weekend is over. */
    fun optionWindow(c: Career): Boolean = c.phase == SeasonPhase.OFFSEASON &&
        c.offseasonStep in setOf(OffseasonStep.RESIGN, OffseasonStep.FREE_AGENCY, OffseasonStep.DRAFT)

    fun yourOptions(c: Career): List<Player> = c.roster.filter { optionEligible(c, it) }.sortedByDescending { it.overall }

    /**
     * What the option year pays, fully guaranteed. It follows the league's tiers: two Pro Bowls cost the franchise
     * tag, one costs the average of the ten biggest deals at the position, and the rest the third to the twentieth
     * (regular starters) or twenty-fifth biggest.
     */
    fun optionPriceK(c: Career, p: Player): Int {
        val deals = c.teams.flatMap { FrontOffice.rosterOf(c, it.id) }
            .filter { it.position == p.position && (p.position != Position.DL || (it.spot == "DT") == (p.spot == "DT")) }
            .map { it.salaryK }.sortedDescending()
        val bowls = proBowls(c, p)
        // The league works from what clubs paid in past years, which trails today's biggest deals.
        val (tier, trail) = when {
            bowls >= 2 -> deals.take(5) to 0.95
            bowls == 1 -> deals.take(10) to 0.85
            p.overall >= 78 -> deals.drop(2).take(18) to 0.7
            else -> deals.drop(2).take(23) to 0.7
        }
        return maxOf(p.salaryK, FrontOffice.minimumK(p, c.season + 1), if (tier.isEmpty()) 0 else (tier.average() * trail).roundToInt() / 10 * 10)
    }

    /** Pro Bowls he's made in this career's record book. */
    fun proBowls(c: Career, p: Player): Int = c.honors.legacies.filter { it.name == p.name && it.pos == p.position }.maxOfOrNull { it.proBowls } ?: 0

    private fun withOption(p: Player, priceK: Int) = p.copy(contractEnd = p.contractEnd + 1, optionK = priceK, guaranteedK = p.guaranteedK + priceK)

    /** Answer one player's option. Returns why not, or null when it's done. */
    fun answerOption(c: Career, id: Int, exercise: Boolean): String? {
        val p = c.roster.firstOrNull { it.id == id } ?: return "Not on your roster"
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (!optionEligible(c, p)) return "His option has been settled"
        val price = optionPriceK(c, p)
        if (exercise) {
            c.roster.replaceAll { if (it.id == id) withOption(it, price) else it }
            FrontOffice.wire(c, "${c.userTeam.club} picked up ${p.position.label} ${p.name}'s fifth-year option (${FrontOffice.money(price)} for ${c.season + 2}).")
        } else {
            c.office.optionsDeclined += id
            FrontOffice.wire(c, "${c.userTeam.club} declined ${p.position.label} ${p.name}'s fifth-year option.")
        }
        return null
    }

    /** What the staff would do: worth it when the option costs about what he'd earn on the market. */
    fun staffWouldExercise(c: Career, p: Player, priceK: Int = optionPriceK(c, p)): Boolean =
        p.overall >= 74 && priceK <= FrontOffice.marketK(p.copy(age = p.age + 1), c.season + 2) * 1.25

    /** The deadline: every option nobody has answered is settled by the club's staff. */
    fun closeOptions(c: Career) {
        for (p in yourOptions(c)) {
            val yes = staffWouldExercise(c, p)
            if (yes) c.roster.replaceAll { if (it.id == p.id) withOption(it, optionPriceK(c, p)) else it }
            c.news.add(0, "Your staff ${if (yes) "picked up" else "declined"} ${p.position.label} ${p.name}'s fifth-year option.")
        }
        for ((id, file) in League.ensure(c).clubs) {
            if (id == c.userTeamId || file.players.none { optionEligible(c, it) }) continue
            file.players = file.players.map { p ->
                if (!optionEligible(c, p)) p else optionPriceK(c, p).let { price -> if (staffWouldExercise(c, p, price)) withOption(p, price) else p }
            }
        }
        c.office.optionsDeclined.clear()
    }

    // ---------- compensatory picks ----------

    /** No club gets more than four. */
    const val MAX_COMP = 4

    /** The round a lost free agent is worth, from what he signs for as a share of the cap (0 = too small to count). */
    fun compRound(salaryK: Int, season: Int): Int {
        val share = salaryK / FrontOffice.capK(season).toDouble()
        return when { share >= 0.060 -> 3; share >= 0.042 -> 4; share >= 0.028 -> 5; share >= 0.014 -> 6; share >= 0.009 -> 7; else -> 0 }
    }

    /**
     * What each club has coming for this spring's free agency. Every qualifying player signed cancels one lost, in the
     * same round if there is one, else the next lower; the losses left over become picks at the end of those rounds.
     */
    fun compPicks(c: Career): List<CompPick> {
        val counted = c.office.moves.map { it to compRound(it.salaryK, it.season) }.filter { it.second > 0 }
        val all = c.teams.flatMap { t ->
            val lost = counted.filter { it.first.from == t.id }.sortedByDescending { it.first.salaryK }.toMutableList()
            for (g in counted.filter { it.first.to == t.id }.sortedByDescending { it.first.salaryK }) {
                if (lost.isEmpty()) break
                lost.remove(lost.firstOrNull { it.second >= g.second } ?: lost.last())
            }
            lost.take(MAX_COMP).map { (m, r) -> CompPick(t.id, r, m) }
        }
        // One round's worth for the whole league; the smallest contracts miss out.
        return all.sortedByDescending { it.lost.salaryK }.take(c.teams.size)
    }

    /** The new league year: last spring's losses turn into picks in the coming draft. */
    fun awardCompPicks(c: Career) {
        val picks = compPicks(c).sortedWith(compareBy({ it.round }, { -it.lost.salaryK }))
        val season = c.season + 1
        picks.forEachIndexed { i, p -> c.office.picks += DraftPick(season, p.round, p.teamId, p.teamId, comp = i + 1) }
        val mine = picks.filter { it.teamId == c.userTeamId }
        if (mine.isNotEmpty()) c.news.add(0, "Compensatory picks: ${c.userTeam.club} gets " +
            mine.joinToString(" and ") { "a ${GameRules.ordinal(it.round)}-round pick for losing ${it.lost.position} ${it.lost.name}" } + ".")
        c.office.moves.clear()
    }
}
