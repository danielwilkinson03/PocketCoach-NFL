package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.owned
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.PackRivalry
import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Rivalry trophies, all-time series records, win streaks and club history.
 *
 * Real history (every division rivalry's results since 1999, who won last, streaks) comes from the data pack
 * (rivalries.json). The career keeps its own copy in [LegacyState] and adds every game it plays. Player and team record
 * books live in [Honors]; this file is only about rivalries, trophies, streaks and club totals.
 */
@Serializable
class Meeting(
    val season: Int,
    val winnerId: String,
    val winnerScore: Int,
    val loserScore: Int,
    /** Home team, or "" for a neutral site. */
    val homeId: String = "",
)

@Serializable
class SeriesState(
    val a: String,
    val b: String,
    var name: String,
    val trophy: String = "",
    /** Trophy shared with other clubs (Commander-in-Chief's Trophy); this pair's games count toward it. */
    val group: String = "",
    val firstYear: Int = 0,
    /** True when the record goes back to the first meeting (real data); false = counted only from the first season of this save. */
    val allTime: Boolean = true,
    var winsA: Int = 0,
    var winsB: Int = 0,
    var ties: Int = 0,
    var streakTeam: String = "",
    var streak: Int = 0,
    var longestTeam: String = "",
    var longest: Int = 0,
    var longestYears: String = "",
    var holder: String = "",
    var lastYear: Int = 0,
    var lastScore: String = "",
    var bigWinTeam: String = "",
    var bigWinMargin: Int = 0,
    var bigWinText: String = "",
    /** Meetings played in this save, newest last. */
    val meetings: MutableList<Meeting> = mutableListOf(),
) {
    fun involves(id: String) = a == id || b == id
    fun other(id: String) = if (a == id) b else a
    fun winsFor(id: String) = if (a == id) winsA else if (b == id) winsB else 0
    val meetingsTotal get() = winsA + winsB + ties
}

@Serializable
class ClubState(
    val id: String,
    var wins: Int = 0,
    var losses: Int = 0,
    var ties: Int = 0,
    val superBowls: MutableList<Int> = mutableListOf(),
    val divTitles: MutableList<Int> = mutableListOf(),
    var playoffWins: Int = 0,
    var playoffLosses: Int = 0,
    val playoffYears: MutableList<Int> = mutableListOf(),
    var firstSeason: Int = 0,
    /** False when the data pack had no real history for this club: totals count from the first season of the save. */
    var allTime: Boolean = true,
    /** Current streak: positive = wins in a row, negative = losses in a row. */
    var streak: Int = 0,
    var homeStreak: Int = 0,
    var longestWinStreak: Int = 0,
    var longestWinYears: String = "",
    var streakStart: Int = 0,
) {
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
    val playoffRecord get() = "$playoffWins-$playoffLosses"
}

@Serializable
class TrophyWin(
    val season: Int,
    val trophy: String,
    val teamId: String,
    val opponentId: String,
    val role: Role,
    val score: String,
    /** True when you took it back from the other club (false = kept it). */
    val won: Boolean,
)

@Serializable
class GroupTrophy(val id: String, val name: String, val teams: List<String>, var holder: String = "", val history: MutableList<Int> = mutableListOf())

/** Your own record as a coach against one club. */
@Serializable
class CoachVs(val teamId: String, var wins: Int = 0, var losses: Int = 0, var ties: Int = 0) {
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
}

@Serializable
class LegacyState(
    var initialized: Boolean = false,
    @Serializable(with = com.pocketcoach.engine.save.PackedSeries::class)
    val series: MutableList<SeriesState> = mutableListOf(),
    val clubs: MutableMap<String, ClubState> = mutableMapOf(),
    val groups: MutableList<GroupTrophy> = mutableListOf(),
    /** Trophies your teams won or kept while you coached there. */
    val trophyCase: MutableList<TrophyWin> = mutableListOf(),
    val coachVs: MutableList<CoachVs> = mutableListOf(),
    /** Your own career win streak as a coach (any role), and the longest. */
    var coachStreak: Int = 0,
    var coachLongest: Int = 0,
    /** Last season whose titles were added to club history. */
    var closedSeason: Int = 0,
    /** Game keys (season-week-home-away) already counted, so a game is never counted twice. */
    val counted: MutableSet<String> = mutableSetOf(),
    /** Rivalry headlines from around the league waiting for this week's summary. */
    val pending: MutableList<String> = mutableListOf(),
)

object Rivalries {
    private val packRivalries get() = DataPackLoader.rivalries()?.rivalries.orEmpty()

    /** The game's name for a matchup ("Battle of Ohio"), or "" if it isn't a named rivalry. */
    fun nameFor(a: String, b: String): String = packRivalries.firstOrNull { it.teams.toSet() == setOf(a, b) }?.name ?: ""

    fun series(c: Career, a: String, b: String): SeriesState? = state(c).series.firstOrNull { it.involves(a) && it.involves(b) && a != b }

    fun club(c: Career, id: String): ClubState? = state(c).clubs[id]

    /** Every rivalry of one club, the busiest first. */
    fun seriesFor(c: Career, id: String): List<SeriesState> =
        state(c).series.filter { it.involves(id) }.sortedWith(compareBy({ if (it.trophy.isNotEmpty()) 0 else 1 }, { -it.meetingsTotal }))

    fun coachVs(c: Career, id: String): CoachVs? = state(c).coachVs.firstOrNull { it.teamId == id }

    /** The career's legacy state, built from the data pack the first time (older saves too). */
    fun state(c: Career): LegacyState {
        val st = c.legacy
        if (!st.initialized) init(c, st)
        return st
    }

    private fun init(c: Career, st: LegacyState) {
        st.initialized = true
        val pack = DataPackLoader.rivalries()
        val known = c.teams.map { it.id }.toSet()
        val baseSeason = pack?.lastSeason ?: (c.season - 1)
        // Real history only lines up with a save that starts right after it.
        val real = c.season == baseSeason + 1
        for (r in pack?.rivalries.orEmpty()) {
            if (r.teams.size != 2 || r.teams.any { it !in known }) continue
            st.series += fromPack(r, real)
        }
        for (g in pack?.groups.orEmpty()) {
            if (g.teams.any { it !in known }) continue
            st.groups += GroupTrophy(g.id, g.name, g.teams, holder = if (real) g.holder else "")
        }
        for (t in c.teams) st.clubs[t.id] = ClubState(t.id, firstSeason = c.season, allTime = false)
        // Games this save already played (a save from before this feature, mid-season) count right away.
        for (g in c.schedule.filter { it.played }.sortedBy { it.week }) recordGame(c, g)
    }

    private fun fromPack(r: PackRivalry, real: Boolean): SeriesState {
        val (a, b) = r.teams
        return if (real && r.known) SeriesState(
            a, b, r.name, r.trophy, r.group, r.firstYear, allTime = true,
            winsA = r.winsA, winsB = r.winsB, ties = r.ties, streakTeam = r.streakTeam, streak = r.streak,
            longestTeam = r.longestTeam, longest = r.longest, longestYears = r.longestYears,
            holder = if (r.trophy.isNotEmpty() || r.group.isNotEmpty()) r.lastWinner else "",
            lastYear = r.lastYear, lastScore = r.lastScore, bigWinTeam = r.bigWinTeam, bigWinMargin = r.bigWinMargin, bigWinText = r.bigWinText,
        ) else if (real) SeriesState(
            // No real series record, but who won last (and holds the trophy) is still known.
            a, b, r.name, r.trophy, r.group, r.firstYear, allTime = false,
            streakTeam = r.streakTeam, streak = r.streak, longestTeam = r.longestTeam, longest = r.longest, longestYears = r.longestYears,
            holder = if (r.trophy.isNotEmpty() || r.group.isNotEmpty()) r.lastWinner else "",
            lastYear = r.lastYear, lastScore = r.lastScore, bigWinTeam = r.bigWinTeam, bigWinMargin = r.bigWinMargin, bigWinText = r.bigWinText,
        ) else SeriesState(a, b, r.name, r.trophy, r.group, allTime = false)
    }

    /** Add one finished game to series records, trophies, streaks and club totals. Returns headlines. */
    fun recordGame(c: Career, g: ScheduledGame): List<String> {
        val st = c.legacy
        if (!st.initialized) { init(c, st); return emptyList() }
        if (!g.played) return emptyList()
        val key = "${c.season}-${g.week}-${g.homeId}-${g.awayId}"
        if (!st.counted.add(key)) return emptyList()
        val winner = g.winnerId()
        if (winner == null) { recordTie(c, g); return emptyList() }
        val loser = g.opponentOf(winner)
        val ws = maxOf(g.homeScore!!, g.awayScore!!)
        val ls = minOf(g.homeScore!!, g.awayScore!!)
        val out = mutableListOf<String>()

        // Club totals and streaks.
        val playoff = Postseason.isPlayoffGame(g)
        val loserRun = st.clubs[loser]?.streak ?: 0
        for (id in listOf(winner, loser)) {
            val p = st.clubs[id] ?: continue
            val won = id == winner
            if (playoff) { if (won) p.playoffWins++ else p.playoffLosses++ } else if (won) p.wins++ else p.losses++
            if (won) {
                if (p.streak <= 0) { p.streak = 0; p.streakStart = c.season }
                p.streak++
                if (p.streak > p.longestWinStreak) {
                    p.longestWinStreak = p.streak
                    p.longestWinYears = if (p.streakStart == c.season) "${c.season}" else "${p.streakStart}-${c.season}"
                }
            } else {
                p.streak = if (p.streak >= 0) -1 else p.streak - 1
            }
            if (!g.neutral && g.homeId == id) p.homeStreak = if (won) maxOf(p.homeStreak, 0) + 1 else 0
        }
        val wp = st.clubs[winner]
        if (wp != null && wp.streak >= 10 && wp.streak % 5 == 0) out += "${c.info(winner).club} has won ${wp.streak} straight."
        if (loserRun >= 8) out += "${c.info(winner).club} ends ${owned(c.info(loser).club)} $loserRun-game winning streak."

        // Series and trophies.
        val s = st.series.firstOrNull { it.involves(winner) && it.involves(loser) }
        if (s != null) {
            val oldHolder = s.holder
            val snapped = if (s.streakTeam == loser) s.streak else 0
            if (winner == s.a) s.winsA++ else s.winsB++
            if (s.streakTeam == winner) s.streak++ else { s.streakTeam = winner; s.streak = 1 }
            s.meetings += Meeting(c.season, winner, ws, ls, if (g.neutral) "" else g.homeId)
            if (s.meetings.size > 40) s.meetings.removeAt(0)
            if (s.streak > s.longest) {
                // Teams can meet twice in a season (division rivals play home and away, and may meet again in the playoffs), so the streak's first year comes from
                // the meetings, not from counting back one season per win.
                val start = if (s.meetings.size >= s.streak) s.meetings[s.meetings.size - s.streak].season
                    else c.season - s.streak + 1
                s.longest = s.streak; s.longestTeam = winner
                s.longestYears = if (start == c.season) "${c.season}" else "$start-${c.season}"
            }
            s.lastYear = c.season
            s.lastScore = "${c.info(winner).club} $ws, ${c.info(loser).club} $ls"
            if (ws - ls > s.bigWinMargin) { s.bigWinMargin = ws - ls; s.bigWinTeam = winner; s.bigWinText = "${c.info(winner).club}, $ws-$ls (${c.season})" }
            // A trophy goes only with the rivalry game itself: a playoff rematch counts in the
            // series record but leaves the trophy where it is.
            val trophyGame = s.trophy.isNotEmpty() && g.label.isEmpty()
            if (trophyGame) s.holder = winner
            val user = c.userTeamId
            if (trophyGame) {
                val changed = oldHolder.isNotEmpty() && oldHolder != winner
                if (winner == user) {
                    st.trophyCase += TrophyWin(c.season, s.trophy, user, loser, c.role, "$ws-$ls", won = changed || oldHolder.isEmpty())
                    out += if (changed) "You took back the ${s.trophy} from ${c.info(loser).club}!" else "The ${s.trophy} stays home: ${c.info(user).club} beat ${c.info(loser).club}."
                } else if (loser == user) {
                    out += if (oldHolder == user) "${c.info(winner).club} took the ${s.trophy} from you." else "${c.info(winner).club} keeps the ${s.trophy}."
                } else if (changed && isNotable(c, winner, loser)) {
                    out += "${c.info(winner).club} reclaims the ${s.trophy} from ${c.info(loser).club}."
                }
            }
            if (snapped >= 5) out += "${c.info(winner).club} snaps a $snapped-game losing streak to ${c.info(loser).club} in the ${s.name.ifEmpty { "series" }}."
            else if (s.streak >= 5 && (winner == c.userTeamId || loser == c.userTeamId || isNotable(c, winner, loser))) {
                out += "${c.info(winner).club} has now won ${s.streak} straight in the ${s.name.ifEmpty { "series" }}."
            }
            if (s.group.isNotEmpty()) settleGroup(c, s.group)?.let { out += it }
        }

        // Your own coaching record.
        val user = c.userTeamId
        if (g.involves(user)) {
            val opp = g.opponentOf(user)
            val cv = st.coachVs.firstOrNull { it.teamId == opp } ?: CoachVs(opp).also { st.coachVs += it }
            if (winner == user) {
                cv.wins++
                st.coachStreak = maxOf(st.coachStreak, 0) + 1
                st.coachLongest = maxOf(st.coachLongest, st.coachStreak)
            } else {
                cv.losses++
                st.coachStreak = minOf(st.coachStreak, 0) - 1
            }
        }
        return out
    }

    /** A tie: nobody's streak goes on, and trophies stay where they are. */
    private fun recordTie(c: Career, g: ScheduledGame) {
        val st = c.legacy
        for (id in listOf(g.homeId, g.awayId)) st.clubs[id]?.let { it.ties++; it.streak = 0 }
        st.series.firstOrNull { it.involves(g.homeId) && it.involves(g.awayId) }?.let {
            it.ties++; it.streak = 0; it.streakTeam = ""
            it.lastYear = c.season
            it.lastScore = "${g.homeScore}-${g.awayScore} tie"
        }
        if (g.involves(c.userTeamId)) {
            val opp = g.opponentOf(c.userTeamId)
            (st.coachVs.firstOrNull { it.teamId == opp } ?: CoachVs(opp).also { st.coachVs += it }).ties++
            st.coachStreak = 0
        }
    }

    private fun isNotable(c: Career, a: String, b: String) = (c.ts(a)?.rank ?: 0) in 1..10 || (c.ts(b)?.rank ?: 0) in 1..10 ||
        c.info(a).division == c.userTeam.division || c.info(b).division == c.userTeam.division

    /** A shared trophy is decided once all its games this season are played: most wins takes it, a split keeps it with the holder. */
    private fun settleGroup(c: Career, id: String): String? {
        val st = c.legacy
        val grp = st.groups.firstOrNull { it.id == id } ?: return null
        if (c.season in grp.history) return null
        val games = c.schedule.filter { g -> g.homeId in grp.teams && g.awayId in grp.teams && g.homeId != g.awayId && g.label.isEmpty() }
        val pairs = grp.teams.size * (grp.teams.size - 1) / 2
        if (games.size < pairs || games.any { !it.played }) return null
        grp.history += c.season
        val wins = grp.teams.associateWith { t -> games.count { it.winnerId() == t } }
        val best = wins.values.max()
        val leaders = wins.filterValues { it == best }.keys
        val old = grp.holder
        val newHolder = if (leaders.size == 1) leaders.first() else old
        grp.holder = newHolder
        if (newHolder.isEmpty()) return null
        if (newHolder == c.userTeamId) {
            st.trophyCase += TrophyWin(c.season, grp.name, newHolder, "", c.role, "${wins[newHolder]}-${grp.teams.size - 1 - (wins[newHolder] ?: 0)}", won = old != newHolder)
            return if (old != newHolder) "You won the ${grp.name}!" else "You keep the ${grp.name}."
        }
        return if (old != newHolder) "${c.info(newHolder).club} wins the ${grp.name}." else "${c.info(newHolder).club} keeps the ${grp.name}."
    }

    /** End of a season: Super Bowls, division titles and playoff trips go into club history. */
    fun closeSeason(c: Career) {
        val st = state(c)
        if (st.closedSeason >= c.season) return
        st.closedSeason = c.season
        // Only this season's games could still be offered twice; older keys just grow the save.
        st.counted.removeAll { !it.startsWith("${c.season}-") }
        for (t in c.teams) {
            val p = st.clubs[t.id] ?: continue
            if (t.divChampion && c.season !in p.divTitles) p.divTitles += c.season
            if (t.id in c.playoffSeeds && c.season !in p.playoffYears) p.playoffYears += c.season
        }
        c.champion?.let { ch -> st.clubs[ch]?.let { if (c.season !in it.superBowls) it.superBowls += c.season } }
    }

    /** One line for the opponent card and pregame: series record, streak and who holds the trophy. */
    fun matchupLine(c: Career, us: String, them: String): String? {
        val s = series(c, us, them)
        if (s != null) {
            val mine = s.winsFor(us)
            val theirs = s.winsFor(them)
            val tie = if (s.ties > 0) "-${s.ties}" else ""
            val lead = when {
                mine > theirs -> "${c.info(us).club} leads $mine-$theirs$tie"
                theirs > mine -> "${c.info(them).club} leads $theirs-$mine$tie"
                s.meetingsTotal == 0 && s.lastYear > 0 -> "Last met ${s.lastYear}"
                s.meetingsTotal == 0 -> "First meeting"
                else -> "Series tied $mine-$theirs$tie"
            }
            val from = if (s.allTime) s.firstYear else s.meetings.firstOrNull()?.season ?: 0
            val since = if (from > 0 && s.meetingsTotal > 0) " since $from" else ""
            val streak = if (s.streak >= 2 && s.streakTeam.isNotEmpty()) ", ${c.info(s.streakTeam).club} has won ${s.streak} straight" else ""
            return "$lead$since$streak"
        }
        val cv = coachVs(c, them) ?: return null
        return "Your record vs ${c.info(them).club}: ${cv.record}"
    }

    fun trophyHolderLine(c: Career, us: String, them: String): String? {
        val s = series(c, us, them) ?: return null
        if (s.trophy.isEmpty()) return null
        return when (s.holder) {
            us -> "You hold the ${s.trophy}"
            them -> "${c.info(them).club} holds the ${s.trophy}"
            else -> "Playing for the ${s.trophy}"
        }
    }

    fun streakText(streak: Int): String = when {
        streak > 0 -> "Won $streak"
        streak < 0 -> "Lost ${abs(streak)}"
        else -> "-"
    }
}
