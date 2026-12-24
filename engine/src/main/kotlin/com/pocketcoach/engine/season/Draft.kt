package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.CompactPlayers
import com.pocketcoach.engine.sim.GameRules
import com.pocketcoach.engine.sim.TeamFactory
import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.random.Random

/** One pick made on draft weekend. [prospect] is his place in [DraftState.prospects]. */
@Serializable
class DraftSelection(val overall: Int, val round: Int, val teamId: String, val prospect: Int)

/** This year's draft class, what your scouts know about it, and the picks as they come in. */
@Serializable
class DraftState(
    /** The season the class will be rookies (0 = not built yet). */
    var season: Int = 0,
    /** The class in the media's order: number 1 on the consensus board first. A prospect's id is his place here. */
    @Serializable(with = CompactPlayers::class)
    var prospects: List<Player> = emptyList(),
    /** How well your scouts know each prospect, 0 (tape only) to 3 (everything). */
    val scouted: MutableMap<Int, Int> = mutableMapOf(),
    /** Your own draft board, best first. */
    val board: MutableList<Int> = mutableListOf(),
    /** Scouting trips left this week. */
    var points: Int = 0,
    val selections: MutableList<DraftSelection> = mutableListOf(),
    var started: Boolean = false,
    var done: Boolean = false,
    /** The scouting combine has been held. */
    var combine: Boolean = false,
    /** One line about each of your picks from past drafts, newest first. */
    val past: MutableList<String> = mutableListOf(),
    /** The order of a round, set once the season is over (empty until then). */
    var order: List<String> = emptyList(),
)

/** What your scouts say about a prospect: a range for how good he is now and could become. */
class ScoutReport(val low: Int, val high: Int, val ceilingLow: Int, val ceilingHigh: Int, val level: Int) {
    val now get() = if (low == high) "$low" else "$low-$high"
    val ceiling get() = if (ceilingLow == ceilingHigh) "$ceilingLow" else "$ceilingLow-$ceilingHigh"
    /** The middle of the ranges, for sorting: where he'll be matters more than where he is. */
    val grade get() = (low + high) / 2.0 * 0.45 + (ceilingLow + ceilingHigh) / 2.0 * 0.55
}

/** The NFL Draft: seven rounds in reverse order of finish, with traded picks, scouting and undrafted free agents. */
object Draft {
    const val ROUNDS = 7
    const val CLASS_SIZE = 300
    const val MAX_LEVEL = 3
    private const val BOARD_LIMIT = 60

    fun state(c: Career): DraftState {
        val s = c.draft
        if (s.season != c.season + 1) build(c)
        return c.draft
    }

    fun isDone(c: Career) = c.draft.season == c.season + 1 && c.draft.done

    // ---------- the class ----------

    /** About how many of each position a real draft class has. */
    private val mix = linkedMapOf(
        Position.QB to 15, Position.RB to 25, Position.WR to 43, Position.TE to 19, Position.OL to 54, Position.DL to 55,
        Position.LB to 31, Position.CB to 37, Position.S to 21,
    )

    private fun build(c: Career) {
        val rng = Random(RosterGen.mix(c.worldSeed, (c.season + 1) * 7_001L))
        val slots = mix.flatMap { (p, n) -> List(n) { p } }.shuffled(rng)
        // Some years are deeper than others.
        val deep = RosterGen.gauss(rng) * 0.8
        val list = slots.mapIndexed { i, pos ->
            // Later on this is where he stands; camp adds a little before his first game.
            val talent = (58 + 20 * exp(-0.0105 * i) + deep + RosterGen.gauss(rng) * 2.2).roundToInt().coerceIn(50, 88)
            // Quarterbacks take longer to get there.
            val now = if (pos == Position.QB) talent - 3 else talent
            val age = if (rng.nextInt(100) < 35) 20 else if (rng.nextInt(100) < 75) 21 else 22
            val p = RosterGen.withOverall(RosterGen.player(i, pos, now, rng, age, -1, RosterGen.college(rng)), now)
            val room = (10 - i / 40.0 + RosterGen.gauss(rng) * 4.5 + (if (pos == Position.QB) 3 else 0)).roundToInt().coerceIn(1, 24)
            p.copy(potential = (p.overall + room).coerceAtMost(99), spot = spotFor(pos, i, rng))
        } + listOf(Position.K, Position.K, Position.P, Position.P).mapIndexed { i, pos ->
            val t = rng.nextInt(68, 80)
            RosterGen.withOverall(RosterGen.player(1000 + i, pos, t, rng, 22, -1, RosterGen.college(rng)), t).let { it.copy(potential = (it.overall + rng.nextInt(2, 10)).coerceAtMost(97)) }
        }
        // The consensus board is good but never perfect: that's where busts and steals come from.
        val ordered = list.map { it to trueGrade(it) + RosterGen.gauss(rng) * 3.0 }.sortedByDescending { it.second }.map { it.first }
        val old = c.draft
        c.draft = DraftState(season = c.season + 1, prospects = ordered.mapIndexed { i, p -> p.copy(id = i) }, points = weeklyPoints(c)).also { it.past += old.past.take(60) }
    }

    private fun spotFor(pos: Position, i: Int, rng: Random): String = when (pos) {
        Position.OL -> if (i < 40) (if (rng.nextInt(3) > 0) "OT" else "OG") else listOf("OT", "OG", "OG", "C")[rng.nextInt(4)]
        Position.DL -> if (rng.nextInt(5) < 3) "EDGE" else "DT"
        else -> ""
    }

    /** Clubs draft for tomorrow, and pay up for the positions that win: quarterback most of all. */
    internal fun trueGrade(p: Player): Double = p.overall * 0.45 + p.potential * 0.55 + premium(p)

    private fun premium(p: Player): Double = when (p.position) {
        Position.QB -> 5.0
        Position.OL -> if (p.spot == "OT") 1.5 else -1.0
        Position.DL -> if (p.spot == "EDGE") 2.0 else 0.0
        Position.WR, Position.CB -> 1.0
        Position.RB, Position.TE, Position.S, Position.LB -> -1.0
        Position.K, Position.P -> -14.0
    }

    /** Prospects by their id. */
    fun prospect(c: Career, id: Int): Player? = state(c).prospects.getOrNull(id)?.copy(id = id)

    fun prospects(c: Career): List<Player> = state(c).prospects.mapIndexed { i, p -> p.copy(id = i) }

    fun available(c: Career, pos: Position? = null): List<Player> {
        val gone = state(c).selections.map { it.prospect }.toSet()
        return prospects(c).filter { it.id !in gone && (pos == null || it.position == pos) }
    }

    /** Where the media expect him to go. */
    fun projection(c: Career, id: Int): String = when {
        id < 5 -> "Top 5"
        id < c.teams.size -> "1st round"
        id < c.teams.size * ROUNDS -> "${GameRules.ordinal(id / c.teams.size + 1)} round"
        else -> "Undrafted"
    }

    /** Combine numbers and his best trait, from his real ratings. */
    fun fortyTime(p: Player): String = String.format(java.util.Locale.US, "%.2f", (5.32 - (p.ratings.speed - 40) * 0.0185).coerceIn(4.22, 5.45))

    fun strengths(p: Player): List<String> {
        val r = p.ratings
        val traits = when (p.position) {
            Position.QB -> listOf("big arm" to r.throwPower, "short accuracy" to r.shortAccuracy, "deep ball" to r.deepAccuracy, "decisions" to r.decisions, "mobility" to r.speed + 6)
            Position.RB -> listOf("speed" to r.speed, "vision" to r.vision, "elusiveness" to r.elusiveness, "ball security" to r.carrying, "power" to r.strength, "hands" to r.catching)
            Position.WR -> listOf("speed" to r.speed, "hands" to r.catching, "route running" to r.routeRunning, "release" to r.release, "quickness" to r.agility)
            Position.TE -> listOf("hands" to r.catching, "blocking" to r.blocking, "strength" to r.strength, "routes" to r.routeRunning, "speed" to r.speed)
            Position.OL -> listOf("run blocking" to r.runBlock, "pass protection" to r.passBlock, "strength" to r.strength - 3, "football IQ" to r.awareness)
            Position.DL -> listOf("pass rush" to r.passRush, "run stopping" to r.runStop, "shedding blocks" to r.blockShedding, "strength" to r.strength - 3)
            Position.LB -> listOf("tackling" to r.tackling - 3, "run stopping" to r.runStop, "coverage" to r.zoneCoverage, "speed" to r.speed, "instincts" to r.awareness)
            Position.CB -> listOf("man coverage" to r.manCoverage, "zone coverage" to r.zoneCoverage, "speed" to r.speed - 4, "ball skills" to r.ballSkills)
            Position.S -> listOf("tackling" to r.tackling, "zone coverage" to r.zoneCoverage, "speed" to r.speed, "instincts" to r.awareness, "ball skills" to r.ballSkills)
            Position.K, Position.P -> listOf("leg strength" to r.kickPower, "accuracy" to r.kickAccuracy)
        }.sortedByDescending { it.second }
        return listOf(traits.first().first, traits.last().first)
    }

    // ---------- scouting ----------

    /** Scouting trips a week: more for a head coach, and for a staff with an eye for talent. */
    fun weeklyPoints(c: Career): Int = (if (c.role == Role.HC) 5 else 3) + Staff.scoutingTrips(c)

    fun weekly(c: Career) { state(c).points = weeklyPoints(c) }

    fun level(c: Career, id: Int) = (state(c).scouted[id] ?: 0)

    /** Send a scout. Each trip narrows the range; the third tells you exactly what you'd be getting. */
    fun scout(c: Career, id: Int): String? {
        val s = state(c)
        val p = s.prospects.getOrNull(id) ?: return "No such prospect"
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (level(c, id) >= MAX_LEVEL) return "Fully scouted"
        if (s.points <= 0) return "No scouting trips left this week"
        s.points--
        s.scouted[id] = level(c, id) + 1
        return null
    }

    fun report(c: Career, id: Int): ScoutReport {
        val p = state(c).prospects[id]
        val lvl = level(c, id)
        val rng = Random(RosterGen.mix(c.worldSeed + state(c).season, id * 31L))
        // The first look can be off in either direction, but the truth is always inside the range.
        val wide = when (lvl) { 0 -> 12; 1 -> 7; 2 -> 3; else -> 0 }.let { (it * (2 - PositionCoaches.scoutingFactor(c, p.position))).roundToInt() }
        val offA = rng.nextDouble(); val offB = rng.nextDouble()
        val low = (p.overall - (wide * offA).roundToInt()).coerceAtLeast(40)
        val cw = (wide * 1.3).roundToInt()
        val cLow = (p.potential - (cw * offB).roundToInt()).coerceAtLeast(low)
        return ScoutReport(low, (low + wide).coerceAtMost(99), cLow, (cLow + cw).coerceAtMost(99), lvl)
    }

    fun toggleBoard(c: Career, id: Int) {
        val b = state(c).board
        if (id in b) b.remove(id) else if (b.size < BOARD_LIMIT) b += id
    }

    fun moveUp(c: Career, id: Int) {
        val b = state(c).board
        val i = b.indexOf(id)
        if (i > 0) { b.removeAt(i); b.add(i - 1, id) }
    }

    /** The scouts use the trips you didn't: on your board first, then the best at your thin positions. */
    fun staffScout(c: Career) {
        val s = state(c)
        var guard = 0
        while (s.points > 0 && guard++ < 40) {
            val target = s.board.firstOrNull { level(c, it) < 2 && FrontOffice.ownsPosition(c.role, s.prospects[it].position) }
                ?: s.prospects.indices.filter { level(c, it) < 1 && FrontOffice.ownsPosition(c.role, s.prospects[it].position) }
                    .take(80).maxByOrNull { FrontOffice.need(c.roster, s.prospects[it].position) * 2 - it * 0.4 } ?: break
            if (scout(c, target) != null) break
        }
    }

    /** The combine: every invited prospect gets one more look for free. */
    fun holdCombine(c: Career) {
        val s = state(c)
        if (s.combine) return
        s.combine = true
        for (i in s.prospects.indices.take(240)) if (level(c, i) < 2) s.scouted[i] = level(c, i) + 1
        s.points = weeklyPoints(c) * 3
    }

    // ---------- the order ----------

    /** Every club in draft order, first pick first: clubs that missed the playoffs by record (easier schedule first), then by how far the rest went. */
    fun order(c: Career): List<String> {
        // Working it out means comparing every club's schedule, so it's done once when the games are over.
        val set = c.phase == SeasonPhase.OFFSEASON && c.draft.season == c.season + 1
        if (set && c.draft.order.isNotEmpty()) return c.draft.order
        val over = c.phase == SeasonPhase.REVIEW || c.phase == SeasonPhase.OFFSEASON
        val sos = c.teams.associate { it.id to TieBreakers.scheduleStrength(c, it.id) }
        return c.teams.sortedWith(
            // New clubs pick first.
            compareBy<TeamSeason> { if (Expansion.isNew(c, it.id)) 0 else 1 }.thenBy { if (over || c.phase == SeasonPhase.POSTSEASON) Postseason.roundReached(c, it.id) else 0 }
                .thenBy { if (it.games == 0) it.strength / 200.0 else it.pct }.thenBy { sos[it.id] ?: 0.5 }.thenBy { it.id },
        ).map { it.id }.also { if (set) c.draft.order = it }
    }

    /** Where a pick falls overall, or about where it looks like falling. Picks in later drafts count as the middle of the round. */
    fun slotOf(c: Career, pick: DraftPick): Int {
        // Once the draft is under way, count from the pick on the clock.
        if (c.draft.started && !c.draft.done && pick.season == c.draft.season) {
            val at = remaining(c).indexOfFirst { it.key == pick.key }
            if (at >= 0) return c.draft.selections.size + at + 1
        }
        val place = if (pick.season == c.season + 1) order(c).indexOf(pick.from) + 1 else {
            // Down the road, today's strong clubs still tend to pick later.
            val strong = c.teams.sortedBy { it.strength }.indexOfFirst { it.id == pick.from } + 1
            (16.5 + (strong - 16.5) * 0.4).roundToInt()
        }
        val extra = c.office.picks.filter { it.comp > 0 && it.season == pick.season }
        val before = extra.count { it.round < pick.round }
        // Compensatory picks come after everyone's own in their round.
        return (pick.round - 1) * c.teams.size + before + if (pick.comp > 0) c.teams.size + extra.count { it.round == pick.round && it.comp <= pick.comp } else place
    }

    /** Picks still to be made this year, in order. */
    fun remaining(c: Career): List<DraftPick> {
        val order = order(c).withIndex().associate { it.value to it.index }
        return c.office.picks.filter { it.season == c.season + 1 }.sortedWith(compareBy({ it.round }, { if (it.comp > 0) 1000 + it.comp else order[it.from] ?: 99 }))
    }

    /** Your picks in the coming drafts. */
    fun yourPicks(c: Career): List<DraftPick> { FrontOffice.ensurePicks(c); return c.office.picks.filter { it.owner == c.userTeamId }.sortedWith(compareBy({ it.season }, { slotOf(c, it) })) }

    // ---------- draft weekend ----------

    fun open(c: Career) {
        val s = state(c)
        FrontOffice.ensurePicks(c)
        if (s.started) return
        s.started = true
        val first = remaining(c).firstOrNull() ?: return
        c.news.add(0, "The ${c.season + 1} NFL Draft is here. ${c.info(first.owner).club} is on the clock.")
        DraftCalls.ring(c)
    }

    fun onClock(c: Career): DraftPick? = if (state(c).done) null else remaining(c).firstOrNull()

    /** The head coach makes the club's picks; a coordinator's club leans on the players he starred. */
    fun yourTurn(c: Career): Boolean = c.role == Role.HC && onClock(c)?.owner == c.userTeamId

    /** Overall number of the pick on the clock. */
    fun currentPick(c: Career): Int = state(c).selections.size + 1

    /** Computer clubs pick until you're on the clock (or it's over). [limit] stops after that many picks. Returns the picks made. */
    fun runToYou(c: Career, limit: Int = Int.MAX_VALUE): List<DraftSelection> {
        val s = state(c)
        val before = s.selections.size
        while (!s.done && !yourTurn(c) && s.selections.size - before < limit) {
            val pick = onClock(c) ?: break
            take(c, pick, choose(c, pick) ?: break)
        }
        if (onClock(c) == null) finish(c) else DraftCalls.ring(c)
        return s.selections.drop(before)
    }

    /** Computer clubs pick until the next round starts (or you're on the clock). */
    fun runRound(c: Career): List<DraftSelection> {
        val round = onClock(c)?.round ?: return emptyList()
        return runToYou(c, remaining(c).count { it.round == round })
    }

    /** You're on the clock: draft him. */
    fun pick(c: Career, id: Int, insist: Boolean = false): String? {
        if (!yourTurn(c)) return "You're not on the clock"
        if (state(c).selections.any { it.prospect == id }) return "He's gone"
        GmSay.stops(c, GmSay.pick(c, id), "drafting ${prospect(c, id)?.name}", insist)?.let { return it }
        take(c, onClock(c)!!, id)
        if (onClock(c) == null) finish(c) else DraftCalls.ring(c)
        return null
    }

    /** Hand the card to your staff for this pick. */
    fun autoPick(c: Career): Int? {
        val pick = onClock(c) ?: return null
        val id = choose(c, pick) ?: return null
        take(c, pick, id)
        if (onClock(c) == null) finish(c) else DraftCalls.ring(c)
        return id
    }

    internal fun choose(c: Career, pick: DraftPick): Int? {
        val s = state(c)
        val team = pick.owner
        c.road.movedUp[pick.key]?.takeIf { id -> c.road.season == s.season && s.selections.none { it.prospect == id } }?.let { return it }
        val extra = PreDraft.bonus(c, pick)
        val roster = FrontOffice.rosterOf(c, team)
        val gone = s.selections.map { it.prospect }.toSet()
        val mine = team == c.userTeamId
        val needs = Position.entries.associateWith { FrontOffice.need(roster, it) }
        // Set at quarterback: nobody spends an early pick on another.
        val qb = League.at(roster, Position.QB).firstOrNull()
        val rng = Random(RosterGen.mix(c.worldSeed + s.season, (s.selections.size + 1) * 977L))
        // How far off a club's board is: the best front offices barely miss.
        val eye = if (mine) 1.6 else (3.6 - League.smarts(c, team) * 1.6).coerceIn(0.6, 7.0)
        return s.prospects.indices.asSequence().filter { it !in gone }.take(28).maxByOrNull { i ->
            val p = s.prospects[i]
            val drafted = s.selections.count { it.teamId == team && s.prospects[it.prospect].position == p.position }
            var v = trueGrade(p) + RosterGen.gauss(rng) * eye + (needs[p.position] ?: 0.0).coerceAtMost(16.0) * 0.28 - drafted * 3.0 + extra(i)
            if (p.position == Position.QB && qb != null && qb.overall >= 80 && qb.age <= 33) v -= if (pick.round <= 3) 14 else 5
            if ((p.position == Position.K || p.position == Position.P) && (League.at(roster, p.position).firstOrNull()?.overall ?: 0) >= 75) v -= 20
            if (mine) {
                val at = s.board.indexOf(i)
                if (at >= 0) v += 3.5 - at * 0.05
            }
            v
        } ?: s.prospects.indices.firstOrNull { it !in gone }
    }

    /** What a pick is paid: four years, slotted, with first-rounders fully guaranteed. */
    fun rookieDeal(c: Career, overall: Int): ContractOffer {
        val f = FrontOffice.capK(c.season + 1) / FrontOffice.CAP_2026_K.toDouble()
        val salary = ((1_080 + 12_600 * exp(-0.045 * (overall - 1))) * f).roundToInt()
        val share = when { overall <= c.teams.size -> 1.0; overall <= c.teams.size * 2 -> 0.7; overall <= 100 -> 0.2; else -> 0.05 }
        return ContractOffer(4, salary, (salary * 4 * share).roundToInt())
    }

    private fun take(c: Career, pick: DraftPick, id: Int) {
        val s = state(c)
        val overall = s.selections.size + 1
        val p = s.prospects[id].copy(draftPick = overall)
        c.office.picks.remove(pick)
        s.selections += DraftSelection(overall, pick.round, pick.owner, id)
        val deal = rookieDeal(c, overall)
        val signed = p.copy(salaryK = deal.salaryK, contractEnd = c.season + deal.years, guaranteedK = deal.guaranteedK)
        if (pick.owner == c.userTeamId) {
            PreDraft.welcome(c, id, join(c, signed))
            s.past.add(0, "${c.season + 1}: ${GameRules.ordinal(pick.round)} round (No. $overall) ${p.position.label} ${p.name}, ${p.college}")
            c.news.add(0, endSentence("With the No. $overall pick, ${c.userTeam.club} selects ${p.position.label} ${p.name}, ${p.college}"))
        } else {
            val file = c.league.clubs[pick.owner] ?: return
            file.players = file.players + signed.copy(id = c.league.nextId++)
            if (overall <= 3) c.news.add(0, endSentence("No. $overall pick: ${c.info(pick.owner).club} takes ${p.position.label} ${p.name}, ${p.college}"))
        }
    }

    private fun join(c: Career, p: Player): Player {
        val mine = p.copy(id = c.nextPlayerId++, morale = Morale.NEUTRAL)
        c.roster += mine
        c.depth.getOrPut(mine.position) { mutableListOf() }.add(mine.id)
        return mine
    }

    /** Sign an undrafted rookie to a minimum deal (the draft must be over). */
    fun signUndrafted(c: Career, freeAgentId: Int): String? {
        if (c.roster.size >= FrontOffice.CAMP_LIMIT) return "No roster spots left (${FrontOffice.CAMP_LIMIT})"
        val p = c.league.freeAgents.firstOrNull { it.id == freeAgentId } ?: return "He signed elsewhere"
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball"
        c.league.freeAgents = c.league.freeAgents.filter { it.id != freeAgentId }
        join(c, p.copy(salaryK = FrontOffice.minimumK(p, c.season + 1), contractEnd = c.season + 3, guaranteedK = 0))
        return null
    }

    /** Undrafted rookies still without a club. */
    fun undrafted(c: Career): List<Player> = if (!isDone(c)) emptyList() else c.league.freeAgents.filter { it.exp < 0 }.sortedByDescending { it.overall * 0.5 + it.potential * 0.5 }

    /** The last pick is in: computer clubs sign undrafted rookies, the rest wait for a call. */
    private fun finish(c: Career) {
        val s = state(c)
        if (s.done) return
        s.done = true
        val gone = s.selections.map { it.prospect }.toSet()
        val rng = Random(c.worldSeed * 91 + c.season)
        val left = s.prospects.indices.filter { it !in gone }.map { s.prospects[it].copy(id = c.league.nextId++) }.toMutableList()
        // Forty of the best stay on the board for you to call first; computer clubs fill out their camps with the rest.
        val open = left.map { it to trueGrade(it) + RosterGen.gauss(rng) * 3 }.sortedByDescending { it.second }.take(40).map { it.first }
        for (p in left.filter { it !in open }) {
            val club = c.league.clubs.entries.filter { it.key != c.userTeamId && it.value.players.size < FrontOffice.CAMP_LIMIT }.maxByOrNull { FrontOffice.need(it.value.players, p.position) + rng.nextDouble() * 6 } ?: continue
            club.value.players = club.value.players + p.copy(salaryK = FrontOffice.minimumK(p, c.season + 1), contractEnd = c.season + 3)
        }
        c.league.freeAgents = c.league.freeAgents + open
        val mine = s.selections.filter { it.teamId == c.userTeamId }
        if (mine.isNotEmpty()) c.news.add(0, "Draft wrap: ${c.userTeam.club} drafted ${plural(mine.size, "player")}. The media give the class a ${grade(c)}.")
    }

    /** Everything left, picked by the staffs, then undrafted signings for you. */
    fun finishAll(c: Career) {
        open(c)
        var guard = 0
        while (!state(c).done && guard++ < 300) { runToYou(c); if (yourTurn(c)) autoPick(c) }
        if (!state(c).done) finish(c)
        // The staff round out the camp roster.
        for (p in undrafted(c)) {
            if (c.roster.size >= FrontOffice.CAMP_LIMIT - 8) break
            if (League.at(c.roster, p.position).size < (RosterGen.rosterTarget[p.position] ?: 1) + 3) {
                c.league.freeAgents = c.league.freeAgents.filter { it.id != p.id }
                join(c, p.copy(salaryK = FrontOffice.minimumK(p, c.season + 1), contractEnd = c.season + 3, guaranteedK = 0))
            }
        }
    }

    /** The media's instant grade for your class: value against where you picked. */
    fun grade(c: Career, teamId: String = c.userTeamId): String {
        val picks = state(c).selections.filter { it.teamId == teamId }
        if (picks.isEmpty()) return "C"
        // A player taken after his consensus rank is a steal, before it a reach.
        val value = picks.map { s -> (FrontOffice.pickValue(s.prospect + 1) - FrontOffice.pickValue(s.overall)) / 40.0 + (s.overall - s.prospect) * 0.05 }.average() + picks.size * 0.08
        return when { value > 2.2 -> "A+"; value > 1.4 -> "A"; value > 0.8 -> "B+"; value > 0.2 -> "B"; value > -0.6 -> "B-"; value > -1.5 -> "C+"; value > -3 -> "C"; else -> "D" }
    }

    fun coachSeed(c: Career) = TeamFactory.teamSeed(c.worldSeed, c.userTeamId, c.season)
}
