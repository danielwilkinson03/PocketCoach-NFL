package com.pocketcoach.engine.season

import kotlinx.serialization.Serializable

/** Super Bowl week, the Pro Bowl Games, NFL Honors night and Hall of Fame day: everything the save keeps about them. */
@Serializable
class BigStageState(
    var week: SuperBowlWeekState = SuperBowlWeekState(),
    var honors: HonorsNightState = HonorsNightState(),
    /** This season's Pro Bowl Games (null until something is picked or played). */
    var proBowl: ProBowlState? = null,
    /** Past Pro Bowl Games, newest first. */
    var proBowls: MutableList<ProBowlLine> = mutableListOf(),
    var hallDay: HallDayState = HallDayState(),
)

/** The week everybody in the league stops for: is it here, and what is there to do? */
object BigStage {
    /** The Super Bowl, when it is the only game left to play. Everyone gets the week, whoever is in it. */
    fun superBowl(c: Career): ScheduledGame? =
        if (c.phase != SeasonPhase.POSTSEASON) null else c.schedule.firstOrNull { it.week == c.week && !it.played && Postseason.isSuperBowl(it) }

    fun isWeek(c: Career) = superBowl(c) != null

    /** You coach in this Super Bowl. */
    fun youPlay(c: Career) = superBowl(c)?.involves(c.userTeamId) == true

    /** The Super Bowl is about to be decided: whatever you left alone this week happens without you. */
    fun beforeKickoff(c: Career) {
        if (c.phase != SeasonPhase.POSTSEASON) return
        ProBowl.finishWithoutYou(c)
        HonorsNight.finish(c)
    }
}
