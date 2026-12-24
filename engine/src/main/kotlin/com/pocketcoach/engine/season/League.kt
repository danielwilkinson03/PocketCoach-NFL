package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.data.Names
import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Aging
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.CompactPlayers
import com.pocketcoach.engine.sim.GameTeam
import com.pocketcoach.engine.sim.TeamFactory
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.random.Random

/** One club's file: its roster and the head coach who runs it. */
@Serializable
class ClubFile(
    /** This season's roster (before in-season growth). Empty for the club you coach: yours is [Career.roster]. */
    @Serializable(with = CompactPlayers::class)
    var players: List<Player> = emptyList(),
    var coachName: String = "",
    /** Head coach skill 30..95: player development and game-day calls. */
    var coach: Int = 60,
    /** Seasons the head coach has been at the club (0 = just hired). */
    var coachYears: Int = 0,
    /** Seasons in a row the team finished well below what the club expects. */
    var hotSeat: Int = 0,
    /** League finish (1 = best, 32 = worst) of the last few seasons, oldest first. */
    val finishes: MutableList<Int> = mutableListOf(),
    /** [players] already includes this season's in-season growth (a club you just left). */
    var grownIn: Boolean = false,
)

/** Every club's roster and head coach, and the players without a club. */
@Serializable
class LeagueState(
    /** The season the rosters are for (0 = not built yet). */
    var season: Int = 0,
    val clubs: MutableMap<String, ClubFile> = mutableMapOf(),
    var nextId: Int = 2_000_000,
    /** Free agents and other clubs' practice squads: anyone here can be signed. */
    @Serializable(with = CompactPlayers::class)
    var freeAgents: List<Player> = emptyList(),
)

/**
 * The clubs you don't run. Each keeps its real players from year to year: they age, get paid, reach free agency,
 * get drafted and get cut under the same rules as yours (see [FrontOffice] and [Draft]).
 */
object League {
    /** Player ids in a computer team's game roster start here (they are renumbered each time it is built). */
    const val VIEW_ID_BASE = 900_000

    /** The league for the current season, built from the data pack's rosters when missing. */
    fun ensure(c: Career): LeagueState {
        val lg = c.league
        if (lg.season != 0 && c.teams.all { it.id in lg.clubs }) return lg
        val pool = mutableListOf<Player>()
        for (t in c.teams) {
            val file = lg.clubs.getOrPut(t.id) { newClub(c, t.id) }
            val (active, extra) = packRoster(c, t.id)
            pool += extra
            if (t.id != c.userTeamId) file.players = active.map { it.copy(id = lg.nextId++) }
        }
        lg.freeAgents = pool.map { it.copy(id = lg.nextId++, salaryK = 0, contractEnd = 0, guaranteedK = 0) }
        lg.season = c.season
        return lg
    }

    /** A club's real roster from the data pack: the best 53, and everyone else (practice squad and extras). */
    fun packRoster(c: Career, teamId: String): Pair<List<Player>, List<Player>> {
        val entries = DataPackLoader.rosters()[teamId]
        val seed = TeamFactory.teamSeed(c.worldSeed, teamId, 0)
        if (entries.isNullOrEmpty()) return RosterGen.generate(c.info(teamId).prestige, seed, 0) to emptyList()
        val squad = entries.filter { it.sq == "P" }.map { it.f to it.l }.toSet()
        val all = RosterGen.fromPack(entries, seed, 0)
        val (ps, main) = all.partition { (it.firstName to it.lastName) in squad }
        val kept = bestRoster(main + ps.filter { p -> main.count { it.position == p.position } < (RosterGen.rosterShape[p.position] ?: 0) })
        val ids = kept.map { it.id }.toSet()
        return kept to all.filter { it.id !in ids }
    }

    /** The 53 players a club keeps: its best at every position first, then the best of the rest by need. */
    fun bestRoster(players: List<Player>, size: Int = FrontOffice.ROSTER_LIMIT): List<Player> {
        val byPos = players.groupBy { it.position }.mapValues { (_, l) -> l.sortedByDescending { keepValue(it) } }
        val kept = mutableListOf<Player>()
        for ((pos, n) in RosterGen.rosterShape) kept += byPos[pos].orEmpty().take(n)
        val ids = kept.map { it.id }.toMutableSet()
        val counts = kept.groupingBy { it.position }.eachCount().toMutableMap()
        val rest = players.filter { it.id !in ids }.toMutableList()
        while (kept.size < size && rest.isNotEmpty()) {
            // Past the usual number at a position, another body there is worth less and less.
            val next = rest.maxBy { p -> keepValue(p) - 6.0 * ((counts[p.position] ?: 0) - (RosterGen.rosterTarget[p.position] ?: 1) + 1).coerceAtLeast(0) }
            rest.remove(next)
            kept += next
            counts[next.position] = (counts[next.position] ?: 0) + 1
        }
        return kept
    }

    /** What a club weighs at cutdown: how good he is now and, for the young, where he's headed. */
    fun keepValue(p: Player): Double = p.overall + (if (p.exp <= 2) (p.potential - p.overall).coerceAtLeast(0) * 0.35 else 0.0) +
        (if (p.draftPick in 1..100 && p.exp <= 1) 4 else 0)

    /**
     * How well a computer club is run upstairs, about -2 (a mess) to +2 (a model club): how it drafts, spends and
     * develops. A new front office comes in every five years or so, which is how dynasties and droughts begin and end.
     */
    fun smarts(c: Career, teamId: String): Double {
        val h = teamId.hashCode().toLong()
        val era = (c.season + Math.floorMod(h, 5L)) / 5
        return RosterGen.gauss(Random(RosterGen.mix(c.worldSeed xor h, era * 311L))).coerceIn(-2.0, 2.0)
    }

    fun club(c: Career, teamId: String): ClubFile? = ensure(c).clubs[teamId]

    /** The head coach's skill at a computer club. */
    fun coachSkill(c: Career, teamId: String): Int =
        CoachingTree.coachAt(c, teamId, Role.HC)?.calling ?: club(c, teamId)?.coach ?: 60

    /** A computer team's roster as it stands after [growthWeeks] game weeks of this season (see [Development]). Players are numbered from [idBase]. */
    fun roster(c: Career, teamId: String, growthWeeks: Int = 0, idBase: Int = VIEW_ID_BASE): List<Player> {
        val base = club(c, teamId)?.players.orEmpty().ifEmpty { packRoster(c, teamId).first }.mapIndexed { i, p -> p.copy(id = idBase + i) }
        return Development.growComputerRoster(base, TeamFactory.teamSeed(c.worldSeed, teamId, c.season), growthWeeks)
    }

    /** A computer team ready for a game: its roster, depth chart and coaches. */
    fun gameTeam(c: Career, teamId: String, growthWeeks: Int = 0, idBase: Int = VIEW_ID_BASE): GameTeam {
        val info = c.info(teamId)
        val prestige = c.ts(teamId)?.prestige ?: info.prestige
        val seed = TeamFactory.teamSeed(c.worldSeed, teamId, c.season)
        val players = roster(c, teamId, growthWeeks, idBase)
        val coach = coachSkill(c, teamId)
        // The head coach shapes the staff: half of each coordinator's game-day rating comes from him.
        fun blend(r: Int) = ((r + coach) / 2.0).roundToInt().coerceIn(30, 95)
        return GameTeam(
            info = info,
            players = players,
            depth = TeamFactory.bestDepth(players),
            offenseCoach = blend(TeamFactory.coachRating(prestige, seed + 1)),
            defenseCoach = blend(TeamFactory.coachRating(prestige, seed + 2)),
            defTendencies = TeamFactory.defTendencies(seed),
            offTendencies = TeamFactory.offTendencies(seed),
        )
    }

    /** A team overall from a game team's offense and defense. */
    fun teamOverall(gt: GameTeam): Int = ((gt.offenseRating + gt.defenseRating) / 2.0).roundToInt().coerceIn(40, 99)

    /** How good your team is right now, from its current offense and defense ratings. */
    fun userOverall(c: Career): Int {
        val ts = c.ts(c.userTeamId) ?: return c.userTeam.overall
        if (ts.offense <= 0 || ts.defense <= 0) return ts.rating.takeIf { it > 0 } ?: c.userTeam.overall
        return ((ts.offense + ts.defense) / 2.0).roundToInt().coerceIn(40, 99)
    }

    /** Where a club of this standing usually finishes (1 = best), from today's ladder. */
    fun expectedFinish(c: Career, prestige: Int): Int = 1 + c.teams.count { it.prestige > prestige }

    /** The usual head coach skill at a club of this standing (new hires average this). */
    fun typicalCoach(prestige: Int): Double = 58 + prestige * 0.15

    // ---------- coaching carousel ----------

    /**
     * After the season: every club's finish is recorded, and head coaches retire or get fired for missing the club's
     * expectations (about six or seven openings a year, like the real league). Returns news about the moves.
     */
    fun carousel(c: Career, userLeaving: Boolean = false): List<String> {
        val lg = ensure(c)
        val rng = Random(c.worldSeed * 41 + c.season * 7_919L)
        val finish = SeasonEngine.powerScores(c).map { it.first.id }.withIndex().associate { it.value to it.index + 1 }
        val expected = c.teams.sortedByDescending { it.prestige }.withIndex().associate { it.value.id to it.index + 1 }
        val openings = mutableListOf<String>()
        val news = mutableListOf<String>()
        val bossNews = mutableListOf<String>()
        for (t in c.teams) {
            if (Expansion.isNew(c, t.id)) continue
            val file = lg.clubs[t.id] ?: continue
            val f = finish[t.id] ?: continue
            file.finishes += f
            while (file.finishes.size > 4) file.finishes.removeAt(0)
            if (t.id == c.userTeamId) {
                // As a coordinator, the head coach you work for can retire or be fired too.
                if (c.role != Role.HC && !userLeaving) bossNews += bossCarousel(c, file, f, expected[t.id] ?: 16)
                continue
            }
            file.coachYears++
            val exp = expected[t.id] ?: 16
            seat(file, f, exp)
            val retireChance = 0.02 + (if (file.coachYears >= 10) 0.04 else 0.0)
            when {
                fired(file, f, rng) -> { openings += t.id; news += "${c.info(t.id).club} fired head coach ${file.coachName} after ${plural(file.coachYears, "season")}." }
                rng.nextDouble() < retireChance -> { openings += t.id; news += "${c.info(t.id).club} head coach ${file.coachName} stepped down after ${plural(file.coachYears, "season")}." }
            }
        }
        for (id in openings.sortedByDescending { c.ts(it)?.prestige ?: 0 }) {
            hire(c, lg.clubs[id]!!, c.ts(id)?.prestige ?: 50, rng)
            news += "${c.info(id).club} hired ${lg.clubs[id]!!.coachName} as head coach."
        }
        return bossNews + news.take(12)
    }

    private fun seat(file: ClubFile, finish: Int, exp: Int) {
        file.hotSeat = when {
            finish >= 28 -> file.hotSeat + 2
            finish > exp + 8 || finish >= 24 -> file.hotSeat + 1
            finish <= 12 -> 0
            else -> (file.hotSeat - 1).coerceAtLeast(0)
        }
    }

    /** Owners rarely give up on a coach after one year, but two bad ones usually end it. */
    private fun fired(file: ClubFile, finish: Int, rng: Random): Boolean = when {
        file.coachYears <= 1 -> finish >= 30 && rng.nextDouble() < 0.15
        file.hotSeat >= 3 -> rng.nextDouble() < 0.85
        file.hotSeat == 2 -> rng.nextDouble() < 0.4
        else -> false
    }

    private fun hire(c: Career, file: ClubFile, prestige: Int, rng: Random) {
        file.coach = hireSkill(prestige, rng)
        file.coachName = coachName(c, rng)
        file.coachYears = 0
        file.hotSeat = 0
    }

    /** Your club's head coach when you are a coordinator: he can retire or be fired like any other. You keep your job under the new one. */
    private fun bossCarousel(c: Career, file: ClubFile, f: Int, exp: Int): List<String> {
        val boss = Staff.coach(c, Role.HC) ?: return emptyList()
        val rng = Random(c.worldSeed * 47 + c.season * 7_927L)
        file.coachYears++
        seat(file, f, exp)
        val fired = fired(file, f, rng)
        val retired = !fired && (boss.age >= 72 || rng.nextDouble() < 0.02 + (if (boss.age >= 65) 0.15 else 0.0))
        if (!fired && !retired) return emptyList()
        val club = c.userTeam.club
        val years = file.coachYears
        CoachingTree.bossLeft(c, boss.name, retired)
        hire(c, file, c.ts(c.userTeamId)?.prestige ?: 50, rng)
        val offense = rng.nextBoolean()
        val schemes = Scheme.entries.filter { it.offense == offense }
        c.staff.remove(boss)
        c.staff += Coach(file.coachName, Role.HC, file.coach,
            (file.coach + rng.nextInt(-10, 11)).coerceIn(30, 97), (file.coach + rng.nextInt(-10, 11)).coerceIn(30, 97),
            schemes[rng.nextInt(schemes.size)], 0, rng.nextInt(38, 61), since = c.season + 1)
        val out = if (retired) "$club head coach ${boss.name} retired after ${plural(years, "season")}."
            else "$club fired head coach ${boss.name} after ${plural(years, "season")}."
        return listOf("$out ${file.coachName} is the new head coach, and you stay on as ${c.role.longLabel.lowercase()}.")
    }

    /** A new head coach for the club you just left (or any opening). */
    fun hireCoach(c: Career, teamId: String) {
        val file = ensure(c).clubs.getOrPut(teamId) { newClub(c, teamId) }
        hire(c, file, c.ts(teamId)?.prestige ?: 50, Random(c.worldSeed * 43 + c.season * 31L + teamId.hashCode()))
    }

    private fun hireSkill(prestige: Int, rng: Random) = (typicalCoach(prestige) + RosterGen.gauss(rng) * 8).roundToInt().coerceIn(40, 92)

    /** The real head coach when the career starts; a made-up one if the data pack doesn't name him. */
    private fun newClub(c: Career, teamId: String): ClubFile {
        val rng = Random(c.worldSeed * 37 + teamId.hashCode())
        val prestige = c.ts(teamId)?.prestige ?: c.info(teamId).prestige
        val real = DataPackLoader.headCoach(teamId)?.takeIf { c.history.isEmpty() }
        val years = real?.let { (c.season - it.since).coerceAtLeast(0) } ?: rng.nextInt(0, 6)
        // Coaches who last do it because they're good at it.
        val skill = (hireSkill(prestige, rng) + years.coerceAtMost(8)).coerceAtMost(94)
        return ClubFile(coachName = real?.name ?: coachName(c, rng), coach = skill, coachYears = years)
    }

    /** A club joins the league with these players and a head coach in his first job there. */
    fun foundClub(c: Career, teamId: String, players: List<Player>) {
        ensure(c)
        c.league.clubs[teamId] = newClub(c, teamId).also { it.players = players; it.coachYears = 0 }
    }

    private fun coachName(rng: Random): String {
        val first = Names.first[rng.nextInt(Names.first.size)]
        return "$first ${Names.lastFor(first, rng)}"
    }

    /** A new head coach's name that no active head coach, staff coach or tree coach already has. */
    fun coachName(c: Career, rng: Random): String {
        val taken = HashSet<String>()
        c.league.clubs.values.forEach { taken += it.coachName }
        c.coaches.coaches.forEach { if (!it.retired) taken += it.name }
        c.tree.coaches.forEach { if (it.active) taken += it.name }
        c.staff.forEach { taken += it.name }
        var name = coachName(rng)
        var guard = 0
        while (name in taken && guard++ < 50) name = coachName(rng)
        return name
    }

    // ---------- the offseason ----------

    /** Right after the season: players hang it up around the league. Returns the notable names from other clubs. */
    fun retirements(c: Career): List<String> {
        val lg = ensure(c)
        val out = mutableListOf<Pair<Int, String>>()
        for ((id, file) in lg.clubs) {
            if (id == c.userTeamId) continue
            file.players = file.players.filter { p ->
                val gone = retires(c, p)
                if (gone) CapMoves.retired(c, id, p)
                if (gone) Honors.playerRetired(c, id, p)?.let { line -> if (p.overall >= 85) out += 200 to line }
                if (gone && p.overall >= 80) out += p.overall to "${c.info(id).club} ${p.position.label} ${p.name} retired at ${p.age} after ${plural(p.exp + 1, "season")}."
                !gone
            }
        }
        lg.freeAgents = lg.freeAgents.filterNot { retires(c, it) }
        return out.sortedByDescending { it.first }.take(4).map { it.second }
    }

    fun retires(c: Career, p: Player): Boolean =
        Random(RosterGen.mix(c.worldSeed + c.season * 13L, (p.name + p.position.name).hashCode().toLong())).nextDouble() < Aging.retireChance(p)

    /** Just before the new season: everyone is a year older (and better or worse), and every club cuts down to 53. */
    fun advance(c: Career) {
        val lg = ensure(c)
        val pool = mutableListOf<Player>()
        // Good staffs make players better, bad ones waste them: measured against the rest of the league, so it evens out overall.
        val typical = lg.clubs.filterKeys { it != c.userTeamId }.values.map { it.coach }.average()
        for ((id, file) in lg.clubs) {
            if (id == c.userTeamId) continue
            val rng = Random(RosterGen.mix(c.worldSeed xor id.hashCode().toLong(), c.season * 2_003L + 17))
            val dev = (file.coach - typical) / 11.0 - 0.35 + smarts(c, id) * 0.9
            // This season's growth counts first, then the offseason's.
            val now = (if (file.grownIn) file.players else roster(c, id, Development.weeksFor(c, id))).zip(file.players) { a, b -> b.copy(ratings = a.ratings) }
            val grown = (if (now.size == file.players.size) now else file.players).map { if (it.id in c.office.aged) it else grow(it, dev, rng) }
            file.grownIn = false
            val kept = bestRoster(grown)
            val ids = kept.map { it.id }.toSet()
            file.players = kept
            pool += grown.filter { it.id !in ids }.map { it.copy(formerClub = id) }
        }
        val rng = Random(c.worldSeed * 61 + c.season * 3L)
        lg.freeAgents = (lg.freeAgents.map { (if (it.id in c.office.aged) it else grow(it, -0.3, rng)).copy(injuryWeeks = 0) } + pool.map { FrontOffice.unsigned(it) })
            .filter { it.exp < 2 || it.overall >= 58 }.sortedByDescending { keepValue(it) }.take(MAX_FREE_AGENTS)
        for ((id, file) in lg.clubs) if (id != c.userTeamId) FrontOffice.fillHoles(c, id, file)
        Waivers.cutdownWire(c, pool)
        c.office.aged.clear()
        lg.season = c.season + 1
    }

    private const val MAX_FREE_AGENTS = 420

    /** One offseason of aging: growth toward potential, or decline past his prime, nudged by the coaching. */
    fun grow(p: Player, coachDev: Double, rng: Random): Player {
        val change = Aging.offseasonChange(p, rng)
        val whole = coachDev.toInt() + if (rng.nextDouble() < kotlin.math.abs(coachDev % 1.0)) (if (coachDev > 0) 1 else -1) else 0
        val coached = if (change < 0) change + whole.coerceIn(-1, 1) else (change + whole).coerceIn(0, (p.potential - p.overall).coerceAtLeast(0))
        val r = if (coached == 0) p.ratings else RosterGen.shift(p.ratings, p.position, coached)
        val older = p.copy(ratings = r, age = p.age + 1, exp = p.exp + 1, devTraitRevealed = p.devTraitRevealed || p.exp >= 2)
        // A player past his prime isn't getting back to what he was.
        return if (coached < 0) older.copy(potential = older.overall) else older
    }

    /** When you leave a club, the roster you built stays there and the club hires a new head coach. */
    fun userLeft(c: Career, teamId: String, roster: List<Player>, newHeadCoach: Boolean = true) {
        val lg = ensure(c)
        val file = lg.clubs.getOrPut(teamId) { newClub(c, teamId) }
        file.players = roster.map { it.copy(id = lg.nextId++, energy = 100, injuryWeeks = 0, startStreak = 0, morale = Morale.NEUTRAL, reserve = false) }
        file.grownIn = true
        // A coordinator leaving does not take the head coach's job with him.
        if (newHeadCoach) hireCoach(c, teamId)
    }

    /** When you take over a club, its roster becomes yours (see [Career.roster]). */
    fun userArrived(c: Career, teamId: String) {
        c.league.clubs[teamId]?.players = emptyList()
    }

    /** Best players at a position on a club's roster, best first. */
    fun at(players: List<Player>, pos: Position) = players.filter { it.position == pos }.sortedByDescending { it.overall }
}
