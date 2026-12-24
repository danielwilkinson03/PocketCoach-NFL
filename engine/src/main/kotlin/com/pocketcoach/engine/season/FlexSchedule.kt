package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Flexible scheduling, by the league's real 2026 windows. Sunday night can change in Weeks 5 to 17 (twice at most
 * through Week 10), Monday night in Weeks 12 to 17 and Thursday night in Weeks 13 to 17 (twice at most). Only Sunday
 * afternoon games move into prime time, and the game they replace takes their afternoon spot. The last week has no
 * times until the week before it is played.
 */
object FlexSchedule {
    /** How much better a game must be before the league moves it. */
    private const val WORTH_MOVING = 15.0
    private const val MOST_NIGHT_GAMES = 7

    enum class Slot(val label: String) { SUNDAY("Sunday night"), MONDAY("Monday night"), THURSDAY("Thursday night") }

    private fun day(g: ScheduledGame): LocalDate? = runCatching { LocalDate.parse(g.date.take(10)) }.getOrNull()
    private fun isNight(g: ScheduledGame) = g.time >= "19:00"

    fun slotOf(g: ScheduledGame): Slot? = if (!isNight(g)) null else when (day(g)?.dayOfWeek) {
        DayOfWeek.SUNDAY -> Slot.SUNDAY
        DayOfWeek.MONDAY -> Slot.MONDAY
        DayOfWeek.THURSDAY -> Slot.THURSDAY
        else -> null
    }

    fun weekStart(c: Career) {
        if (c.week == c.regularWeeks) { lastWeek(c); return }
        // Sunday night: 12 days of notice through Week 13, 6 days after that. Monday 12 days, Thursday 21.
        if (c.week + 1 in 5..13) flex(c, c.week + 1, Slot.SUNDAY)
        if (c.week in 14..17) flex(c, c.week, Slot.SUNDAY)
        if (c.week + 1 in 12..17) flex(c, c.week + 1, Slot.MONDAY)
        if (c.week + 3 in 13..17) flex(c, c.week + 3, Slot.THURSDAY)
    }

    /** How much the country wants to watch a game right now: good teams, close races, big names. */
    fun interest(c: Career, g: ScheduledGame): Double {
        val n = c.teams.size
        val ranks = listOf(g.homeId, g.awayId).map { c.ts(it)?.rank?.takeIf { r -> r > 0 } ?: n }
        var x = ranks.sumOf { (n + 1 - it).toDouble() } * 32 / n + (n + 1 - ranks.max()) * 0.5
        x += (c.info(g.homeId).brand + c.info(g.awayId).brand) * 0.1
        if (g.division) {
            val h = c.ts(g.homeId); val a = c.ts(g.awayId)
            if (h != null && a != null && h.pct >= 0.5 && a.pct >= 0.5) x += 6
        }
        if (g.rivalry.isNotEmpty()) x += 3
        return x
    }

    private fun nightGames(c: Career, id: String) = c.schedule.count { it.week <= c.regularWeeks && it.involves(id) && isNight(it) }

    private fun used(c: Career, slot: Slot, weeks: IntRange) =
        GameWeek.state(c).moves.filter { it.week in weeks }.count { m -> slotOf(ScheduledGame(m.week, m.homeId, m.awayId, false, date = m.toDate, time = m.toTime)) == slot }

    private fun flex(c: Career, week: Int, slot: Slot) {
        if (slot == Slot.SUNDAY && week <= 10 && used(c, slot, 5..10) >= 2) return
        if (slot == Slot.THURSDAY && used(c, slot, 13..17) >= 2) return
        val games = c.schedule.filter { it.week == week && !it.played && !it.neutral }
        // Holiday games stay where they are.
        if (slot == Slot.THURSDAY && week == Schedule.thanksgivingWeek(c.season)) return
        val current = games.filter { slotOf(it) == slot && !holiday(it) }.minByOrNull { interest(c, it) } ?: return
        val bar = interest(c, current) + WORTH_MOVING
        val best = games.filter { day(it)?.dayOfWeek == DayOfWeek.SUNDAY && !isNight(it) }
            .filter { g -> listOf(g.homeId, g.awayId).all { nightGames(c, it) < MOST_NIGHT_GAMES } }
            .sortedByDescending { interest(c, it) }
            .takeWhile { interest(c, it) >= bar }
            .firstOrNull { legalSwap(c, it, current) } ?: return
        val (d, t) = current.date to current.time
        move(c, current, best.date, afternoon(c, current, best.time))
        move(c, best, d, t)
        announce(c, best, current, slot)
    }

    private fun holiday(g: ScheduledGame): Boolean = day(g)?.let { it.monthValue == 12 && it.dayOfMonth in 24..25 } ?: false

    /** Nobody plays on fewer than four days of rest, and nobody gets a third short week. */
    private fun legalSwap(c: Career, a: ScheduledGame, b: ScheduledGame): Boolean {
        val dates = mapOf(a to b.date, b to a.date)
        for (id in listOf(a.homeId, a.awayId, b.homeId, b.awayId)) {
            val days = c.schedule.filter { it.involves(id) && it.week <= c.regularWeeks }.sortedBy { it.week }
                .mapNotNull { g -> runCatching { LocalDate.parse((dates[g] ?: g.date).take(10)) }.getOrNull() }
            val gaps = days.zipWithNext { x, y -> ChronoUnit.DAYS.between(x, y).toInt() }
            if (gaps.any { it < 4 } || gaps.count { it <= 5 } > 2) return false
        }
        return true
    }

    private fun western(c: Career, g: ScheduledGame): Boolean =
        DataPackLoader.venue(c.info(g.homeId).stadium, c.info(g.homeId).city)?.timezone in setOf("America/Los_Angeles", "America/Denver", "America/Phoenix")

    private fun afternoon(c: Career, g: ScheduledGame, time: String) = if (time < "16:00" && western(c, g)) "16:05" else time

    private fun move(c: Career, g: ScheduledGame, date: String, time: String) {
        GameWeek.state(c).moves += FlexNotice(g.week, g.homeId, g.awayId, g.date, g.time, date, time, c.week)
        g.date = date
        g.time = time
    }

    /** The latest move of a game this season, or null when it is still where the schedule first put it. */
    fun moveOf(c: Career, g: ScheduledGame): FlexNotice? =
        if (c.gameWeek.season != c.season || g.week == c.regularWeeks) null
        else c.gameWeek.moves.lastOrNull { it.week == g.week && it.homeId == g.homeId && it.awayId == g.awayId }

    /** "Sunday night", or "Sunday, 1:00 PM ET". */
    fun whenText(date: String, time: String): String {
        val d = runCatching { LocalDate.parse(date.take(10)) }.getOrNull() ?: return ""
        val name = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.US)
        val h = time.take(2).toIntOrNull() ?: return name
        if (h >= 19) return "$name night"
        return "$name, ${if (h > 12) h - 12 else h}:${time.substring(3, 5)} ${if (h >= 12) "PM" else "AM"} ET"
    }

    private fun matchup(c: Career, g: ScheduledGame) = "${c.info(g.awayId).club} at ${c.info(g.homeId).club}"

    private fun announce(c: Career, up: ScheduledGame, down: ScheduledGame, slot: Slot) {
        val mine = up.involves(c.userTeamId) || down.involves(c.userTeamId)
        val head = "Week ${up.week} flex: ${matchup(c, up)} moves to ${slot.label}"
        News.schedule(c, head, "The league wants its best game in prime time. ${matchup(c, down)} moves to ${whenText(down.date, down.time)}.", listOf(up.homeId, up.awayId, down.homeId, down.awayId), mine)
        if (up.involves(c.userTeamId)) c.news.add(0, "Your Week ${up.week} game against ${c.info(up.opponentOf(c.userTeamId)).club} has been flexed to ${slot.label}.${restNote(c, up)}")
        if (down.involves(c.userTeamId)) c.news.add(0, "Your Week ${down.week} game against ${c.info(down.opponentOf(c.userTeamId)).club} is out of prime time: ${whenText(down.date, down.time)}.${restNote(c, down)}")
    }

    /** What a move does to your rest before that game and the next one. */
    private fun restNote(c: Career, g: ScheduledGame): String {
        val before = TravelRest.daysRest(c, c.userTeamId, g)
        val next = c.schedule.filter { it.week in (g.week + 1)..c.regularWeeks && it.involves(c.userTeamId) }.minByOrNull { it.week }
        val after = next?.let { TravelRest.daysRest(c, c.userTeamId, it) }
        return when {
            before != null && before <= 5 -> " That makes it a short week."
            after != null && after <= 6 -> " It leaves you $after days to get ready for Week ${next.week}."
            else -> ""
        }
    }

    // ---------- the last week ----------

    /** Two games on Saturday, the biggest one on Sunday night, the rest on Sunday afternoon. */
    private fun lastWeek(c: Career) {
        val games = c.schedule.filter { it.week == c.week && !it.played && !it.neutral }
        val s = SeedLocks.ensure(c)
        fun alive(id: String) = id !in s.out && id !in s.locked
        fun stakes(g: ScheduledGame): Double {
            val live = listOf(g.homeId, g.awayId).count(::alive)
            val decider = live == 2 && listOf(g.homeId, g.awayId).toSet() == SeasonEngine.standings(c, c.info(g.homeId).division).take(2).map { it.id }.toSet()
            return interest(c, g) + live * 25 + if (decider) 25 else 0
        }
        val order = games.sortedByDescending(::stakes)
        val sunday = Schedule.openingSunday(c.season).plusWeeks(c.week - 1L)
        val night = order.firstOrNull() ?: return
        // A club that played on Monday night doesn't play on Saturday.
        val saturday = order.drop(1).filter { g ->
            listOf(g.homeId, g.awayId).all { id ->
                val last = c.schedule.filter { it.week < g.week && it.involves(id) }.maxByOrNull { it.week }?.let(::day)
                last == null || ChronoUnit.DAYS.between(last, sunday.minusDays(1)) >= 6
            }
        }.take(2)
        for (g in games) {
            val at = saturday.indexOf(g)
            val (d, t) = when {
                g === night -> sunday to "20:20"
                at == 0 -> sunday.minusDays(1) to "20:00"
                at == 1 -> sunday.minusDays(1) to "16:30"
                western(c, g) -> sunday to "16:25"
                else -> sunday to "13:00"
            }
            g.date = d.toString()
            g.time = t
        }
        c.userGameThisWeek()?.let { c.news.add(0, "The Week ${c.week} schedule is out: you play ${c.info(it.opponentOf(c.userTeamId)).club} on ${whenText(it.date, it.time)}.") }
        News.schedule(c, "Week ${c.week} schedule set: ${matchup(c, night)} is the last game of the season",
            "Saturday: ${saturday.reversed().joinToString(" and ") { matchup(c, it) }}. Everyone else plays on Sunday afternoon.", listOf(night.homeId, night.awayId), false)
    }
}
