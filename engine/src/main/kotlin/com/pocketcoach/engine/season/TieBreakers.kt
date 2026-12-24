package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import kotlin.math.abs

/** One step of the NFL's tiebreaking procedure. */
enum class TieStep(val label: String) {
    HEAD_TO_HEAD("head-to-head record"),
    DIVISION("division record"),
    COMMON("record in common games"),
    CONFERENCE("conference record"),
    VICTORY("strength of victory"),
    SCHEDULE("strength of schedule"),
    POINTS_CONFERENCE("points ranking in the conference"),
    POINTS_LEAGUE("points ranking in the league"),
    NET_COMMON("net points in common games"),
    NET_ALL("net points in all games"),
    COIN("coin toss"),
}

/** An ordered table with how its ties were broken. */
class Standings(val table: List<TeamSeason>, private val splits: List<Split>) {
    /** One tiebreaker decision: every team in [above] finished ahead of every team in [below] because of [step]. */
    class Split(val above: Set<String>, val below: Set<String>, val step: TieStep)

    /** The step that put [a] ahead of [b], or null when their records already did. */
    fun decidedBy(a: String, b: String): TieStep? = splits.firstOrNull { a in it.above && b in it.below }?.step
}

/**
 * The NFL's real tiebreakers. Division ties and wild-card ties each have their own order of steps; a tie among three
 * or more clubs starts over from the first step whenever one of them is separated; and in the wild-card race only the
 * best club left in each division is compared at a time.
 */
object TieBreakers {
    private val divisionSteps = listOf(TieStep.HEAD_TO_HEAD, TieStep.DIVISION, TieStep.COMMON, TieStep.CONFERENCE, TieStep.VICTORY, TieStep.SCHEDULE,
        TieStep.POINTS_CONFERENCE, TieStep.POINTS_LEAGUE, TieStep.NET_COMMON, TieStep.NET_ALL, TieStep.COIN)
    private val wildCardSteps = listOf(TieStep.HEAD_TO_HEAD, TieStep.CONFERENCE, TieStep.COMMON, TieStep.VICTORY, TieStep.SCHEDULE,
        TieStep.POINTS_CONFERENCE, TieStep.POINTS_LEAGUE, TieStep.NET_ALL, TieStep.COIN)

    /** A division's table, first place first. */
    fun standings(c: Career, division: String): Standings {
        val ctx = Ctx(c)
        return Standings(ctx.rank(c.teams.filter { c.info(it.id).division == division }, wildCard = false), ctx.splits)
    }

    /** All 16 clubs of a conference in playoff order: the four division winners, then everyone else in the wild-card race. [games] = results to use instead of the real ones. */
    fun conference(c: Career, conference: String, games: List<ScheduledGame>? = null): Standings {
        val ctx = Ctx(c, games)
        val tables = c.divisions.filter { it.startsWith(conference) }.map { d -> ctx.rank(c.teams.filter { c.info(it.id).division == d }, wildCard = false) }
        val place = tables.flatMap { t -> t.withIndex().map { (i, x) -> x.id to i } }.toMap()
        val winners = ctx.rank(tables.mapNotNull { it.firstOrNull() }, wildCard = true, place = place)
        val rest = ctx.rank(tables.flatMap { it.drop(1) }, wildCard = true, place = place)
        return Standings(winners + rest, ctx.splits)
    }

    /** One line saying why [winner] is ahead of [loser], when a tiebreaker decided it. */
    fun explain(c: Career, standings: Standings, winner: String, loser: String): String? {
        val step = standings.decidedBy(winner, loser) ?: return null
        return "${c.info(winner).club} wins the tiebreaker over ${c.info(loser).club} (${step.label})."
    }

    /** Combined winning percentage of a club's opponents, by game. */
    fun scheduleStrength(c: Career, id: String): Double = Ctx(c).opponentsPct(id, winsOnly = false)

    /** Wins, losses and ties in a set of games. */
    class Tally(var w: Int = 0, var l: Int = 0, var t: Int = 0) {
        val games get() = w + l + t
        val pct get() = if (games == 0) 0.0 else (w + t * 0.5) / games
        override fun toString() = if (t > 0) "$w-$l-$t" else "$w-$l"
    }

    fun tally(id: String, games: List<ScheduledGame>): Tally {
        val out = Tally()
        for (g in games) if (g.played) when (g.winnerId()) { null -> out.t++; id -> out.w++; else -> out.l++ }
        return out
    }

    /** A club's record inside its conference. */
    fun conferenceRecord(c: Career, id: String): Tally {
        val conf = c.info(id).conference
        return tally(id, c.schedule.filter { it.involves(id) && it.week <= c.regularWeeks && c.info(it.opponentOf(id)).conference == conf })
    }

    private class Ctx(val c: Career, games: List<ScheduledGame>? = null) {
        val splits = mutableListOf<Standings.Split>()
        val played = games ?: c.schedule.filter { it.played && it.week <= c.regularWeeks }
        val byTeam = c.teams.associate { t -> t.id to played.filter { it.involves(t.id) } }
        val records = c.teams.associate { it.id to tally(it.id, byTeam[it.id].orEmpty()) }
        val pf by lazy { c.teams.associate { t -> t.id to byTeam[t.id].orEmpty().sumOf { scored(it, t.id) } } }
        val pa by lazy { c.teams.associate { t -> t.id to byTeam[t.id].orEmpty().sumOf { scored(it, it.opponentOf(t.id)) } } }

        fun scored(g: ScheduledGame, id: String) = if (g.homeId == id) g.homeScore!! else g.awayScore!!
        fun pct(id: String) = records[id]?.pct ?: 0.0

        /** Orders [list] by winning percentage, breaking each tie by the book. [place] = each club's place in its division (wild card). */
        fun rank(list: List<TeamSeason>, wildCard: Boolean, place: Map<String, Int> = emptyMap()): List<TeamSeason> {
            val left = list.toMutableList()
            val out = mutableListOf<TeamSeason>()
            while (left.isNotEmpty()) {
                val top = left.maxOf { pct(it.id) }
                val tied = left.filter { abs(pct(it.id) - top) < 1e-9 }
                val next = if (tied.size == 1) tied[0] else if (played.isEmpty()) tied.maxBy { it.strength * 100 + it.prestige } else first(tied, wildCard, place)
                left.remove(next)
                out += next
            }
            return out
        }

        /** The one club that wins a tie. */
        private fun first(tied: List<TeamSeason>, wildCard: Boolean, place: Map<String, Int>): TeamSeason {
            var group = tied
            if (wildCard) {
                // Only the highest club left in each division is in the comparison.
                group = tied.groupBy { c.info(it.id).division }.values.map { g -> g.minBy { place[it.id] ?: 0 } }
                if (group.size == 1) return group[0]
            }
            while (group.size > 1) {
                var cut: List<TeamSeason>? = null
                for (step in if (wildCard) wildCardSteps else divisionSteps) {
                    val scores = values(step, group, wildCard) ?: continue
                    val best = scores.values.max()
                    val keep = group.filter { abs(scores.getValue(it.id) - best) < 1e-9 }
                    if (keep.size < group.size) {
                        splits += Standings.Split(keep.map { it.id }.toSet(), group.filter { it !in keep }.map { it.id }.toSet(), step)
                        cut = keep
                        break
                    }
                }
                // Start over with whoever is left.
                group = cut ?: return group.minBy { it.id }
            }
            return group[0]
        }

        /** Each tied club's score on a step (higher wins), or null when the step doesn't apply. */
        private fun values(step: TieStep, group: List<TeamSeason>, wildCard: Boolean): Map<String, Double>? {
            val ids = group.map { it.id }.toSet()
            fun each(f: (String) -> Double) = ids.associateWith(f)
            return when (step) {
                TieStep.HEAD_TO_HEAD -> {
                    val among = ids.associateWith { id -> byTeam[id].orEmpty().filter { it.opponentOf(id) in ids } }
                    if (among.values.all { it.isEmpty() }) null
                    else if (wildCard && ids.size > 2) {
                        // Three or more: it only counts for a club that beat (or lost to) every one of the others.
                        each { id ->
                            val g = among.getValue(id)
                            val all = g.map { it.opponentOf(id) }.toSet().size == ids.size - 1
                            val t = tally(id, g)
                            if (all && t.l + t.t == 0) 1.0 else if (all && t.w + t.t == 0) -1.0 else 0.0
                        }
                    } else each { tally(it, among.getValue(it)).pct }
                }
                TieStep.DIVISION -> each { id -> tally(id, byTeam[id].orEmpty().filter { it.division }).pct }
                TieStep.COMMON, TieStep.NET_COMMON -> {
                    val common = ids.map { id -> byTeam[id].orEmpty().map { it.opponentOf(id) }.toSet() }.reduce { a, b -> a intersect b } - ids
                    val games = ids.associateWith { id -> byTeam[id].orEmpty().filter { it.opponentOf(id) in common } }
                    if (common.isEmpty() || wildCard && games.values.any { it.size < 4 }) null
                    else if (step == TieStep.COMMON) each { tally(it, games.getValue(it)).pct }
                    else each { id -> games.getValue(id).sumOf { scored(it, id) - scored(it, it.opponentOf(id)) }.toDouble() }
                }
                TieStep.CONFERENCE -> each { id -> tally(id, byTeam[id].orEmpty().filter { c.info(it.opponentOf(id)).conference == c.info(id).conference }).pct }
                TieStep.VICTORY -> each { opponentsPct(it, winsOnly = true) }
                TieStep.SCHEDULE -> each { opponentsPct(it, winsOnly = false) }
                TieStep.POINTS_CONFERENCE -> each { id -> -pointsRank(id, c.teams.filter { c.info(it.id).conference == c.info(id).conference }).toDouble() }
                TieStep.POINTS_LEAGUE -> each { id -> -pointsRank(id, c.teams).toDouble() }
                TieStep.NET_ALL -> each { (pf.getValue(it) - pa.getValue(it)).toDouble() }
                TieStep.COIN -> each { (RosterGen.mix(c.worldSeed + c.season, it.hashCode().toLong()) ushr 12).toDouble() }
            }
        }

        fun opponentsPct(id: String, winsOnly: Boolean): Double {
            val opp = byTeam[id].orEmpty().filter { !winsOnly || it.winnerId() == id }.mapNotNull { records[it.opponentOf(id)] }
            val games = opp.sumOf { it.games }
            return if (games == 0) 0.0 else opp.sumOf { it.w + it.t * 0.5 } / games
        }

        /** Place in points scored plus place in points allowed (lower is better). */
        private fun pointsRank(id: String, among: List<TeamSeason>) =
            among.count { pf.getValue(it.id) > pf.getValue(id) } + among.count { pa.getValue(it.id) < pa.getValue(id) }
    }
}
