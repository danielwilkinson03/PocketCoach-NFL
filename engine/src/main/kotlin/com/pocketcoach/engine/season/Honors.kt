package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.data.Names
import com.pocketcoach.engine.model.Stage
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import kotlin.random.Random

// ---------- saved data ----------

/** Someone who won something: a player (key "team|name|POS") or a coach (key "coach|team|ROLE"). Saved as one short string. */
@Serializable(with = HonoreePacked::class)
class Honoree(
    val key: String,
    val name: String,
    val teamId: String,
    /** Position label ("QB", "HC", "OC"...). */
    val pos: String,
    /** Where he was in his career ("Prime"), blank for coaches. */
    val year: String = "",
    /** Short stat line ("4,210 pass yds, 38 TD"). */
    val line: String = "",
    /** True when this is the user. */
    val you: Boolean = false,
)

@Serializable
class AwardResult(val award: Award, val winner: Honoree, val finalists: List<Honoree> = emptyList())

@Serializable
class MVPVote(val who: Honoree, val first: Int, val second: Int, val third: Int) {
    val points get() = first * 3 + second * 2 + third
}

/** A spot on an All-Pro team or a Pro Bowl roster. Saved as one short string. */
@Serializable(with = TeamSpotPacked::class)
class TeamSpot(val team: Int, val slot: String, val who: Honoree)

@Serializable
class ConferenceHonors(
    val conference: String,
    val offensivePlayer: Honoree? = null,
    val defensivePlayer: Honoree? = null,
    val rookie: Honoree? = null,
    val coach: Honoree? = null,
    /** The Pro Bowl roster. Kept for the last 5 seasons (older ones are trimmed to keep saves small). */
    var team: List<TeamSpot> = emptyList(),
)

@Serializable
class LeaderSpot(val stat: Stat, val who: Honoree, val value: Int)

/** Everything handed out in one season. */
@Serializable
class SeasonHonors(
    val season: Int,
    val awards: MutableList<AwardResult> = mutableListOf(),
    val mvp: List<MVPVote> = emptyList(),
    val allPro: List<TeamSpot> = emptyList(),
    val conferences: List<ConferenceHonors> = emptyList(),
    var leaders: List<LeaderSpot> = emptyList(),
    var champion: String = "",
)

@Serializable
enum class RecordScope(val label: String) { GAME("Single game"), SEASON("Single season"), CAREER("Career") }

/** Team records that aren't one player's. */
@Serializable
enum class TeamStat(val label: String, val scope: RecordScope) {
    WINS("Wins", RecordScope.SEASON), POINTS("Points scored", RecordScope.SEASON),
    GAME_POINTS("Points in a game", RecordScope.GAME), MARGIN("Margin of victory", RecordScope.GAME),
}

/**
 * A record set in this career. [book] is a team id, a conference ("conf:AFC"), or [NFL] for the league book. Short field names keep saves small
 * (every club has its own book).
 */
@Serializable(with = RecordMarkPacked::class)
class RecordMark(
    val book: String,
    val scope: RecordScope,
    val stat: Stat? = null,
    val teamStat: TeamStat? = null,
    val value: Int,
    val holder: String,
    val holderTeam: String,
    val years: String,
    val detail: String = "",
) {
    companion object {
        const val NFL = "NFL"
        private const val CONF = "conf:"

        /** The book key of a conference's record book ("conf:AFC"). */
        fun conference(name: String) = CONF + name
        fun isConference(book: String) = book.startsWith(CONF)
        fun conferenceOf(book: String) = book.removePrefix(CONF)
    }
}

/** A player followed across seasons for career totals, the Ring of Honor and the Hall of Fame. Saved as one short string. */
@Serializable(with = LegacyPacked::class)
class Legacy(
    /** "team|name|POS" for his club now; it changes when he changes clubs. */
    var key: String,
    val pos: Position,
    var firstSeason: Int,
    var lastSeason: Int,
    var year: Stage,
    val totals: IntArray = IntArray(Stat.entries.size),
    val honors: MutableList<String> = mutableListOf(),
    var mvps: Int = 0,
    var allProFirst: Int = 0,
    var allPro: Int = 0,
    var majorAwards: Int = 0,
    var proBowls: Int = 0,
    var done: Boolean = false,
    /** Season the career ended (0 while still playing). */
    var finalSeason: Int = 0,
    var ringOfHonor: Boolean = false,
    var hallOfFame: Boolean = false,
    /** Last season whose stats were added to [totals]. */
    var totalsSeason: Int = 0,
    /** What he has done for his club now (club record books only count this part). */
    var clubTotals: IntArray = IntArray(Stat.entries.size),
    /** Seasons with each club, so the one he gave the most years honors him. */
    val clubs: MutableMap<String, Int> = mutableMapOf(),
) {
    /** The club he is remembered with: the one he played the most seasons for. */
    val homeClub get() = clubs.entries.maxByOrNull { it.value }?.key ?: teamId
    val teamId get() = PlayerKeys.team(key)
    val name get() = PlayerKeys.name(key)
    val years get() = if (firstSeason == lastSeason) "$firstSeason" else "$firstSeason-${lastSeason % 100}"
}

@Serializable
class RingEntry(val teamId: String, val name: String, val pos: String, val years: String, val reason: String, val inducted: Int)

@Serializable
class HallEntry(val classOf: Int, val name: String, val teamId: String, val pos: String, val years: String, val resume: String, val you: Boolean = false)

@Serializable
class HonorsState(
    /** Real box scores of the user's games in [linesSeason] (kept through the review; dropped at the next season's first game). */
    var userLines: MutableList<GameLine> = mutableListOf(),
    /** Season of [userLines]. */
    var linesSeason: Int = 0,
    @Serializable(with = com.pocketcoach.engine.save.PackedSeasonHonors::class)
    var seasons: MutableList<SeasonHonors> = mutableListOf(),
    @Serializable(with = com.pocketcoach.engine.save.PackedRecords::class)
    var records: MutableList<RecordMark> = mutableListOf(),
    @Serializable(with = com.pocketcoach.engine.save.PackedLegacies::class)
    var legacies: MutableList<Legacy> = mutableListOf(),
    var ring: MutableList<RingEntry> = mutableListOf(),
    var hall: MutableList<HallEntry> = mutableListOf(),
    /** Seasons a player waits after his last season before Hall of Fame voters can pick him. */
    var hallWait: Int = 5,
    var announced: Int = 0,
    var closed: Int = 0,
    /** Teams the user has already been honored by (Ring of Honor as a coach). */
    var coachRings: MutableList<String> = mutableListOf(),
    /** Table keys of good players who missed most of last season hurt: candidates for the comeback award. */
    val comebacks: MutableSet<String> = mutableSetOf(),
    /** Conference record books exist. */
    var confBooks: Boolean = false,
)

/**
 * The league's awards, in the order of the awards show. Their real names live in the data pack (datapack/awards.json),
 * so they can be swapped with the rest of the real names; the names here are generic stand-ins used only if the pack
 * has none.
 */
@Serializable
enum class Award(private val generic: String, private val genericBlurb: String, val coach: Boolean = false) {
    MVP("Most Valuable Player", "The league's most valuable player"),
    OPOY("Offensive Player of the Year", "Best season by an offensive player"),
    DPOY("Defensive Player of the Year", "Best season by a defensive player"),
    OROY("Offensive Rookie of the Year", "Best offensive rookie"),
    DROY("Defensive Rookie of the Year", "Best defensive rookie"),
    COMEBACK("Comeback Player of the Year", "Best return from injury or a lost season"),
    PROTECTOR("Lineman of the Year", "Best offensive lineman"),
    COACH("Coach of the Year", "Best head coach", true),
    ASSISTANT("Assistant Coach of the Year", "Best coordinator", true),
    SB_MVP("Super Bowl MVP", "Best player in the Super Bowl"),
    ;

    /** The award's real name from the data pack ("MVP award"). */
    val label: String get() = AwardNames.of(this)?.name?.ifBlank { null } ?: generic
    val blurb: String get() = AwardNames.of(this)?.blurb?.ifBlank { null } ?: genericBlurb
    /** The name for tight spaces and talk ("MVP"). */
    val short: String get() = AwardNames.of(this)?.short?.ifBlank { null } ?: label
}

/** One award's names in datapack/awards.json. */
@Serializable
class PackAward(val id: String, val name: String = "", val short: String = "", val blurb: String = "")

@Serializable
class PackAwards(val awards: List<PackAward> = emptyList())

/** Real award names from datapack/awards.json. */
object AwardNames {
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    private val byId: Map<String, PackAward> by lazy {
        DataPackLoader.text("awards.json")?.let { json.decodeFromString(PackAwards.serializer(), it) }?.awards
            ?.associateBy { it.id } ?: emptyMap()
    }

    fun of(a: Award): PackAward? = byId[a.name]
}

/** Real history shipped in the data pack (history.json). */
@Serializable
class PackHistory(
    val mvp: List<PackMVP> = emptyList(),
    val leagueRecords: List<PackRecord> = emptyList(),
    /**
     * Marks a career has to beat before the league book takes notice, in categories with no official record we can
     * cite (tackles are not an official league statistic). Never shown as anyone's record.
     */
    val recordFloors: List<PackFloor> = emptyList(),
)

@Serializable
class PackFloor(val scope: RecordScope, val stat: Stat, val value: Int)

@Serializable
class PackMVP(val year: Int, val name: String, val club: String, val pos: String, val teamId: String = "")

@Serializable
class PackRecord(val scope: RecordScope, val stat: Stat, val value: Int, val holder: String, val club: String, val years: String, val teamIds: List<String> = emptyList())

/** A record as shown in a record book: real history or set in this career. */
class BookLine(val label: String, val value: Int, val holder: String, val team: String, val years: String, val detail: String, val real: Boolean, val inCareer: Boolean)

/**
 * Awards, All-Pro teams, Pro Bowls, record books, Rings of Honor and the Hall of Fame,
 * following docs/design/season-and-career.md ("Honors and history").
 */
object Honors {
    /** [hallScore] a player needs to be voted into the Hall of Fame. */
    const val HALL_BAR = 85

    private val json = Json { ignoreUnknownKeys = true }
    val history: PackHistory by lazy {
        DataPackLoader.text("history.json")?.let { json.decodeFromString(PackHistory.serializer(), it) } ?: PackHistory()
    }

    /** What today's real players had done before the first season ("team|name|POS" to first season and totals), from careers.json. */
    private val careers: Map<String, List<Int>> by lazy {
        DataPackLoader.text("careers.json")?.let { json.decodeFromString(it) } ?: emptyMap()
    }

    fun state(c: Career): HonorsState = c.honors

    // ---------- scoring ----------

    /** How productive a stat line is, by position (the basis of every player award). */
    fun production(r: StatRow): Double = prod(r)

    private fun prod(r: StatRow): Double = when (r.pos) {
        Position.QB -> r[Stat.PASS_YDS] / 20.0 + r[Stat.PASS_TD] * 4 - r[Stat.INT_THROWN] * 2 + r[Stat.RUSH_YDS] / 10.0 + r[Stat.RUSH_TD] * 6
        Position.RB -> r[Stat.RUSH_YDS] / 10.0 + r[Stat.RUSH_TD] * 6 + r[Stat.REC_YDS] / 10.0 + r[Stat.REC_TD] * 6 + r[Stat.REC] * 0.5
        Position.WR, Position.TE -> r[Stat.REC_YDS] / 10.0 + r[Stat.REC_TD] * 6 + r[Stat.REC] * 0.5 + r[Stat.RUSH_YDS] / 10.0
        Position.DL -> r[Stat.SACKS] * 6.0 + r[Stat.TACKLES] * 0.7 + r[Stat.DEF_INT] * 6
        Position.LB -> r[Stat.TACKLES] * 1.0 + r[Stat.SACKS] * 5 + r[Stat.DEF_INT] * 7
        Position.CB, Position.S -> r[Stat.DEF_INT] * 10.0 + r[Stat.TACKLES] * 0.8 + r[Stat.SACKS] * 5
        else -> 0.0
    }

    private fun teamFactor(c: Career, teamId: String): Double {
        val ts = c.ts(teamId) ?: return 0.8
        val gp = ts.games.coerceAtLeast(1)
        return 0.72 + ts.pct * 0.38 + when (ts.rank) { in 1..4 -> 0.14; in 5..9 -> 0.08; in 10..14 -> 0.04; else -> 0.0 } +
            (if (teamId in c.playoffSeeds) 0.04 else 0.0)
    }

    private fun isDefense(p: Position) = p == Position.DL || p == Position.LB || p == Position.CB || p == Position.S

    /** MVP score: quarterbacks win nearly every year, a historic season by a back now and then. */
    private fun starScore(c: Career, r: StatRow): Double {
        val mult = when (r.pos) { Position.QB -> 1.0; Position.RB -> 0.82; Position.WR, Position.TE -> 0.72; else -> 0.5 }
        return prod(r) * teamFactor(c, r.teamId) * mult + r.ovr * 0.8
    }

    private fun positionScore(c: Career, r: StatRow): Double = prod(r) * (0.8 + teamFactor(c, r.teamId) * 0.25) + r.ovr * 1.6

    private fun defenseScore(c: Career, r: StatRow): Double {
        val norm = when (r.pos) { Position.DL -> 1.35; Position.LB -> 1.0; Position.CB -> 1.4; Position.S -> 1.15; else -> 0.0 }
        return prod(r) * norm * (0.8 + teamFactor(c, r.teamId) * 0.25) + r.ovr * 1.6
    }

    /** Linemen, kickers and punters have no stats here: talent plus how the team did. */
    private fun noStatScore(c: Career, teamId: String, p: Player): Double {
        val ts = c.ts(teamId) ?: return p.overall * 3.0
        val gp = ts.games.coerceAtLeast(1)
        val ppg = ts.pointsFor.toDouble() / gp
        return p.overall * 3.0 + ts.wins * 1.5 + when (p.position) { Position.OL -> ppg * 0.6; Position.K -> ppg * 0.3; else -> 0.0 }
    }

    /** A player's season in a few words ("4,210 pass yds, 38 TD, 6 INT"). */
    fun statLine(r: StatRow): String {
        fun n(v: Int) = "%,d".format(v)
        return when (r.pos) {
            Position.QB -> "${n(r[Stat.PASS_YDS])} pass yds, ${r[Stat.PASS_TD]} TD, ${r[Stat.INT_THROWN]} INT" +
                (if (r[Stat.RUSH_YDS] >= 300) ", ${n(r[Stat.RUSH_YDS])} rush yds" else "")
            Position.RB -> "${n(r[Stat.RUSH_YDS])} rush yds, ${r[Stat.RUSH_TD]} TD" + (if (r[Stat.REC] >= 15) ", ${r[Stat.REC]} rec" else "")
            Position.WR, Position.TE -> "${r[Stat.REC]} rec, ${n(r[Stat.REC_YDS])} yds, ${r[Stat.REC_TD]} TD"
            Position.DL -> "${plural(r[Stat.SACKS], "sack")}, ${plural(r[Stat.TACKLES], "tackle")}"
            Position.LB -> "${plural(r[Stat.TACKLES], "tackle")}, ${plural(r[Stat.SACKS], "sack")}" + (if (r[Stat.DEF_INT] > 0) ", ${r[Stat.DEF_INT]} INT" else "")
            else -> "${r[Stat.DEF_INT]} INT, ${plural(r[Stat.TACKLES], "tackle")}"
        }
    }

    fun honoree(c: Career, r: StatRow) = Honoree(r.key, r.name, r.teamId, r.pos.label, r.year.label, statLine(r), you = false)

    private fun honoree(c: Career, teamId: String, p: Player, line: String = "${p.overall} overall"): Honoree =
        Honoree(PlayerKeys.of(teamId, p), p.name, teamId, p.position.label, p.year.label, line)

    // ---------- coaches ----------

    /** A coach's name: you, your own staff, or a made-up (but consistent) coach at a computer club. */
    fun coachName(c: Career, teamId: String, role: Role): Pair<String, Boolean> {
        if (teamId == c.userTeamId) {
            if (c.role == role) return "You" to true
            Staff.coach(c, role)?.let { return it.name to false }
        }
        CoachingTree.coachAt(c, teamId, role)?.let { return it.name to false }
        if (role == Role.HC) RivalCoaches.coachAt(c, teamId)?.let { return it.name to false }
        val rng = Random(c.worldSeed xor (teamId.hashCode().toLong() * 31 + role.ordinal))
        return "${Names.first[rng.nextInt(Names.first.size)]} ${Names.last[rng.nextInt(Names.last.size)]}" to false
    }

    private fun coachHonoree(c: Career, teamId: String, role: Role, line: String): Honoree {
        val (name, you) = coachName(c, teamId, role)
        return Honoree("coach|$teamId|${role.name}", name, teamId, role.label, "", line, you)
    }

    private fun expectedWins(c: Career, ts: TeamSeason): Double {
        val avg = c.teams.map { if (it.rating > 0) it.rating else 75 }.average()
        val gp = ts.games.coerceAtLeast(1)
        return ((8.5 + ((if (ts.rating > 0) ts.rating else 75) - avg) * 0.55) * gp / 17.0).coerceIn(1.0, (gp - 0.5).coerceAtLeast(1.0))
    }

    private fun coachScore(c: Career, ts: TeamSeason, rng: Random): Double =
        ts.wins + ts.ties * 0.5 - expectedWins(c, ts) + (if (ts.divChampion) 1.5 else 0.0) + (if (ts.id in c.playoffSeeds) 1.0 else 0.0) +
            (if (ts.rank in 1..5) 1.0 else 0.0) + rng.nextDouble() * 1.2

    // ---------- the awards show (at the end of the regular season) ----------

    private val allProSlots = listOf(
        Position.QB to 1, Position.RB to 1, Position.WR to 3, Position.TE to 1, Position.OL to 5, Position.K to 1,
        Position.DL to 4, Position.LB to 3, Position.CB to 2, Position.S to 2, Position.P to 1,
    )

    /** How many of each position a conference sends to the Pro Bowl. */
    private val proBowlSlots = listOf(
        Position.QB to 3, Position.RB to 3, Position.WR to 4, Position.TE to 2, Position.OL to 8, Position.K to 1,
        Position.DL to 6, Position.LB to 4, Position.CB to 4, Position.S to 3, Position.P to 1,
    )

    private class Candidates(val rows: List<StatRow>, val noStat: List<Triple<String, Player, Double>>)

    private fun candidates(c: Career, table: SeasonTable): Candidates {
        val rows = table.rows.values.filter { it.games > 0 && c.ts(it.teamId) != null }
        val noStat = mutableListOf<Triple<String, Player, Double>>()
        for (t in c.teams) {
            val team = NationalStats.lineup(c, t.id) ?: continue
            (team.ol + listOf(team.kicker, team.punter)).forEach { p -> noStat += Triple(t.id, p, noStatScore(c, t.id, p)) }
        }
        return Candidates(rows, noStat)
    }

    /** Ranked candidates at a position (stat players by position score, linemen and specialists by talent and team). */
    private fun ranked(c: Career, cand: Candidates, pos: Position, filter: (String) -> Boolean = { true }): List<Honoree> =
        if (pos == Position.OL || pos == Position.K || pos == Position.P) {
            cand.noStat.filter { it.second.position == pos && filter(it.first) }.sortedByDescending { it.third }.map { honoree(c, it.first, it.second) }
        } else {
            val rows = cand.rows.filter { it.pos == pos && filter(it.teamId) }
            (if (isDefense(pos)) rows.sortedByDescending { defenseScore(c, it) } else rows.sortedByDescending { positionScore(c, it) }).map { honoree(c, it) }
        }

    private fun pickTeams(c: Career, cand: Candidates, teams: Int, slots: List<Pair<Position, Int>> = allProSlots, filter: (String) -> Boolean): List<TeamSpot> {
        val out = mutableListOf<TeamSpot>()
        for ((pos, n) in slots) {
            val list = ranked(c, cand, pos, filter)
            for (team in 1..teams) list.drop((team - 1) * n).take(n).forEach { out += TeamSpot(team, pos.label, it) }
        }
        return out
    }

    /** Leaders now, for the "MVP watch" during the season. */
    fun mvpWatch(c: Career, n: Int = 5): List<Honoree> {
        val t = NationalStats.table(c)
        return t.rows.values.filter { it.games > 0 && c.ts(it.teamId) != null }.sortedByDescending { starScore(c, it) }.take(n).map { honoree(c, it) }
    }

    /** Hand out the season's awards, all voted on when the regular season ends. */
    fun announceAwards(c: Career) {
        val st = state(c)
        if (st.announced >= c.season) return
        st.announced = c.season
        val table = NationalStats.table(c)
        val cand = candidates(c, table)
        val rng = Random(c.worldSeed + c.season * 4243L)
        val rows = cand.rows
        val result = SeasonHonors(c.season)

        fun noisy(s: Double) = s * (0.94 + rng.nextDouble() * 0.12)
        fun award(a: Award, list: List<Honoree>) { if (list.isNotEmpty()) result.awards += AwardResult(a, list.first(), list.take(3)) }
        fun byScore(filter: (StatRow) -> Boolean, score: (StatRow) -> Double): List<Honoree> =
            rows.filter(filter).map { it to noisy(score(it)) }.sortedByDescending { it.second }.map { honoree(c, it.first) }

        // MVP: 50 voters rank their top five, 10-5-3-2-1. Shown here as first, second and third-place votes.
        val front = rows.map { it to starScore(c, it) }.sortedByDescending { it.second }.take(10)
        val votes = if (front.isEmpty()) emptyList() else {
            val top = front.first().second
            val weight = front.map { kotlin.math.exp((it.second - top) / (top * 0.06)) }
            val tally = Array(front.size) { IntArray(3) }
            val ballotRng = Random(rng.nextLong())
            repeat(50) {
                val left = front.indices.toMutableList()
                for (place in 0..2) {
                    if (left.isEmpty()) break
                    var roll = ballotRng.nextDouble() * left.sumOf { weight[it] }
                    val pick = left.firstOrNull { roll -= weight[it]; roll <= 0 } ?: left.last()
                    tally[pick][place]++
                    left.remove(pick)
                }
            }
            front.mapIndexed { i, (r, _) -> MVPVote(honoree(c, r), tally[i][0], tally[i][1], tally[i][2]) }.sortedByDescending { it.points }
        }
        if (votes.isNotEmpty()) result.awards += AwardResult(Award.MVP, votes.first().who, votes.take(5).map { it.who })
        val rookies = rookieKeys(c)
        // The offensive award usually goes to a back or a receiver: voters save quarterbacks for MVP.
        award(Award.OPOY, byScore({ !isDefense(it.pos) && !(it.pos == Position.QB && it.key == result.awards.firstOrNull()?.winner?.key) }) { positionScore(c, it) * (if (it.pos == Position.QB) 0.82 else 1.0) })
        award(Award.DPOY, byScore({ isDefense(it.pos) }) { defenseScore(c, it) })
        award(Award.OROY, byScore({ it.key in rookies && !isDefense(it.pos) }) { prod(it) * (if (it.pos == Position.QB) 1.0 else 0.95) + it.ovr * 0.5 })
        award(Award.DROY, byScore({ it.key in rookies && isDefense(it.pos) }) { defenseScore(c, it) })
        award(Award.COMEBACK, byScore({ c.honors.comebacks.contains(it.key) }) { positionScore(c, it) })
        c.honors.comebacks.clear()
        award(Award.PROTECTOR, cand.noStat.filter { it.second.position == Position.OL }.map { honoree(c, it.first, it.second) to noisy(it.third) }.sortedByDescending { it.second }.map { it.first })

        // Coaches.
        val coachRng = Random(rng.nextLong())
        val headCoaches = c.teams.map { it to coachScore(c, it, coachRng) }.sortedByDescending { it.second }.take(3)
            .map { (ts, _) -> coachHonoree(c, ts.id, Role.HC, ts.record) }
        if (headCoaches.isNotEmpty()) result.awards += AwardResult(Award.COACH, headCoaches.first(), headCoaches)
        // The best assistant: coordinators of good teams, judged by their side of the ball.
        val asst = c.teams.filter { it.rank in 1..16 || it.id == c.userTeamId }.flatMap { ts ->
            val gp = ts.games.coerceAtLeast(1)
            listOf(
                Triple(ts, Role.OC, (ts.pointsFor.toDouble() / gp - 22.5) * 0.6 + ts.wins + coachRng.nextDouble() * 2),
                Triple(ts, Role.DC, (22.5 - ts.pointsAgainst.toDouble() / gp) * 0.7 + ts.wins + coachRng.nextDouble() * 2),
            )
        }.sortedByDescending { it.third }.take(3).map { (ts, role, _) ->
            val gp = ts.games.coerceAtLeast(1)
            val line = if (role == Role.OC) "%.1f points per game".format(ts.pointsFor.toDouble() / gp) else "%.1f points allowed per game".format(ts.pointsAgainst.toDouble() / gp)
            coachHonoree(c, ts.id, role, line)
        }
        if (asst.isNotEmpty()) result.awards += AwardResult(Award.ASSISTANT, asst.first(), asst)

        val allPro = pickTeams(c, cand, 2) { true }
        val conferences = Postseason.CONFERENCES.map { conf ->
            val inConf: (String) -> Boolean = { c.info(it).conference == conf }
            val confRows = rows.filter { inConf(it.teamId) }
            val coach = c.teams.filter { inConf(it.id) }.maxByOrNull { coachScore(c, it, coachRng) }
            ConferenceHonors(
                conference = conf,
                offensivePlayer = confRows.filter { !isDefense(it.pos) }.maxByOrNull { starScore(c, it) }?.let { honoree(c, it) },
                defensivePlayer = confRows.filter { isDefense(it.pos) }.maxByOrNull { defenseScore(c, it) }?.let { honoree(c, it) },
                rookie = confRows.filter { it.key in rookies }.maxByOrNull { starScore(c, it) * (if (isDefense(it.pos)) 1.5 else 1.0) }?.let { honoree(c, it) },
                coach = coach?.let { coachHonoree(c, it.id, Role.HC, it.record) },
                team = pickTeams(c, cand, 1, proBowlSlots, inConf),
            )
        }
        val done = SeasonHonors(c.season, result.awards, votes, allPro, conferences)
        st.seasons.removeAll { it.season == c.season }
        st.seasons += done

        // Credit players' legacies and tell the user.
        for (a in done.awards) if (!a.award.coach) credit(c, a.winner, "${c.season} ${a.award.label}", major = true, mvp = a.award == Award.MVP)
        for (s in allPro) credit(c, s.who, "${c.season} All-Pro (${ordinal(s.team)} team)", aa = s.team)
        for (ch in conferences) for (s in ch.team) credit(c, s.who, "${c.season} Pro Bowl", proBowl = true)
        // The award winners stay secret until NFL Honors; the All-Pro and Pro Bowl teams are out now.
        HonorsNight.announceFinalists(c)
        val aa = allPro.count { it.who.teamId == c.userTeamId }
        if (aa > 0) c.news.add(0, "$aa of your players made All-Pro (${allPro.count { it.who.teamId == c.userTeamId && it.team == 1 }} on the first team).")
        val bowlers = conferences.sumOf { ch -> ch.team.count { it.who.teamId == c.userTeamId } }
        if (bowlers > 0) c.news.add(0, "Pro Bowl: ${plural(bowlers, "of your players was", "of your players were").replaceFirst(",", "")} picked.")
    }

    /** Table keys of this season's rookies. */
    private fun rookieKeys(c: Career): Set<String> =
        c.teams.flatMap { t -> NationalStats.lineup(c, t.id)?.players.orEmpty().filter { it.exp == 0 }.map { PlayerKeys.of(t.id, it) } }.toSet()

    /** The best player in the Super Bowl: the winning quarterback about half the time, else its biggest game. */
    fun superBowlMvp(c: Career, g: ScheduledGame) {
        val honors = state(c).seasons.firstOrNull { it.season == c.season } ?: return
        if (honors.awards.any { it.award == Award.SB_MVP }) return
        val winner = g.winnerId() ?: return
        val box = NationalStats.gameRows(c, g).filter { it.teamId == winner }
        val best = box.map { r ->
            val base = if (isDefense(r.pos)) prod(r) * 1.6 else prod(r) * (if (r.pos == Position.QB) 1.15 else 1.0)
            r to base
        }.sortedByDescending { it.second }.map { honoree(c, it.first) }
        if (best.isEmpty()) return
        honors.awards += AwardResult(Award.SB_MVP, best.first(), best.take(3))
        credit(c, best.first(), "${c.season} ${Award.SB_MVP.label}", sbMvp = true)
        c.news.add(0, "${Award.SB_MVP.label}: ${best.first().name} (${best.first().pos}, ${c.info(winner).club}), ${best.first().line}.")
    }

    fun ordinal(n: Int) = when (n) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th" }

    private fun legacy(c: Career, key: String, pos: Position, year: Stage): Legacy {
        val st = state(c)
        return st.legacies.firstOrNull { it.key == key && !it.done } ?: newLegacy(c, key, pos, year).also { st.legacies += it }
    }

    /** Start following a player, picking up a real veteran's career so far. */
    private fun newLegacy(c: Career, key: String, pos: Position, year: Stage): Legacy {
        val before = if (c.history.isEmpty() || c.history.none { it.season < c.season }) careers[key] else null
        val l = Legacy(key, pos, before?.first() ?: c.season, c.season, year)
        if (before != null) {
            for (i in l.totals.indices) l.totals[i] = before.getOrElse(i + 1) { 0 }
            l.mvps = history.mvp.count { it.name == l.name && it.year >= l.firstSeason }
            history.mvp.filter { it.name == l.name && it.year >= l.firstSeason }.forEach { l.honors += "${it.year} ${Award.MVP.label}" }
            l.majorAwards = l.mvps
            l.allProFirst = l.mvps
            l.allPro = l.mvps
        }
        return l
    }

    private fun credit(c: Career, h: Honoree, text: String, major: Boolean = false, mvp: Boolean = false, aa: Int = 0, proBowl: Boolean = false, sbMvp: Boolean = false) {
        if (h.key.startsWith("coach|") || h.key.startsWith("unit|")) return
        val pos = Position.entries.firstOrNull { it.label == h.pos } ?: return
        val year = Stage.entries.firstOrNull { it.label == h.year } ?: Stage.ROOKIE
        val l = legacy(c, h.key, pos, year)
        // Linemen and specialists have no stat rows, so an honor is also proof he played this season.
        if (c.season >= l.lastSeason) { l.lastSeason = c.season; l.year = year }
        if (text !in l.honors) l.honors += text
        if (major || sbMvp) l.majorAwards++
        if (mvp) l.mvps++
        if (aa == 1) l.allProFirst++
        if (aa > 0) l.allPro++
        if (proBowl) l.proBowls++
    }

    // ---------- records ----------

    fun realRecord(scope: RecordScope, stat: Stat): PackRecord? = history.leagueRecords.firstOrNull { it.scope == scope && it.stat == stat }

    /** The league book's minimum for a category without an official record (0 when there is a real one). */
    fun floor(scope: RecordScope, stat: Stat): Int = history.recordFloors.firstOrNull { it.scope == scope && it.stat == stat }?.value ?: 0

    private fun current(c: Career, book: String, scope: RecordScope, stat: Stat?, teamStat: TeamStat?): RecordMark? =
        state(c).records.firstOrNull { it.book == book && it.scope == scope && it.stat == stat && it.teamStat == teamStat }

    /** The value to beat in a book: this career's record, else the real one. */
    fun toBeat(c: Career, book: String, scope: RecordScope, stat: Stat): Int {
        val mine = current(c, book, scope, stat, null)?.value ?: 0
        val real = if (book == RecordMark.NFL) maxOf(realRecord(scope, stat)?.value ?: 0, floor(scope, stat))
        else realHeldBy(c, book, scope, stat)?.value ?: 0
        return maxOf(mine, real)
    }

    /** Clubs a book covers: one club, or a conference's clubs. */
    private fun bookClubs(c: Career, book: String): Set<String> =
        if (RecordMark.isConference(book)) RecordMark.conferenceOf(book).let { conf -> c.teamInfo.filter { it.conference == conf }.map { it.id }.toSet() }
        else setOf(book)

    /** The best real NFL record held by a player from one of the book's clubs. */
    private fun realHeldBy(c: Career, book: String, scope: RecordScope, stat: Stat): PackRecord? {
        val clubs = bookClubs(c, book)
        return history.leagueRecords.filter { it.scope == scope && it.stat == stat && it.teamIds.any { id -> id in clubs } }.maxByOrNull { it.value }
    }

    /** The conference record book a club's marks also go into. */
    fun conferenceBook(c: Career, teamId: String): String? = c.info(teamId).conference.takeIf { it.isNotBlank() }?.let { RecordMark.conference(it) }

    /** Conferences with a record book, the user's first. */
    fun conferenceBooks(c: Career): List<String> = Postseason.CONFERENCES.sortedBy { it != c.userTeam.conference }

    /** A record book's name in a sentence: "NFL", "AFC" or "Buffalo". */
    fun bookName(c: Career, book: String): String = when {
        book == RecordMark.NFL -> "NFL"
        RecordMark.isConference(book) -> RecordMark.conferenceOf(book)
        else -> c.info(book).club
    }

    /**
     * Fill the conference books once: each conference takes the best marks its
     * current clubs already hold in their own books. Safe to call more than once.
     */
    fun ensureConferenceBooks(c: Career) {
        val st = state(c)
        if (st.confBooks) return
        val clubMarks = st.records.filter { it.book != RecordMark.NFL && !RecordMark.isConference(it.book) }
        // Nothing to copy yet (a new career): the first season close turns the books on.
        if (clubMarks.isEmpty()) return
        st.confBooks = true
        for (m in clubMarks.sortedByDescending { it.value }) {
            val conf = conferenceBook(c, m.book) ?: continue
            offer(c, conf, m.scope, m.stat, m.teamStat, m.value, m.holder, m.holderTeam, m.years, m.detail)
        }
    }

    /** Set a record if [value] beats it. Returns true when it did. */
    private fun offer(c: Career, book: String, scope: RecordScope, stat: Stat?, teamStat: TeamStat?, value: Int, holder: String, holderTeam: String, years: String, detail: String): Boolean {
        val beat = if (stat != null) toBeat(c, book, scope, stat) else current(c, book, scope, null, teamStat)?.value ?: 0
        if (value <= beat || value <= 0) return false
        val st = state(c)
        st.records.removeAll { it.book == book && it.scope == scope && it.stat == stat && it.teamStat == teamStat }
        st.records += RecordMark(book, scope, stat, teamStat, value, holder, holderTeam, years, detail)
        return true
    }

    /**
     * A record the user's team set in the game just played, for a headline right away. Records are written into the
     * books when the season closes, so the best marks earlier this season count too (a lower mark is never announced).
     */
    fun recordWatch(c: Career, week: Int): List<String> {
        val news = mutableListOf<String>()
        val all = NationalStats.userLines(c).filter { PlayerKeys.team(it.key) == c.userTeamId }
        val lines = all.filter { it.week == week }
        val earlier = all.filter { it.week != week }
        val elsewhere by lazy { NationalStats.table(c).teamBests.values.filter { PlayerKeys.team(it.key) != c.userTeamId } }
        // Two players can reach the same number in one game: only the best of the week is announced.
        val announced = HashMap<Stat, Int>()
        for (l in lines.sortedByDescending { it.v.sum() }) for (s in Stat.RECORDS) {
            val v = l.v[s.ordinal]
            if (v <= 0 || v <= (announced[s] ?: 0)) continue
            val before = news.size
            val name = PlayerKeys.name(l.key)
            val clubSeasonBest = earlier.maxOfOrNull { it.v[s.ordinal] } ?: 0
            val nfl = toBeat(c, RecordMark.NFL, RecordScope.GAME, s)
            when {
                nfl > 0 && v > nfl && v > clubSeasonBest && v > (elsewhere.filter { it.stat == s }.maxOfOrNull { it.value } ?: 0) ->
                    news += "NFL RECORD! $name: ${s.amount(v)} in one game."
                v > toBeat(c, c.userTeamId, RecordScope.GAME, s) && v > clubSeasonBest && current(c, c.userTeamId, RecordScope.GAME, s, null) != null ->
                    news += "Club record: $name, ${s.amount(v)} in one game."
            }
            if (news.size > before) announced[s] = v
        }
        return news
    }

    private fun opponentText(c: Career, oppId: String, week: Int) = "vs ${c.info(oppId).club}, week $week"

    // ---------- closing the season (after the Super Bowl) ----------

    fun closeSeason(c: Career) {
        val st = state(c)
        if (st.closed >= c.season) return
        if (st.announced < c.season) announceAwards(c)
        st.closed = c.season
        ensureConferenceBooks(c)
        st.confBooks = true
        seedCareers(c)
        followMoves(c)
        val table = NationalStats.table(c)
        val season = c.season
        val news = mutableListOf<String>()
        val honors = st.seasons.firstOrNull { it.season == season }
        honors?.champion = c.champion ?: ""
        honors?.leaders = Stat.RECORDS.flatMap { s -> table.leaders(s, 5).map { LeaderSpot(s, honoree(c, it), it[s]) } }

        // Single-game records.
        for ((k, m) in table.teamBests) {
            val (teamId, stat) = k
            val name = PlayerKeys.name(m.key)
            val detail = opponentText(c, m.oppId, m.week)
            if (offer(c, teamId, RecordScope.GAME, stat, null, m.value, name, teamId, "$season", detail) && teamId == c.userTeamId) Unit
            if (offer(c, RecordMark.NFL, RecordScope.GAME, stat, null, m.value, name, teamId, "$season", detail)) news += "NFL record: $name (${c.info(teamId).club}), ${stat.amount(m.value)} in one game."
            conferenceBook(c, teamId)?.let { conf ->
                if (offer(c, conf, RecordScope.GAME, stat, null, m.value, name, teamId, "$season", detail) && teamId == c.userTeamId)
                    news += "${RecordMark.conferenceOf(conf)} record: $name, ${stat.amount(m.value)} in one game."
            }
        }
        for (m in table.teamPoints.values) {
            conferenceBook(c, m.teamId)?.let { offer(c, it, RecordScope.GAME, null, TeamStat.GAME_POINTS, m.points, c.info(m.teamId).club, m.teamId, "$season", opponentText(c, m.oppId, m.week)) }
            offer(c, m.teamId, RecordScope.GAME, null, TeamStat.GAME_POINTS, m.points, c.info(m.teamId).club, m.teamId, "$season", opponentText(c, m.oppId, m.week))
            offer(c, RecordMark.NFL, RecordScope.GAME, null, TeamStat.GAME_POINTS, m.points, c.info(m.teamId).club, m.teamId, "$season", opponentText(c, m.oppId, m.week))
        }
        for (m in table.teamMargins.values) {
            conferenceBook(c, m.teamId)?.let { offer(c, it, RecordScope.GAME, null, TeamStat.MARGIN, m.margin, c.info(m.teamId).club, m.teamId, "$season", opponentText(c, m.oppId, m.week)) }
            offer(c, m.teamId, RecordScope.GAME, null, TeamStat.MARGIN, m.margin, c.info(m.teamId).club, m.teamId, "$season", opponentText(c, m.oppId, m.week))
            offer(c, RecordMark.NFL, RecordScope.GAME, null, TeamStat.MARGIN, m.margin, c.info(m.teamId).club, m.teamId, "$season", opponentText(c, m.oppId, m.week))
        }
        // Single-season records.
        val byTeam = table.rows.values.filter { c.ts(it.teamId) != null }.groupBy { it.teamId }
        for ((teamId, rows) in byTeam) for (s in Stat.RECORDS) {
            val best = rows.maxByOrNull { it[s] } ?: continue
            val clubBefore = current(c, teamId, RecordScope.SEASON, s, null)
            if (offer(c, teamId, RecordScope.SEASON, s, null, best[s], best.name, teamId, "$season", "") && teamId == c.userTeamId && clubBefore != null)
                news += "Club record: ${best.name}, ${s.amount(best[s])} this season."
            if (offer(c, RecordMark.NFL, RecordScope.SEASON, s, null, best[s], best.name, teamId, "$season", ""))
                news += "NFL record: ${best.name} (${c.info(teamId).club}), ${s.amount(best[s])} in a season."
            conferenceBook(c, teamId)?.let { conf ->
                if (offer(c, conf, RecordScope.SEASON, s, null, best[s], best.name, teamId, "$season", "") && teamId == c.userTeamId)
                    news += "${RecordMark.conferenceOf(conf)} record: ${best.name}, ${s.amount(best[s])} this season."
            }
        }
        for (t in c.teams) {
            conferenceBook(c, t.id)?.let { conf ->
                offer(c, conf, RecordScope.SEASON, null, TeamStat.WINS, t.wins, c.info(t.id).club, t.id, "$season", t.record)
                offer(c, conf, RecordScope.SEASON, null, TeamStat.POINTS, t.pointsFor, c.info(t.id).club, t.id, "$season", "")
            }
            offer(c, t.id, RecordScope.SEASON, null, TeamStat.WINS, t.wins, c.info(t.id).club, t.id, "$season", t.record)
            offer(c, t.id, RecordScope.SEASON, null, TeamStat.POINTS, t.pointsFor, c.info(t.id).club, t.id, "$season", "")
            offer(c, RecordMark.NFL, RecordScope.SEASON, null, TeamStat.WINS, t.wins, c.info(t.id).club, t.id, "$season", t.record)
            offer(c, RecordMark.NFL, RecordScope.SEASON, null, TeamStat.POINTS, t.pointsFor, c.info(t.id).club, t.id, "$season", "")
        }

        // Careers: follow every notable player (top 80 in the league in a category, honored, or on your team).
        val notable = HashSet<String>()
        for (s in Stat.RECORDS) table.leaders(s, 80).forEach { notable += it.key }
        table.rows.values.filter { it.teamId == c.userTeamId }.forEach { notable += it.key }
        st.legacies.filter { !it.done }.forEach { notable += it.key }
        for (key in notable) {
            val r = table.rows[key] ?: continue
            val l = legacy(c, key, r.pos, r.year)
            if (l.totalsSeason == season) continue
            for (i in r.v.indices) { l.totals[i] += r.v[i]; l.clubTotals[i] += r.v[i] }
            l.clubs[l.teamId] = (l.clubs[l.teamId] ?: 0) + 1
            l.totalsSeason = season
            l.lastSeason = season
            l.year = r.year
        }
        // Career records (active players count too, like real record books).
        for (l in st.legacies.filter { it.lastSeason == season }) for (s in Stat.RECORDS) {
            val v = l.totals[s.ordinal]
            if (v <= 0) continue
            val forClub = l.clubTotals[s.ordinal]
            if (forClub > 0) offer(c, l.teamId, RecordScope.CAREER, s, null, forClub, l.name, l.teamId, l.years, "")
            if (offer(c, RecordMark.NFL, RecordScope.CAREER, s, null, v, l.name, l.teamId, l.years, ""))
                news += "NFL record: ${l.name} (${c.info(l.teamId).club}) now has ${s.amount(v)} in his career."
            conferenceBook(c, l.teamId)?.let { offer(c, it, RecordScope.CAREER, s, null, v, l.name, l.teamId, l.years, "") }
        }
        news += hallOfFameClass(c, season + 1)
        // Forget role players who never did anything worth remembering, to keep the save small: finished careers without
        // honors, and ones that ended a while ago without a case for the Hall of Fame, unless they were All-Pros for you
        // (your career yearbook lists them). The record books keep their marks, names and years themselves.
        st.legacies.removeAll {
            it.done && !it.hallOfFame && !it.ringOfHonor && !(it.allPro > 0 && coachedThere(c, it)) &&
                (it.honors.isEmpty() && hallScore(it) < HALL_BAR || it.finalSeason < season && hallScore(it) < HALL_BAR)
        }
        if (st.linesSeason == 0) st.linesSeason = season
        st.seasons.filter { it.season <= season - 5 }.forEach { old -> old.conferences.forEach { it.team = emptyList() } }
        // Last season's stat leaders are kept; older lists are never shown, so they go.
        st.seasons.filter { it.season < season }.forEach { it.leaders = emptyList() }
        // Good players who missed most of the year: next season's comeback candidates.
        st.comebacks.clear()
        for (t in c.teams) for (p in FrontOffice.rosterOf(c, t.id)) {
            val key = PlayerKeys.of(t.id, p)
            if (p.overall >= 80 && p.exp > 0 && p.position != Position.OL && (table.rows[key]?.games ?: 0) <= 8) st.comebacks += key
        }
        c.news.addAll(0, news.distinct().take(8))
        News.trimFeed(c)
    }

    /** You coached at his club while he played there (the yearbook's test). */
    private fun coachedThere(c: Career, l: Legacy) = c.history.any { it.teamId == l.teamId && it.season in l.firstSeason..l.lastSeason } ||
        (l.teamId == c.userTeamId && c.season in l.firstSeason..l.lastSeason)

    /**
     * Club career records that mean something: club books start empty with the career, so a mark only counts
     * toward the Ring of Honor and the Hall of Fame once it is a career a club would really celebrate.
     */
    private val careerMarkFloor = mapOf(
        Stat.PASS_YDS to 25_000, Stat.PASS_TD to 160, Stat.RUSH_YDS to 6_500, Stat.RUSH_TD to 50, Stat.REC to 500,
        Stat.REC_YDS to 7_000, Stat.REC_TD to 50, Stat.TACKLES to 750, Stat.SACKS to 60, Stat.DEF_INT to 25,
    )

    private fun clubCareerRecords(c: Career, l: Legacy) =
        state(c).records.filter {
            it.book == l.teamId && it.scope == RecordScope.CAREER && it.holder == l.name && it.holderTeam == l.teamId &&
                it.stat != null && it.value >= (careerMarkFloor[it.stat] ?: Int.MAX_VALUE)
        }

    /** Career milestones worth a Hall of Fame argument: about 100 points is a typical first-ballot career. */
    private val milestone = mapOf(
        Stat.PASS_YDS to 45_000, Stat.PASS_TD to 330, Stat.RUSH_YDS to 11_000, Stat.RUSH_TD to 90, Stat.REC to 1_050,
        Stat.REC_YDS to 13_500, Stat.REC_TD to 100, Stat.TACKLES to 1_500, Stat.SACKS to 130, Stat.DEF_INT to 55,
    )

    /** How strong a player's Hall of Fame case is: awards, All-Pro teams, Pro Bowls and career numbers. */
    fun hallScore(l: Legacy): Int {
        val numbers = milestone.maxOf { (s, m) -> l.totals[s.ordinal].toDouble() / m }
        return (l.mvps * 22 + l.allProFirst * 12 + (l.allPro - l.allProFirst) * 5 + l.proBowls * 4 + (l.majorAwards - l.mvps) * 10 + numbers.coerceAtMost(1.4) * 55).roundToInt()
    }

    /** The first closing of a career: start following real veterans whose careers are already worth following. */
    private fun seedCareers(c: Career) {
        if (c.history.any { it.season < c.season } || state(c).legacies.any { it.totalsSeason != 0 }) return
        val have = state(c).legacies.map { it.key }.toSet()
        for (key in careers.keys) {
            if (key in have) continue
            val team = PlayerKeys.team(key)
            val p = NationalStats.lineup(c, team)?.players?.firstOrNull { PlayerKeys.of(team, it) == key } ?: continue
            legacy(c, key, p.position, p.year)
        }
    }

    /** Players change clubs: give each one we follow his new club's key, and end the careers of those out of the league. */
    private fun followMoves(c: Career) {
        val here = HashMap<String, String>()
        fun note(team: String, players: List<Player>) { for (p in players) here.putIfAbsent("${p.name}|${p.position.name}", team) }
        for (t in c.teams) note(t.id, FrontOffice.rosterOf(c, t.id))
        for (l in state(c).legacies.filter { !it.done }) {
            val id = l.key.substringAfter('|')
            // Still at his club, or unsigned for now (he may be back): nothing changes.
            val team = here[id] ?: continue
            if (team == l.teamId || FrontOffice.rosterOf(c, l.teamId).any { "${it.name}|${it.position.name}" == id }) continue
            moved(l, team)
        }
    }

    private fun moved(l: Legacy, team: String) {
        l.key = "$team|${l.key.substringAfter('|')}"
        l.clubTotals = IntArray(Stat.entries.size)
    }

    /** A career ended (retired): his numbers are final, and the club he gave the most years honors him if he earned it. */
    fun playerRetired(c: Career, teamId: String, p: Player): String? {
        val l = state(c).legacies.firstOrNull { !it.done && it.key == PlayerKeys.of(teamId, p) } ?: return null
        l.done = true
        l.finalSeason = c.season
        return ringOfHonor(c, l)
    }

    /** A club honors its greats when their careers end. */
    private fun ringOfHonor(c: Career, l: Legacy): String? {
        val records = clubCareerRecords(c, l).size
        val worthy = l.mvps > 0 || l.allProFirst >= 2 || l.proBowls >= 5 || (records >= 1 && l.proBowls >= 2) || hallScore(l) >= HALL_BAR
        if (!worthy || l.ringOfHonor) return null
        l.ringOfHonor = true
        val reason = buildList {
            if (l.mvps > 0) add(if (l.mvps > 1) "${l.mvps}x ${Award.MVP.label}" else Award.MVP.label)
            if (l.allProFirst > 0) add("${l.allProFirst}x first-team All-Pro")
            if (l.proBowls > 0) add(plural(l.proBowls, "Pro Bowl"))
            if (records > 0) add(plural(records, "club career record"))
        }.joinToString(", ")
        state(c).ring += RingEntry(l.homeClub, l.name, l.pos.label, l.years, reason, c.season)
        return "${c.info(l.homeClub).club} adds ${l.name} to its Ring of Honor."
    }

    /** You join a club's Ring of Honor as a coach after a great run there. */
    fun coachRing(c: Career) {
        val st = state(c)
        val stints = c.history.groupBy { it.teamId }
        for ((teamId, seasons) in stints) {
            if (teamId in st.coachRings) continue
            val titles = seasons.count { it.finish == "Super Bowl champion" }
            val hc = seasons.filter { it.role == Role.HC }
            val wins = hc.sumOf { it.wins }; val losses = hc.sumOf { it.losses }
            val worthy = (titles >= 1 && hc.isNotEmpty()) || (hc.size >= 8 && wins >= (wins + losses) * 0.6)
            if (!worthy) continue
            st.coachRings += teamId
            val years = "${seasons.minOf { it.season }}-${seasons.maxOf { it.season } % 100}"
            val reason = (if (titles > 0) "$titles Super Bowl${if (titles > 1) "s" else ""}, " else "") + "$wins-$losses as head coach"
            st.ring += RingEntry(teamId, "You (head coach)", "HC", years, reason, c.season)
            c.news.add(0, "${c.info(teamId).club} puts you in its Ring of Honor.")
        }
        News.trimFeed(c)
    }

    /**
     * The Pro Football Hall of Fame's real rule: a player waits five full seasons after his last game
     * ([HonorsState.hallWait]). Up to 6 players a year.
     */
    /** Vote in the coming class (at NFL Honors, or at the season review if the show never ran) and tell the user. */
    internal fun electHallClass(c: Career) = hallOfFameClass(c, c.season + 1).forEach { c.news.add(0, it) }

    private fun hallOfFameClass(c: Career, classOf: Int): List<String> {
        val st = state(c)
        // Already introduced at NFL Honors.
        if (st.hall.any { it.classOf == classOf }) return emptyList()
        val eligible = st.legacies.filter { it.done && !it.hallOfFame && classOf - it.finalSeason > st.hallWait }
        val picked = eligible.map { it to hallScore(it) }
            .filter { it.second >= HALL_BAR }.sortedByDescending { it.second }.take(6).map { it.first }
        val news = mutableListOf<String>()
        for (l in picked) {
            l.hallOfFame = true
            val resume = buildList {
                if (l.mvps > 0) add("${Award.MVP.label} ${l.honors.filter { Award.MVP.short in it }.joinToString(", ") { it.take(4) }}")
                if (l.allProFirst > 0) add("${l.allProFirst}x first-team All-Pro")
                if (l.proBowls > 0) add(plural(l.proBowls, "Pro Bowl"))
                if (l.majorAwards - l.mvps > 0) add(plural(l.majorAwards - l.mvps, "major award"))
            }.joinToString(", ")
            st.hall += HallEntry(classOf, l.name, l.homeClub, l.pos.label, l.years, resume)
            // Only players the user actually coached (a club's stars from before he arrived are not "yours").
            if (c.history.any { it.teamId == l.teamId && it.season in l.firstSeason..l.lastSeason }) news += "Hall of Fame: ${l.name} (${c.info(l.homeClub).club}), who played for you, is in the class of $classOf."
        }
        if (picked.isNotEmpty() && news.isEmpty()) news += endSentence("Pro Football Hall of Fame class of $classOf: ${picked.joinToString(", ") { it.name }}")
        return news
    }

    /** What coaches in the Hall of Fame usually have (100 wins as head coach and a title, or 150 wins), for the Hall of Fame screen. */
    class CoachResume(val seasons: Int, val games: Int, val pct: Double, val titles: Int) {
        val wins get() = (games * pct).roundToInt()
        val meets get() = (wins >= 100 && titles >= 1) || wins >= 150
    }

    fun coachResume(c: Career): CoachResume {
        val hc = c.history.filter { it.role == Role.HC }
        val w = hc.sumOf { it.wins }; val l = hc.sumOf { it.losses }
        return CoachResume(hc.size, w + l, if (w + l == 0) 0.0 else w.toDouble() / (w + l), hc.count { it.finish == "Super Bowl champion" })
    }

    // ---------- record books for the screens ----------

    /** A book's lines for one scope: every player category and team category, real history first where it still stands. */
    fun book(c: Career, book: String, scope: RecordScope): List<BookLine> {
        val out = mutableListOf<BookLine>()
        for (s in Stat.RECORDS) {
            val mine = current(c, book, scope, s, null)
            val real = if (book == RecordMark.NFL) realRecord(scope, s) else realHeldBy(c, book, scope, s)
            when {
                mine != null && (real == null || mine.value > real.value) -> out += BookLine(s.label, mine.value, mine.holder, c.info(mine.holderTeam).club, mine.years, mine.detail, false, true)
                real != null -> out += BookLine(s.label, real.value, real.holder, real.club, real.years, if (book != RecordMark.NFL) "NFL record" else "", true, false)
            }
        }
        for (t in TeamStat.entries.filter { it.scope == scope }) {
            val mine = current(c, book, scope, null, t) ?: continue
            out += BookLine(t.label, mine.value, mine.holder, c.info(mine.holderTeam).club, mine.years, mine.detail, false, true)
        }
        return out
    }

    /** A club's Ring of Honor: its real MVP winners, then everyone honored in this career. */
    fun ringFor(c: Career, teamId: String): List<RingEntry> =
        history.mvp.filter { it.teamId == teamId }.groupBy { it.name }.map { (name, wins) ->
            RingEntry(teamId, name, wins.first().pos, wins.joinToString(", ") { "${it.year}" }, Award.MVP.label + if (wins.size > 1) " (twice)" else "", 0)
        } + state(c).ring.filter { it.teamId == teamId }

    /** Season awards for a past season or this one. */
    fun season(c: Career, season: Int): SeasonHonors? = state(c).seasons.firstOrNull { it.season == season }

    /** How a player's honors read on his player card. */
    fun honorsFor(c: Career, teamId: String, p: Player): Legacy? {
        val key = PlayerKeys.of(teamId, p)
        return state(c).legacies.lastOrNull { it.key == key }
    }
}

// ---------- compact save format ----------
// Every club has a record book and hundreds of players are followed each season, so these are saved as
// one delimited string each instead of JSON objects (about a third of the size).

private abstract class PackedSerializer<T>(name: String) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)
    abstract fun pack(v: T): String
    abstract fun unpack(s: String): T
    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(pack(value))
    override fun deserialize(decoder: Decoder): T = unpack(decoder.decodeString())
}

private fun clean(s: String) = s.replace('|', '/').replace(';', ',').replace('^', ' ')

private object HonoreeCodec {
    fun pack(v: Honoree): String {
        val derived = !v.key.startsWith("coach|") && !v.key.startsWith("unit|") && PlayerKeys.name(v.key) == v.name && PlayerKeys.team(v.key) == v.teamId
        return listOf(v.key.replace('|', '^'), if (derived) "" else clean(v.name), if (derived) "" else v.teamId, v.pos, v.year, clean(v.line), if (v.you) "1" else "")
            .joinToString("|").trimEnd('|')
    }
    fun unpack(s: String): Honoree {
        val f = s.split('|')
        fun at(i: Int) = f.getOrElse(i) { "" }
        val key = at(0).replace('^', '|')
        return Honoree(key, at(1).ifEmpty { PlayerKeys.name(key) }, at(2).ifEmpty { PlayerKeys.team(key) }, at(3), at(4), at(5), at(6) == "1")
    }
}

object HonoreePacked : KSerializer<Honoree> by object : PackedSerializer<Honoree>("Honoree") {
    override fun pack(v: Honoree) = HonoreeCodec.pack(v)
    override fun unpack(s: String) = HonoreeCodec.unpack(s)
}

object TeamSpotPacked : KSerializer<TeamSpot> by object : PackedSerializer<TeamSpot>("TeamSpot") {
    override fun pack(v: TeamSpot) = "${v.team};${v.slot};${HonoreeCodec.pack(v.who)}"
    override fun unpack(s: String): TeamSpot {
        val f = s.split(';', limit = 3)
        return TeamSpot(f[0].toInt(), f[1], HonoreeCodec.unpack(f[2]))
    }
}

object RecordMarkPacked : KSerializer<RecordMark> by object : PackedSerializer<RecordMark>("RecordMark") {
    override fun pack(v: RecordMark) = listOf(
        v.book, v.scope.ordinal.toString(), v.stat?.name ?: "", v.teamStat?.name ?: "", v.value.toString(), clean(v.holder),
        if (v.holderTeam == v.book) "" else v.holderTeam, v.years, clean(v.detail),
    ).joinToString("|").trimEnd('|')
    override fun unpack(s: String): RecordMark {
        val f = s.split('|')
        fun at(i: Int) = f.getOrElse(i) { "" }
        return RecordMark(at(0), RecordScope.entries[at(1).toInt()], at(2).ifEmpty { null }?.let { Stat.valueOf(it) },
            at(3).ifEmpty { null }?.let { TeamStat.valueOf(it) }, at(4).toInt(), at(5), at(6).ifEmpty { at(0) }, at(7), at(8))
    }
}

object LegacyPacked : KSerializer<Legacy> by object : PackedSerializer<Legacy>("Legacy") {
    override fun pack(v: Legacy) = listOf(
        v.key.replace('|', '^'), v.pos.name, v.firstSeason, v.lastSeason, v.year.name,
        v.totals.toList().dropLastWhile { it == 0 }.joinToString(","),
        v.honors.joinToString(";") { clean(it) },
        listOf(v.mvps, v.allProFirst, v.allPro, v.majorAwards, v.proBowls).joinToString(","),
        listOf(if (v.done) 1 else 0, v.finalSeason, if (v.ringOfHonor) 1 else 0, if (v.hallOfFame) 1 else 0, v.totalsSeason).joinToString(","),
        v.clubTotals.toList().dropLastWhile { it == 0 }.joinToString(","),
        v.clubs.entries.joinToString(",") { "${it.key}=${it.value}" },
    ).joinToString("|")
    override fun unpack(s: String): Legacy {
        val f = s.split('|')
        val totals = IntArray(Stat.entries.size)
        f[5].split(',').forEachIndexed { i, n -> if (i < totals.size) totals[i] = n.toIntOrNull() ?: 0 }
        val counts = f[7].split(',').map { it.toInt() }
        val flags = f[8].split(',').map { it.toInt() }
        return Legacy(
            f[0].replace('^', '|'), Position.valueOf(f[1]), f[2].toInt(), f[3].toInt(), Stage.valueOf(f[4]), totals,
            f[6].split(';').filter { it.isNotEmpty() }.toMutableList(),
            counts[0], counts[1], counts[2], counts[3], counts[4], flags[0] == 1, flags[1], flags[2] == 1, flags[3] == 1, flags[4],
            IntArray(Stat.entries.size).also { a -> f[9].split(',').forEachIndexed { i, n -> if (i < a.size) a[i] = n.toIntOrNull() ?: 0 } },
            f[10].split(',').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').toInt() }.toMutableMap(),
        )
    }
}
