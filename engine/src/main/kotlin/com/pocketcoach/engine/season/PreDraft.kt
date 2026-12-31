package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Where a rumor came from. League talk is sometimes a smokescreen; what you see and hear in person is not. */
@Serializable
enum class RumorSource(val label: String, val sure: Boolean) {
    TALK("League talk", false), PRO_DAY("Seen at his pro day", true), VISIT("He told you himself", true),
}

/** Word that a club likes a prospect. */
@Serializable
class DraftRumor(val teamId: String, val prospect: Int, val source: RumorSource)

/** Everything between the combine and the last pick that isn't the draft itself: trips, visits, rumors, mock drafts and phone calls. */
@Serializable
class DraftRoad(
    /** The draft this is about (0 = none yet). */
    var season: Int = 0,
    /** Trips left: each one is a college's pro day or a private workout. */
    var flights: Int = 0,
    /** Prospects you can still bring to your building. */
    var visits: Int = 0,
    val proDays: MutableSet<String> = mutableSetOf(),
    val workouts: MutableSet<Int> = mutableSetOf(),
    val visited: MutableSet<Int> = mutableSetOf(),
    /** Prospects the league knows you like: a club picking just before you may grab them. */
    val leaked: MutableSet<Int> = mutableSetOf(),
    /** The prospects each club has fallen for. Never shown; rumors are how you find out. */
    val loves: MutableMap<String, MutableList<Int>> = mutableMapOf(),
    /** What you've heard, newest first. */
    val rumors: MutableList<DraftRumor> = mutableListOf(),
    /** The media's mock drafts of round 1, oldest first. */
    val mocks: MutableList<MockDraft> = mutableListOf(),
    /** Clubs on the phone for the pick on the clock, and the pick number they are calling about. */
    val calls: MutableList<DraftCall> = mutableListOf(),
    var callPick: Int = 0,
    /** Picks a club traded up for, and who it wants with each. */
    val movedUp: MutableMap<String, Int> = mutableMapOf(),
)

/** The weeks before the draft: pro days, private workouts, 30 visits and rumors. */
object PreDraft {
    private const val MAX_RUMORS = 80
    /** How often a piece of league talk is true. */
    const val TALK_TRUE = 0.75
    /** How much extra a club gives a prospect it has fallen for. */
    private const val LOVE = 6.0
    private const val LEAK = 1.5
    /** A leak only matters to the clubs picking this close in front of you. */
    private const val LEAK_REACH = 8

    fun flightsFor(role: Role) = if (role == Role.HC) 6 else 4
    fun visitsFor(role: Role) = if (role == Role.HC) 30 else 15

    /** This spring's state, started the first time it's needed after the combine. */
    fun state(c: Career): DraftRoad {
        if (c.phase == SeasonPhase.OFFSEASON && c.road.season != c.season + 1) open(c)
        return c.road
    }

    /** True once this spring's state is there to show (the combine is over). */
    fun started(c: Career) = c.phase == SeasonPhase.OFFSEASON && Draft.state(c).combine

    /** Trips and visits run from the combine until draft weekend. */
    fun isOpen(c: Career) = started(c) && !c.draft.started && (c.offseasonStep == OffseasonStep.RESIGN || c.offseasonStep == OffseasonStep.FREE_AGENCY)

    /** After the combine: a fresh travel budget, the first rumors and the first mock draft. */
    fun open(c: Career) {
        val s = Draft.state(c)
        FrontOffice.ensurePicks(c)
        val road = DraftRoad(season = s.season)
        c.road = road
        if (s.done) return
        if (!s.started) { road.flights = flightsFor(c.role); road.visits = visitsFor(c.role) }
        fallInLove(c, road)
        talk(c, 8)
        if (!s.started) MockDrafts.publish(c)
    }

    /** The calendar moved on: new talk and a new mock draft; before draft weekend the staff use up what you left. */
    fun step(c: Career) {
        state(c)
        if (c.offseasonStep == OffseasonStep.DRAFT) staffFinish(c)
        talk(c, 8)
        MockDrafts.publish(c)
    }

    private fun dice(c: Career, salt: Long) = Random(RosterGen.mix(c.worldSeed xor 0x5D0AL, c.season * 100_003L + salt))

    /** Every club picks favorites around where it drafts: players who fit a need, and some it just loves. */
    private fun fallInLove(c: Career, road: DraftRoad) {
        val rng = dice(c, 1)
        val size = c.draft.prospects.size
        for (pick in Draft.remaining(c).filter { it.round <= 3 }) {
            if (pick.owner == c.userTeamId) continue
            val at = Draft.slotOf(c, pick) - 1
            val roster = FrontOffice.rosterOf(c, pick.owner)
            val mine = road.loves.getOrPut(pick.owner) { mutableListOf() }
            ((at - 6).coerceAtLeast(0)..(at + 14).coerceAtMost(size - 1)).filter { it !in mine }.maxByOrNull { i ->
                FrontOffice.need(roster, c.draft.prospects[i].position).coerceAtMost(16.0) * 0.28 + RosterGen.gauss(rng) * 2
            }?.let { mine += it }
        }
    }

    /** What a computer club adds to a prospect's grade beyond what it scouted: its favorites, and players it knows you want. */
    internal fun bonus(c: Career, pick: DraftPick): (Int) -> Double {
        val road = c.road
        if (road.season != c.draft.season || pick.owner == c.userTeamId) return { 0.0 }
        val mine = road.loves[pick.owner].orEmpty()
        val near = road.leaked.isNotEmpty() && Draft.remaining(c).indexOfFirst { it.owner == c.userTeamId } in 1..LEAK_REACH
        return { id -> (if (id in mine) LOVE else 0.0) + (if (near && id in road.leaked) LEAK else 0.0) }
    }

    // ---------- rumors ----------

    private fun hear(c: Career, r: DraftRumor): Boolean {
        val list = c.road.rumors
        val old = list.firstOrNull { it.teamId == r.teamId && it.prospect == r.prospect }
        // Seeing it for yourself beats having heard it.
        if (old != null) { if (old.source.sure || !r.source.sure) return false; list.remove(old) }
        list.add(0, r)
        while (list.size > MAX_RUMORS) list.removeAt(list.lastIndex)
        return true
    }

    /** Talk from around the league, some of it planted. */
    private fun talk(c: Career, n: Int) {
        val road = c.road
        val rng = dice(c, 100L + c.offseasonStep.ordinal)
        val clubs = road.loves.filterValues { it.isNotEmpty() }.keys.sorted()
        if (clubs.isEmpty()) return
        var heard = 0
        var guard = 0
        while (heard < n && guard++ < 60) {
            val team = clubs.random(rng)
            val real = road.loves.getValue(team)
            val star = real.random(rng)
            val who = if (rng.nextDouble() < TALK_TRUE) star
                else (star + rng.nextInt(-10, 11)).coerceIn(0, c.draft.prospects.size - 1).takeIf { it !in real } ?: continue
            if (hear(c, DraftRumor(team, who, RumorSource.TALK))) heard++
        }
    }

    /** What you've heard about one prospect. */
    fun rumorsAbout(c: Career, id: Int): List<DraftRumor> = if (c.road.season != c.draft.season) emptyList() else c.road.rumors.filter { it.prospect == id }

    fun line(c: Career, r: DraftRumor): String {
        val p = c.draft.prospects.getOrNull(r.prospect) ?: return ""
        val club = c.info(r.teamId).club
        val who = "${p.spotLabel} ${p.name}"
        return when (r.source) {
            RumorSource.TALK -> "$club is said to like $who."
            RumorSource.PRO_DAY -> "$club had its top people at $who's workout."
            RumorSource.VISIT -> "$who says $club can't stop calling him."
        }
    }

    private fun admirers(c: Career, id: Int) = c.road.loves.filter { id in it.value }.keys.sorted()

    // ---------- pro days and private workouts ----------

    /** One college's pro day: everyone there you could scout, best first. */
    class ProDay(val college: String, val prospects: List<Player>, val attended: Boolean)

    /** Pro days worth a flight: colleges with prospects on your side of the ball, the best class first. */
    fun proDays(c: Career): List<ProDay> = Draft.prospects(c).filter { FrontOffice.ownsPosition(c.role, it.position) && it.college.isNotBlank() }
        .groupBy { it.college }.map { (school, list) -> ProDay(school, list, school in c.road.proDays) }
        .sortedByDescending { d -> d.prospects.sumOf { pull(it.id) } }

    /** How much a trip to see a prospect is worth before you know anything about him. */
    private fun pull(id: Int) = 100.0 / (id + 12)

    private fun closed(c: Career): String? = if (isOpen(c)) null else if (started(c)) "The travel season is over" else "Trips start after the combine"

    /** Fly to a college's pro day: a closer look at every prospect there on your side of the ball. Returns a problem, or null. */
    fun attend(c: Career, college: String): String? {
        val road = state(c)
        closed(c)?.let { return it }
        if (college in road.proDays) return "You've been there"
        if (road.flights <= 0) return "No trips left"
        val there = proDays(c).firstOrNull { it.college == college }?.prospects ?: return "Nobody to see there"
        road.flights--
        road.proDays += college
        there.forEach { look(c, it.id, 1) }
        there.take(3).forEach { p -> admirers(c, p.id).take(1).forEach { hear(c, DraftRumor(it, p.id, RumorSource.PRO_DAY)) } }
        return null
    }

    /** Fly out for a private workout with one prospect: afterwards you know everything about him. */
    fun workout(c: Career, id: Int): String? {
        val road = state(c)
        closed(c)?.let { return it }
        val p = c.draft.prospects.getOrNull(id) ?: return "No such prospect"
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (id in road.workouts) return "You've worked him out"
        if (road.flights <= 0) return "No trips left"
        road.flights--
        road.workouts += id
        look(c, id, Draft.MAX_LEVEL)
        maybeLeak(c, id, 0.4)
        return null
    }

    /** Bring a prospect to your building: a closer look, his personality, and who else is after him. */
    fun visit(c: Career, id: Int): String? {
        val road = state(c)
        closed(c)?.let { return it }
        val p = c.draft.prospects.getOrNull(id) ?: return "No such prospect"
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball"
        if (id in road.visited) return "He's been here"
        if (road.visits <= 0) return "No visits left"
        road.visits--
        road.visited += id
        look(c, id, 1)
        admirers(c, id).take(2).forEach { hear(c, DraftRumor(it, id, RumorSource.VISIT)) }
        maybeLeak(c, id, 0.25)
        return null
    }

    private fun look(c: Career, id: Int, levels: Int) { c.draft.scouted[id] = (Draft.level(c, id) + levels).coerceAtMost(Draft.MAX_LEVEL) }

    private fun maybeLeak(c: Career, id: Int, chance: Double) {
        if (dice(c, 10_000L + id * 7L + (if (id in c.road.workouts) 1 else 0)).nextDouble() < chance) c.road.leaked += id
    }

    /** You have seen him in person: his personality is known whatever the scouts have. */
    fun metHim(c: Career, id: Int) = c.road.season == c.draft.season && (id in c.road.visited || id in c.road.workouts)

    /** How he looked in front of you against where the media rank him: 1 better, 0 as expected, -1 worse, null = you weren't there. */
    fun showing(c: Career, id: Int): Int? {
        val road = c.road
        val p = c.draft.prospects.getOrNull(id) ?: return null
        if (road.season != c.draft.season || (p.college !in road.proDays && id !in road.workouts) || !FrontOffice.ownsPosition(c.role, p.position)) return null
        val around = ((id - 10).coerceAtLeast(0)..(id + 10).coerceAtMost(c.draft.prospects.size - 1)).map { Draft.trueGrade(c.draft.prospects[it]) }.sorted()
        val d = Draft.trueGrade(p) - around[around.size / 2]
        return if (d > 2.0) 1 else if (d < -2.0) -1 else 0
    }

    /** The staff use every trip and half the visits you left: your board first, then the best players at your thin spots. */
    private fun staffFinish(c: Career) {
        val road = c.road
        val s = c.draft
        // They travel before draft weekend opens, so look as if it were still free agency.
        val step = c.offseasonStep
        c.offseasonStep = OffseasonStep.FREE_AGENCY
        fun open(id: Int) = Draft.level(c, id) < Draft.MAX_LEVEL && FrontOffice.ownsPosition(c.role, s.prospects[id].position)
        var guard = 0
        while (road.flights > 0 && guard++ < 20) {
            val star = s.board.firstOrNull { open(it) && it !in road.workouts }
            val problem = if (star != null) workout(c, star)
                else proDays(c).firstOrNull { !it.attended }?.let { attend(c, it.college) } ?: break
            if (problem != null) break
        }
        val wanted = s.board.filter { it !in road.visited && open(it) } +
            s.prospects.indices.take(150).filter { it !in s.board && it !in road.visited && open(it) }
                .sortedByDescending { FrontOffice.need(c.roster, s.prospects[it].position) * 2 - it * 0.4 }
        wanted.take(road.visits / 2).forEach { visit(c, it) }
        c.offseasonStep = step
        road.flights = 0
        road.visits = 0
    }

    /** A prospect you hosted joins you: he remembers who wanted him. */
    internal fun welcome(c: Career, id: Int, joined: Player) {
        if (!metHim(c, id)) return
        val i = c.roster.indexOfFirst { it.id == joined.id }
        if (i >= 0) c.roster[i] = c.roster[i].copy(morale = Morale.HAPPY)
    }
}
