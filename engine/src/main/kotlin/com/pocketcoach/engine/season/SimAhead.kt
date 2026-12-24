package com.pocketcoach.engine.season

import com.pocketcoach.engine.sim.PlayMode

/** How far "sim ahead" should go. */
enum class SimTarget(val label: String, val blurb: String) {
    NEXT_WEEK("Next week", "Sim this week's game and stop."),
    NEXT_DECISION("Until I'm needed", "Keep going until something needs you."),
    END_OF_REGULAR_SEASON("End of regular season", "Sim to the playoffs, still stopping if something needs you."),
}

/** What a sim-ahead run did and why it stopped. */
data class SimReport(val weeks: Int, val results: List<String>, val stopReason: String)

/**
 * Smart sim-ahead: your staff handle each week (practice, game plan, depth chart, locker room) and the games
 * are quick-simmed, but it stops as soon as something needs you: a starter gets hurt, a trade offer
 * comes in, a locker-room situation comes up, or a big game is next (rivalry, a top-10 opponent,
 * a playoff game). Which of these stop it is set in [Settings].
 */
object SimAhead {
    private const val MAX_WEEKS = 24

    fun canSim(c: Career) = !c.fired && (c.phase == SeasonPhase.REGULAR || c.phase == SeasonPhase.POSTSEASON)

    /** Why this week's game is a big one, or null. */
    fun bigGameReason(c: Career): String? {
        val g = c.userGameThisWeek() ?: return null
        val opp = c.info(g.opponentOf(c.userTeamId))
        val where = if (g.neutral) "vs" else if (g.homeId == c.userTeamId) "vs" else "at"
        val rank = c.ts(opp.id)?.rank ?: 0
        return when {
            c.phase == SeasonPhase.POSTSEASON -> "${g.label.ifBlank { g.rivalry.ifBlank { "Playoff game" } }} $where ${opp.club} is up next."
            g.rivalry.isNotBlank() -> "Rivalry week: ${g.rivalry} $where ${opp.club}."
            rank in 1..10 -> "Big game: $where No. $rank ${opp.club}."
            else -> null
        }
    }

    /** Sim one week the way your staff would run it. Returns your result line, if you played. */
    fun simWeek(c: Career): String? {
        val game = c.userGameThisWeek()
        if (game == null) {
            SeasonEngine.endWeek(c)
            return null
        }
        if (!c.prep.practiceSet) WeekPlanner.staffPractice(c)
        RestStarters.staffDecides(c)
        SeasonEngine.prepareForGame(c)
        val sim = SeasonEngine.startLiveGame(c, PlayMode.QUICK_SIM, c.settings.hcCallsOffense, c.settings.hcCallsDefense)
        sim.simToEnd()
        val home = game.homeId == c.userTeamId
        val opp = c.info(game.opponentOf(c.userTeamId))
        val us = if (home) sim.homeScore else sim.awayScore
        val them = if (home) sim.awayScore else sim.homeScore
        val line = "${if (us > them) "W" else if (us == them) "T" else "L"} $us-$them ${if (game.neutral) "vs" else if (home) "vs" else "at"} ${opp.club}"
        SeasonEngine.finishUserGame(c, sim)
        return line
    }

    /** Run sim-ahead to [target]. Leaves the career in REVIEW if the season ends. */
    fun run(c: Career, target: SimTarget): SimReport {
        val s = c.settings
        val results = mutableListOf<String>()
        var weeks = 0
        var reason = ""
        while (weeks < MAX_WEEKS) {
            if (!canSim(c)) { reason = "The season is over."; break }
            // Before simming a week (other than the one you pressed it on): stop for a big game.
            if (weeks > 0 && s.simStopBigGame) {
                bigGameReason(c)?.let { reason = "$it Play it yourself?"; return SimReport(weeks, results, reason) }
                if (ProBowl.canCoach(c)) return SimReport(weeks, results, "You were picked to coach in the Pro Bowl Games.")
            }
            if (weeks > 0 && target != SimTarget.NEXT_WEEK && RestStarters.offered(c) > 0 && !c.gameWeek.restDecided) {
                return SimReport(weeks, results, "You're locked in as the No. ${RestStarters.offered(c)} seed. Rest your starters this week?")
            }
            val hurtBefore = WeekTodo.injuredStarters(c).map { it.id }.toSet()
            val offerBefore = c.office.incoming
            val phaseBefore = c.phase
            val storiesBefore = WeekTodo.storyDecisions(c).map { it.id }.toSet()
            simWeek(c)?.let { results += it }
            weeks++

            if (c.phase == SeasonPhase.REVIEW || c.phase == SeasonPhase.OFFSEASON) { reason = "The season is over."; break }
            if (target == SimTarget.NEXT_WEEK) { reason = ""; break }
            if (s.simStopInjury) {
                val newHurt = WeekTodo.injuredStarters(c).filter { it.id !in hurtBefore }
                if (newHurt.isNotEmpty()) {
                    val p = newHurt.first()
                    reason = "Starter ${p.position.label} ${p.name} is hurt (out ${p.injuryWeeks} week${if (p.injuryWeeks > 1) "s" else ""})" +
                        (if (newHurt.size > 1) " and ${newHurt.size - 1} more starter${if (newHurt.size > 2) "s" else ""}" else "") + ". Check your depth chart."
                    break
                }
            }
            if (s.simStopTrade && c.office.incoming != null && c.office.incoming !== offerBefore) {
                reason = "${c.info(c.office.incoming!!.teamId).club} called with a trade offer."
                break
            }
            if (s.simStopDiscipline && c.discipline.case != null && c.role == com.pocketcoach.engine.model.Role.HC) { reason = "${c.discipline.case!!.kind.label}: ${c.discipline.case!!.title}. Your call."; break }
            if (s.simStopLocker && c.event != null) { reason = "Locker room: ${c.event!!.title}"; break }
            if (s.simStopLocker) {
                WeekTodo.storyDecisions(c).firstOrNull { it.id !in storiesBefore }?.let { reason = "${it.headline} needs a decision."; return SimReport(weeks, results, reason) }
            }
            if (target == SimTarget.END_OF_REGULAR_SEASON && phaseBefore == SeasonPhase.REGULAR && c.phase != SeasonPhase.REGULAR) {
                reason = "The regular season is over."
                break
            }
        }
        return SimReport(weeks, results, reason)
    }

    /** Offseason: let your staff handle re-signings and free agency, and stop at the draft. */
    fun toDraft(c: Career) {
        var guard = 0
        while (c.phase == SeasonPhase.OFFSEASON && (c.offseasonStep == OffseasonStep.RESIGN || c.offseasonStep == OffseasonStep.FREE_AGENCY) && guard++ < 8) {
            SeasonEngine.advanceOffseason(c)
        }
    }
}
