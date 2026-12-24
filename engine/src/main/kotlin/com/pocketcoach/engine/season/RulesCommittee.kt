package com.pocketcoach.engine.season

import com.pocketcoach.engine.sim.GameRules
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** The rulebook a career's games are played under, this offseason's proposal, and every past proposal. */
@Serializable
class Rulebook(
    var rules: GameRules = GameRules(),
    /** The competition committee's proposal this offseason (null when it proposed nothing). */
    var proposal: RuleProposalState? = null,
    var history: MutableList<RuleChangeRecord> = mutableListOf(),
)

/** A proposal waiting to take effect at the start of [season]. The user can have his club lobby against it until then. */
@Serializable
class RuleProposalState(val id: String, val season: Int, var vetoed: Boolean = false)

/** What happened to one proposal: adopted, or voted down. */
@Serializable
class RuleChangeRecord(val season: Int, val id: String, val title: String, val adopted: Boolean)

/** One change the committee can make, with the real-world reasoning behind it. */
class RuleProposal(
    val id: String,
    val title: String,
    /** What changes on the field, in one sentence. */
    val summary: String,
    /** Why the committee wants it (the real debate around it). */
    val why: String,
    /** How likely the committee is to pick this one when it can (relative). */
    val weight: Double,
    val fits: (GameRules) -> Boolean,
    val apply: (GameRules) -> GameRules,
)

/**
 * The NFL competition committee, like the real one: it meets around the scouting combine and brings proposals to the
 * league meeting in March, where 24 of the 32 clubs must vote yes. The league changes something most years, but only
 * some of it touches how a game is played, so here a rule changes every few seasons. The user sees each proposal in the
 * offseason and can have his club lobby against it, which sinks it. Changes take effect when the next season starts.
 *
 * Only rules the game actually plays by are proposed ([GameRules]); every proposal is a change that is really being
 * talked about in the league.
 */
object RulesCommittee {
    /** Chance the clubs vote on something that changes the game in a given year. */
    const val YEARLY_CHANCE = 0.35

    val proposals: List<RuleProposal> = listOf(
        RuleProposal(
            "touchback_30", "Kickoff touchbacks move back to the 30",
            "A kickoff that reaches the end zone in the air comes out to the 30 instead of the 35.",
            "The 35 brought returns back, but some kickers now aim for the end zone late in games on purpose. Moving the spot changes the math again.",
            weight = 0.7, fits = { it.kickoffTouchback == 35 }, apply = { it.copy(kickoffTouchback = 30) },
        ),
        RuleProposal(
            "touchback_35", "Kickoff touchbacks move to the 35",
            "A kickoff that reaches the end zone in the air comes out to the 35 instead of the 30.",
            "With the ball at the 30, too many teams just boot it out of the end zone. The 35 punishes that and brings returns back, as it did in 2025.",
            weight = 1.0, fits = { it.kickoffTouchback == 30 }, apply = { it.copy(kickoffTouchback = 35) },
        ),
        RuleProposal(
            "pat_20", "The extra point moves back to the 20",
            "Extra-point kicks are snapped from the 20, making them 38-yard kicks instead of 33.",
            "Kickers have caught up with the 2015 change and make about 95% again. A longer kick puts some doubt back in and nudges coaches to go for two.",
            weight = 0.8, fits = { it.patSnapFrom == 15 }, apply = { it.copy(patSnapFrom = 20) },
        ),
        RuleProposal(
            "pat_15", "The extra point returns to the 15",
            "Extra-point kicks go back to being snapped from the 15 (a 33-yard kick).",
            "Coaches complained that games were being decided by missed extra points rather than football. The clubs are undoing the change.",
            weight = 0.4, fits = { it.patSnapFrom > 15 }, apply = { it.copy(patSnapFrom = 15) },
        ),
        RuleProposal(
            "two_from_1", "Two-point tries from the 1",
            "Two-point tries are snapped from the 1 instead of the 2.",
            "More teams would go for two and line up to run it, and fans like the drama. Clubs have floated this one for years.",
            weight = 0.7, fits = { it.twoPointFrom == 2 }, apply = { it.copy(twoPointFrom = 1) },
        ),
        RuleProposal(
            "two_from_2", "Two-point tries go back to the 2",
            "Two-point tries are snapped from the 2 again.",
            "From the 1, going for two became automatic, and the extra point almost disappeared. The clubs want the choice to be hard again.",
            weight = 0.5, fits = { it.twoPointFrom == 1 }, apply = { it.copy(twoPointFrom = 2) },
        ),
        RuleProposal(
            "ot_15", "Regular-season overtime goes back to 15 minutes",
            "Overtime in the regular season is 15 minutes instead of 10.",
            "Now that both teams always get the ball, 10 minutes often isn't enough to settle it. A longer period means fewer ties, at the cost of more snaps for tired players.",
            weight = 0.8, fits = { it.otMinutes == 10 }, apply = { it.copy(otMinutes = 15) },
        ),
        RuleProposal(
            "ot_10", "Regular-season overtime is cut to 10 minutes",
            "Overtime in the regular season is 10 minutes instead of 15.",
            "Player safety: the league shortened overtime in 2017 for the same reason, to protect tired players, especially before a Thursday game.",
            weight = 0.6, fits = { it.otMinutes == 15 }, apply = { it.copy(otMinutes = 10) },
        ),
        RuleProposal(
            "tush_push_ban", "The tush push is banned",
            "Teammates can't push or pull the ball carrier, so quarterback sneaks lose their extra shove.",
            "In 2025 a ban got 22 of the 24 votes it needed. Critics call it unsafe and automatic; the clubs that run it best say everyone else should learn to stop it.",
            weight = 1.2, fits = { it.tushPush }, apply = { it.copy(tushPush = false) },
        ),
        RuleProposal(
            "tush_push_back", "Pushing the runner is legal again",
            "Teammates may push the ball carrier, so the tush push is back.",
            "Officials struggled to tell a push from a block in the pile, and short yardage got messy. The clubs are dropping the ban.",
            weight = 0.3, fits = { !it.tushPush }, apply = { it.copy(tushPush = true) },
        ),
        RuleProposal(
            "dpi_15", "Pass interference is capped at 15 yards",
            "Defensive pass interference costs 15 yards at most instead of placing the ball at the spot of the foul.",
            "One flag on a deep throw can be worth 50 yards. College football caps the penalty at 15, and clubs have asked to do the same.",
            weight = 0.7, fits = { it.dpiSpotFoul }, apply = { it.copy(dpiSpotFoul = false) },
        ),
        RuleProposal(
            "dpi_spot", "Pass interference is a spot foul again",
            "Defensive pass interference puts the ball at the spot of the foul.",
            "Beaten defenders learned to grab first and give up 15 yards instead of a touchdown. The clubs want the old rule back.",
            weight = 0.6, fits = { !it.dpiSpotFoul }, apply = { it.copy(dpiSpotFoul = true) },
        ),
        RuleProposal(
            "onside_4th_20", "4th and 20 replaces the onside kick",
            "Instead of an onside kick, a team can keep the ball by converting a 4th and 20 from its own 20.",
            "Onside kicks almost never work under the new kickoff rules. This gives a trailing team a real chance, and clubs have voted on it several times.",
            weight = 0.9, fits = { !it.onsideFourthAnd20 }, apply = { it.copy(onsideFourthAnd20 = true) },
        ),
        RuleProposal(
            "onside_kick_back", "The onside kick returns",
            "Teams that need the ball back must recover an onside kick again.",
            "Trailing teams with a great quarterback were getting the ball back too often. The clubs are going back to the kick.",
            weight = 0.4, fits = { it.onsideFourthAnd20 }, apply = { it.copy(onsideFourthAnd20 = false) },
        ),
    )

    fun byId(id: String): RuleProposal? = proposals.firstOrNull { it.id == id }

    /** The proposal waiting for the user this offseason, if any. */
    fun pending(c: Career): Pair<RuleProposal, RuleProposalState>? {
        val st = c.rulebook.proposal ?: return null
        val p = byId(st.id) ?: return null
        return p to st
    }

    /**
     * The committee meets (called when the offseason begins, after season [Career.season]). It may propose one
     * change for the next season. Adds a news line and returns the proposal, if any.
     */
    fun meet(c: Career): RuleProposal? {
        val book = c.rulebook
        val next = c.season + 1
        if (book.proposal?.season == next) return byId(book.proposal!!.id) // already met this offseason
        book.proposal = null
        val rng = Random(c.worldSeed * 59 + c.season * 7919L + 0x2B1E)
        var chance = YEARLY_CHANCE
        // Right after a change, the league usually lets it settle.
        if (book.history.any { it.season == c.season && it.adopted }) chance *= 0.5
        if (rng.nextDouble() >= chance) return null
        val open = proposals.filter { it.fits(book.rules) }
        if (open.isEmpty()) return null
        var roll = rng.nextDouble() * open.sumOf { it.weight }
        val pick = open.firstOrNull { roll -= it.weight; roll < 0 } ?: open.last()
        book.proposal = RuleProposalState(pick.id, next)
        c.news.add(0, "Competition committee proposal for $next: ${pick.title.replaceFirstChar { it.lowercase() }}. Your club can lobby against it before the season.")
        return pick
    }

    /** Lobby against (or stop lobbying against) this offseason's proposal. */
    fun setVeto(c: Career, veto: Boolean) {
        c.rulebook.proposal?.vetoed = veto
    }

    /** The new season starts: the proposal becomes a rule unless the user's club got it voted down. Returns the news line. */
    fun enact(c: Career): String? {
        val book = c.rulebook
        val st = book.proposal ?: return null
        book.proposal = null
        val p = byId(st.id) ?: return null
        val adopted = !st.vetoed && p.fits(book.rules)
        if (adopted) book.rules = p.apply(book.rules)
        book.history += RuleChangeRecord(st.season, p.id, p.title, adopted)
        val line = if (adopted) "New rule for ${st.season}: ${p.title.replaceFirstChar { it.lowercase() }}." else "Voted down: \"${p.title.replaceFirstChar { it.lowercase() }}\" fell short of 24 votes and will not happen in ${st.season}."
        c.news.add(0, line)
        return line
    }
}
