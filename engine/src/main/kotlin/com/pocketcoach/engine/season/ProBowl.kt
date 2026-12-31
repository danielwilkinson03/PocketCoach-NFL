package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.random.Random

/** The skills contests before the flag game. Points go straight onto the scoreboard. */
@Serializable
enum class SkillEvent(val label: String, val blurb: String) {
    PASSING("Passing accuracy", "A quarterback throws at moving targets for a minute."),
    RELAY("Relay race", "Pure speed: your runner brings it home on the last leg."),
    DODGEBALL("Dodgeball", "Quick feet and a good arm. Last one standing."),
}

@Serializable
enum class FlagOffense(val label: String, val blurb: String) {
    QUICK("Quick game", "Short and safe: 3 to 9 yards."),
    CROSSERS("Crossing routes", "Receivers rub off each other: 7 to 16 yards. Best against man."),
    DEEP("Deep shot", "Half the field in one throw, if he comes down with it."),
    TRICK("Trick play", "Laterals and a wide receiver pass. Anything can happen."),
}

@Serializable
enum class FlagDefense(val label: String, val blurb: String) {
    MAN("Man to man", "Tight on short throws. Crossing routes hurt it."),
    ZONE("Zone", "Sees the crossers and the trick plays coming. Gives up the short stuff."),
    RUSH("Send three", "The most rushers the rules allow. Rushes the deep ball, but the quick throw beats it."),
    DEEP("Two deep", "No bombs today. Everything underneath is open."),
}

@Serializable
class SkillResult(val event: SkillEvent, val yours: String, val theirs: String, val won: Boolean)

/** A player's points in the flag game. */
@Serializable
class FlagScorer(val name: String, val pos: String, val teamId: String, val forYou: Boolean, var points: Int = 0)

/**
 * The Pro Bowl Games as they stand. "Us" is the conference you coach (or your club's conference when you only watch).
 * Every play rolls dice from the season and the play count, so leaving and coming back changes nothing.
 */
@Serializable
class ProBowlState(
    val season: Int,
    val conference: String,
    val skills: MutableList<SkillResult> = mutableListOf(),
    /** Name of the receiver you build the offense around. */
    var featured: String = "",
    var us: Int = 0,
    var them: Int = 0,
    /** Drive number, 0 until [ProBowl.DRIVES]; even ones are ours. */
    var drive: Int = 0,
    /** Yards from our own goal line for the offense, 0..50. */
    var yard: Int = ProBowl.START,
    var down: Int = 1,
    /** A touchdown was just scored: the try is next. */
    var tryNext: Boolean = false,
    var plays: Int = 0,
    val log: MutableList<String> = mutableListOf(),
    val scorers: MutableList<FlagScorer> = mutableListOf(),
    var done: Boolean = false,
) {
    val ourBall get() = drive % 2 == 0
    val pastMidfield get() = yard >= ProBowl.FIELD / 2
}

@Serializable
class ProBowlLine(val season: Int, val winner: String, val loser: String, val score: String, val mvp: String, val mvpTeam: String, val youCoached: Boolean, val yourPlayers: Int)

/**
 * The Pro Bowl Games: the two conferences' stars in skills contests and a 7-on-7 flag game, on the Tuesday of Super
 * Bowl week. A conference is coached by the staff of its best club among those that lost in the divisional round, so
 * you coach only when that is your club. Super Bowl clubs' players stay away and the next man in goes.
 *
 * The flag game follows the real format, shortened: a 50-yard field, four downs to reach midfield and four more to
 * score, no blitz, one point for a try from the 5 and two from the 10. Each side gets [DRIVES] / 2 drives.
 */
object ProBowl {
    const val FIELD = 50
    const val START = 5
    const val DRIVES = 8
    const val SKILL_POINTS = 3

    /** The club whose staff coaches a conference ("" before the divisional round is over). */
    fun staffClub(c: Career, conference: String): String =
        c.schedule.filter { it.label == Postseason.DIVISIONAL && it.played }.mapNotNull { g -> g.winnerId()?.let(g::opponentOf) }
            .filter { c.info(it).conference == conference }.mapNotNull { c.ts(it) }
            .maxWithOrNull(compareBy<TeamSeason> { it.pct }.thenBy { -Postseason.seed(c, it.id) })?.id ?: ""

    /** Your staff was picked to coach your conference this season. */
    fun selected(c: Career) = c.phase == SeasonPhase.POSTSEASON && staffClub(c, c.userTeam.conference) == c.userTeamId

    fun state(c: Career): ProBowlState? = c.bigStage.proBowl?.takeIf { it.season == c.season }

    fun played(c: Career) = state(c)?.done == true || c.bigStage.proBowls.any { it.season == c.season }

    /** You're picked, it's the week, and the game isn't over. */
    fun canCoach(c: Career) = BigStage.isWeek(c) && selected(c) && !played(c)

    /** Your players in it (Super Bowl players stay with their club). */
    fun yourPlayers(c: Career): List<Star> = Postseason.CONFERENCES.flatMap { roster(c, it) }.filter { it.teamId == c.userTeamId }

    /** The sides of the ball you call: a coordinator keeps his own. */
    fun yourSides(c: Career): Set<Side> = when (c.role) {
        Role.OC -> setOf(Side.OFFENSE)
        Role.DC -> setOf(Side.DEFENSE)
        Role.HC -> setOf(Side.OFFENSE, Side.DEFENSE)
    }

    // ---------- the players ----------

    /** A Pro Bowler with the skills this game asks about. */
    class Star(val name: String, val pos: Position, val teamId: String, private val p: Player?) {
        val overall = p?.overall ?: 85
        val arm = p?.ratings?.let { (it.shortAccuracy + it.deepAccuracy) / 2 } ?: 80
        val speed = p?.ratings?.speed ?: 85
        val quick = p?.ratings?.agility ?: 85
        val catching = p?.ratings?.let { (it.catching + it.routeRunning + it.speed) / 3 } ?: 82
        val cover = p?.ratings?.let { (it.manCoverage + it.zoneCoverage + it.speed) / 3 } ?: 78
        fun rating(e: SkillEvent) = when (e) { SkillEvent.PASSING -> arm; SkillEvent.RELAY -> speed; SkillEvent.DODGEBALL -> quick }
    }

    fun roster(c: Career, conference: String): List<Star> {
        val busy = c.schedule.firstOrNull(Postseason::isSuperBowl)?.let { setOf(it.homeId, it.awayId) } ?: emptySet()
        return Honors.season(c, c.season)?.conferences?.firstOrNull { it.conference == conference }?.team.orEmpty().filter { it.who.teamId !in busy }.mapNotNull { s ->
            val pos = Position.entries.firstOrNull { it.label == s.who.pos } ?: return@mapNotNull null
            Star(s.who.name, pos, s.who.teamId, FrontOffice.rosterOf(c, s.who.teamId).firstOrNull { PlayerKeys.of(s.who.teamId, it) == s.who.key })
        }
    }

    fun other(conference: String) = Postseason.CONFERENCES.first { it != conference }

    private val receivers = setOf(Position.WR, Position.TE, Position.RB)
    private val defenders = setOf(Position.CB, Position.S, Position.LB)

    /** Who you can send to a contest: the three best for it. */
    fun candidates(c: Career, conference: String, e: SkillEvent): List<Star> =
        roster(c, conference).filter { if (e == SkillEvent.PASSING) it.pos == Position.QB else it.pos in receivers || it.pos in defenders }
            .sortedByDescending { it.rating(e) }.take(3)

    /** Receivers you can build the flag offense around. */
    fun targets(c: Career, conference: String): List<Star> = roster(c, conference).filter { it.pos in receivers }.sortedByDescending { it.catching }.take(4)

    // ---------- playing it ----------

    private fun rng(c: Career, salt: Int) = Random(c.worldSeed * 31 + c.season * 6151L + salt * 7919L)

    private fun start(c: Career) = state(c) ?: ProBowlState(c.season, c.userTeam.conference).also { c.bigStage.proBowl = it }

    /** The next contest to send somebody to, or null once they are over. */
    fun nextEvent(c: Career): SkillEvent? = SkillEvent.entries.getOrNull(state(c)?.skills?.size ?: 0)

    fun playSkill(c: Career, name: String): SkillResult? {
        if (!canCoach(c)) return null
        val e = nextEvent(c) ?: return null
        val mine = candidates(c, c.userTeam.conference, e).firstOrNull { it.name == name } ?: return null
        return skill(c, start(c), e, mine)
    }

    private fun skill(c: Career, st: ProBowlState, e: SkillEvent, mine: Star?): SkillResult {
        val r = rng(c, 900 + e.ordinal)
        val foe = candidates(c, other(st.conference), e).let { l -> if (l.isEmpty()) null else l[r.nextInt(l.size)] }
        val edge = ((mine?.rating(e) ?: 70) - (foe?.rating(e) ?: 70)) * 0.03
        val res = SkillResult(e, mine?.name ?: "Nobody", foe?.name ?: "Nobody", r.nextDouble() < (0.5 + edge).coerceIn(0.15, 0.85))
        st.skills += res
        if (res.won) st.us += SKILL_POINTS else st.them += SKILL_POINTS
        return res
    }

    fun feature(c: Career, name: String): Boolean {
        if (!canCoach(c)) return false
        val st = start(c)
        if (st.plays > 0 || targets(c, st.conference).none { it.name == name }) return false
        st.featured = name
        return true
    }

    /** The flag game is waiting for your call on this side (the staff calls the other side for a coordinator). */
    fun yourCall(c: Career): Side? {
        if (!canCoach(c) || nextEvent(c) != null) return null
        val st = state(c) ?: return null
        // Their try after a touchdown is nobody's call but theirs.
        if (st.tryNext && !st.ourBall) return null
        val side = if (st.ourBall) Side.OFFENSE else Side.DEFENSE
        return side.takeIf { it in yourSides(c) }
    }

    fun callOffense(c: Career, call: FlagOffense) { if (yourCall(c) == Side.OFFENSE && !state(c)!!.tryNext) { snap(c, state(c)!!, call, null); staffTurns(c) } }
    fun callDefense(c: Career, call: FlagDefense) { if (yourCall(c) == Side.DEFENSE) { snap(c, state(c)!!, null, call); staffTurns(c) } }
    fun callTry(c: Career, two: Boolean) { if (yourCall(c) == Side.OFFENSE && state(c)!!.tryNext) { doTry(c, state(c)!!, two); staffTurns(c) } }

    /** Kick off: plays the snaps that aren't yours until it's your call. */
    fun kickOff(c: Career) { if (canCoach(c) && nextEvent(c) == null) { start(c); staffTurns(c) } }

    /** Play every snap that belongs to somebody else. */
    private fun staffTurns(c: Career) {
        val st = state(c) ?: return
        while (!st.done && yourCall(c) == null) step(c, st)
    }

    private fun step(c: Career, st: ProBowlState) { if (st.tryNext) doTry(c, st, null) else snap(c, st, null, null) }

    /** Hand the rest to your staff. */
    fun simRest(c: Career) { if (canCoach(c)) playOut(c, start(c)) }

    /** The game happens whether you coach it or not. */
    fun finishWithoutYou(c: Career) {
        if (played(c) || Honors.season(c, c.season)?.conferences.isNullOrEmpty()) return
        playOut(c, start(c))
    }

    private fun playOut(c: Career, st: ProBowlState) {
        while (st.skills.size < SkillEvent.entries.size) SkillEvent.entries[st.skills.size].let { e -> skill(c, st, e, candidates(c, st.conference, e).firstOrNull()) }
        while (!st.done) step(c, st)
    }

    /** Chance the pass is caught, before talent. */
    private val catchRate = mapOf(FlagOffense.QUICK to 0.78, FlagOffense.CROSSERS to 0.62, FlagOffense.DEEP to 0.36, FlagOffense.TRICK to 0.50)
    private val gain = mapOf(FlagOffense.QUICK to 3..9, FlagOffense.CROSSERS to 7..16, FlagOffense.DEEP to 18..38, FlagOffense.TRICK to 2..30)
    private val pickRate = mapOf(FlagOffense.QUICK to 0.02, FlagOffense.CROSSERS to 0.04, FlagOffense.DEEP to 0.08, FlagOffense.TRICK to 0.07)

    /** What the defense's call does to the catch chance. */
    fun edge(o: FlagOffense, d: FlagDefense): Double = when (d) {
        FlagDefense.MAN -> when (o) { FlagOffense.QUICK -> -0.10; FlagOffense.CROSSERS -> 0.14; FlagOffense.DEEP -> 0.02; FlagOffense.TRICK -> 0.08 }
        FlagDefense.ZONE -> when (o) { FlagOffense.QUICK -> 0.06; FlagOffense.CROSSERS -> -0.14; FlagOffense.DEEP -> 0.04; FlagOffense.TRICK -> -0.14 }
        FlagDefense.RUSH -> when (o) { FlagOffense.QUICK -> 0.12; FlagOffense.CROSSERS -> 0.0; FlagOffense.DEEP -> -0.14; FlagOffense.TRICK -> -0.08 }
        FlagDefense.DEEP -> when (o) { FlagOffense.QUICK -> 0.14; FlagOffense.CROSSERS -> 0.08; FlagOffense.DEEP -> -0.22; FlagOffense.TRICK -> 0.0 }
    }

    private fun staffOffense(st: ProBowlState, r: Random): FlagOffense {
        val need = (if (st.pastMidfield) FIELD else FIELD / 2) - st.yard
        val roll = r.nextDouble()
        return when {
            need <= 7 -> if (roll < 0.6) FlagOffense.QUICK else FlagOffense.CROSSERS
            st.down >= 4 && need > 16 -> if (roll < 0.7) FlagOffense.DEEP else FlagOffense.TRICK
            roll < 0.30 -> FlagOffense.QUICK
            roll < 0.68 -> FlagOffense.CROSSERS
            roll < 0.88 -> FlagOffense.DEEP
            else -> FlagOffense.TRICK
        }
    }

    private fun staffDefense(st: ProBowlState, r: Random): FlagDefense {
        val need = (if (st.pastMidfield) FIELD else FIELD / 2) - st.yard
        return if (need > 16 && st.down >= 3) listOf(FlagDefense.DEEP, FlagDefense.DEEP, FlagDefense.ZONE, FlagDefense.RUSH)[r.nextInt(4)] else FlagDefense.entries[r.nextInt(4)]
    }

    private fun last(name: String) = name.substringAfter(' ')

    private fun snap(c: Career, st: ProBowlState, off: FlagOffense?, def: FlagDefense?) {
        val r = rng(c, st.plays++)
        // Both calls always roll, so what you pick never changes the other side's pick.
        val so = staffOffense(st, r); val sd = staffDefense(st, r)
        val o = off ?: so; val d = def ?: sd
        val offConf = if (st.ourBall) st.conference else other(st.conference)
        val offense = roster(c, offConf); val defense = roster(c, other(offConf))
        val qbs = offense.filter { it.pos == Position.QB }
        val qb = qbs.getOrNull(st.drive / 2 % qbs.size.coerceAtLeast(1))
        val catchers = offense.filter { it.pos in receivers }
        val star = catchers.firstOrNull { it.name == st.featured }.takeIf { st.ourBall }
        val man = if (star != null && r.nextDouble() < 0.4) star else catchers.getOrNull(r.nextInt(catchers.size.coerceAtLeast(1)))
        val cover = defense.filter { it.pos in defenders }
        val stopper = cover.getOrNull(r.nextInt(cover.size.coerceAtLeast(1)))
        val talent = ((qb?.arm ?: 78) - 80) * 0.004 + ((man?.catching ?: 80) - (stopper?.cover ?: 78)) * 0.004
        val p = (catchRate.getValue(o) + edge(o, d) + talent).coerceIn(0.08, 0.95)
        val qbName = last(qb?.name ?: "The quarterback"); val manName = last(man?.name ?: "the receiver"); val stopName = last(stopper?.name ?: "the defense")
        val roll = r.nextDouble()
        val head = "${ordinal(st.down)} down, ${o.label.lowercase()} against ${d.label.lowercase()}: "
        val wasPast = st.pastMidfield
        when {
            roll < p -> {
                val range = gain.getValue(o)
                val yards = range.first + (r.nextDouble() * (range.last - range.first + 1)).toInt()
                st.yard += yards
                if (st.yard >= FIELD) {
                    score(st, 6, man)
                    st.tryNext = true
                    say(st, head + "$qbName to $manName, touchdown!")
                    return
                }
                val crossed = !wasPast && st.pastMidfield
                say(st, head + "$qbName finds $manName for $yards." + if (crossed) " Past midfield: four new downs." else "")
                if (crossed) { st.down = 1; return }
            }
            r.nextDouble() < pickRate.getValue(o) / (1 - p) -> {
                say(st, head + "picked off by $stopName!")
                endDrive(c, st); return
            }
            else -> say(st, head + if (d == FlagDefense.RUSH && r.nextDouble() < 0.4) "$qbName has to throw it away." else "$stopName knocks it away from $manName.")
        }
        if (st.down >= 4) { say(st, "Out of downs."); endDrive(c, st) } else st.down++
    }

    private fun doTry(c: Career, st: ProBowlState, two: Boolean?) {
        val r = rng(c, st.plays++)
        // The staff goes for two when the last drives leave it no choice, else now and then.
        val mine = if (st.ourBall) st.us - st.them else st.them - st.us
        val goTwo = two ?: (r.nextDouble() < 0.25 || (st.drive >= DRIVES - 2 && mine in listOf(-2, -1, 1)))
        val good = r.nextDouble() < if (goTwo) 0.45 else 0.72
        val conf = if (st.ourBall) st.conference else other(st.conference)
        if (good) score(st, if (goTwo) 2 else 1, roster(c, conf).filter { it.pos in receivers }.let { l -> l.getOrNull(r.nextInt(l.size.coerceAtLeast(1))) })
        say(st, "${if (goTwo) "Two-point try from the 10" else "One-point try from the 5"}: ${if (good) "good!" else "no good."}")
        st.tryNext = false
        endDrive(c, st)
    }

    private fun score(st: ProBowlState, pts: Int, who: Star?) {
        if (st.ourBall) st.us += pts else st.them += pts
        if (who == null) return
        val s = st.scorers.firstOrNull { it.name == who.name && it.forYou == st.ourBall } ?: FlagScorer(who.name, who.pos.label, who.teamId, st.ourBall).also { st.scorers += it }
        s.points += pts
    }

    private fun say(st: ProBowlState, text: String) { st.log += (if (st.ourBall) st.conference else other(st.conference)) + ": " + text }

    private fun endDrive(c: Career, st: ProBowlState) {
        st.drive++
        st.yard = START; st.down = 1; st.tryNext = false
        // Tied after the last drive: each side gets another one until somebody leads.
        if (st.drive >= DRIVES && st.drive % 2 == 0 && st.us != st.them) finish(c, st)
    }

    private fun ordinal(n: Int) = Honors.ordinal(n)

    private fun finish(c: Career, st: ProBowlState) {
        val coached = selected(c)
        val won = st.us > st.them
        val winner = if (won) st.conference else other(st.conference)
        val mvp = st.scorers.filter { it.forYou == won }.maxByOrNull { it.points }
        st.done = true
        val line = ProBowlLine(c.season, winner, other(winner), "${maxOf(st.us, st.them)}-${minOf(st.us, st.them)}", mvp?.name ?: "", mvp?.teamId ?: "", coached, yourPlayers(c).size)
        c.bigStage.proBowls.removeAll { it.season == c.season }
        c.bigStage.proBowls.add(0, line)
        c.news.add(0, "Pro Bowl Games: the $winner wins ${line.score}." + (mvp?.let { " MVP: ${it.name} (${it.pos}, ${c.info(it.teamId).club})." } ?: ""))
        if (coached) {
            // A fun week together, and a small feather in your cap.
            Reputation.nudge(c, if (won) 2 else 1)
            if (won) c.chemistry = (c.chemistry + 2).coerceAtMost(100)
            Fans.bigStage(c, if (won) 3 else 1, if (won) "You coached the ${st.conference} to a Pro Bowl win" else "You coached in the Pro Bowl Games")
        }
        News.trimFeed(c)
    }

    /** Rough share of the field gained, for the drive bar. */
    fun progress(st: ProBowlState): Int = (st.yard * 100.0 / FIELD).roundToInt().coerceIn(0, 100)
}
