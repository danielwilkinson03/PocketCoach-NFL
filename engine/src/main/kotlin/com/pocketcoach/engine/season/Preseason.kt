package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.sim.CrowdSetup
import com.pocketcoach.engine.sim.GameSetup
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.GameTeam
import com.pocketcoach.engine.sim.PlayMode
import com.pocketcoach.engine.sim.StarterPlan
import com.pocketcoach.engine.sim.TeamFactory
import com.pocketcoach.engine.sim.TeamSide
import com.pocketcoach.engine.sim.Weather
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/** Everything the summer keeps: this year's preseason games, the Hard Knocks show and which clubs it has followed. */
@Serializable
class SummerCampState(
    var preseason: PreseasonState? = null,
    var show: HardKnocksShow? = null,
    /** Clubs the show followed in this career, by summer. */
    val pastShows: MutableMap<Int, String> = mutableMapOf(),
)

/** One preseason game: who, where, how the starters are used, and what came out of it. */
@Serializable
class PreseasonGame(
    val opponentId: String,
    val home: Boolean,
    val date: String,
    val seed: Long,
    var plan: StarterPlan,
    /** Players you keep out of this game altogether. */
    val heldOut: MutableSet<Int> = mutableSetOf(),
    /** Players who go in first when the starters come out. */
    val longLook: MutableSet<Int> = mutableSetOf(),
    var live: CampLive? = null,
    var played: Boolean = false,
    /** Never played (it could not be simulated). */
    var calledOff: Boolean = false,
    var staffRan: Boolean = false,
    var us: Int = 0,
    var them: Int = 0,
    /** Film grade, snaps and stat line by player id. */
    val grades: MutableMap<Int, Int> = mutableMapOf(),
    val snaps: MutableMap<Int, Int> = mutableMapOf(),
    val lines: MutableMap<Int, String> = mutableMapOf(),
    val hurt: MutableList<Int> = mutableListOf(),
)

@Serializable
class PreseasonState(
    /** The season these games come before. */
    val season: Int,
    val games: MutableList<PreseasonGame>,
    /** Who was in camp when it started (later signings had no chance to play). */
    val inCamp: Set<Int>,
    var finished: Boolean = false,
    /** What the staff took from the preseason. */
    val report: MutableList<String> = mutableListOf(),
)

/** How a player's preseason went. */
class PreseasonLook(val snaps: Int, val grade: Int?, val line: String) {
    /** 1 = helped himself, -1 = hurt his chances, 0 = neither (or not enough snaps to tell). */
    val stock: Int get() = when {
        grade == null || snaps < Preseason.MIN_SNAPS -> 0
        grade >= 70 -> 1
        grade < 52 -> -1
        else -> 0
    }
    val label: String get() = when {
        snaps == 0 -> "hasn't played"
        stock > 0 -> "stock up"
        stock < 0 -> "stock down"
        else -> "holding steady"
    }
}

/**
 * Three real preseason games between training camp and the cut to 53. The starters play as long as the head coach
 * decides: injuries are real and carry into the season, but starters who never play open the season rusty. The rest of
 * the night belongs to the players fighting for the last roster spots: enough good snaps show a player's development
 * trait and can make a young one better. Results don't count, and a tie stays a tie.
 */
object Preseason {
    const val GAMES = 3
    /** Snaps before a player's grade says something about him. */
    const val MIN_SNAPS = 12
    /** Snaps over the preseason that keep a starter sharp. */
    const val SHARP_SNAPS = 10
    /** Snaps that show the staff what kind of developer a player is. */
    const val REVEAL_SNAPS = 40
    /** Energy a rusty starter opens the season with (100 = fresh). */
    const val RUSTY_ENERGY = 78
    private const val CAMP_BODY = 61_000_000

    /** What most head coaches do: a series, then the dress rehearsal, then nobody who matters plays. */
    val STAFF_PLAN = listOf(StarterPlan.SERIES, StarterPlan.QUARTER, StarterPlan.SIT)

    fun state(c: Career): PreseasonState? = c.summerCamp.preseason?.takeIf { it.season == c.season + 1 && c.phase == SeasonPhase.OFFSEASON }

    fun nextGame(c: Career): PreseasonGame? = state(c)?.games?.firstOrNull { !it.played }

    /** Camp is over: draw up the three games. */
    fun open(c: Career) {
        val season = c.season + 1
        val rng = Random(c.worldSeed * 131 + season * 6_151L)
        val me = c.userTeam
        val conf = me.division.substringBefore(' ')
        // Mostly clubs from the other conference, never your own division: you'll see those soon enough.
        val pool = c.teams.map { c.info(it.id) }.filter { it.id != me.id && it.division != me.division }.shuffled(rng)
        val far = pool.filter { it.division.substringBefore(' ') != conf }
        val near = pool.filter { it.division.substringBefore(' ') == conf }
        val opponents = (far.take(2) + near.take(1) + far.drop(2)).take(GAMES).shuffled(rng)
        // The conference that hosts nine season games hosts one of these, the other hosts two.
        val nineAtHome = (conf == "AFC") == (season % 2 != 0)
        val homes = (if (nineAtHome) listOf(true, false, false) else listOf(true, true, false)).shuffled(rng)
        val opener = Schedule.openingSunday(season)
        val games = opponents.mapIndexed { i, o ->
            PreseasonGame(o.id, homes[i], opener.minusDays(29L - 7L * i).toString(), rng.nextLong(), STAFF_PLAN[i])
        }.toMutableList()
        c.summerCamp.preseason = PreseasonState(season, games, c.roster.map { it.id }.toSet())
        c.news.add(0, "Preseason: " + games.joinToString(", ") { "${if (it.home) "vs" else "at"} ${c.info(it.opponentId).nickname}" } + ".")
    }

    // ---------- your choices ----------

    /** Only the head coach decides how long the starters play. */
    fun setsPlan(c: Career) = c.role == Role.HC

    fun setPlan(c: Career, plan: StarterPlan) { if (setsPlan(c)) nextGame(c)?.takeIf { it.live == null }?.plan = plan }

    /** Stars you may want to keep out of harm's way: your quarterback, then your best players. */
    fun stars(c: Career): List<Player> {
        val mine = c.roster.filter { it.available && FrontOffice.ownsPosition(c.role, it.position) && it.position != Position.K && it.position != Position.P }
        val qb = mine.filter { it.position == Position.QB }.maxByOrNull { it.overall }
        return listOfNotNull(qb) + mine.filter { it.position != Position.QB }.sortedByDescending { it.overall }.take(if (qb != null) 5 else 6)
    }

    /** The last few who would make the 53 today and the first few who wouldn't. True = in. */
    fun bubble(c: Career, each: Int = 5): List<Pair<Player, Boolean>> {
        val active = FrontOffice.active(c)
        val kept = League.bestRoster(active).map { it.id }.toSet()
        val mine = active.filter { !it.injured && FrontOffice.ownsPosition(c.role, it.position) && it.position != Position.K && it.position != Position.P }
        val starters = Position.entries.flatMap { pos -> active.filter { it.position == pos }.sortedByDescending { it.overall }.take(RosterGen.startersAt(pos)) }.map { it.id }.toSet()
        val (ins, outs) = mine.partition { it.id in kept }
        return ins.filter { it.id !in starters }.sortedBy { League.keepValue(it) }.take(each).reversed().map { it to true } +
            outs.sortedByDescending { League.keepValue(it) }.take(each).map { it to false }
    }

    fun toggleHoldOut(c: Career, id: Int) = toggle(c, id) { it.heldOut }
    fun toggleLongLook(c: Career, id: Int) = toggle(c, id) { it.longLook }

    private fun toggle(c: Career, id: Int, set: (PreseasonGame) -> MutableSet<Int>) {
        val g = nextGame(c)?.takeIf { it.live == null } ?: return
        val p = c.roster.firstOrNull { it.id == id } ?: return
        if (!FrontOffice.ownsPosition(c.role, p.position)) return
        if (!set(g).remove(id)) set(g).add(id)
    }

    // ---------- the game ----------

    fun setup(c: Career, g: PreseasonGame, mode: PlayMode, callsOffense: Boolean, callsDefense: Boolean): GameSetup {
        val info = c.userTeam
        val dressed = c.roster.filter { !it.injured && !it.reserve && it.id !in g.heldOut }.map { it.copy(energy = 100, suspendedGames = 0) }.toMutableList()
        val rng = Random(g.seed + 77)
        for (pos in Position.entries) {
            // Too few left at a position: someone you held out plays after all, then a camp body fills in.
            val need = max(if (pos == Position.QB) 2 else 1, RosterGen.startersAt(pos))
            fun have() = dressed.count { it.position == pos }
            c.roster.filter { it.position == pos && it.id in g.heldOut && !it.injured && !it.reserve }.sortedBy { it.overall }
                .take((need - have()).coerceAtLeast(0)).forEach { dressed += it.copy(energy = 100, suspendedGames = 0) }
            for (k in have() until need) dressed += RosterGen.player(CAMP_BODY + pos.ordinal * 10 + k, pos, 56, rng)
        }
        val depth = TeamFactory.bestDepth(dressed).mapValues { it.value.toMutableList() }.toMutableMap()
        CampGame.honorBattles(c, depth)
        for ((pos, order) in depth) {
            val n = RosterGen.startersAt(pos)
            val look = order.drop(n).filter { it in g.longLook }
            if (look.isNotEmpty()) depth[pos] = (order.take(n) + look + order.drop(n).filter { it !in look }).toMutableList()
        }
        val seed = TeamFactory.teamSeed(c.worldSeed, info.id, c.season)
        val mine = GameTeam(info, dressed, depth, Staff.offenseCalling(c), Staff.defenseCalling(c), TeamFactory.defTendencies(seed), TeamFactory.offTendencies(seed))
        mine.starterPlan = g.plan
        mine.injuryFactor = Facilities.gameInjuryFactor(c)
        val theirs = campRoster(League.gameTeam(c, g.opponentId, Development.weeksFor(c, g.opponentId)), dressed, rng)
        theirs.starterPlan = STAFF_PLAN[(state(c)?.games?.indexOf(g) ?: 1).coerceIn(0, GAMES - 1)]
        val host = if (g.home) info else theirs.info
        val guest = if (g.home) theirs.info else info
        val venue = DataPackLoader.venue(host.stadium, host.city)
        val wx = Weather.forGame(venue, host.state, g.date, "${g.date}T23:00Z", g.seed, guest.state,
            DataPackLoader.venue(guest.stadium, guest.city)?.elevationFt ?: 0)
        return GameSetup(
            home = if (g.home) mine else theirs,
            away = if (g.home) theirs else mine,
            userSide = if (g.home) TeamSide.HOME else TeamSide.AWAY,
            userCallsOffense = callsOffense,
            userCallsDefense = callsDefense,
            userBigDecisions = c.role == Role.HC && (callsOffense || callsDefense),
            mode = mode,
            seed = g.seed,
            adviceQuality = if (c.settings.advice) Staff.adviceQuality(c) else 0,
            conditions = wx,
            crowd = CrowdSetup(base = 30),
            scouting = false,
            customPlays = c.customPlays,
            injuries = true,
            preseason = true,
        )
    }

    /** The other club has a full camp roster in August too: as deep as yours, with the same kind of players at the bottom. */
    private fun campRoster(gt: GameTeam, mine: List<Player>, rng: Random): GameTeam {
        val players = gt.players.toMutableList()
        for (pos in Position.entries) {
            val ours = mine.filter { it.position == pos }.map { it.overall }.sortedDescending()
            for (k in players.count { it.position == pos } until ours.size) players += RosterGen.player(CAMP_BODY + 10_000 + pos.ordinal * 100 + k, pos, ours[k], rng)
        }
        return GameTeam(gt.info, players, TeamFactory.bestDepth(players), gt.offenseCoach, gt.defenseCoach, gt.defTendencies, gt.offTendencies)
    }

    fun start(c: Career, mode: PlayMode, callsOffense: Boolean, callsDefense: Boolean): GameSim? {
        val g = nextGame(c) ?: return null
        g.live = CampLive(mode, callsOffense, callsDefense)
        return GameSim(setup(c, g, mode, callsOffense, callsDefense))
    }

    /** Rebuild the preseason game in progress, or null if there is none. */
    fun resume(c: Career): GameSim? {
        if (c.offseasonStep != OffseasonStep.PRESEASON) return null
        val g = nextGame(c) ?: return null
        val live = g.live ?: return null
        val sim = if (live.rules != GameSim.RULES_VERSION) null
            else runCatching { GameSim.replay(setup(c, g, live.mode, live.callsOffense, live.callsDefense), live.actions) }.getOrNull()
        if (sim == null) g.live = null
        return sim
    }

    fun record(c: Career, sim: GameSim) {
        val live = nextGame(c)?.live ?: return
        live.actions.clear()
        live.actions += sim.actions
    }

    fun abandon(c: Career) { nextGame(c)?.live = null }

    /** The staff coach the next game. One that can't be played is called off, so the summer always goes on. */
    fun simByStaff(c: Career) {
        val g = nextGame(c) ?: return
        g.live = null
        val sim = runCatching { GameSim(setup(c, g, PlayMode.QUICK_SIM, false, false)).also { it.simToEnd() } }.getOrNull()
        if (sim != null) finishGame(c, sim, staffRan = true)
        else {
            g.played = true; g.calledOff = true
            c.news.add(0, "The preseason game against ${c.info(g.opponentId).club} was called off.")
        }
    }

    /** Write a finished game into the books: score, grades, injuries, and a week of healing for everyone else. */
    fun finishGame(c: Career, sim: GameSim, staffRan: Boolean = false) {
        val g = nextGame(c) ?: return
        if (!sim.isOver || !sim.setup.preseason || sim.setup.seed != g.seed) return
        val side = sim.userSide
        val team = sim.team(side)
        g.live = null
        g.played = true
        g.staffRan = staffRan
        g.us = sim.score(side); g.them = sim.score(side.other())
        val ids = c.roster.map { it.id }.toSet()
        sim.filmGrades().forEach { (id, f) -> if (id in ids) g.grades[id] = f.grade }
        for (p in c.roster) {
            team.snaps(p.id).takeIf { it > 0 }?.let { g.snaps[p.id] = it }
            sim.playerStats[p.id]?.let { l -> CampGame.line(p.position, l).takeIf { it != "no stats" && !it.startsWith("0 tackles") }?.let { g.lines[p.id] = it } }
        }
        val hurt = Injuries.afterGame(c, sim, emptySet())
        g.hurt += hurt
        aWeekPasses(c, hurt)
        val opp = c.info(g.opponentId)
        val star = c.roster.filter { (g.snaps[it.id] ?: 0) >= MIN_SNAPS && it.id in g.lines && it.exp <= 2 }.maxByOrNull { g.grades[it.id] ?: 0 }
        c.news.add(0, "Preseason: ${result(g)} ${if (g.home) "vs" else "at"} ${opp.club}." +
            (star?.let { " ${it.position.label} ${it.name} stood out (${g.lines[it.id]})." } ?: ""))
        HardKnocks.afterGame(c, state(c)!!.games.indexOf(g))
    }

    fun result(g: PreseasonGame): String = if (g.calledOff) "Called off" else "${if (g.us > g.them) "W" else if (g.us < g.them) "L" else "T"} ${g.us}-${g.them}"

    fun record(s: PreseasonState): String {
        val done = s.games.filter { it.played && !it.calledOff }
        val ties = done.count { it.us == it.them }
        return "${done.count { it.us > it.them }}-${done.count { it.us < it.them }}" + if (ties > 0) "-$ties" else ""
    }

    private fun aWeekPasses(c: Career, except: Set<Int> = emptySet()) {
        c.roster.replaceAll { p ->
            if (p.injuryWeeks <= 0 || p.id in except) p.copy(knock = false)
            else (p.injuryWeeks - 1).let { w -> p.copy(injuryWeeks = w, injuryType = if (w == 0) null else p.injuryType, knock = false) }
        }
    }

    // ---------- what it told you ----------

    /** A player's whole preseason so far (last summer's is gone once the season starts). */
    fun look(c: Career, id: Int): PreseasonLook? {
        val games = state(c)?.games?.filter { it.played && !it.calledOff }.orEmpty()
        if (games.isEmpty()) return null
        val snaps = games.sumOf { it.snaps[id] ?: 0 }
        val graded = games.filter { id in it.grades }
        val weight = graded.sumOf { it.snaps[id] ?: 1 }
        val grade = if (weight == 0) null else (graded.sumOf { it.grades[id]!! * (it.snaps[id] ?: 1) }.toDouble() / weight).roundToInt()
        val best = graded.filter { id in it.lines }.maxByOrNull { it.grades[id]!! }?.lines?.get(id).orEmpty()
        return PreseasonLook(snaps, grade, best)
    }

    /** One line for the cut list: "Preseason 74 grade, 58 snaps, stock up", or null when there is nothing to say. */
    fun cutLine(c: Career, id: Int): String? = look(c, id)?.let { l ->
        if (l.snaps == 0) "Preseason: didn't play" else "Preseason: " + (l.grade?.let { "$it grade, " } ?: "") + "${plural(l.snaps, "snap")}, ${l.label}"
    }

    /** The preseason is over (the staff coach any game you skipped): traits show, and the best young players take a step. */
    fun finish(c: Career) {
        val s = state(c) ?: return
        while (s.games.any { !it.played }) simByStaff(c)
        if (s.finished) return
        s.finished = true
        val looks = c.roster.associate { it.id to look(c, it.id) }
        val risers = c.roster.filter { p -> p.exp <= 2 && p.potential > p.overall && (looks[p.id]?.let { it.snaps >= REVEAL_SNAPS && (it.grade ?: 0) >= 70 } == true) }
            .sortedByDescending { looks[it.id]?.grade ?: 0 }.take(3).map { it.id }.toSet()
        c.roster.replaceAll { p ->
            val shown = (looks[p.id]?.snaps ?: 0) >= REVEAL_SNAPS
            p.copy(devTraitRevealed = p.devTraitRevealed || shown, ratings = if (p.id in risers) SeasonEngine.boost(p.ratings, p.position, 1) else p.ratings)
        }
        c.roster.filter { it.id in risers }.forEach { s.report += "${it.position.label} ${it.name} played his way to a step forward (now ${it.overall})." }
        c.roster.filter { it.id !in risers && looks[it.id]?.stock == -1 && it.overall < 72 }.minByOrNull { looks[it.id]?.grade ?: 99 }
            ?.let { s.report += "${it.position.label} ${it.name} didn't help his case (${looks[it.id]?.grade} grade)." }
        c.roster.filter { it.injuryWeeks > 2 }.sortedByDescending { it.overall }.take(2)
            .forEach { s.report += "${it.position.label} ${it.name} is hurt: ${Injuries.typeLabel(it).lowercase()}." }
        val rusty = rustyStarters(c).size
        if (rusty >= 5) s.report += "$rusty starters barely played, so expect some rust in week 1."
        News.yourTeam(c, "${c.userTeam.club} wrap up the preseason ${record(s)}", s.report.joinToString(" ").ifEmpty { "No surprises. On to the cut to 53." })
    }

    /** Healthy starters who were in camp and hardly played. */
    fun rustyStarters(c: Career): List<Player> {
        val s = c.summerCamp.preseason ?: return emptyList()
        val games = s.games.filter { it.played && !it.calledOff }
        if (games.size < GAMES) return emptyList()
        val byPos = c.roster.filter { !it.reserve && !it.injured }.groupBy { it.position }
        return byPos.filterKeys { it != Position.K && it != Position.P }.flatMap { (pos, list) ->
            list.sortedByDescending { it.overall }.take(RosterGen.startersAt(pos)).filter { p -> p.id in s.inCamp && games.sumOf { it.snaps[p.id] ?: 0 } < SHARP_SNAPS }
        }
    }

    /** Before the staff's cuts: a good player who will miss more than a month goes on injured reserve instead of taking a spot. */
    fun staffReserve(c: Career) {
        for (p in c.roster.filter { !it.reserve && it.injuryWeeks >= 6 && it.overall >= 68 }) {
            if (FrontOffice.toReserve(c, p.id) == null) c.news.add(0, "${p.position.label} ${p.name} goes on injured reserve.")
        }
    }

    /** The first week of the season: one more week of healing since the last game, and the rust shows. */
    fun openingDay(c: Career) {
        val s = c.summerCamp.preseason?.takeIf { it.season == c.season } ?: return
        aWeekPasses(c)
        val rusty = rustyStarters(c).map { it.id }.toSet()
        if (rusty.isNotEmpty()) c.roster.replaceAll { if (it.id in rusty) it.copy(energy = minOf(it.energy, RUSTY_ENERGY)) else it }
        if (rusty.size >= 5) c.news.add(0, "${rusty.size} starters hardly played in the preseason. The staff expect some rust in week 1.")
        WeekPlanner.bestLineupIfStarterHurt(c)
        SeasonEngine.refreshUserRatings(c)
        // The details have done their job: keep the save small.
        s.games.forEach { it.grades.clear(); it.snaps.clear(); it.lines.clear(); it.heldOut.clear(); it.longLook.clear() }
    }
}
