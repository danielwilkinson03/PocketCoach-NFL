package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.Names
import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * What kind of boss a general manager is. The style sets what the GM asks of you each season, how hard bad
 * results land (patience) and how freely money flows (generosity); each GM also has their own numbers around it.
 */
@Serializable
enum class GmStyle(
    val label: String,
    val blurb: String,
    val cares: String,
    /** Typical patience and generosity (1..99) for this style. */
    val patience: Int,
    val generosity: Int,
) {
    WIN_NOW("Win-now", "Spent big to get here and wants trophies now, not in five years.", "Wins, rankings and the playoff", 25, 70),
    BUILDER("Roster builder", "Thinks in five-year plans: draft well, develop them, keep them.", "Young players getting snaps and getting better", 75, 55),
    BUDGET_HAWK("Budget hawk", "Came up through the business office. Every dollar has to earn its keep.", "Staying on budget and getting value for money", 50, 25),
    SHOWMAN("Showman", "Sells tickets and suites, and knows what fills them.", "Rivalry wins and a loud building", 45, 65),
    SPOTLIGHT("Spotlight seeker", "Wants the club in prime time and in every headline.", "The power rankings and big-stage wins", 40, 55),
    OLD_SCHOOL("Old school", "A former coach. Loyal and patient, but hates drama.", "A close locker room and doing things the right way", 70, 45),
}

/** One club's general manager. Names are generated (no real people). */
@Serializable
class GeneralManager(
    val name: String,
    /** Birth year. */
    val born: Int,
    val style: GmStyle,
    /** 1..99: high = slow to blame the coach. */
    val patience: Int,
    /** 1..99: high = bigger staff budget and more facilities money. */
    val generosity: Int,
    /** First season on the job at this club. */
    val since: Int,
    /** Where they came from, for the profile. */
    val background: String,
) {
    fun age(season: Int) = season - born
}

/** Something the GM wants this season, on top of the season goals. */
@Serializable
enum class DemandKind { BEAT_RIVAL, POWER_RANKING, PLAY_YOUTH, PLAYOFF_WIN, CHEMISTRY, UNDER_BUDGET }

@Serializable
class GmDemand(
    val kind: DemandKind,
    val text: String,
    val target: Int,
    val season: Int,
    val opponentId: String = "",
    /** You agreed to it at the preseason meeting (pushing back drops it). */
    var accepted: Boolean = true,
    var met: Boolean? = null,
)

/** What tapping a meeting answer does. Outcomes with a roll are settled when you tap. */
@Serializable
enum class GmAction {
    AGREE_DEMAND, PUSH_BACK, ASK_BUDGET, OFFER_SAVINGS, KEEP_BUDGET,
    ASK_PATIENCE, TAKE_BLAME, BLAME_INJURIES, THANK, ASK_FACILITIES,
    ASK_RESOURCES, COMMIT_PRIORITIES, NOTHING,
}

@Serializable
class GmChoice(val label: String, val effect: String, val action: GmAction, val enabled: Boolean = true, val why: String = "")

@Serializable
class GmTopic(val prompt: String, val choices: List<GmChoice>, var answered: Int? = null, var result: String = "")

@Serializable
enum class MeetingKind(val label: String) { PRESEASON("Preseason meeting"), MIDSEASON("Midseason check-in"), REVIEW("End-of-season review") }

@Serializable
class GmMeeting(val kind: MeetingKind, val season: Int, val intro: String, val topics: List<GmTopic>) {
    val done get() = topics.all { it.answered != null }
}

/** Your club's general manager and your relationship with them. Belongs to the club, like facilities. */
@Serializable
class GmState(
    val teamId: String,
    var gm: GeneralManager,
    /** 0..100: how much the GM trusts you. Low trust can cost you the job; high trust can save it once. */
    var confidence: Int = 55,
    var demand: GmDemand? = null,
    var meeting: GmMeeting? = null,
    /** Staff budget change agreed for this season, in percent (+10 after a granted ask, -5 after offering savings). */
    var budgetPct: Int = 0,
    var budgetSeason: Int = 0,
    /** Season the GM stood by you after the owner wanted you out (once per GM). */
    var stoodBySeason: Int = 0,
    /** Season you went over the GM's head to the owner (once per job). */
    var ownerSeason: Int = 0,
    /** How many times the GM has changed at this club (picks the next GM). */
    var generation: Int = 0,
    /** Recent moments, newest first. */
    val log: MutableList<String> = mutableListOf(),
)

/**
 * The general manager (approved December 2026): a boss with a personality who sets your staff budget and
 * facilities money, meets with you three times a season, makes one demand a season, decides with the hot seat
 * whether you keep your job, and can leave and be replaced. As OC or DC your boss is the head coach, so the GM's
 * meetings and demands go to them; you only see the GM's profile.
 */
object GeneralManagers {
    const val MIDSEASON_WEEK = 9

    private val femaleFirst = listOf("Allison", "Andrea", "Beth", "Carla", "Dana", "Erin", "Gwen", "Heather", "Jill", "Karen",
        "Laura", "Lisa", "Megan", "Monica", "Nora", "Renee", "Sandra", "Tracy", "Valerie", "Wendy")
    private val backgrounds = listOf(
        "Former assistant general manager of a title team", "Former pro quarterback", "Started as a scouting intern",
        "Spent 20 years in the salary cap office", "Former player agent", "Former college scouting director",
        "Former league office executive", "Former pro personnel director",
    )

    fun state(c: Career): GmState {
        val s = c.gm
        if (s != null && s.teamId == c.userTeamId) return s
        val fresh = GmState(c.userTeamId, forClub(c, c.userTeamId, c.season), confidence = startConfidence(c))
        c.gm = fresh
        return fresh
    }

    /** The GM at any club (same every time for a club and season, so job offers can show who you'd work for). */
    fun forClub(c: Career, teamId: String, season: Int, generation: Int = 0, newHire: Boolean = false): GeneralManager {
        val rng = Random(c.worldSeed + teamId.hashCode() * 131L + generation * 7919L)
        val style = GmStyle.entries[rng.nextInt(GmStyle.entries.size)]
        val first = if (rng.nextInt(100) < 18) femaleFirst[rng.nextInt(femaleFirst.size)] else Names.first[rng.nextInt(Names.first.size)]
        val name = "$first ${Names.lastFor(first, rng)}"
        val prestige = c.ts(teamId)?.prestige ?: 50
        // Big clubs hire win-now GMs more often... and pay more, whoever it is.
        val gen = (style.generosity + rng.nextInt(-15, 16) + (prestige - 50) / 5).coerceIn(5, 95)
        val pat = (style.patience + rng.nextInt(-15, 16) - (prestige - 50) / 6).coerceIn(5, 95)
        val since = if (newHire) season else season - rng.nextInt(0, 9)
        return GeneralManager(name, season - rng.nextInt(42, 66), style, pat, gen, since, backgrounds[rng.nextInt(backgrounds.size)])
    }

    private fun startConfidence(c: Career) = (45 + (c.reputation - 40) / 4).coerceIn(35, 65)

    // ---------- money ----------

    /** Multiplier on the coordinators' staff budget: the GM's generosity plus this season's budget meeting. */
    fun staffBudgetFactor(c: Career): Double {
        val s = state(c)
        val meeting = if (s.budgetSeason == c.season) s.budgetPct / 100.0 else 0.0
        return 0.85 + s.gm.generosity * 0.003 + meeting
    }

    /** Multiplier on the yearly facilities budget (builders and showmen push more money into buildings). */
    fun facilitiesFactor(c: Career): Double {
        val s = state(c)
        val bonus = when (s.gm.style) { GmStyle.BUILDER, GmStyle.SHOWMAN -> 0.08; GmStyle.BUDGET_HAWK -> -0.06; else -> 0.0 }
        return 0.88 + s.gm.generosity * 0.0024 + bonus
    }

    /** How hard results move the hot seat under this GM (head coaches only; a coordinator's boss is the head coach). */
    fun pressure(c: Career): Double {
        if (c.role != Role.HC) return 1.0
        return 1.3 - state(c).gm.patience * 0.006
    }

    fun scaleHotSeat(c: Career, delta: Int): Int = if (delta > 0) (delta * pressure(c)).roundToInt() else delta

    // ---------- the season ----------

    /** Season start: the GM sets this season's demand and calls you in (head coaches). */
    fun seasonStart(c: Career) {
        val s = state(c)
        if (c.role != Role.HC) { s.demand = null; s.meeting = null; return }
        val demand = makeDemand(c)
        s.demand = demand
        val lvl = Goals.level(c)
        val intro = "${s.gm.name} goes over the season. \"This is a ${lvl.label.lowercase()}. ${lvl.blurb}\"" +
            (demand?.let { " And one more thing: \"${it.text}.\"" } ?: "")
        val topics = mutableListOf<GmTopic>()
        if (demand != null) {
            val canPushBack = s.confidence >= 35
            topics += GmTopic("The GM wants you to ${demand.text.replaceFirstChar { it.lowercase() }}.", listOf(
                GmChoice("Agree", "Trust +3 now. Deliver for +10 trust and a cooler hot seat; miss it and both go the wrong way.", GmAction.AGREE_DEMAND),
                GmChoice("Push back", "Trust -6, and the demand is dropped.", GmAction.PUSH_BACK, enabled = canPushBack,
                    why = if (canPushBack) "" else "The GM isn't asking. You need more trust to push back."),
            ))
        }
        topics += GmTopic("Your staff budget is ${FrontOffice.money(Staff.budgetK(c))} for the coordinators.", listOf(
            GmChoice("Ask for 10% more", "The GM may say yes (more trust and a generous GM help). A no costs a little trust.", GmAction.ASK_BUDGET),
            GmChoice("Offer to save 5%", "Smaller budget, more trust (a budget hawk loves it).", GmAction.OFFER_SAVINGS),
            GmChoice("Keep it as is", "No change.", GmAction.KEEP_BUDGET),
        ))
        s.meeting = GmMeeting(MeetingKind.PRESEASON, c.season, intro, topics)
        s.log.add(0, "${c.season} preseason: ${s.gm.name} called you in." + (demand?.let { " Demand: ${it.text}." } ?: ""))
        trimLog(s)
    }

    private fun makeDemand(c: Career): GmDemand? {
        val s = state(c)
        val lvl = Goals.level(c)
        val rival = c.schedule.filter { it.involves(c.userTeamId) && !Postseason.isPlayoffGame(it) && it.rivalry.isNotEmpty() }
            .maxByOrNull { c.ts(it.opponentOf(c.userTeamId))?.prestige ?: 0 }
        val rankTarget = when (lvl) { JobLevel.POWERHOUSE -> 5; JobLevel.CONTENDER -> 8; else -> 12 }
        val canRank = lvl != JobLevel.BUILDING || c.userSeason.prestige >= 40
        return when (s.gm.style) {
            GmStyle.SHOWMAN -> rival?.let { g ->
                val opp = g.opponentOf(c.userTeamId)
                GmDemand(DemandKind.BEAT_RIVAL, "Beat ${c.info(opp).club} (${g.rivalry}). The whole town lives for it", 1, c.season, opp)
            } ?: GmDemand(DemandKind.PLAYOFF_WIN, "Win a playoff game. The town is starving for one", 1, c.season)
            GmStyle.SPOTLIGHT -> if (canRank) GmDemand(DemandKind.POWER_RANKING, "Finish the season in the top $rankTarget of the power rankings", rankTarget, c.season)
                else GmDemand(DemandKind.PLAYOFF_WIN, "Win a playoff game on national TV", 1, c.season)
            GmStyle.WIN_NOW -> if (lvl == JobLevel.POWERHOUSE || lvl == JobLevel.CONTENDER) GmDemand(DemandKind.POWER_RANKING, "Finish in the top $rankTarget of the power rankings", rankTarget, c.season)
                else GmDemand(DemandKind.PLAYOFF_WIN, "Win a playoff game this year", 1, c.season)
            GmStyle.BUILDER -> {
                val target = (youngStarters(c) + 1).coerceIn(4, 14)
                GmDemand(DemandKind.PLAY_YOUTH, "Have $target starters aged 25 or younger by the end of the season", target, c.season)
            }
            GmStyle.OLD_SCHOOL -> {
                val target = (c.chemistry + 5).coerceIn(55, 80)
                GmDemand(DemandKind.CHEMISTRY, "Keep the locker room together (team chemistry $target or better at season end)", target, c.season)
            }
            GmStyle.BUDGET_HAWK -> {
                val budget = Staff.budgetK(c)
                GmDemand(DemandKind.UNDER_BUDGET, "Keep the coordinators' pay under 90% of the staff budget", (budget * 0.9).roundToInt(), c.season)
            }
        }
    }

    /** Week start: the midseason check-in (head coaches). A meeting left unanswered for a week is skipped quietly. */
    fun weekStart(c: Career) {
        val s = state(c)
        s.meeting?.let { m -> if (!m.done && (m.kind != MeetingKind.PRESEASON || c.week > 2)) skip(c) }
        if (c.role != Role.HC || c.phase != SeasonPhase.REGULAR || c.week != MIDSEASON_WEEK) return
        val t = c.userSeason
        val played = t.games
        if (played == 0) return
        val onPace = c.expectedWins * played / c.schedule.count { it.involves(c.userTeamId) && !Postseason.isPlayoffGame(it) }.coerceAtLeast(1)
        val good = t.wins >= onPace - 0.3
        val hurt = WeekTodo.injuredStarters(c).size
        val intro = if (good) "${s.gm.name} stops by your office. \"${t.record}. I like what I'm seeing. Keep it going.\""
            else "${s.gm.name} stops by your office. \"${t.record} isn't what we talked about in August. What's going on?\""
        val choices = if (good) listOf(
            GmChoice("Ask for facilities money", "With enough trust, the GM adds money to the facilities fund. Trust -3 either way.", GmAction.ASK_FACILITIES,
                enabled = s.confidence >= 55, why = if (s.confidence >= 55) "" else "You need more of the GM's trust first."),
            GmChoice("Thank the GM for the support", "Trust +3.", GmAction.THANK),
            GmChoice("Keep it short", "No change.", GmAction.NOTHING),
        ) else listOf(
            GmChoice("Ask for patience", "A patient GM gives it (trust up, hot seat down). An impatient one doesn't like hearing it.", GmAction.ASK_PATIENCE),
            GmChoice("Take the blame", "Trust +3. Owning it plays well with any boss.", GmAction.TAKE_BLAME),
            GmChoice("Point to the injuries", if (hurt >= 2) "You have $hurt starters hurt: a fair point. Trust +1." else "Few starters are hurt, so it sounds like an excuse. Trust -4.", GmAction.BLAME_INJURIES),
            GmChoice("Keep it short", "No change.", GmAction.NOTHING),
        )
        s.meeting = GmMeeting(MeetingKind.MIDSEASON, c.season, intro, listOf(GmTopic("How do you answer?", choices)))
        s.log.add(0, "${c.season} week $MIDSEASON_WEEK: midseason check-in at ${t.record}.")
        trimLog(s)
    }

    /** After each of your games: the GM's trust moves with the things this GM cares about. */
    fun afterGame(c: Career, g: ScheduledGame, won: Boolean, winChance: Double) {
        if (c.role != Role.HC) return
        val s = state(c)
        val opp = g.opponentOf(c.userTeamId)
        var d = if (won) (if (winChance < 0.4) 2 else 0) else (if (winChance > 0.7) -3 else -1)
        when (s.gm.style) {
            GmStyle.SHOWMAN -> if (g.rivalry.isNotEmpty()) d += if (won) 4 else -4
            GmStyle.SPOTLIGHT -> if ((c.ts(opp)?.rank ?: 0) in 1..10) d += if (won) 4 else -1
            GmStyle.WIN_NOW -> d += if (won) 1 else -2
            else -> {}
        }
        s.confidence = (s.confidence + d).coerceIn(0, 100)
    }

    // ---------- meetings ----------

    /** Answer a meeting topic. Returns the result line. */
    fun answer(c: Career, topicIndex: Int, choiceIndex: Int): String? {
        val s = state(c)
        val m = s.meeting ?: return null
        val topic = m.topics.getOrNull(topicIndex) ?: return null
        if (topic.answered != null) return null
        val choice = topic.choices.getOrNull(choiceIndex) ?: return null
        if (!choice.enabled) return null
        val rng = Random(c.worldSeed + c.season * 409L + c.week * 31L + topicIndex)
        val r = apply(c, s, choice.action, rng)
        topic.answered = choiceIndex
        topic.result = r
        s.log.add(0, "${m.kind.label}: ${choice.label}. $r")
        trimLog(s)
        if (m.done) s.meeting = null.also { c.news.add(0, "You met with general manager ${s.gm.name}. $r") }
        return r
    }

    /** Skip the rest of a meeting: nothing changes (a demand you didn't push back on stands). */
    fun skip(c: Career) {
        val s = state(c)
        val m = s.meeting ?: return
        if (m.topics.any { it.answered == null }) s.log.add(0, "${m.kind.label}: skipped.")
        trimLog(s)
        s.meeting = null
    }

    private fun bump(s: GmState, d: Int) { s.confidence = (s.confidence + d).coerceIn(0, 100) }

    private fun apply(c: Career, s: GmState, a: GmAction, rng: Random): String {
        val gm = s.gm
        return when (a) {
            GmAction.AGREE_DEMAND -> { s.demand?.accepted = true; bump(s, 3); "You agreed. The GM will hold you to it." }
            GmAction.PUSH_BACK -> { s.demand?.accepted = false; bump(s, -6); "The GM dropped it, but didn't love hearing no." }
            GmAction.ASK_BUDGET -> {
                val last = c.history.lastOrNull { it.teamId == c.userTeamId }?.grade ?: 50
                val chance = (gm.generosity * 0.5 + s.confidence * 0.5 + (last - 50) * 0.5 - 20).coerceIn(5.0, 90.0)
                if (rng.nextInt(100) < chance) { s.budgetPct = 10; s.budgetSeason = c.season; bump(s, -1); "Granted: the staff budget is now ${FrontOffice.money(Staff.budgetK(c))}." }
                else { bump(s, -3); "Denied. \"We all have to live within our means.\"" }
            }
            GmAction.OFFER_SAVINGS -> {
                s.budgetPct = -5; s.budgetSeason = c.season
                bump(s, if (gm.style == GmStyle.BUDGET_HAWK) 7 else 3)
                "The staff budget drops to ${FrontOffice.money(Staff.budgetK(c))}. The GM appreciated it."
            }
            GmAction.KEEP_BUDGET -> "No change to the budget."
            GmAction.ASK_PATIENCE -> if (gm.patience >= 55) { bump(s, 2); c.hotSeat = (c.hotSeat - 3).coerceAtLeast(0); "\"You'll get your time.\" Hot seat cools a little." }
                else { bump(s, -4); "\"Patience is for people who are winning.\"" }
            GmAction.TAKE_BLAME -> { bump(s, 3); "The GM respects that you owned it." }
            GmAction.BLAME_INJURIES -> if (WeekTodo.injuredStarters(c).size >= 2) { bump(s, 1); "The GM nods. It's been a rough run of injuries." }
                else { bump(s, -4); "\"Everybody has injuries.\"" }
            GmAction.THANK -> { bump(s, 3); "The GM is glad to hear it." }
            GmAction.ASK_FACILITIES -> {
                bump(s, -3)
                if (s.confidence + gm.generosity / 2 + rng.nextInt(0, 30) >= 75) {
                    val gift = (Facilities.yearlyIncomeK(c) * (0.15 + gm.generosity / 400.0)).roundToInt()
                    Facilities.state(c).fundK += gift
                    "The GM found ${FrontOffice.money(gift)} for the facilities fund."
                } else "\"Not this year. Win and we'll talk.\""
            }
            GmAction.ASK_RESOURCES -> {
                if (s.confidence >= 60) { s.budgetPct = 8; s.budgetSeason = c.season + 1; bump(s, -2); "Next season's staff budget goes up 8%." }
                else { bump(s, -4); "\"Earn it first.\"" }
            }
            GmAction.COMMIT_PRIORITIES -> { bump(s, 4); "The GM likes hearing that: ${gm.style.cares.lowercase()}." }
            GmAction.NOTHING -> "Nothing changed."
        }
    }

    // ---------- season end ----------

    /** Settle the demand and the season with the GM. Returns news lines. Call after goals are evaluated. */
    fun closeSeason(c: Career, goalsMet: Int, goalsTotal: Int): List<String> {
        val s = state(c)
        if (c.role != Role.HC) return emptyList()
        skip(c)
        val out = mutableListOf<String>()
        bump(s, goalsMet * 5 - (goalsTotal - goalsMet) * 6)
        val d = s.demand
        if (d != null && d.season == c.season) {
            d.met = demandMet(c, d)
            if (d.accepted) {
                if (d.met == true) { bump(s, 10); c.hotSeat = (c.hotSeat - 6).coerceAtLeast(0); out += "You delivered on the GM's demand: ${d.text}." }
                else { bump(s, -10); c.hotSeat = (c.hotSeat + scaleHotSeat(c, 7)).coerceAtMost(100); out += "You fell short of the GM's demand: ${d.text}." }
            }
        }
        return out
    }

    fun demandMet(c: Career, d: GmDemand): Boolean = when (d.kind) {
        DemandKind.BEAT_RIVAL -> c.schedule.any { it.played && it.involves(c.userTeamId) && it.involves(d.opponentId) && it.winnerId() == c.userTeamId }
        DemandKind.POWER_RANKING -> c.userSeason.rank in 1..d.target
        DemandKind.PLAY_YOUTH -> youngStarters(c) >= d.target
        DemandKind.PLAYOFF_WIN -> c.schedule.any { it.played && it.involves(c.userTeamId) && it.week >= c.firstPostseasonWeek && it.winnerId() == c.userTeamId }
        DemandKind.CHEMISTRY -> c.chemistry >= d.target
        DemandKind.UNDER_BUDGET -> Staff.payrollK(c) <= d.target
    }

    /** Starters on offense and defense who are 25 or younger. */
    fun youngStarters(c: Career): Int {
        val byId = c.roster.associateBy { it.id }
        return com.pocketcoach.engine.model.Position.entries.filter { it.side != com.pocketcoach.engine.model.Side.SPECIAL }
            .sumOf { pos -> c.depth[pos].orEmpty().take(com.pocketcoach.engine.data.RosterGen.startersAt(pos)).count { id -> (byId[id]?.age ?: 99) <= 25 } }
    }

    /** Progress line for the GM screen. */
    fun demandProgress(c: Career, d: GmDemand): String = when (d.kind) {
        DemandKind.BEAT_RIVAL -> {
            val g = c.schedule.filter { it.involves(c.userTeamId) && it.involves(d.opponentId) }
            if (g.none { it.played }) "Not played yet" else if (demandMet(c, d)) "Won" else "Lost"
        }
        DemandKind.POWER_RANKING -> "No. ${c.userSeason.rank} now"
        DemandKind.PLAY_YOUTH -> "${youngStarters(c)} now"
        DemandKind.PLAYOFF_WIN -> if (demandMet(c, d)) "Won" else "Decided in the postseason"
        DemandKind.CHEMISTRY -> "Chemistry ${c.chemistry} now"
        DemandKind.UNDER_BUDGET -> "Pay ${FrontOffice.money(Staff.payrollK(c))} of ${FrontOffice.money(d.target)} allowed"
    }

    /**
     * The GM has the final say on firing. Very low trust plus a hot seat costs you the job even when the goals
     * alone wouldn't; very high trust saves you once per GM (never on Ruthless). Never fires on "Firing off" or
     * in a first season here.
     */
    fun decideFiring(c: Career, firedByGoals: Boolean): Boolean {
        if (c.role != Role.HC || c.difficulty == Difficulty.NO_FIRING) return firedByGoals
        val s = state(c)
        if (firedByGoals) {
            if (c.difficulty != Difficulty.RUTHLESS && s.confidence >= 75 && s.stoodBySeason == 0) {
                s.stoodBySeason = c.season
                bump(s, -30)
                c.news.add(0, "General manager ${s.gm.name} stood by you when the owner wanted a change. You get one more year.")
                s.log.add(0, "${c.season}: the GM saved your job. That won't happen twice.")
                return false
            }
            return true
        }
        val honeymoon = Goals.seasonsInJob(c) == 0
        if (!honeymoon && s.confidence <= 10 && c.hotSeat >= 70) {
            c.news.add(0, "General manager ${s.gm.name} lost faith in you.")
            return true
        }
        return false
    }

    /** End-of-season review meeting (head coaches who keep the job). */
    fun reviewMeeting(c: Career) {
        val s = state(c)
        if (c.role != Role.HC || c.fired) return
        val d = s.demand?.takeIf { it.season == c.season && it.accepted }
        val verdict = when {
            s.confidence >= 70 -> "\"Good year. You have my full support.\""
            s.confidence >= 45 -> "\"Solid. Let's build on it.\""
            s.confidence >= 25 -> "\"We need more from you next year.\""
            else -> "\"I'll be honest: I'm running out of reasons to defend you.\""
        }
        val demandLine = d?.let { if (it.met == true) " You did what I asked." else " You didn't do what I asked." } ?: ""
        s.meeting = GmMeeting(MeetingKind.REVIEW, c.season, "${s.gm.name}: $verdict$demandLine", listOf(
            GmTopic("Anything you need for next season?", listOf(
                GmChoice("Ask for more resources", "With trust 60+, next season's staff budget goes up 8%. Otherwise trust -4.", GmAction.ASK_RESOURCES),
                GmChoice("Promise to focus on the GM's priorities", "Trust +4.", GmAction.COMMIT_PRIORITIES),
                GmChoice("Nothing for now", "No change.", GmAction.NOTHING),
            )),
        ))
    }

    // ---------- the GM changes ----------

    /**
     * Offseason (you stayed): the GM may retire, leave for a bigger job or be let go. A new GM starts fresh with
     * you, but if your seat is already hot, a new boss often wants their own coach. Returns news lines.
     */
    fun offseason(c: Career): List<String> {
        val s = state(c)
        // A coordinator's demand and meeting were never theirs; clear stale ones.
        if (c.role != Role.HC) { s.meeting = null; s.demand = null }
        val rng = Random(c.worldSeed + c.season * 61L + c.userTeamId.hashCode())
        val gm = s.gm
        val years = c.season - gm.since
        val age = gm.age(c.season)
        val wins = c.userSeason.wins
        val chance = 5 + (if (age >= 64) 18 else 0) + (if (years >= 10) 6 else 0) + (if (wins <= 4) 14 else 0) + (if (wins >= 12) 4 else 0)
        if (rng.nextInt(100) >= chance) return emptyList()
        val why = when {
            age >= 64 -> "retired"
            wins >= 12 -> "left to run another club"
            wins <= 4 -> "was let go by the owner"
            else -> listOf("retired", "left for another job", "stepped down")[rng.nextInt(3)]
        }
        return replace(c, s, "General manager ${gm.name} $why.")
    }

    private fun replace(c: Career, s: GmState, headline: String): List<String> {
        s.generation++
        val next = forClub(c, c.userTeamId, c.season + 1, generation = s.generation, newHire = true)
        val out = mutableListOf(headline, "${c.userTeam.club} hired ${next.name} (${next.style.label.lowercase()}) as general manager.")
        s.gm = next
        s.confidence = 50
        s.demand = null
        s.meeting = null
        s.budgetPct = 0
        s.stoodBySeason = 0
        if (c.role == Role.HC && c.hotSeat >= 60) {
            c.hotSeat = (c.hotSeat + 8).coerceAtMost(100)
            out += "The new GM didn't hire you. With your seat already warm, that's a risk."
        }
        s.log.add(0, "New GM: ${next.name}, ${next.style.label.lowercase()}.")
        trimLog(s)
        return out
    }

    /** Why you can't go to the owner right now, or null if you can. */
    fun ownerProblem(c: Career): String? {
        val s = state(c)
        return when {
            c.role != Role.HC -> "Only head coaches have the owner's ear"
            c.fired -> "You've already been let go"
            c.phase != SeasonPhase.REVIEW && c.phase != SeasonPhase.OFFSEASON -> "Only after the season"
            s.ownerSeason != 0 -> "You already went over the GM's head at this club"
            s.confidence > 40 -> "Things with the GM aren't bad enough to risk it"
            c.reputation < 60 -> "You need a bigger name (reputation 60+) for the owner to side with you"
            else -> null
        }
    }

    /** The odds the owner sides with you, in percent. */
    fun ownerChance(c: Career): Int {
        val grade = c.history.lastOrNull { it.teamId == c.userTeamId }?.grade ?: 50
        return ((c.reputation - 50) * 2 + (grade - 50) + 20).coerceIn(10, 85)
    }

    /**
     * Go over the GM's head: the owner replaces the GM (a fresh start, hot seat cools), or sides with the GM
     * (hot seat jumps and trust collapses). Once per job. Returns the result lines.
     */
    fun goToOwner(c: Career): List<String> {
        ownerProblem(c)?.let { return listOf(it) }
        val s = state(c)
        s.ownerSeason = c.season
        val rng = Random(c.worldSeed + c.season * 89L + 5)
        val out = if (rng.nextInt(100) < ownerChance(c)) {
            val lines = replace(c, s, "The owner sided with you. General manager ${s.gm.name} is out.")
            s.confidence = 60
            c.hotSeat = (c.hotSeat - 10).coerceAtLeast(0)
            s.ownerSeason = c.season
            lines
        } else {
            s.confidence = 5
            c.hotSeat = (c.hotSeat + 20).coerceAtMost(100)
            listOf("The owner backed general manager ${s.gm.name}. Going over the GM's head has made your seat much hotter.")
        }
        out.reversed().forEach { c.news.add(0, it) }
        return out
    }

    /** One line for the Career tab. */
    fun line(c: Career): String {
        val s = state(c)
        return "${s.gm.name} · ${s.gm.style.label}" + if (c.role == Role.HC) " · trust ${s.confidence}" else ""
    }

    private fun trimLog(s: GmState) { while (s.log.size > 12) s.log.removeAt(s.log.lastIndex) }
}
