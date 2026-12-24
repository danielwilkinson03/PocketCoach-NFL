package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.PositionGroup

/** Where a to-do item sends you. */
enum class TodoTarget { PRACTICE, GAME_PLAN, DEPTH_CHART, LOCKER_ROOM, SCOUTING, ROSTER, TRADES, CALL_SHEET, PRESS, STORYLINES, RIVALRY, INJURY_REPORT, OPPONENT_FILM, GENERAL_MANAGER, REST_STARTERS, WAIVERS }

/**
 * One line of the week hub's to-do list. [needsYou] items are real problems (an injured starter, a trade
 * offer on the table); the rest are reminders that your staff will cover if you skip them.
 */
data class TodoItem(val text: String, val target: TodoTarget, val needsYou: Boolean, val done: Boolean = false)

object WeekTodo {
    /** Ids of the current starters (healthy or not), by the depth chart. */
    fun starterIds(c: Career): Set<Int> = Position.entries.flatMap { pos ->
        val n = RosterGen.startersAt(pos).let { if (pos == Position.CB) 2 else it }
        WeekPlanner.ordered(c, pos).take(n).map { it.id }
    }.toSet()

    fun injuredStarters(c: Career): List<com.pocketcoach.engine.model.Player> {
        val ids = starterIds(c)
        return c.roster.filter { it.id in ids && it.injured }
    }

    /** Starters (by the depth chart) who are suspended or on injured reserve. */
    fun unavailableStarters(c: Career): List<com.pocketcoach.engine.model.Player> {
        val ids = starterIds(c)
        return c.roster.filter { it.id in ids && !it.injured && !it.available }
    }

    /** The week's to-do list, things that need you first. Empty when there's no game this week. */
    fun items(c: Career): List<TodoItem> {
        if (c.userGameThisWeek() == null) return emptyList()
        val out = mutableListOf<TodoItem>()
        val p = c.prep

        // Questionable and doubtful starters: play them or sit them (the trainers decide if you don't).
        injuredStarters(c).filter { WeekPlanner.controlsPosition(c.role, it.position) && Injuries.canPlayHurt(it) }.let { q ->
            if (q.isNotEmpty()) {
                val open = q.filter { it.id !in p.injuryCalls }
                val names = q.take(2).joinToString(", ") { "${it.position.label} ${it.shortName}" } + if (q.size > 2) " and ${q.size - 2} more" else ""
                out += TodoItem("Game-time decision: $names. Play or sit?", TodoTarget.INJURY_REPORT, needsYou = open.isNotEmpty(), done = open.isEmpty())
            }
        }
        injuredStarters(c).filter { WeekPlanner.controlsPosition(c.role, it.position) && !Injuries.canPlayHurt(it) }.let { hurt ->
            if (hurt.isNotEmpty()) {
                val names = hurt.take(2).joinToString(", ") { "${it.position.label} ${it.shortName}" } + if (hurt.size > 2) " and ${hurt.size - 2} more" else ""
                out += TodoItem("Injured starter${if (hurt.size > 1) "s" else ""}: $names. Check the depth chart.", TodoTarget.DEPTH_CHART, needsYou = !p.depthSet, done = p.depthSet)
            }
        }
        RestStarters.offered(c).takeIf { it > 0 }?.let { seed ->
            val decided = c.gameWeek.restDecided
            out += TodoItem("You're locked in as the No. $seed seed. Rest your starters?", TodoTarget.REST_STARTERS, needsYou = !decided, done = decided)
        }
        c.event?.let { out += TodoItem("Locker room: ${it.title}", TodoTarget.LOCKER_ROOM, needsYou = true) }
        c.discipline.case?.let { out += TodoItem("${it.kind.label}: ${it.title}. Your call.", TodoTarget.LOCKER_ROOM, needsYou = true) }
        unavailableStarters(c).filter { WeekPlanner.controlsPosition(c.role, it.position) }.let { out2 ->
            if (out2.isNotEmpty()) {
                val names = out2.take(2).joinToString(", ") { "${it.position.label} ${it.shortName} (${it.outReason!!.lowercase()})" } + if (out2.size > 2) " and ${out2.size - 2} more" else ""
                out += TodoItem("Starter${if (out2.size > 1) "s" else ""} can't play: $names. Check the depth chart.", TodoTarget.DEPTH_CHART, needsYou = !p.depthSet, done = p.depthSet)
            }
        }
        storyDecisions(c).take(2).forEach { out += TodoItem("${it.headline}: decision needed.", TodoTarget.STORYLINES, needsYou = true) }
        c.gm?.meeting?.takeIf { c.gm?.teamId == c.userTeamId }?.let { out += TodoItem("General manager: ${it.kind.label.lowercase()}", TodoTarget.GENERAL_MANAGER, needsYou = false) }
        c.media.press?.let { out += TodoItem("Press conference: ${it.title}", TodoTarget.PRESS, needsYou = false) }

        val tired = PositionGroup.entries.filter { WeekPlanner.controlsGroup(c.role, it) && WeekPlanner.projectedEnergy(c, it) < 60 }
        if (tired.isNotEmpty()) {
            val who = tired.joinToString(", ") { if (it == PositionGroup.ST) "special teams" else it.label }
            out += TodoItem("$who will be worn down on game day. Lighten practice or rest players.", TodoTarget.PRACTICE, needsYou = true)
        }

        c.office.incoming?.let { t -> out += TodoItem("${c.info(t.teamId).club} called with a trade offer.", TodoTarget.TRADES, needsYou = true) }
        val active = FrontOffice.active(c).size
        if (active > FrontOffice.ROSTER_LIMIT) out += TodoItem("${active - FrontOffice.ROSTER_LIMIT} over the 53-man limit. Release someone or your staff will.", TodoTarget.ROSTER, needsYou = true)
        val hurtLong = c.roster.count { !it.reserve && it.injuryWeeks > FrontOffice.RESERVE_GAMES && FrontOffice.ownsPosition(c.role, it.position) }
        if (hurtLong > 0) out += TodoItem("${plural(hurtLong, "player")} out more than a month: use injured reserve to open a roster spot.", TodoTarget.ROSTER, needsYou = false)
        val ready = c.roster.count { it.reserve && !it.injured && it.reserveGames >= FrontOffice.RESERVE_GAMES && FrontOffice.ownsPosition(c.role, it.position) }
        if (ready > 0) out += TodoItem("${plural(ready, "player")} ready to come off injured reserve.", TodoTarget.ROSTER, needsYou = false)
        Holdouts.open(c).firstOrNull()?.let { h -> out += TodoItem("${h.name} is holding out (${plural(h.games, "game")} missed). Pay him, trade him or wait.", TodoTarget.ROSTER, needsYou = false) }
        Waivers.wire(c).size.let { if (it > 0 && !Waivers.settled(c)) out += TodoItem("${plural(it, "player")} on the waiver wire" + (c.moves.waivers.claims.size.let { n -> if (n > 0) ", ${plural(n, "claim")} in" else "" }), TodoTarget.WAIVERS, needsYou = false, done = c.moves.waivers.claims.isNotEmpty()) }
        if (c.draft.points > 0) out += TodoItem("${plural(c.draft.points, "scouting trip")} left this week for the draft", TodoTarget.SCOUTING, needsYou = false)

        RivalryWeek.thisWeek(c)?.let { cd ->
            out += TodoItem("Hate week: pick how you handle the ${cd.game.rivalry}", TodoTarget.RIVALRY, needsYou = false, done = RivalryWeek.approach(c) != null)
        }
        out += TodoItem("Set practice", TodoTarget.PRACTICE, needsYou = false, done = p.practiceSet)
        out += TodoItem("Pick game plan points", TodoTarget.GAME_PLAN, needsYou = false, done = p.planSet)
        if (OpponentFilm.available(c)) out += TodoItem("Study the opponent's film (a small edge on game day)", TodoTarget.OPPONENT_FILM, needsYou = false, done = OpponentFilm.grade(c).done)
        if (c.callSheet.isEmpty) out += TodoItem("Build your call sheet (one-tap plays in games)", TodoTarget.CALL_SHEET, needsYou = false)
        return out.sortedWith(compareBy({ it.done }, { !it.needsYou }))
    }

    /** Player storylines waiting on a one-tap decision from you. */
    fun storyDecisions(c: Career): List<Storyline> = c.media.storylines.filter { it.active && it.choices.isNotEmpty() }

    fun needsYouCount(c: Career) = items(c).count { it.needsYou && !it.done }
}
