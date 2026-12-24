package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Role
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** What kind of game a logged game was. */
@Serializable
enum class CoachGameKind(val label: String) {
    REGULAR("Regular season"), PLAYOFF("Playoffs"), CONF_TITLE("Conference championship"), TITLE("Super Bowl"),
}

/**
 * One game you coached, kept for your coach profile. Saved as one short delimited string ([CoachGamePacked]) to keep
 * saves small: a 30-year career is about 400 of these.
 */
@Serializable(with = CoachGamePacked::class)
class CoachGame(
    val season: Int,
    val week: Int,
    /** Your club that day. */
    val teamId: String,
    val role: Role,
    val oppId: String,
    val pf: Int,
    val pa: Int,
    /** 0 = home, 1 = away, 2 = neutral site. */
    val site: Int,
    /** Power rankings going into the game (0 = none yet). */
    val ourRank: Int = 0,
    val oppRank: Int = 0,
    val kind: CoachGameKind = CoachGameKind.REGULAR,
    val label: String = "",
    val division: Boolean = false,
    val rivalry: Boolean = false,
) {
    val won get() = pf > pa
    val tied get() = pf == pa
    val score get() = "$pf-$pa"
    val siteWord get() = when (site) { 0 -> "vs"; 1 -> "at"; else -> "vs" }
}

/** Packs a [CoachGame] as "season|week|team|role|opp|pf|pa|site|ourRank|oppRank|kind|div|rivalry|label". */
object CoachGamePacked : KSerializer<CoachGame> {
    override val descriptor = PrimitiveSerialDescriptor("CoachGame", PrimitiveKind.STRING)
    private fun clean(s: String) = s.replace('|', '/')
    override fun serialize(encoder: Encoder, value: CoachGame) = encoder.encodeString(
        listOf(
            value.season, value.week, value.teamId, value.role.name, value.oppId, value.pf, value.pa, value.site,
            value.ourRank, value.oppRank, value.kind.ordinal, if (value.division) 1 else 0, if (value.rivalry) 1 else 0,
            clean(value.label),
        ).joinToString("|").trimEnd('|'),
    )
    override fun deserialize(decoder: Decoder): CoachGame {
        val f = decoder.decodeString().split('|')
        fun at(i: Int) = f.getOrElse(i) { "" }
        return CoachGame(
            season = at(0).toInt(), week = at(1).toInt(), teamId = at(2), role = Role.valueOf(at(3)), oppId = at(4),
            pf = at(5).toInt(), pa = at(6).toInt(), site = at(7).toInt(), ourRank = at(8).toInt(), oppRank = at(9).toInt(),
            kind = CoachGameKind.entries[at(10).toInt()], division = at(11) == "1", rivalry = at(12) == "1",
            label = at(13),
        )
    }
}

@Serializable
class CoachLog(
    val games: MutableList<CoachGame> = mutableListOf(),
    /** First season whose games are all here (older seasons count in the season table only). 0 = not started yet. */
    var since: Int = 0,
)

/** A win-loss record with a name ("vs top 10", "Playoff games"). */
class Split(val label: String, val wins: Int, val losses: Int, val note: String = "", val ties: Int = 0) {
    val games get() = wins + losses + ties
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
    val pct get() = if (games == 0) 0.0 else (wins + ties * 0.5) / games
}

/** One line of the season-by-season table. */
class ProfileSeason(
    val season: Int,
    val teamId: String,
    val role: Role,
    val wins: Int,
    val losses: Int,
    val finish: String,
    val grade: Int,
    val inProgress: Boolean,
    val divChamp: Boolean,
    /** Final power ranking (0 = not known). */
    val rank: Int = 0,
    val ties: Int = 0,
    /** Made the playoffs (or is in them now). */
    val playoffs: Boolean = false,
) {
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
}

/** A run at one club: years, roles, record and titles. */
class Stint(
    val teamId: String,
    val first: Int,
    val last: Int,
    val roles: List<Role>,
    val wins: Int,
    val losses: Int,
    val divTitles: Int,
    val superBowls: Int,
    val playoffs: Int,
    val playoffWins: Int,
    val ties: Int = 0,
) {
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
    val years get() = if (first == last) "$first" else "$first-${last % 100}"
}

/** A former opponent and your record against them. */
class OpponentLine(val oppId: String, val name: String, val wins: Int, val losses: Int, val last: CoachGame?, val streak: Int, val ties: Int = 0) {
    val games get() = wins + losses + ties
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
}

/** The players who shone for you: honors while you coached them, and your draft picks. */
class Produced(
    val mvps: List<String>,
    val majorAwards: List<String>,
    val allProFirst: Int,
    val allPro: Int,
    val proBowls: Int,
    val hallOfFame: Int,
    /** Players your clubs drafted while you were there, newest first. */
    val draftPicks: List<String>,
)

/**
 * Your coach profile: full record by season, club, role and opponent; playoff and Super Bowl records;
 * records against the league's best; your awards; and the players who shone for you. Every game you coach is logged as
 * it's played ([recordGame]).
 */
object CoachProfile {
    fun log(c: Career): CoachLog {
        val log = c.coachLog
        if (log.since == 0) {
            // First use: start with this season, filling in games already played.
            log.since = c.season
            c.schedule.filter { it.played && it.involves(c.userTeamId) }.sortedBy { it.week }.forEach { add(c, it) }
        }
        return log
    }

    /** Log one of your games once it has a final score (called for every result, any phase). */
    fun recordGame(c: Career, g: ScheduledGame) {
        if (!g.played || !g.involves(c.userTeamId)) return
        log(c)
        add(c, g)
    }

    private fun add(c: Career, g: ScheduledGame) {
        val user = c.userTeamId
        val opp = g.opponentOf(user)
        val log = c.coachLog
        if (log.games.any { it.season == c.season && it.week == g.week && it.oppId == opp && it.teamId == user }) return
        val home = g.homeId == user
        log.games += CoachGame(
            season = c.season, week = g.week, teamId = user, role = c.role, oppId = opp,
            pf = if (home) g.homeScore!! else g.awayScore!!, pa = if (home) g.awayScore!! else g.homeScore!!,
            site = if (g.neutral) 2 else if (home) 0 else 1,
            ourRank = c.ts(user)?.rank ?: 0, oppRank = c.ts(opp)?.rank ?: 0,
            kind = kindOf(c, g), label = g.label, division = g.division,
            rivalry = g.rivalry.isNotEmpty() || Rivalries.series(c, g.homeId, g.awayId) != null,
        )
    }

    fun kindOf(c: Career, g: ScheduledGame): CoachGameKind = when {
        Postseason.isSuperBowl(g) -> CoachGameKind.TITLE
        Postseason.isConferenceTitleGame(g) -> CoachGameKind.CONF_TITLE
        Postseason.isPlayoffGame(g) -> CoachGameKind.PLAYOFF
        else -> CoachGameKind.REGULAR
    }

    fun games(c: Career): List<CoachGame> = log(c).games

    // ---------- seasons, clubs, roles ----------

    /** Every season of your career, oldest first, with the season in progress last (until it's reviewed). */
    fun seasons(c: Career): List<ProfileSeason> {
        val games = games(c)
        val done = c.history.map { h ->
            ProfileSeason(h.season, h.teamId, h.role, h.wins, h.losses, h.finish, h.grade, false, h.divChampion, h.rank, h.ties, madePlayoffs(h.finish))
        }
        if (c.history.any { it.season == c.season }) return done
        val us = c.ts(c.userTeamId) ?: return done
        if (us.games == 0 && c.phase == SeasonPhase.REGULAR && c.week <= 1) return done
        return done + ProfileSeason(c.season, c.userTeamId, c.role, us.wins, us.losses, "In progress", -1, true, us.divChampion, us.rank, us.ties, Postseason.seed(c, us.id) > 0)
    }

    /** Whether a season's finish line says the team made the playoffs. */
    fun madePlayoffs(finish: String) = finish == "Super Bowl champion" || finish == "Conference champion" || finish.startsWith("Playoffs")

    fun overall(c: Career): Split {
        val s = seasons(c)
        return Split("Career", s.sumOf { it.wins }, s.sumOf { it.losses }, ties = s.sumOf { it.ties })
    }

    fun byRole(c: Career): List<Split> = Role.entries.reversed().mapNotNull { r ->
        val s = seasons(c).filter { it.role == r }
        if (s.isEmpty()) null else Split(r.longLabel, s.sumOf { it.wins }, s.sumOf { it.losses }, "${s.size} season${if (s.size == 1) "" else "s"}", s.sumOf { it.ties })
    }

    /** Your runs at each club, in order (a club you return to later counts as a new run). */
    fun stints(c: Career): List<Stint> {
        val out = mutableListOf<Stint>()
        val games = games(c)
        var run = mutableListOf<ProfileSeason>()
        fun close() {
            if (run.isEmpty()) return
            val id = run.first().teamId
            val years = run.map { it.season }.toSet()
            val post = games.filter { it.teamId == id && it.season in years }
            out += Stint(
                id, run.first().season, run.last().season, run.map { it.role }.distinct(),
                run.sumOf { it.wins }, run.sumOf { it.losses },
                run.count { it.divChamp }, run.count { it.finish == "Super Bowl champion" },
                run.count { it.playoffs },
                post.count { it.kind != CoachGameKind.REGULAR && it.won }, run.sumOf { it.ties },
            )
            run = mutableListOf()
        }
        for (s in seasons(c)) {
            if (run.isNotEmpty() && run.last().teamId != s.teamId) close()
            run += s
        }
        close()
        return out
    }

    // ---------- splits from the game log ----------

    private fun split(label: String, games: List<CoachGame>, note: String = "") = Split(label, games.count { it.won }, games.count { !it.won && !it.tied }, note, games.count { it.tied })

    /** Records by situation. Empty splits are left out. */
    fun splits(c: Career): List<Split> {
        val g = games(c)
        return listOf(
            split("Home", g.filter { it.site == 0 }),
            split("Away", g.filter { it.site == 1 }),
            split("Neutral site", g.filter { it.site == 2 }),
            split("Division games", g.filter { it.division }),
            split("Non-division", g.filter { !it.division && it.kind == CoachGameKind.REGULAR }),
            split("Rivalry games", g.filter { it.rivalry }),
            split("vs top 10", g.filter { it.oppRank in 1..10 }),
            split("vs top 5", g.filter { it.oppRank in 1..5 }),
            split("As a top-10 team", g.filter { it.ourRank in 1..10 }),
            split("Outside the top 10 vs top 10", g.filter { it.ourRank !in 1..10 && it.oppRank in 1..10 }, "upset chances"),
            split("One-score games", g.filter { kotlin.math.abs(it.pf - it.pa) <= 8 }),
            split("Blowouts (21+)", g.filter { kotlin.math.abs(it.pf - it.pa) >= 21 }),
        ).filter { it.games > 0 }
    }

    /** Playoff games, conference championships and Super Bowls. */
    fun postseason(c: Career): List<Split> {
        val g = games(c)
        return listOf(
            split("Playoff games", g.filter { it.kind != CoachGameKind.REGULAR }),
            split("Conference championships", g.filter { it.kind == CoachGameKind.CONF_TITLE }),
            split("Super Bowls", g.filter { it.kind == CoachGameKind.TITLE }),
        )
    }

    fun postseasonGames(c: Career): List<CoachGame> = games(c).filter { it.kind != CoachGameKind.REGULAR }.sortedWith(compareByDescending<CoachGame> { it.season }.thenByDescending { it.week })

    /** Your best wins: over the highest-ranked opponents, then the biggest postseason wins. */
    fun bestWins(c: Career, n: Int = 5): List<CoachGame> = games(c).filter { it.won && (it.oppRank in 1..10 || it.kind != CoachGameKind.REGULAR) }
        .sortedWith(compareBy<CoachGame> { if (it.kind == CoachGameKind.TITLE) 0 else 1 }.thenBy { if (it.oppRank in 1..10) it.oppRank else 40 }.thenByDescending { it.season })
        .take(n)

    /** Your toughest losses: as a top-10 team to one ranked far lower, worst ranking gap first. */
    fun worstLosses(c: Career, n: Int = 3): List<CoachGame> = games(c).filter { !it.won && !it.tied && it.ourRank in 1..10 && it.oppRank > it.ourRank + 10 }
        .sortedWith(compareBy<CoachGame> { it.ourRank }.thenByDescending { it.pa - it.pf })
        .take(n)

    // ---------- opponents ----------

    fun opponentName(c: Career, g: CoachGame): String = c.info(g.oppId).club

    /**
     * Your record against every opponent, most-played first. Wins and losses come from the rivalry book;
     * the log adds the last meeting and the streak.
     */
    fun opponents(c: Career): List<OpponentLine> {
        val games = games(c)
        val ids = (Rivalries.state(c).coachVs.map { it.teamId } + games.map { it.oppId }).distinct()
        return ids.map { id ->
            val mine = games.filter { it.oppId == id }.sortedWith(compareBy<CoachGame> { it.season }.thenBy { it.week })
            val book = Rivalries.coachVs(c, id)
            val w = maxOf(book?.wins ?: 0, mine.count { it.won })
            val l = maxOf(book?.losses ?: 0, mine.count { !it.won && !it.tied })
            val t = maxOf(book?.ties ?: 0, mine.count { it.tied })
            var streak = 0
            for (g in mine.asReversed()) {
                if (g.tied) break
                if (streak == 0) streak = if (g.won) 1 else -1
                else if (g.won && streak > 0) streak++ else if (!g.won && streak < 0) streak-- else break
            }
            val name = mine.lastOrNull()?.let { opponentName(c, it) } ?: c.info(id).club
            OpponentLine(id, name, w, l, mine.lastOrNull(), streak, t)
        }.filter { it.games > 0 }.sortedWith(compareByDescending<OpponentLine> { it.games }.thenBy { it.name })
    }

    // ---------- honors and players produced ----------

    /** Which club you coached each season. */
    private fun clubBySeason(c: Career): Map<Int, String> = c.history.associate { it.season to it.teamId } + (c.season to c.userTeamId)

    /** Your coaching awards ("2029 Coach of the Year"), newest first. */
    fun coachAwards(c: Career): List<String> {
        val out = mutableListOf<Pair<Int, String>>()
        for (s in Honors.state(c).seasons) {
            HonorsNight.public(c, s).filter { it.award.coach && it.winner.you }.forEach { out += s.season to "${s.season} ${it.award.label}" }
            if (!HonorsNight.sealed(c, s.season)) s.conferences.filter { it.coach?.you == true }.forEach { out += s.season to "${s.season} ${it.conference} Coach of the Year" }
        }
        Honors.state(c).ring.filter { it.pos == "HC" && it.name.startsWith("You") }.forEach { out += it.inducted to "${it.inducted} ${c.info(it.teamId).club} Ring of Honor" }
        return out.sortedByDescending { it.first }.map { it.second }
    }

    fun produced(c: Career): Produced {
        val bySeason = clubBySeason(c)
        val mvps = mutableListOf<String>()
        val awards = mutableListOf<String>()
        var aa1 = 0
        var aa = 0
        var bowls = 0
        for (s in Honors.state(c).seasons) {
            val team = bySeason[s.season] ?: continue
            for (a in HonorsNight.public(c, s)) {
                if (a.award.coach || a.winner.teamId != team) continue
                val line = "${s.season} ${a.award.label}: ${a.winner.name} (${a.winner.pos})"
                if (a.award == Award.MVP) mvps += line else awards += line
            }
            s.allPro.filter { it.who.teamId == team }.forEach { aa++; if (it.team == 1) aa1++ }
            s.conferences.forEach { ch -> bowls += ch.team.count { it.who.teamId == team } }
        }
        return Produced(
            mvps = mvps.reversed(), majorAwards = awards.reversed(), allProFirst = aa1, allPro = aa, proBowls = bowls,
            hallOfFame = Honors.state(c).legacies.count { l -> l.hallOfFame && bySeason.any { (y, t) -> t == l.teamId && y in l.firstSeason..l.lastSeason } },
            draftPicks = c.draft.past.toList(),
        )
    }

    /** Super Bowls, division titles and playoff trips across the career. */
    fun titles(c: Career): Triple<Int, Int, Int> {
        val s = seasons(c)
        return Triple(
            s.count { it.finish == "Super Bowl champion" },
            s.count { it.divChamp },
            s.count { it.playoffs },
        )
    }

    /** Win percentage as baseball-style text: ".667". */
    fun pctText(s: Split): String = if (s.games == 0) "---" else if (s.wins == s.games) "1.000" else ".%03d".format(kotlin.math.round(s.pct * 1000).toInt().coerceAtMost(999))

    fun streakText(n: Int): String = when {
        n > 0 -> "Won $n"
        n < 0 -> "Lost ${-n}"
        else -> "-"
    }
}
