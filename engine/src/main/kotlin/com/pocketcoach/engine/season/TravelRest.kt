package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.VenueInfo
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** A club's trip to a game. [hours] = how far the body clock is off; positive when flying east. */
class Trip(val city: String, val hours: Int, val overseas: Boolean)

/** One reason a club is fresher or more tired than usual on game day. */
class RestLine(val text: String, val energy: Int)

class RestReport(val days: Int?, val trip: Trip?, val lines: List<RestLine>) {
    /** Game-day energy gained or lost, on the 0 to 100 energy scale. */
    val energy: Int get() = lines.sumOf { it.energy }.coerceIn(-16, 6)
}

/**
 * Short weeks and travel: how many days a club has had since its last game, how far it flew, and what both do to
 * its players' energy. The same rules apply to every club, worked out from the schedule's real dates and stadiums.
 */
object TravelRest {
    const val SHORT_WEEK = -8
    const val SIX_DAYS = -2
    const val EXTRA_DAYS = 3
    const val BYE = 5
    /** Points on the scoreboard that one point of energy is worth in games decided by the score model. */
    const val POINTS_PER_ENERGY = 0.12
    /** Trips that cost at least this much can be softened by flying out early. */
    private const val LONG_TRIP = 3

    private fun day(g: ScheduledGame): LocalDate? = runCatching { LocalDate.parse(g.date.take(10)) }.getOrNull()

    fun isOverseas(v: VenueInfo?): Boolean = v != null && v.state.isBlank() && v.timezone.isNotBlank()

    /** Days between a club's last game and [g], or null before its first game of the season. */
    fun daysRest(c: Career, teamId: String, g: ScheduledGame): Int? {
        val last = c.schedule.filter { it.week < g.week && it.involves(teamId) }.maxByOrNull { it.week } ?: return null
        return ChronoUnit.DAYS.between(day(last) ?: return null, day(g) ?: return null).toInt()
    }

    /** A club's trip to [g], or null when it plays in its own stadium. */
    fun trip(c: Career, teamId: String, g: ScheduledGame): Trip? {
        if (g.homeId == teamId && !g.neutral) return null
        val home = c.info(teamId).let { DataPackLoader.venue(it.stadium, it.city) } ?: return null
        val site = GameDay.venueFor(c, g) ?: return null
        if (site.name == home.name) return null
        val noon = (day(g) ?: return null).atTime(12, 0)
        fun offset(v: VenueInfo) = runCatching { ZoneId.of(v.timezone).rules.getOffset(noon).totalSeconds / 3600.0 }.getOrNull()
        var hours = ((offset(site) ?: return null) - (offset(home) ?: return null)).roundToInt()
        // The far side of the world is closer going the other way round.
        if (hours > 12) hours -= 24 else if (hours < -12) hours += 24
        return Trip(site.city.ifBlank { g.city }, hours, isOverseas(site))
    }

    private fun tripCost(t: Trip): Int = when {
        t.overseas -> -3 - min(abs(t.hours), 8) / 2
        abs(t.hours) >= 3 -> -3
        abs(t.hours) == 2 -> -1
        else -> 0
    }

    fun report(c: Career, teamId: String, g: ScheduledGame): RestReport {
        val lines = mutableListOf<RestLine>()
        val user = teamId == c.userTeamId
        val days = daysRest(c, teamId, g)
        when {
            days == null -> {}
            days <= 5 -> lines += RestLine("Short week: $days days since the last game", SHORT_WEEK)
            days == 6 -> lines += RestLine("6 days of rest, one fewer than usual", SIX_DAYS)
            // Your own players already get their extra bye-week recovery when the bye ends.
            days >= 13 -> lines += if (user) RestLine("Off a bye: the extra rest is already in your energy", 0) else RestLine("Rested: coming off a bye", BYE)
            days >= 10 -> lines += RestLine("$days days of rest", EXTRA_DAYS)
        }
        if (days != null && days < 13) {
            val last = c.schedule.filter { it.week < g.week && it.involves(teamId) }.maxByOrNull { it.week }!!
            if (last.neutral && isOverseas(GameDay.venueFor(c, last))) lines += RestLine("Just back from ${last.city.ifBlank { "overseas" }}", -3)
        }
        val trip = trip(c, teamId, g)
        if (trip != null) {
            val cost = tripCost(trip)
            if (cost < 0) {
                val clock = if (trip.hours == 0) "" else ", ${plural(abs(trip.hours), "hour")} ${if (trip.hours > 0) "ahead" else "behind"}"
                val early = user && flyingEarly(c, g)
                lines += RestLine("Flight to ${trip.city}$clock" + if (early) " (flying out early)" else "", if (early) cost / 2 else cost)
            }
        }
        return RestReport(days, trip, lines)
    }

    /** Energy your players gain or lose for this week's game. */
    fun userEnergy(c: Career): Int = c.userGameThisWeek()?.let { report(c, c.userTeamId, it).energy } ?: 0

    /** The same for this week's opponent. */
    fun clubEnergy(c: Career, teamId: String): Int =
        c.schedule.firstOrNull { it.week == c.week && it.involves(teamId) }?.let { report(c, teamId, it).energy } ?: 0

    /** The home club's edge in points from rest and travel. */
    fun homeEdge(c: Career, g: ScheduledGame): Double =
        (report(c, g.homeId, g).energy - report(c, g.awayId, g).energy) * POINTS_PER_ENERGY

    // ---------- flying out early ----------

    private fun flyingEarly(c: Career, g: ScheduledGame) = c.gameWeek.season == c.season && c.gameWeek.earlyFlightWeek == g.week

    fun flyingEarly(c: Career): Boolean = c.userGameThisWeek()?.let { flyingEarly(c, it) } ?: false

    /** Long trips let the head coach fly out two days early: half the travel fatigue, one game plan key fewer. */
    fun canFlyEarly(c: Career): Boolean {
        val g = c.userGameThisWeek() ?: return false
        return c.role == com.pocketcoach.engine.model.Role.HC && (trip(c, c.userTeamId, g)?.let { -tripCost(it) >= LONG_TRIP } ?: false)
    }

    fun setFlyEarly(c: Career, on: Boolean) {
        if (c.liveGame != null || (on && !canFlyEarly(c))) return
        GameWeek.state(c).earlyFlightWeek = if (on) c.week else 0
        while (c.prep.gamePlan.size > planKeys(c)) c.prep.gamePlan.remove(c.prep.gamePlan.last())
    }

    /** Game plan keys you can prepare this week. */
    fun planKeys(c: Career): Int = WeekPlanner.maxPlanPoints(c) - if (flyingEarly(c)) 1 else 0
}
