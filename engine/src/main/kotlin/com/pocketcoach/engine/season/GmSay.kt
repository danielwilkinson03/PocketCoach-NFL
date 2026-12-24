package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** How much of the roster is really yours to decide. */
enum class SayLevel(val label: String, val blurb: String) {
    GM_DECIDES("GM has the final word", "The GM looks at every trade that matters and your picks in the first three rounds, and can overrule you."),
    SHARED("Shared say", "The GM only steps in on blockbuster trades and your first-round picks."),
    FULL("Full control", "The roster is yours. The GM no longer overrules you."),
}

@Serializable
class SayState(
    val teamId: String,
    /** 0..100, see [GmSay.level]. */
    var points: Int,
    /** Which of the club's GMs this standing is with ([GmState.generation]). */
    var generation: Int = 0,
    /** League year you last put your foot down in. */
    var footDown: Int = 0,
)

/** What the GM thinks of a move: [blocked] = he'll overrule it, [uneasy] = he'll allow it but won't like it. */
class GmView(val blocked: Boolean, val uneasy: Boolean, val reason: String)

/**
 * Coach's say with the GM. New coaches answer to the general manager, who can overrule a trade or a draft pick he
 * thinks is a mistake. Winning, delivering and staying around earn more say, up to full control. His view is worked out
 * from the move itself (no dice), so the screens can show it before you commit.
 */
object GmSay {
    const val SHARED_AT = 45
    const val FULL_AT = 80
    /** What putting your foot down costs in GM trust, and the trust you need to try. */
    const val FOOT_DOWN_COST = 8
    const val FOOT_DOWN_TRUST = 25

    private val FINE = GmView(false, false, "")

    fun state(c: Career): SayState {
        val gm = GeneralManagers.state(c)
        val s = c.moves.say?.takeIf { it.teamId == c.userTeamId } ?: SayState(c.userTeamId, start(c), gm.generation).also { c.moves.say = it }
        if (s.generation != gm.generation) {
            // A new GM has to learn to trust you.
            s.generation = gm.generation
            s.points = (s.points - 12).coerceAtLeast(0)
        }
        return s
    }

    /** Your name and your winning seasons here decide where you start. */
    private fun start(c: Career): Int = (12 + c.reputation / 2 + 8 * c.history.count { it.teamId == c.userTeamId && it.wins > it.losses }).coerceIn(10, 85)

    /** A coordinator never has the last word on the roster. */
    fun level(c: Career): SayLevel {
        if (c.role != Role.HC) return SayLevel.GM_DECIDES
        val p = state(c).points
        return when { p >= FULL_AT -> SayLevel.FULL; p >= SHARED_AT -> SayLevel.SHARED; else -> SayLevel.GM_DECIDES }
    }

    /** How big an objection he lets go. */
    private fun tolerance(c: Career): Double = (if (level(c) == SayLevel.SHARED) 60 else 36) + (if (c.role == Role.HC) (GeneralManagers.state(c).confidence - 50) * 0.4 else 0.0)

    private fun judge(c: Career, objections: List<Pair<Double, String>>): GmView {
        val worst = objections.maxByOrNull { it.first } ?: return FINE
        val total = worst.first + (objections.sumOf { it.first } - worst.first) * 0.4
        val t = tolerance(c)
        return when { total > t -> GmView(true, false, worst.second); total > t - 14 -> GmView(false, true, worst.second); else -> FINE }
    }

    // ---------- trades ----------

    fun trade(c: Career, t: TradeOffer): GmView {
        val lvl = level(c)
        if (lvl == SayLevel.FULL) return FINE
        val mine = t.sendPlayers.mapNotNull { id -> c.roster.firstOrNull { it.id == id } }
        val theirs = FrontOffice.rosterOf(c, t.teamId).filter { it.id in t.getPlayers }
        fun picks(keys: List<String>) = keys.mapNotNull { k -> c.office.picks.firstOrNull { it.key == k } }
        val give = mine.sumOf { FrontOffice.playerValue(c, it) } + picks(t.sendPicks).sumOf { FrontOffice.pickValue(c, it) }
        val get = theirs.sumOf { FrontOffice.playerValue(c, it) } + picks(t.getPicks).sumOf { FrontOffice.pickValue(c, it) }
        // Small moves are yours to make.
        if (maxOf(give, get) < if (lvl == SayLevel.SHARED) 260 else 60) return FINE
        val out = mutableListOf<Pair<Double, String>>()
        // Every club wants to win a trade by a little; he minds when it's a lot.
        if (give - get > 40) out += ((give / get.coerceAtLeast(10.0) - 1.15) * 100).coerceIn(0.0, 150.0) to "We're giving up too much."
        val best = mine.filter { Holdouts.of(c, it.id) == null }.maxByOrNull { it.overall }
        val back = theirs.maxOfOrNull { it.overall } ?: 0
        when (GeneralManagers.state(c).gm.style) {
            GmStyle.WIN_NOW -> if (best != null && best.overall >= 80 && back < best.overall - 3) out += 40.0 to "${best.name} helps us win now. I'm not trading him for the future."
            GmStyle.BUILDER -> if (picks(t.sendPicks).any { it.round == 1 } && picks(t.getPicks).none { it.round == 1 }) out += 34.0 to "We build through the draft. I don't like giving up a first-round pick."
            GmStyle.BUDGET_HAWK -> (theirs.sumOf { it.salaryK } - mine.sumOf { it.salaryK }).let { if (it > 8_000) out += (30.0 + (it - 8_000) / 1_000.0) to "That adds ${FrontOffice.money(it)} a year to the payroll." }
            GmStyle.SHOWMAN -> if (best != null && best.overall >= 86 && back < best.overall - 2) out += 42.0 to "Fans buy tickets to see ${best.name}."
            GmStyle.SPOTLIGHT -> if (best != null && best.overall >= 86 && back < best.overall - 2) out += 38.0 to "${best.name} puts us on national television."
            GmStyle.OLD_SCHOOL -> mine.firstOrNull { Captains.isCaptain(c, it.id) }?.let { out += 42.0 to "${it.name} is a captain. You don't trade a captain." }
        }
        return judge(c, out)
    }

    // ---------- draft picks ----------

    fun pick(c: Career, prospect: Int): GmView {
        val lvl = level(c)
        val on = Draft.onClock(c) ?: return FINE
        if (c.role != Role.HC || lvl == SayLevel.FULL || on.round > (if (lvl == SayLevel.SHARED) 1 else 3)) return FINE
        val p = Draft.prospect(c, prospect) ?: return FINE
        val no = Draft.currentPick(c)
        val out = mutableListOf<Pair<Double, String>>()
        val reach = p.id + 1 - no
        // Know a player inside out and the GM listens.
        val homework = if (Draft.level(c, prospect) >= Draft.MAX_LEVEL) 0.7 else 1.0
        if (reach > 0) out += (reach / (14 + no * 0.5) * 36 * homework).coerceAtMost(150.0) to "Nobody else has him this high. The media rank him No. ${p.id + 1}, and we can get him later."
        if (p.position == Position.K || p.position == Position.P) out += 90.0 to "We're not using this pick on a kicker."
        val qb = c.roster.filter { it.position == Position.QB }.maxByOrNull { it.overall }
        if (p.position == Position.QB && on.round == 1 && qb != null && qb.overall >= 86 && qb.age <= 31) out += 44.0 to "We have ${qb.name}. We don't need a quarterback."
        return judge(c, out)
    }

    // ---------- the final word ----------

    /** Why you can't put your foot down, or null when you can. */
    fun footDownProblem(c: Career): String? = when {
        c.role != Role.HC -> "Only a head coach can push back"
        state(c).footDown == FrontOffice.leagueYear(c) -> "You already put your foot down this year"
        GeneralManagers.state(c).confidence < FOOT_DOWN_TRUST -> "You need $FOOT_DOWN_TRUST trust with the GM to insist"
        else -> null
    }

    /** Does the GM stop a move? Returns his answer when he does. [insist] = you put your foot down (once a year, costs trust). */
    fun stops(c: Career, view: GmView, what: String, insist: Boolean): String? {
        val gm = GeneralManagers.state(c)
        if (!view.blocked) {
            if (view.uneasy && c.role == Role.HC) gm.confidence = (gm.confidence - 2).coerceAtLeast(0)
            return null
        }
        if (insist && footDownProblem(c) == null) {
            state(c).footDown = FrontOffice.leagueYear(c)
            gm.confidence = (gm.confidence - FOOT_DOWN_COST).coerceAtLeast(0)
            log(gm, "You put your foot down over $what. The GM gave in, and won't forget it.")
            return null
        }
        log(gm, "The GM overruled $what.")
        return "${gm.gm.name} overruled you: \"${view.reason}\""
    }

    private fun log(gm: GmState, line: String) {
        if (gm.log.firstOrNull() == line) return
        gm.log.add(0, line)
        while (gm.log.size > 12) gm.log.removeAt(gm.log.lastIndex)
    }

    /** The season is graded (0..100): good years earn you more say. Returns news. */
    fun closeSeason(c: Career, grade: Int): List<String> {
        if (c.role != Role.HC) return emptyList()
        val s = state(c)
        val before = level(c)
        val run = when { c.champion == c.userTeamId -> 12; Postseason.seed(c, c.userTeamId) > 0 -> 3; else -> 0 }
        val change = ((grade - 50) / 3).coerceIn(-10, 12) + 3 + run + ((GeneralManagers.state(c).confidence - 50) / 10.0).roundToInt()
        s.points = (s.points + change).coerceIn(0, 100)
        val now = level(c)
        return when {
            now > before && now == SayLevel.FULL -> listOf("You've earned full control of the roster. The GM won't overrule you anymore.")
            now > before -> listOf("You've earned more say: the GM now only steps in on blockbuster trades and first-round picks.")
            now < before -> listOf("After this season the GM is taking back some control over the roster.")
            else -> emptyList()
        }
    }

    /** "24 more points for full control" for the GM page. */
    fun nextStep(c: Career): String {
        val p = state(c).points
        return when (level(c)) {
            SayLevel.GM_DECIDES -> "$p of $SHARED_AT for a shared say"
            SayLevel.SHARED -> "$p of $FULL_AT for full control"
            SayLevel.FULL -> "$p. Drop below $FULL_AT and the GM has a say again"
        }
    }
}
