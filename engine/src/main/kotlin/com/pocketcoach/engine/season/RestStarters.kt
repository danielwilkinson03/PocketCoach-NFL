package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.sim.GameTeam
import kotlin.random.Random

/** What the last week can still change for each club. */
object SeedLocks {
    /** More last-week games than this in a conference and the outcomes are sampled instead of all being tried. */
    private const val TRY_ALL = 9

    /**
     * Plays out every way the last week's games can go in each conference (the other conference's results change
     * at random, since they only matter for deep tiebreakers) and notes the clubs that finish in the same seed every time.
     * Ties are left out, as in the real "locked in" lists.
     */
    fun ensure(c: Career): GameWeekState {
        val s = GameWeek.state(c)
        if (s.locksReady || c.phase != SeasonPhase.REGULAR || c.week != c.regularWeeks) return s
        val done = c.schedule.filter { it.played && it.week < c.regularWeeks }
        val left = c.schedule.filter { it.week == c.regularWeeks }
        val rng = Random(c.worldSeed * 41 + c.season * 353L)
        for (conf in Postseason.CONFERENCES) {
            val own = left.filter { c.info(it.homeId).conference == conf || c.info(it.awayId).conference == conf }
            val runs = 1 shl own.size.coerceAtMost(TRY_ALL)
            val seeds = HashMap<String, MutableSet<Int>>()
            for (run in 0 until runs) {
                val games = done + left.map { g ->
                    val i = own.indexOf(g)
                    val homeWins = if (i in 0 until TRY_ALL) (run shr i) and 1 == 1 else rng.nextBoolean()
                    val lose = rng.nextInt(3, 28)
                    val win = lose + rng.nextInt(1, 25)
                    ScheduledGame(g.week, g.homeId, g.awayId, g.division, homeScore = if (homeWins) win else lose, awayScore = if (homeWins) lose else win)
                }
                TieBreakers.conference(c, conf, games).table.forEachIndexed { i, t ->
                    seeds.getOrPut(t.id) { mutableSetOf() } += if (i < Postseason.FIELD) i + 1 else 0
                }
            }
            for ((id, all) in seeds) if (all.size == 1) { if (all.first() == 0) s.out += id else s.locked[id] = all.first() }
        }
        s.locksReady = true
        return s
    }
}

/**
 * Resting starters in the last week, once your playoff seed can't change. Players who sit take no hits and get their
 * energy back, but they come back a step rusty, the backups may lose the game, and the other side takes it as an insult.
 * Computer clubs with nothing to play for do the same.
 */
object RestStarters {
    /** Sit at least this many and the opponent takes it personally. */
    const val INSULT = 5
    const val RUST = 0.985
    /** After a first-round bye it has been three weeks. */
    const val LONG_RUST = 0.97
    /** Scoreboard points the quarterback and any other starter are worth over the next man up. */
    private const val QB_POINTS = 3.0
    private const val STARTER_POINTS = 0.3
    private const val RUSTY_CLUB_POINTS = 1.0

    fun weekStart(c: Career) {
        val s = SeedLocks.ensure(c)
        for ((id, seed) in s.locked) {
            if (id == c.userTeamId) continue
            val chance = if (seed == 1) 0.9 else 0.65
            if (Random(c.worldSeed * 53 + c.season * 211L + id.hashCode()).nextDouble() < chance) s.resting += id
        }
        val seed = s.locked[c.userTeamId] ?: return
        if (c.role != Role.HC) {
            // The head coach rests the stars on the side of the ball you don't run.
            s.sitting += starsOf(c).filter { p -> !WeekPlanner.controlsPosition(c.role, p.position) }.map { it.id }
        }
        c.news.add(0, "You're locked in as the No. $seed seed. Decide whether to rest your starters this week.")
    }

    /** Your locked seed when resting starters is on the table this week, else 0. */
    fun offered(c: Career): Int =
        if (c.phase == SeasonPhase.REGULAR && c.week == c.regularWeeks && c.userGameThisWeek() != null) SeedLocks.ensure(c).locked[c.userTeamId] ?: 0 else 0

    // ---------- who can sit ----------

    /**
     * Starters who can sit: a 53-man roster doesn't have a backup for everyone, so at most about half of each position's
     * starters rest (always the best ones), and never so many that the position can't line up. Kickers play.
     */
    private fun sitters(order: (Position) -> List<Player>): List<Player> {
        val out = mutableListOf<Player>()
        for (pos in Position.entries) {
            if (pos.side == Side.SPECIAL) continue
            val n = RosterGen.startersAt(pos)
            val healthy = order(pos).filter { it.id !in out.map { o -> o.id } }
            val spare = (healthy.size - n).coerceIn(0, (n + 1) / 2)
            out += healthy.take(n).filter { it.position == pos }.sortedByDescending { it.overall }.take(spare)
        }
        return out
    }

    private fun canPlay(c: Career, p: Player) = p.available && (!p.injured || Injuries.playsThisWeek(c, p))

    /** Your starters who could sit this week. */
    fun candidates(c: Career): List<Player> = sitters { pos -> WeekPlanner.ordered(c, pos).filter { canPlay(c, it) } }

    /** The quarterback and the six best of the rest. */
    private fun starsOf(c: Career): List<Player> = candidates(c).let { l ->
        l.filter { it.position == Position.QB } + l.filter { it.position != Position.QB }.sortedByDescending { it.overall }.take(6)
    }

    enum class Plan(val label: String) { NOBODY("Play everyone"), STARS("Rest the stars"), EVERYONE("Rest all we can") }

    fun choose(c: Career, plan: Plan) {
        if (offered(c) == 0 || c.liveGame != null) return
        val s = GameWeek.state(c)
        s.sitting.removeAll { id -> c.roster.firstOrNull { it.id == id }?.let { WeekPlanner.controlsPosition(c.role, it.position) } ?: true }
        val pick = when (plan) { Plan.NOBODY -> emptyList(); Plan.STARS -> starsOf(c); Plan.EVERYONE -> candidates(c) }
        s.sitting += pick.filter { WeekPlanner.controlsPosition(c.role, it.position) }.map { it.id }
        s.restDecided = true
    }

    fun toggle(c: Career, playerId: Int) {
        if (offered(c) == 0 || c.liveGame != null) return
        val s = GameWeek.state(c)
        val p = candidates(c).firstOrNull { it.id == playerId } ?: return
        if (!WeekPlanner.controlsPosition(c.role, p.position)) return
        if (!s.sitting.remove(playerId)) s.sitting += playerId
        s.restDecided = true
    }

    /** The staff's call when you sim past the week without making it. */
    fun staffDecides(c: Career) {
        if (offered(c) > 0 && !GameWeek.state(c).restDecided) choose(c, Plan.STARS)
    }

    /**
     * Your players sitting out the last week's game. Checked against today's roster and depth chart, so a signing, an
     * injury or a new backup in the lineup never leaves a position short.
     */
    fun sitting(c: Career): Set<Int> {
        if (offered(c) == 0) return emptySet()
        val s = c.gameWeek.sitting
        return if (s.isEmpty()) s else candidates(c).map { it.id }.filter { it in s }.toSet()
    }

    // ---------- the game ----------

    private fun points(l: List<Player>, side: Side) = l.filter { it.position.side == side }.sumOf { if (it.position == Position.QB) QB_POINTS else STARTER_POINTS }

    /**
     * Points a club gives up on [side] of the ball this week by resting starters or bringing back rusty ones.
     * [g] keeps it out of projections of other weeks.
     */
    fun cost(c: Career, id: String, g: ScheduledGame, side: Side): Double {
        if (c.gameWeek.season != c.season || g.week != c.week) return 0.0
        if (g.week == c.regularWeeks) return when (id) {
            c.userTeamId -> sitting(c).let { ids -> points(c.roster.filter { it.id in ids }, side) }
            in c.gameWeek.resting -> points(clubSitters(SeasonEngine.computerTeam(c, id)), side)
            else -> 0.0
        }
        val rusty = if (id == c.userTeamId) c.gameWeek.rusty.size >= INSULT else rustyClub(c, id, g)
        return if (rusty) RUSTY_CLUB_POINTS / 2 else 0.0
    }

    private fun clubSitters(t: GameTeam) = sitters { pos -> t.depthOrder(pos).filter { !it.injured && it.available } }

    /** The first game after a computer club rested its starters. */
    private fun rustyClub(c: Career, id: String, g: ScheduledGame) = id in c.gameWeek.resting && g.week > c.regularWeeks &&
        c.schedule.none { it.involves(id) && it.week > c.regularWeeks && it.week < g.week }

    /** A computer club's players for this week's game, without anyone resting, and rusty if they just did. */
    fun clubPlayers(c: Career, t: GameTeam, players: List<Player>): List<Player> {
        val id = t.info.id
        if (c.gameWeek.season != c.season || id !in c.gameWeek.resting) return players
        val g = c.schedule.firstOrNull { it.week == c.week && it.involves(id) } ?: return players
        val byPos = GameTeam(t.info, players, com.pocketcoach.engine.sim.TeamFactory.bestDepth(players), t.offenseCoach, t.defenseCoach, t.defTendencies, t.offTendencies)
        val sat = clubSitters(byPos).map { it.id }.toSet()
        return when {
            g.week == c.regularWeeks -> players.filter { it.id !in sat }
            rustyClub(c, id, g) -> players.map { if (it.id in sat) rust(c, id, g, it) else it }
            else -> players
        }
    }

    private fun rust(c: Career, id: String, g: ScheduledGame, p: Player): Player {
        val shape = if ((TravelRest.daysRest(c, id, g) ?: 7) >= 13) LONG_RUST else RUST
        return Injuries.hurtCopy(p, shape).copy(injuryWeeks = p.injuryWeeks)
    }

    /** Your game-day roster: nobody who is resting, and players who rested last time a step slow. */
    fun userPlayers(c: Career, players: List<Player>): List<Player> {
        val g = c.userGameThisWeek() ?: return players
        val sat = sitting(c)
        val rusty = if (c.gameWeek.season == c.season) c.gameWeek.rusty else emptySet()
        if (sat.isEmpty() && rusty.isEmpty()) return players
        return players.filter { it.id !in sat }.map { if (it.id in rusty) rust(c, c.userTeamId, g, it) else it }
    }

    /** Your opponent is fired up because you sent out the backups. */
    fun insulted(c: Career): Boolean = sitting(c).size >= INSULT

    /** Will this week's opponent rest its starters? */
    fun opponentRests(c: Career): Boolean {
        if (c.phase != SeasonPhase.REGULAR || c.week != c.regularWeeks) return false
        val opp = c.userGameThisWeek()?.opponentOf(c.userTeamId) ?: return false
        return SeedLocks.ensure(c).resting.contains(opp)
    }

    /** After your game: those who sat are rusty, those who played have shaken it off. */
    fun afterGame(c: Career, satOut: Set<Int>) {
        val s = GameWeek.state(c)
        s.rusty.clear()
        s.rusty += satOut
    }
}
