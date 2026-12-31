package com.pocketcoach.engine.season

import kotlinx.serialization.Serializable

/** One game moved to a new time during the season. */
@Serializable
class FlexNotice(
    val week: Int,
    val homeId: String,
    val awayId: String,
    val fromDate: String,
    val fromTime: String,
    val toDate: String,
    val toTime: String,
    /** The week it was announced in. */
    val announced: Int,
)

/** Short weeks and travel, flexed games, and resting starters (one place in the save for all three). */
@Serializable
class GameWeekState(
    /** The season the lists below belong to. */
    var season: Int = 0,
    /** Every game moved this season, oldest first. */
    val moves: MutableList<FlexNotice> = mutableListOf(),
    /** The week you chose to fly out early for (0 = none). */
    var earlyFlightWeek: Int = 0,
    /** Going into the last week: clubs whose playoff seed can't change any more, and that seed. */
    val locked: MutableMap<String, Int> = mutableMapOf(),
    /** Going into the last week: clubs that can't make the playoffs any more. */
    val out: MutableSet<String> = mutableSetOf(),
    var locksReady: Boolean = false,
    /** Computer clubs that rest their starters in the last week. */
    val resting: MutableSet<String> = mutableSetOf(),
    /** Your players who sit out the last week. */
    val sitting: MutableSet<Int> = mutableSetOf(),
    /** You made the call on who sits. */
    var restDecided: Boolean = false,
    /** Your players who sat and haven't played since. */
    val rusty: MutableSet<Int> = mutableSetOf(),
)

/** The hooks the season calls, so the shared week code only needs one line for each. */
object GameWeek {
    fun state(c: Career): GameWeekState {
        if (c.gameWeek.season != c.season) c.gameWeek = GameWeekState(season = c.season)
        return c.gameWeek
    }

    /** A new week has begun: the league moves games, and in the last week clubs find out what is still at stake. */
    fun weekStart(c: Career) {
        if (c.phase != SeasonPhase.REGULAR || c.week > c.regularWeeks) return
        FlexSchedule.weekStart(c)
        if (c.week == c.regularWeeks) RestStarters.weekStart(c)
    }
}
